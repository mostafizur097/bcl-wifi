package com.nrsuite.pro

import com.nrsuite.pro.core.oui.OuiLookup
import com.nrsuite.pro.core.security.LogSanitizer
import com.nrsuite.pro.domain.esp32.NrSuiteEspProtocol
import com.nrsuite.pro.domain.firmware.EspTargetChip
import com.nrsuite.pro.domain.firmware.FirmwareInspector
import com.nrsuite.pro.domain.ir.FlipperIrParser
import com.nrsuite.pro.domain.pcap.PcapParser
import com.nrsuite.pro.domain.sensors.Ld2450Parser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class NrSuiteDomainTests {

    @Test
    fun `PcapParser parses valid little-endian classic PCAP with Ethernet IPv4 UDP DNS`() {
        // Minimal Ethernet (14B) + IPv4 (20B) + UDP (8B, dst port 53) = 42 bytes
        val pkt = ByteArray(42)
        pkt[12] = 0x08; pkt[13] = 0x00 // IPv4
        pkt[14] = 0x45 // IHL=5
        pkt[23] = 17   // UDP
        pkt[26] = 192.toByte(); pkt[27] = 168.toByte(); pkt[28] = 1; pkt[29] = 10
        pkt[30] = 8; pkt[31] = 8; pkt[32] = 8; pkt[33] = 8
        pkt[34] = 0xD4.toByte(); pkt[35] = 0x31 // sport 54321
        pkt[36] = 0x00; pkt[37] = 53 // dport 53 (DNS)

        val buf = ByteBuffer.allocate(24 + 16 + pkt.size).order(ByteOrder.LITTLE_ENDIAN)
        buf.putInt(0xA1B2C3D4.toInt())
        buf.putShort(2)
        buf.putShort(4)
        buf.putInt(0)
        buf.putInt(0)
        buf.putInt(65535)
        buf.putInt(1) // Ethernet
        // Packet header
        buf.putInt(1700000000)
        buf.putInt(500000)
        buf.putInt(pkt.size)
        buf.putInt(pkt.size)
        buf.put(pkt)

        val report = PcapParser.parse(ByteArrayInputStream(buf.array()), "test.pcap", buf.capacity().toLong())
        assertEquals(1, report.totalFrames)
        assertEquals(1, report.protocolCounts["DNS"])
        assertEquals("192.168.1.10:54321", report.sampledPackets.first().source)
        assertEquals("8.8.8.8:53", report.sampledPackets.first().destination)
    }

    @Test
    fun `FlipperIrParser parses parsed and raw signals and generates NEC pattern`() {
        val irText = """
            Filetype: IR signals file
            Version: 1
            #
            name: Power
            type: parsed
            protocol: NEC
            address: 04 00 00 00
            command: 08 00 00 00
            #
            name: CustomRaw
            type: raw
            frequency: 38000
            duty_cycle: 0.330000
            data: 9000 4500 560 560
        """.trimIndent()

        val parsed = FlipperIrParser.parse(irText)
        assertEquals(2, parsed.signals.size)
        assertEquals("Power", parsed.signals[0].name)
        val necPattern = FlipperIrParser.toTransmitPattern(parsed.signals[0])
        assertNotNull(necPattern)
        assertEquals(38000, necPattern?.first)
        assertTrue((necPattern?.second?.size ?: 0) > 60)
    }

    @Test
    fun `FirmwareInspector validates ESP32 image header and detects chip mismatch`() {
        val bin = ByteArray(64)
        bin[0] = 0xE9.toByte() // ESP image magic
        bin[1] = 3 // segments
        bin[2] = 2 // DIO
        // Chip ID at offset 12..13 LE = 0x0009 (ESP32-S3)
        bin[12] = 0x09
        bin[13] = 0x00

        val matchS3 = FirmwareInspector.inspect(ByteArrayInputStream(bin), "fw.bin", bin.size.toLong(), EspTargetChip.ESP32_S3)
        assertTrue(matchS3.isValidFormat)
        assertTrue(matchS3.isCompatibleWithSelectedTarget)
        assertEquals(EspTargetChip.ESP32_S3, matchS3.detectedChip)

        val mismatchC3 = FirmwareInspector.inspect(ByteArrayInputStream(bin), "fw.bin", bin.size.toLong(), EspTargetChip.ESP32_C3)
        assertTrue(mismatchC3.isValidFormat)
        assertFalse(mismatchC3.isCompatibleWithSelectedTarget)
    }

    @Test
    fun `NrSuiteEspProtocol roundtrips frame and verifies CRC16`() {
        val payload = "FW=1.3.0".toByteArray()
        val encoded = NrSuiteEspProtocol.encodeFrame(NrSuiteEspProtocol.FrameType.TELEMETRY, 42, payload)
        val decoded = NrSuiteEspProtocol.decodeFrame(encoded)
        assertNotNull(decoded)
        assertEquals(NrSuiteEspProtocol.FrameType.TELEMETRY, decoded?.type)
        assertEquals(42, decoded?.sequence)
        assertEquals("FW=1.3.0", String(decoded!!.payload))

        // Corrupt payload byte and ensure CRC check fails
        encoded[8] = (encoded[8].toInt() xor 0xFF).toByte()
        assertEquals(null, NrSuiteEspProtocol.decodeFrame(encoded))
    }

    @Test
    fun `Ld2450Parser decodes 30-byte radar target frame`() {
        val frame = ByteArray(30)
        frame[0] = 0xAA.toByte(); frame[1] = 0xFF.toByte(); frame[2] = 0x03; frame[3] = 0x00
        // Target 1: x = +150mm (0x8096 LE -> 96 80), y = +1200mm (0x84B0 LE -> B0 84)
        frame[4] = 0x96.toByte(); frame[5] = 0x80.toByte()
        frame[6] = 0xB0.toByte(); frame[7] = 0x84.toByte()
        frame[8] = 0x0A; frame[9] = 0x00 // speed -10 cm/s
        frame[10] = 0x68; frame[11] = 0x01 // 360mm
        frame[28] = 0x55; frame[29] = 0xCC.toByte()

        val targets = Ld2450Parser.parseFrame(frame)
        assertNotNull(targets)
        assertEquals(1, targets?.size)
        assertEquals(150, targets!![0].xMm)
        assertEquals(1200, targets[0].yMm)
    }

    @Test
    fun `OuiLookup and LogSanitizer behave safely`() {
        assertEquals("Espressif Systems", OuiLookup.lookupVendor("24:0a:c4:11:22:33"))
        assertTrue(OuiLookup.isLocallyAdministered("DA:11:22:33:44:55"))

        val redacted = LogSanitizer.redact("password=supersecret -----BEGIN OPENSSH PRIVATE KEY-----\nabc\n-----END OPENSSH PRIVATE KEY-----")
        assertFalse(redacted.contains("supersecret"))
        assertTrue(redacted.contains("[REDACTED_PRIVATE_KEY]"))
    }
}
