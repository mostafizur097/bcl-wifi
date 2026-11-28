package com.nrsuite.pro.domain.firmware

import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest

enum class EspTargetChip(
    val displayName: String,
    val chipIdCode: Int,
    val defaultFlashOffsetHex: String,
    val romBootloaderUsbPids: Set<Int>
) {
    ESP32("ESP32 (Xtensa LX6)", 0x0000, "0x1000", setOf(0xEA60, 0x7523, 0x55D4)),
    ESP32_S2("ESP32-S2 (Xtensa LX7)", 0x0002, "0x1000", setOf(0x0002)),
    ESP32_S3("ESP32-S3 (Xtensa LX7)", 0x0009, "0x0000", setOf(0x1001, 0x0009)),
    ESP32_C3("ESP32-C3 (RISC-V)", 0x0005, "0x0000", setOf(0x1001, 0x0005)),
    ESP32_C5("ESP32-C5 (RISC-V Dual-Band)", 0x0017, "0x2000", setOf(0x1001, 0x0017))
}

data class FirmwareInspectionResult(
    val fileName: String,
    val fileSizeBytes: Long,
    val sha256Hex: String,
    val format: String,
    val isValidFormat: Boolean,
    val detectedChip: EspTargetChip?,
    val isCompatibleWithSelectedTarget: Boolean,
    val compatibilityNotes: String,
    val segmentCount: Int?,
    val entryPointHex: String?,
    val spiMode: String?,
    val appProjectName: String?,
    val appVersion: String?,
    val idfVersion: String?,
    val compileTimestamp: String?
)

object FirmwareInspector {
    private const val ESP_IMAGE_MAGIC = 0xE9
    private const val ESP_APP_DESC_MAGIC = 0xABCD5432.toInt()
    private const val UF2_MAGIC_0 = 0x0A324655
    private const val UF2_MAGIC_1 = 0x9E5D5157.toInt()

    fun inspect(
        inputStream: InputStream,
        fileName: String,
        fileSizeBytes: Long,
        selectedTarget: EspTargetChip
    ): FirmwareInspectionResult {
        val digest = MessageDigest.getInstance("SHA-256")
        val allHeadBytes = ByteArray(minOf(fileSizeBytes, 256 * 1024L).toInt().coerceAtLeast(0))
        var headFilled = 0
        val buffer = ByteArray(16384)
        var totalRead = 0L

        while (true) {
            val n = inputStream.read(buffer)
            if (n <= 0) break
            digest.update(buffer, 0, n)
            if (headFilled < allHeadBytes.size) {
                val copyLen = minOf(n, allHeadBytes.size - headFilled)
                System.arraycopy(buffer, 0, allHeadBytes, headFilled, copyLen)
                headFilled += copyLen
            }
            totalRead += n
        }

        val sha256 = digest.digest().joinToString("") { "%02x".format(it) }
        val head = allHeadBytes.copyOf(headFilled)

        if (head.size < 24) {
            return FirmwareInspectionResult(
                fileName = fileName,
                fileSizeBytes = totalRead,
                sha256Hex = sha256,
                format = "Invalid / Truncated",
                isValidFormat = false,
                detectedChip = null,
                isCompatibleWithSelectedTarget = false,
                compatibilityNotes = "Image file is smaller than minimum 24-byte ESP header.",
                segmentCount = null,
                entryPointHex = null,
                spiMode = null,
                appProjectName = null,
                appVersion = null,
                idfVersion = null,
                compileTimestamp = null
            )
        }

        val magic0 = head[0].toInt() and 0xFF
        val bbLE = ByteBuffer.wrap(head).order(ByteOrder.LITTLE_ENDIAN)

        // Check UF2
        if (head.size >= 32 && bbLE.getInt(0) == UF2_MAGIC_0 && bbLE.getInt(4) == UF2_MAGIC_1) {
            val familyId = bbLE.getInt(28)
            val detectedChip = when (familyId) {
                0xBFDD4EEE.toInt() -> EspTargetChip.ESP32_S2
                0xC47E5767.toInt() -> EspTargetChip.ESP32_S3
                0xD42BA06C.toInt() -> EspTargetChip.ESP32_C3
                else -> null
            }
            val compatible = detectedChip == null || detectedChip == selectedTarget
            return FirmwareInspectionResult(
                fileName = fileName,
                fileSizeBytes = totalRead,
                sha256Hex = sha256,
                format = "UF2 Bootloader Image",
                isValidFormat = true,
                detectedChip = detectedChip,
                isCompatibleWithSelectedTarget = compatible,
                compatibilityNotes = if (compatible) {
                    "Valid UF2 container. Family ID 0x${Integer.toHexString(familyId).uppercase()}."
                } else {
                    "Chip mismatch: UF2 targets ${detectedChip?.displayName}, but ${selectedTarget.displayName} is selected."
                },
                segmentCount = null,
                entryPointHex = null,
                spiMode = null,
                appProjectName = null,
                appVersion = null,
                idfVersion = null,
                compileTimestamp = null
            )
        }

        // Check ELF
        if (head[0] == 0x7F.toByte() && head[1] == 'E'.code.toByte() && head[2] == 'L'.code.toByte() && head[3] == 'F'.code.toByte()) {
            val eMachine = bbLE.getShort(18).toInt() and 0xFFFF
            val archNote = when (eMachine) {
                94 -> "Xtensa (ESP32 / S2 / S3)"
                243 -> "RISC-V (ESP32-C3 / C5)"
                else -> "ELF Machine 0x${eMachine.toString(16)}"
            }
            val compatible = when {
                eMachine == 94 && (selectedTarget == EspTargetChip.ESP32 || selectedTarget == EspTargetChip.ESP32_S2 || selectedTarget == EspTargetChip.ESP32_S3) -> true
                eMachine == 243 && (selectedTarget == EspTargetChip.ESP32_C3 || selectedTarget == EspTargetChip.ESP32_C5) -> true
                else -> false
            }
            return FirmwareInspectionResult(
                fileName = fileName,
                fileSizeBytes = totalRead,
                sha256Hex = sha256,
                format = "ELF Debug Executable ($archNote)",
                isValidFormat = true,
                detectedChip = null,
                isCompatibleWithSelectedTarget = compatible,
                compatibilityNotes = if (compatible) {
                    "ELF architecture ($archNote) matches ${selectedTarget.displayName}. Note: Flashing typically requires a .bin image."
                } else {
                    "Architecture mismatch: ELF is $archNote while selected target is ${selectedTarget.displayName}."
                },
                segmentCount = null,
                entryPointHex = "0x%08X".format(bbLE.getInt(24)),
                spiMode = null,
                appProjectName = null,
                appVersion = null,
                idfVersion = null,
                compileTimestamp = null
            )
        }

        // Check ESP32 .bin image (esp_image_header_t + esp_image_extended_header_t)
        if (magic0 == ESP_IMAGE_MAGIC) {
            val segments = head[1].toInt() and 0xFF
            val spiModeByte = head[2].toInt() and 0xFF
            val spiMode = when (spiModeByte) {
                0 -> "QIO"
                1 -> "QOUT"
                2 -> "DIO"
                3 -> "DOUT"
                else -> "Mode $spiModeByte"
            }
            val entryPoint = bbLE.getInt(4)
            val chipId = bbLE.getShort(12).toInt() and 0xFFFF
            val detectedChip = EspTargetChip.entries.find { it.chipIdCode == chipId }

            val appDesc = extractEspAppDesc(head)
            val compatible = detectedChip == null || detectedChip == selectedTarget
            val note = when {
                detectedChip == null -> "Valid ESP binary header (Chip ID 0x%04X). Verify target board manually.".format(chipId)
                compatible -> "Validated for ${detectedChip.displayName} (Chip ID 0x%04X).".format(chipId)
                else -> "CHIP MISMATCH: Binary targets ${detectedChip.displayName}, selected target is ${selectedTarget.displayName}."
            }

            return FirmwareInspectionResult(
                fileName = fileName,
                fileSizeBytes = totalRead,
                sha256Hex = sha256,
                format = "ESP-IDF Binary (.bin)",
                isValidFormat = true,
                detectedChip = detectedChip,
                isCompatibleWithSelectedTarget = compatible,
                compatibilityNotes = note,
                segmentCount = segments,
                entryPointHex = "0x%08X".format(entryPoint),
                spiMode = spiMode,
                appProjectName = appDesc?.projectName,
                appVersion = appDesc?.version,
                idfVersion = appDesc?.idfVersion,
                compileTimestamp = appDesc?.compileTimestamp
            )
        }

        return FirmwareInspectionResult(
            fileName = fileName,
            fileSizeBytes = totalRead,
            sha256Hex = sha256,
            format = "Unrecognized Binary",
            isValidFormat = false,
            detectedChip = null,
            isCompatibleWithSelectedTarget = false,
            compatibilityNotes = "File header does not match ESP32 .bin (0xE9), UF2, or ELF magic bytes.",
            segmentCount = null,
            entryPointHex = null,
            spiMode = null,
            appProjectName = null,
            appVersion = null,
            idfVersion = null,
            compileTimestamp = null
        )
    }

    private data class EspAppDesc(
        val version: String,
        val projectName: String,
        val compileTimestamp: String,
        val idfVersion: String
    )

    private fun extractEspAppDesc(bytes: ByteArray): EspAppDesc? {
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0..(bytes.size - 256) step 4) {
            if (bb.getInt(i) == ESP_APP_DESC_MAGIC) {
                val version = readCString(bytes, i + 16, 32)
                val project = readCString(bytes, i + 48, 32)
                val time = readCString(bytes, i + 80, 16)
                val date = readCString(bytes, i + 96, 16)
                val idf = readCString(bytes, i + 112, 32)
                return EspAppDesc(
                    version = version.ifBlank { "Unknown" },
                    projectName = project.ifBlank { "ESP32 App" },
                    compileTimestamp = "$date $time".trim(),
                    idfVersion = idf.ifBlank { "ESP-IDF" }
                )
            }
        }
        return null
    }

    private fun readCString(bytes: ByteArray, offset: Int, maxLen: Int): String {
        val end = (offset + maxLen).coerceAtMost(bytes.size)
        var zeroIdx = end
        for (idx in offset until end) {
            if (bytes[idx].toInt() == 0) {
                zeroIdx = idx
                break
            }
        }
        return String(bytes, offset, (zeroIdx - offset).coerceAtLeast(0), Charsets.US_ASCII)
            .filter { it in ' '..'~' }
            .trim()
    }
}
