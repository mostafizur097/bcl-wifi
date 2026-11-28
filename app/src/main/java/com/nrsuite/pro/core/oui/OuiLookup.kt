package com.nrsuite.pro.core.oui

/**
 * Offline IEEE OUI vendor lookup table for BSSID/MAC identification in WiFi Defense & BLE modules.
 */
object OuiLookup {
    private val ouiMap: Map<String, String> = mapOf(
        // Espressif (ESP32 / ESP8266)
        "24:0A:C4" to "Espressif Systems",
        "30:AE:A4" to "Espressif Systems",
        "3C:71:BF" to "Espressif Systems",
        "48:3F:DA" to "Espressif Systems",
        "7C:9E:BD" to "Espressif Systems",
        "84:CC:A8" to "Espressif Systems",
        "94:B9:7E" to "Espressif Systems",
        "A4:CF:12" to "Espressif Systems",
        "AC:67:B2" to "Espressif Systems",
        "B4:E6:2D" to "Espressif Systems",
        "C4:4F:33" to "Espressif Systems",
        "CC:50:E3" to "Espressif Systems",
        "D8:A0:1D" to "Espressif Systems",
        "EC:FA:BC" to "Espressif Systems",
        "F0:08:D1" to "Espressif Systems",
        "F4:12:FA" to "Espressif Systems",
        // Google
        "3C:5A:B4" to "Google LLC",
        "54:60:09" to "Google LLC",
        "94:EB:2C" to "Google LLC",
        "D8:6C:63" to "Google LLC",
        "F4:F5:D8" to "Google LLC",
        // Apple
        "00:1B:63" to "Apple Inc.",
        "28:CF:E9" to "Apple Inc.",
        "3C:15:C2" to "Apple Inc.",
        "40:B3:95" to "Apple Inc.",
        "70:56:81" to "Apple Inc.",
        "A4:83:E7" to "Apple Inc.",
        "DC:A9:04" to "Apple Inc.",
        "F0:18:98" to "Apple Inc.",
        // Samsung
        "00:16:32" to "Samsung Electronics",
        "24:4B:81" to "Samsung Electronics",
        "50:01:BB" to "Samsung Electronics",
        "8C:77:12" to "Samsung Electronics",
        "CC:07:AB" to "Samsung Electronics",
        "E4:58:E7" to "Samsung Electronics",
        // Xiaomi / Redmi
        "04:CF:8C" to "Xiaomi Communications",
        "14:F6:5A" to "Xiaomi Communications",
        "28:6C:07" to "Xiaomi Communications",
        "64:09:80" to "Xiaomi Communications",
        "78:11:DC" to "Xiaomi Communications",
        "F8:A4:5F" to "Xiaomi Communications",
        // Ubiquiti
        "04:18:D6" to "Ubiquiti Inc.",
        "18:E8:29" to "Ubiquiti Inc.",
        "24:5A:4C" to "Ubiquiti Inc.",
        "68:D7:9A" to "Ubiquiti Inc.",
        "74:83:C2" to "Ubiquiti Inc.",
        "B4:FB:E4" to "Ubiquiti Inc.",
        "FC:EC:DA" to "Ubiquiti Inc.",
        // TP-Link
        "14:CC:20" to "TP-Link Technologies",
        "50:C7:BF" to "TP-Link Technologies",
        "60:32:B1" to "TP-Link Technologies",
        "98:DA:C4" to "TP-Link Technologies",
        "B0:BE:76" to "TP-Link Technologies",
        "C0:06:C3" to "TP-Link Technologies",
        // ASUS
        "04:92:26" to "ASUSTek Computer",
        "1C:87:2C" to "ASUSTek Computer",
        "2C:FD:A1" to "ASUSTek Computer",
        "50:46:5D" to "ASUSTek Computer",
        "AC:9E:17" to "ASUSTek Computer",
        // Netgear
        "08:BD:43" to "NETGEAR",
        "20:0C:C8" to "NETGEAR",
        "4C:60:DE" to "NETGEAR",
        "9C:3D:CF" to "NETGEAR",
        "C4:04:15" to "NETGEAR",
        // Cisco / Meraki / Linksys
        "00:18:0A" to "Cisco Meraki",
        "00:1E:13" to "Cisco Systems",
        "58:BC:27" to "Cisco Systems",
        "00:1A:70" to "Linksys",
        "C0:56:27" to "Belkin / Linksys",
        // Aruba / HPE
        "00:0B:86" to "Aruba / HPE",
        "24:DE:C6" to "Aruba / HPE",
        "9C:1C:12" to "Aruba / HPE",
        // MikroTik
        "4C:5E:0C" to "MikroTik",
        "64:D1:54" to "MikroTik",
        "B8:69:F4" to "MikroTik",
        "D4:CA:6D" to "MikroTik",
        // Raspberry Pi
        "B8:27:EB" to "Raspberry Pi Foundation",
        "DC:A6:32" to "Raspberry Pi Trading",
        "E4:5F:01" to "Raspberry Pi Trading",
        "28:CD:C1" to "Raspberry Pi Trading",
        // Intel
        "00:1E:64" to "Intel Corporate",
        "3C:A9:F4" to "Intel Corporate",
        "80:86:F2" to "Intel Corporate",
        "A4:C3:F0" to "Intel Corporate",
        // Nordic Semi & BLE chips
        "C0:00:00" to "Nordic Semiconductor",
        "E0:7D:EA" to "Nordic Semiconductor",
        // Broadcom / Qualcomm / Realtek / MediaTek
        "00:10:18" to "Broadcom",
        "00:03:7F" to "Qualcomm Atheros",
        "00:E0:4C" to "Realtek Semiconductor",
        "00:0C:43" to "MediaTek / Ralink"
    )

    fun lookupVendor(macAddress: String?): String {
        if (macAddress.isNullOrBlank()) return "Unknown Vendor"
        val normalized = macAddress.trim().uppercase().replace("-", ":")
        val parts = normalized.split(":")
        if (parts.size < 3) return "Invalid MAC"
        val prefix = "${parts[0]}:${parts[1]}:${parts[2]}"
        ouiMap[prefix]?.let { return it }

        // Check locally administered bit (bit 1 of first octet)
        val firstOctet = parts[0].toIntOrNull(16)
        if (firstOctet != null && (firstOctet and 0x02) != 0) {
            return "Locally Administered / Randomized MAC"
        }
        return "Unlisted OUI ($prefix)"
    }

    fun isLocallyAdministered(macAddress: String?): Boolean {
        if (macAddress.isNullOrBlank()) return false
        val firstHex = macAddress.trim().take(2).toIntOrNull(16) ?: return false
        return (firstHex and 0x02) != 0
    }
}
