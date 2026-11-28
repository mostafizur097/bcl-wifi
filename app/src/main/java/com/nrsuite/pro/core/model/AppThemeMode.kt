package com.nrsuite.pro.core.model

enum class AppThemeMode(val label: String, val description: String) {
    OBSIDIAN("Dark Obsidian", "Deep slate cybersecurity console with neon cyan & lime accents"),
    BLACK("AMOLED Black", "Pure #000000 high-contrast mode for OLED panels"),
    DAYLIGHT("Daylight", "Crisp high-legibility light console for bright field work"),
    SYSTEM("System", "Automatically follows Android system light/dark setting")
}
