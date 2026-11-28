package com.nrsuite.pro.domain.pcap

import kotlinx.serialization.Serializable
import java.io.BufferedInputStream
import java.io.EOFException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@Serializable
data class PcapPacketMeta(
    val frameNumber: Int,
    val timestampMicros: Long,
    val timestampIso: String,
    val capturedLength: Int,
    val originalLength: Int,
    val protocol: String,
    val source: String,
    val destination: String,
    val info: String
)

@Serializable
data class PcapSummaryReport(
    val fileName: String,
    val fileSizeBytes: Long,
    val formatLabel: String,
    val linkTypeCode: Int,
    val linkTypeName: String,
    val snapLen: Int,
    val totalFrames: Int,
    val minFrameBytes: Int,
    val maxFrameBytes: Int,
    val avgFrameBytes: Double,
    val durationSeconds: Double,
    val firstTimestampIso: String,
    val lastTimestampIso: String,
    val protocolCounts: Map<String, Int>,
    val sampledPackets: List<PcapPacketMeta>,
    val truncatedSampleNote: String? = null
)

object PcapParser {
    private const val MAX_SAMPLED_PACKETS = 500
    private const val MAX_PACKETS_TO_SCAN = 100_000

    fun parse(inputStream: InputStream, fileName: String, fileSizeBytes: Long): PcapSummaryReport {
        val buffered = BufferedInputStream(inputStream, 65536)
        buffered.mark(32)
        val magicBytes = ByteArray(4)
        val readMagic = readFully(buffered, magicBytes)
        if (readMagic < 4) {
            throw IllegalArgumentException("File too small ($readMagic bytes) to be a valid PCAP/PCAPNG capture.")
        }
        buffered.reset()

        val magicBE = ByteBuffer.wrap(magicBytes).order(ByteOrder.BIG_ENDIAN).int
        val magicLE = ByteBuffer.wrap(magicBytes).order(ByteOrder.LITTLE_ENDIAN).int

        return when {
            magicBE == 0x0A0D0D0A -> parsePcapNg(buffered, fileName, fileSizeBytes)
            magicBE == -0x5e4d3c2c || magicLE == -0x5e4d3c2c || // 0xA1B2C3D4
                magicBE == -0x5e4dc3b3 || magicLE == -0x5e4dc3b3 -> // 0xA1B23C4D
                parseClassicPcap(buffered, fileName, fileSizeBytes)
            else -> {
                val hex = magicBytes.joinToString(" ") { "%02X".format(it) }
                throw IllegalArgumentException(
                    "Unsupported capture header magic: $hex. Expected PCAP (A1 B2 C3 D4) or PCAPNG (0A 0D 0D 0A)."
                )
            }
        }
    }

    private fun parseClassicPcap(
        stream: BufferedInputStream,
        fileName: String,
        fileSizeBytes: Long
    ): PcapSummaryReport {
        val header = ByteArray(24)
        if (readFully(stream, header) < 24) {
            throw IllegalArgumentException("Truncated PCAP global header.")
        }

        val magicBE = ByteBuffer.wrap(header, 0, 4).order(ByteOrder.BIG_ENDIAN).int
        val (order, isNano) = when (magicBE) {
            0xA1B2C3D4.toInt() -> ByteOrder.BIG_ENDIAN to false
            0xD4C3B2A1.toInt() -> ByteOrder.LITTLE_ENDIAN to false
            0xA1B23C4D.toInt() -> ByteOrder.BIG_ENDIAN to true
            0x4D3CB2A1.toInt() -> ByteOrder.LITTLE_ENDIAN to true
            else -> throw IllegalArgumentException("Unrecognized PCAP magic.")
        }

        val bb = ByteBuffer.wrap(header).order(order)
        bb.position(4)
        val major = bb.short.toInt() and 0xFFFF
        val minor = bb.short.toInt() and 0xFFFF
        bb.int // thiszone
        bb.int // sigfigs
        val snapLen = bb.int
        val linkType = bb.int

        val linkName = linkTypeName(linkType)
        val formatLabel = "PCAP v$major.$minor (${if (isNano) "ns" else "µs"}, ${if (order == ByteOrder.LITTLE_ENDIAN) "LE" else "BE"})"

        val pktHdr = ByteArray(16)
        val protocolCounts = linkedMapOf<String, Int>()
        val sampled = mutableListOf<PcapPacketMeta>()

        var frameCount = 0
        var totalBytes = 0L
        var minLen = Int.MAX_VALUE
        var maxLen = 0
        var firstTsUs = -1L
        var lastTsUs = -1L

        while (frameCount < MAX_PACKETS_TO_SCAN) {
            val n = readFully(stream, pktHdr)
            if (n == 0) break
            if (n < 16) break

            val pbb = ByteBuffer.wrap(pktHdr).order(order)
            val tsSec = pbb.int.toLong() and 0xFFFFFFFFL
            val tsSub = pbb.int.toLong() and 0xFFFFFFFFL
            val inclLen = pbb.int
            val origLen = pbb.int

            if (inclLen < 0 || inclLen > 1024 * 1024) {
                throw IllegalArgumentException("Invalid packet length ($inclLen bytes) at frame ${frameCount + 1}.")
            }

            val payload = ByteArray(inclLen)
            val got = readFully(stream, payload)
            if (got < inclLen) break

            frameCount++
            val tsUs = if (isNano) tsSec * 1_000_000L + (tsSub / 1000L) else tsSec * 1_000_000L + tsSub
            if (firstTsUs < 0) firstTsUs = tsUs
            lastTsUs = tsUs

            totalBytes += origLen
            if (origLen < minLen) minLen = origLen
            if (origLen > maxLen) maxLen = origLen

            val dissected = dissectFrame(linkType, payload)
            protocolCounts[dissected.protocol] = (protocolCounts[dissected.protocol] ?: 0) + 1

            if (sampled.size < MAX_SAMPLED_PACKETS) {
                sampled.add(
                    PcapPacketMeta(
                        frameNumber = frameCount,
                        timestampMicros = tsUs,
                        timestampIso = formatMicrosIso(tsUs),
                        capturedLength = inclLen,
                        originalLength = origLen,
                        protocol = dissected.protocol,
                        source = dissected.source,
                        destination = dissected.destination,
                        info = dissected.info
                    )
                )
            }
        }

        val durationSec = if (firstTsUs >= 0 && lastTsUs >= firstTsUs) {
            (lastTsUs - firstTsUs) / 1_000_000.0
        } else 0.0

        return PcapSummaryReport(
            fileName = fileName,
            fileSizeBytes = fileSizeBytes,
            formatLabel = formatLabel,
            linkTypeCode = linkType,
            linkTypeName = linkName,
            snapLen = snapLen,
            totalFrames = frameCount,
            minFrameBytes = if (frameCount == 0) 0 else minLen,
            maxFrameBytes = maxLen,
            avgFrameBytes = if (frameCount == 0) 0.0 else totalBytes.toDouble() / frameCount,
            durationSeconds = durationSec,
            firstTimestampIso = if (firstTsUs >= 0) formatMicrosIso(firstTsUs) else "N/A",
            lastTimestampIso = if (lastTsUs >= 0) formatMicrosIso(lastTsUs) else "N/A",
            protocolCounts = protocolCounts.entries.sortedByDescending { it.value }.associate { it.key to it.value },
            sampledPackets = sampled,
            truncatedSampleNote = if (frameCount > MAX_SAMPLED_PACKETS) {
                "Showing first $MAX_SAMPLED_PACKETS packet metadata rows out of $frameCount frames."
            } else null
        )
    }

    private fun parsePcapNg(
        stream: BufferedInputStream,
        fileName: String,
        fileSizeBytes: Long
    ): PcapSummaryReport {
        val hdr = ByteArray(8)
        if (readFully(stream, hdr) < 8) throw IllegalArgumentException("Truncated PCAPNG block header.")
        // Determine endianness from SHB byte-order magic at offset 8..11
        val shbLenLE = ByteBuffer.wrap(hdr, 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
        val shbRest = ByteArray(16)
        if (readFully(stream, shbRest) < 8) throw IllegalArgumentException("Truncated PCAPNG SHB.")
        val byteOrderMagicBE = ByteBuffer.wrap(shbRest, 0, 4).order(ByteOrder.BIG_ENDIAN).int
        val order = if (byteOrderMagicBE == 0x1A2B3C4D) ByteOrder.BIG_ENDIAN else ByteOrder.LITTLE_ENDIAN
        val blockLen = ByteBuffer.wrap(hdr, 4, 4).order(order).int
        val remainingShb = (blockLen - 8 - 16).coerceAtLeast(0)
        if (remainingShb > 0) skipFully(stream, remainingShb.toLong())

        var linkType = 1
        var snapLen = 65535
        val protocolCounts = linkedMapOf<String, Int>()
        val sampled = mutableListOf<PcapPacketMeta>()
        var frameCount = 0
        var totalBytes = 0L
        var minLen = Int.MAX_VALUE
        var maxLen = 0
        var firstTsUs = -1L
        var lastTsUs = -1L

        while (frameCount < MAX_PACKETS_TO_SCAN) {
            val bHdr = ByteArray(8)
            val n = readFully(stream, bHdr)
            if (n < 8) break
            val bb = ByteBuffer.wrap(bHdr).order(order)
            val blockType = bb.int
            val bLen = bb.int
            if (bLen < 12 || bLen > 4 * 1024 * 1024) break

            val bodyLen = bLen - 12
            val body = ByteArray(bodyLen)
            if (readFully(stream, body) < bodyLen) break
            val trailer = ByteArray(4)
            if (readFully(stream, trailer) < 4) break

            when (blockType) {
                0x00000001 -> { // IDB
                    if (body.size >= 8) {
                        val ibb = ByteBuffer.wrap(body).order(order)
                        linkType = ibb.short.toInt() and 0xFFFF
                        ibb.short
                        snapLen = ibb.int
                    }
                }
                0x00000006 -> { // EPB
                    if (body.size >= 20) {
                        val ebb = ByteBuffer.wrap(body).order(order)
                        ebb.int // interfaceId
                        val tsHigh = ebb.int.toLong() and 0xFFFFFFFFL
                        val tsLow = ebb.int.toLong() and 0xFFFFFFFFL
                        val capLen = ebb.int
                        val origLen = ebb.int
                        val tsUs = (tsHigh shl 32) or tsLow
                        val payload = if (capLen in 0..(body.size - 20)) {
                            body.copyOfRange(20, 20 + capLen)
                        } else ByteArray(0)

                        frameCount++
                        if (firstTsUs < 0) firstTsUs = tsUs
                        lastTsUs = tsUs
                        totalBytes += origLen
                        if (origLen < minLen) minLen = origLen
                        if (origLen > maxLen) maxLen = origLen

                        val dissected = dissectFrame(linkType, payload)
                        protocolCounts[dissected.protocol] = (protocolCounts[dissected.protocol] ?: 0) + 1
                        if (sampled.size < MAX_SAMPLED_PACKETS) {
                            sampled.add(
                                PcapPacketMeta(
                                    frameNumber = frameCount,
                                    timestampMicros = tsUs,
                                    timestampIso = formatMicrosIso(tsUs),
                                    capturedLength = capLen,
                                    originalLength = origLen,
                                    protocol = dissected.protocol,
                                    source = dissected.source,
                                    destination = dissected.destination,
                                    info = dissected.info
                                )
                            )
                        }
                    }
                }
            }
        }

        val durationSec = if (firstTsUs >= 0 && lastTsUs >= firstTsUs) {
            (lastTsUs - firstTsUs) / 1_000_000.0
        } else 0.0

        return PcapSummaryReport(
            fileName = fileName,
            fileSizeBytes = fileSizeBytes,
            formatLabel = "PCAPNG (${if (order == ByteOrder.LITTLE_ENDIAN) "LE" else "BE"})",
            linkTypeCode = linkType,
            linkTypeName = linkTypeName(linkType),
            snapLen = snapLen,
            totalFrames = frameCount,
            minFrameBytes = if (frameCount == 0) 0 else minLen,
            maxFrameBytes = maxLen,
            avgFrameBytes = if (frameCount == 0) 0.0 else totalBytes.toDouble() / frameCount,
            durationSeconds = durationSec,
            firstTimestampIso = if (firstTsUs >= 0) formatMicrosIso(firstTsUs) else "N/A",
            lastTimestampIso = if (lastTsUs >= 0) formatMicrosIso(lastTsUs) else "N/A",
            protocolCounts = protocolCounts.entries.sortedByDescending { it.value }.associate { it.key to it.value },
            sampledPackets = sampled,
            truncatedSampleNote = if (frameCount > MAX_SAMPLED_PACKETS) {
                "Showing first $MAX_SAMPLED_PACKETS packet metadata rows out of $frameCount frames."
            } else null
        )
    }

    private data class DissectedPacket(
        val protocol: String,
        val source: String,
        val destination: String,
        val info: String
    )

    private fun dissectFrame(linkType: Int, data: ByteArray): DissectedPacket {
        if (data.isEmpty()) return DissectedPacket("EMPTY", "-", "-", "0 bytes")
        return when (linkType) {
            1 -> dissectEthernet(data)
            101 -> dissectIp(data, 0)
            105 -> dissect80211(data, 0)
            127 -> {
                // Radiotap header: version (1), pad (1), len (2 LE)
                if (data.size >= 4) {
                    val rtLen = (data[2].toInt() and 0xFF) or ((data[3].toInt() and 0xFF) shl 8)
                    if (rtLen in 4 until data.size) {
                        dissect80211(data, rtLen)
                    } else {
                        DissectedPacket("Radiotap", "-", "-", "Radiotap header (${data.size}B)")
                    }
                } else DissectedPacket("Radiotap", "-", "-", "Truncated Radiotap")
            }
            113 -> {
                // Linux cooked capture (16 bytes header, ethertype at 14..15)
                if (data.size >= 16) {
                    val etherType = ((data[14].toInt() and 0xFF) shl 8) or (data[15].toInt() and 0xFF)
                    dissectEtherType(etherType, data, 16, "SLL", "SLL")
                } else DissectedPacket("Linux-SLL", "-", "-", "Truncated SLL")
            }
            else -> DissectedPacket("Link-$linkType", "-", "-", "${data.size} bytes")
        }
    }

    private fun dissectEthernet(data: ByteArray): DissectedPacket {
        if (data.size < 14) return DissectedPacket("Ethernet", "-", "-", "Short frame (${data.size}B)")
        val dstMac = formatMac(data, 0)
        val srcMac = formatMac(data, 6)
        var offset = 12
        var etherType = ((data[offset].toInt() and 0xFF) shl 8) or (data[offset + 1].toInt() and 0xFF)
        offset += 2
        if (etherType == 0x8100 && data.size >= 18) { // 802.1Q VLAN
            etherType = ((data[16].toInt() and 0xFF) shl 8) or (data[17].toInt() and 0xFF)
            offset = 18
        }
        return dissectEtherType(etherType, data, offset, srcMac, dstMac)
    }

    private fun dissectEtherType(
        etherType: Int,
        data: ByteArray,
        offset: Int,
        srcMac: String,
        dstMac: String
    ): DissectedPacket {
        return when (etherType) {
            0x0800 -> dissectIp(data, offset)
            0x0806 -> DissectedPacket("ARP", srcMac, dstMac, "ARP frame (${data.size}B)")
            0x86DD -> dissectIpv6(data, offset)
            0x888E -> DissectedPacket("802.1X", srcMac, dstMac, "EAPOL Key / Auth metadata")
            else -> DissectedPacket("Ether-0x%04X".format(etherType), srcMac, dstMac, "${data.size}B")
        }
    }

    private fun dissectIp(data: ByteArray, offset: Int): DissectedPacket {
        if (data.size < offset + 20) return DissectedPacket("IPv4", "-", "-", "Truncated IPv4")
        val ihl = (data[offset].toInt() and 0x0F) * 4
        val proto = data[offset + 9].toInt() and 0xFF
        val srcIp = formatIpv4(data, offset + 12)
        val dstIp = formatIpv4(data, offset + 16)
        val l4Offset = offset + ihl
        return dissectL4(proto, data, l4Offset, srcIp, dstIp)
    }

    private fun dissectIpv6(data: ByteArray, offset: Int): DissectedPacket {
        if (data.size < offset + 40) return DissectedPacket("IPv6", "-", "-", "Truncated IPv6")
        val nextHdr = data[offset + 6].toInt() and 0xFF
        val src = formatIpv6Short(data, offset + 8)
        val dst = formatIpv6Short(data, offset + 24)
        return dissectL4(nextHdr, data, offset + 40, src, dst)
    }

    private fun dissectL4(
        proto: Int,
        data: ByteArray,
        l4Offset: Int,
        src: String,
        dst: String
    ): DissectedPacket {
        return when (proto) {
            1 -> DissectedPacket("ICMP", src, dst, "ICMP message")
            58 -> DissectedPacket("ICMPv6", src, dst, "ICMPv6 message")
            6 -> {
                if (data.size >= l4Offset + 4) {
                    val sport = ((data[l4Offset].toInt() and 0xFF) shl 8) or (data[l4Offset + 1].toInt() and 0xFF)
                    val dport = ((data[l4Offset + 2].toInt() and 0xFF) shl 8) or (data[l4Offset + 3].toInt() and 0xFF)
                    val appProto = when {
                        sport == 443 || dport == 443 -> "TLS/HTTPS"
                        sport == 22 || dport == 22 -> "SSH"
                        sport == 80 || dport == 80 -> "HTTP"
                        else -> "TCP"
                    }
                    DissectedPacket(appProto, "$src:$sport", "$dst:$dport", "TCP $sport → $dport")
                } else DissectedPacket("TCP", src, dst, "TCP segment")
            }
            17 -> {
                if (data.size >= l4Offset + 4) {
                    val sport = ((data[l4Offset].toInt() and 0xFF) shl 8) or (data[l4Offset + 1].toInt() and 0xFF)
                    val dport = ((data[l4Offset + 2].toInt() and 0xFF) shl 8) or (data[l4Offset + 3].toInt() and 0xFF)
                    val appProto = when {
                        sport == 53 || dport == 53 -> "DNS"
                        sport == 5353 || dport == 5353 -> "mDNS"
                        sport == 67 || dport == 67 || sport == 68 || dport == 68 -> "DHCP"
                        sport == 443 || dport == 443 -> "QUIC"
                        else -> "UDP"
                    }
                    DissectedPacket(appProto, "$src:$sport", "$dst:$dport", "UDP $sport → $dport")
                } else DissectedPacket("UDP", src, dst, "UDP datagram")
            }
            else -> DissectedPacket("IP-Proto-$proto", src, dst, "IP protocol $proto")
        }
    }

    private fun dissect80211(data: ByteArray, offset: Int): DissectedPacket {
        if (data.size < offset + 10) return DissectedPacket("802.11", "-", "-", "Short 802.11 frame")
        val fc0 = data[offset].toInt() and 0xFF
        val type = (fc0 shr 2) and 0x03
        val subType = (fc0 shr 4) and 0x0F
        val dst = if (data.size >= offset + 10) formatMac(data, offset + 4) else "-"
        val src = if (data.size >= offset + 16) formatMac(data, offset + 10) else "-"

        val label = when (type) {
            0 -> when (subType) {
                8 -> "802.11 Beacon"
                4 -> "802.11 ProbeReq"
                5 -> "802.11 ProbeResp"
                11 -> "802.11 Auth"
                0 -> "802.11 AssocReq"
                else -> "802.11 Mgmt($subType)"
            }
            1 -> "802.11 Control($subType)"
            2 -> "802.11 Data"
            else -> "802.11 Frame"
        }
        return DissectedPacket(label, src, dst, "$label (${data.size - offset}B)")
    }

    private fun linkTypeName(code: Int): String = when (code) {
        1 -> "Ethernet (DLT_EN10MB)"
        101 -> "Raw IP (DLT_RAW)"
        105 -> "IEEE 802.11 (DLT_IEEE802_11)"
        113 -> "Linux Cooked (DLT_LINUX_SLL)"
        127 -> "Radiotap 802.11 (DLT_IEEE802_11_RADIO)"
        else -> "DLT_$code"
    }

    private fun formatMac(data: ByteArray, offset: Int): String {
        return (0 until 6).joinToString(":") { "%02X".format(data[offset + it]) }
    }

    private fun formatIpv4(data: ByteArray, offset: Int): String {
        return (0 until 4).joinToString(".") { (data[offset + it].toInt() and 0xFF).toString() }
    }

    private fun formatIpv6Short(data: ByteArray, offset: Int): String {
        return (0 until 4).joinToString(":") { i ->
            val hi = data[offset + i * 2].toInt() and 0xFF
            val lo = data[offset + i * 2 + 1].toInt() and 0xFF
            "%x".format((hi shl 8) or lo)
        } + "::"
    }

    private fun formatMicrosIso(tsMicros: Long): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(Date(tsMicros / 1000L)) + "Z"
    }

    private fun readFully(stream: InputStream, buffer: ByteArray): Int {
        var total = 0
        while (total < buffer.size) {
            val read = stream.read(buffer, total, buffer.size - total)
            if (read == -1) break
            total += read
        }
        return total
    }

    private fun skipFully(stream: InputStream, bytes: Long) {
        var remaining = bytes
        while (remaining > 0) {
            val skipped = stream.skip(remaining)
            if (skipped <= 0) {
                if (stream.read() == -1) throw EOFException()
                remaining--
            } else {
                remaining -= skipped
            }
        }
    }
}
