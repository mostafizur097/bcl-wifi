package com.nrsuite.pro.domain.esp32

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Documented NRSuite ESP32 Binary Framing Protocol (v1):
 * [SYNC: 0xAA 0x55][VER: 1B][TYPE: 1B][SEQ: 2B LE][LEN: 2B LE][PAYLOAD: N][CRC16-CCITT: 2B LE]
 */
object NrSuiteEspProtocol {
    const val SYNC_0: Byte = 0xAA.toByte()
    const val SYNC_1: Byte = 0x55.toByte()
    const val PROTOCOL_VERSION: Byte = 0x01

    enum class FrameType(val code: Byte) {
        HELLO(0x01),
        AUTH_CHALLENGE(0x02),
        AUTH_RESPONSE(0x03),
        HEARTBEAT(0x04),
        TELEMETRY(0x05),
        IR_STATUS(0x06),
        RADAR_FRAME(0x07),
        CMD_PING(0x08),
        ACK(0x7F),
        NACK(0x7E);

        companion object {
            fun fromCode(code: Byte): FrameType? = entries.find { it.code == code }
        }
    }

    data class Frame(
        val version: Byte,
        val type: FrameType,
        val sequence: Int,
        val payload: ByteArray
    )

    fun encodeFrame(type: FrameType, sequence: Int, payload: ByteArray = ByteArray(0)): ByteArray {
        val buf = ByteBuffer.allocate(10 + payload.size).order(ByteOrder.LITTLE_ENDIAN)
        buf.put(SYNC_0)
        buf.put(SYNC_1)
        buf.put(PROTOCOL_VERSION)
        buf.put(type.code)
        buf.putShort((sequence and 0xFFFF).toShort())
        buf.putShort((payload.size and 0xFFFF).toShort())
        buf.put(payload)
        val crcInput = buf.array().copyOfRange(2, 8 + payload.size)
        val crc = crc16Ccitt(crcInput)
        buf.putShort((crc and 0xFFFF).toShort())
        return buf.array()
    }

    fun decodeFrame(bytes: ByteArray): Frame? {
        if (bytes.size < 10) return null
        if (bytes[0] != SYNC_0 || bytes[1] != SYNC_1) return null
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val ver = bb.get(2)
        val type = FrameType.fromCode(bb.get(3)) ?: return null
        val seq = bb.getShort(4).toInt() and 0xFFFF
        val len = bb.getShort(6).toInt() and 0xFFFF
        if (bytes.size < 10 + len) return null
        val expectedCrc = bb.getShort(8 + len).toInt() and 0xFFFF
        val actualCrc = crc16Ccitt(bytes.copyOfRange(2, 8 + len))
        if (expectedCrc != actualCrc) return null
        val payload = bytes.copyOfRange(8, 8 + len)
        return Frame(ver, type, seq, payload)
    }

    fun computeAuthHmac(challenge: ByteArray, sharedSecret: String): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        val keyBytes = MessageDigest.getInstance("SHA-256").digest(sharedSecret.toByteArray(Charsets.UTF_8))
        mac.init(SecretKeySpec(keyBytes, "HmacSHA256"))
        return mac.doFinal(challenge)
    }

    fun crc16Ccitt(data: ByteArray): Int {
        var crc = 0xFFFF
        for (b in data) {
            crc = crc xor ((b.toInt() and 0xFF) shl 8)
            repeat(8) {
                crc = if ((crc and 0x8000) != 0) {
                    ((crc shl 1) xor 0x1021) and 0xFFFF
                } else {
                    (crc shl 1) and 0xFFFF
                }
            }
        }
        return crc
    }

    fun identifyUsbChip(vendorId: Int, productId: Int): String {
        return when (vendorId) {
            0x303A -> when (productId) {
                0x1001 -> "Espressif ESP32-S3 / C3 / C5 USB-JTAG/Serial"
                0x0002 -> "Espressif ESP32-S2 Native USB"
                0x0009 -> "Espressif ESP32-S3 Native USB"
                else -> "Espressif Native USB (PID 0x%04X)".format(productId)
            }
            0x10C4 -> "Silicon Labs CP210x UART Bridge (ESP32)"
            0x1A86 -> "WCH CH340/CH9102 USB-Serial (ESP32)"
            0x0403 -> "FTDI FT232 USB-UART (ESP32)"
            0x067B -> "Prolific PL2303 USB-Serial"
            else -> "USB Device (VID 0x%04X / PID 0x%04X)".format(vendorId, productId)
        }
    }

    fun isBootloaderPid(vendorId: Int, productId: Int): Boolean {
        return vendorId == 0x303A && (productId == 0x0002 || productId == 0x0009 || productId == 0x1001)
    }
}
