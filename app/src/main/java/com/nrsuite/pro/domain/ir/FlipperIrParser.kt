package com.nrsuite.pro.domain.ir

import kotlinx.serialization.Serializable

@Serializable
data class IrSignal(
    val name: String,
    val type: String, // "parsed" or "raw"
    val protocol: String = "",
    val address: String = "",
    val command: String = "",
    val frequencyHz: Int = 38000,
    val dutyCycle: Float = 0.33f,
    val rawTimings: List<Int> = emptyList()
)

data class ParsedFlipperIrFile(
    val filetype: String,
    val version: Int,
    val signals: List<IrSignal>
)

object FlipperIrParser {

    fun parse(content: String): ParsedFlipperIrFile {
        val lines = content.lineSequence().map { it.trim() }.toList()
        var filetype = ""
        var version = 1
        val signals = mutableListOf<IrSignal>()

        var currentName = ""
        var currentType = ""
        var currentProtocol = ""
        var currentAddress = ""
        var currentCommand = ""
        var currentFreq = 38000
        var currentDuty = 0.33f
        var currentData = emptyList<Int>()

        fun flushCurrent() {
            if (currentName.isNotBlank() && currentType.isNotBlank()) {
                signals.add(
                    IrSignal(
                        name = currentName,
                        type = currentType,
                        protocol = currentProtocol.ifBlank { if (currentType == "raw") "RAW" else "UNKNOWN" },
                        address = currentAddress,
                        command = currentCommand,
                        frequencyHz = currentFreq,
                        dutyCycle = currentDuty,
                        rawTimings = currentData
                    )
                )
            }
            currentName = ""
            currentType = ""
            currentProtocol = ""
            currentAddress = ""
            currentCommand = ""
            currentFreq = 38000
            currentDuty = 0.33f
            currentData = emptyList()
        }

        for (line in lines) {
            if (line.isEmpty() || line.startsWith("#")) {
                if (line.startsWith("#") && currentName.isNotBlank()) {
                    flushCurrent()
                }
                continue
            }
            val colonIdx = line.indexOf(':')
            if (colonIdx <= 0) continue
            val key = line.substring(0, colonIdx).trim().lowercase()
            val value = line.substring(colonIdx + 1).trim()

            when (key) {
                "filetype" -> filetype = value
                "version" -> version = value.toIntOrNull() ?: 1
                "name" -> {
                    flushCurrent()
                    currentName = value
                }
                "type" -> currentType = value.lowercase()
                "protocol" -> currentProtocol = value
                "address" -> currentAddress = value
                "command" -> currentCommand = value
                "frequency" -> currentFreq = value.toIntOrNull()?.coerceIn(15000, 60000) ?: 38000
                "duty_cycle" -> currentDuty = value.toFloatOrNull()?.coerceIn(0.1f, 0.9f) ?: 0.33f
                "data" -> {
                    currentData = value.split(Regex("\\s+"))
                        .mapNotNull { it.toIntOrNull() }
                        .filter { it > 0 }
                }
            }
        }
        flushCurrent()

        if (filetype.isNotBlank() && !filetype.contains("IR", ignoreCase = true)) {
            throw IllegalArgumentException("Not a valid Flipper .ir file (Filetype: $filetype).")
        }
        if (signals.isEmpty()) {
            throw IllegalArgumentException("No valid IR signals found in file.")
        }

        return ParsedFlipperIrFile(
            filetype = filetype.ifBlank { "IR signals file" },
            version = version,
            signals = signals
        )
    }

    /**
     * Converts a parsed NEC or raw IR signal into alternating mark/space microsecond durations
     * compatible with Android's ConsumerIrManager.transmit(carrierFrequency, pattern).
     */
    fun toTransmitPattern(signal: IrSignal): Pair<Int, IntArray>? {
        if (signal.type == "raw" && signal.rawTimings.isNotEmpty()) {
            return signal.frequencyHz to signal.rawTimings.toIntArray()
        }
        if (signal.protocol.startsWith("NEC", ignoreCase = true)) {
            val addrBytes = parseHexBytes(signal.address)
            val cmdBytes = parseHexBytes(signal.command)
            if (addrBytes.isNotEmpty() && cmdBytes.isNotEmpty()) {
                val addr = addrBytes[0] and 0xFF
                val addrInv = if (addrBytes.size > 1) addrBytes[1] and 0xFF else addr.inv() and 0xFF
                val cmd = cmdBytes[0] and 0xFF
                val cmdInv = if (cmdBytes.size > 1) cmdBytes[1] and 0xFF else cmd.inv() and 0xFF
                val pattern = buildNecPattern(addr, addrInv, cmd, cmdInv)
                return 38000 to pattern
            }
        }
        return null
    }

    private fun parseHexBytes(hexStr: String): List<Int> {
        return hexStr.trim().split(Regex("\\s+"))
            .mapNotNull { it.toIntOrNull(16) }
    }

    private fun buildNecPattern(a0: Int, a1: Int, c0: Int, c1: Int): IntArray {
        val list = mutableListOf(9000, 4500)
        val bytes = intArrayOf(a0, a1, c0, c1)
        for (b in bytes) {
            for (bit in 0 until 8) {
                list.add(560)
                if (((b shr bit) and 1) == 1) {
                    list.add(1690)
                } else {
                    list.add(560)
                }
            }
        }
        list.add(560)
        return list.toIntArray()
    }
}
