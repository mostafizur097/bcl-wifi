package com.nrsuite.pro.domain.sensors

import kotlin.math.hypot

data class Ld2450Target(
    val id: Int,
    val xMm: Int,
    val yMm: Int,
    val speedCmPerSec: Int,
    val distanceResolutionMm: Int
) {
    val distanceMeters: Float
        get() = hypot(xMm.toFloat(), yMm.toFloat()) / 1000f
}

/**
 * Binary UART parser for HLK-LD2450 24GHz mmWave multi-target tracking radar connected via ESP32.
 * Frame format: [AA FF 03 00] + 3x 8-byte target blocks + [55 CC] = 30 bytes total.
 */
object Ld2450Parser {
    private val HEADER = byteArrayOf(0xAA.toByte(), 0xFF.toByte(), 0x03, 0x00)
    private val TAIL = byteArrayOf(0x55, 0xCC.toByte())

    fun parseFrame(frame: ByteArray): List<Ld2450Target>? {
        if (frame.size < 30) return null
        val start = findHeader(frame)
        if (start < 0 || start + 30 > frame.size) return null
        if (frame[start + 28] != TAIL[0] || frame[start + 29] != TAIL[1]) return null

        val targets = mutableListOf<Ld2450Target>()
        for (i in 0 until 3) {
            val off = start + 4 + (i * 8)
            val rawX = ((frame[off + 1].toInt() and 0xFF) shl 8) or (frame[off].toInt() and 0xFF)
            val rawY = ((frame[off + 3].toInt() and 0xFF) shl 8) or (frame[off + 2].toInt() and 0xFF)
            val rawSpeed = ((frame[off + 5].toInt() and 0xFF) shl 8) or (frame[off + 4].toInt() and 0xFF)
            val distRes = ((frame[off + 7].toInt() and 0xFF) shl 8) or (frame[off + 6].toInt() and 0xFF)

            if (rawX == 0 && rawY == 0 && rawSpeed == 0) continue

            val x = decodeSigned15(rawX)
            val y = decodeSigned15(rawY)
            val speed = decodeSigned15(rawSpeed)
            targets.add(Ld2450Target(i + 1, x, y, speed, distRes))
        }
        return targets
    }

    private fun decodeSigned15(raw: Int): Int {
        val magnitude = raw and 0x7FFF
        return if ((raw and 0x8000) != 0) magnitude else -magnitude
    }

    private fun findHeader(data: ByteArray): Int {
        for (i in 0..(data.size - 4)) {
            if (data[i] == HEADER[0] && data[i + 1] == HEADER[1] &&
                data[i + 2] == HEADER[2] && data[i + 3] == HEADER[3]
            ) {
                return i
            }
        }
        return -1
    }
}
