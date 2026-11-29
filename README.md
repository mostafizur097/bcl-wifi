# NRSuite PRO

**Wireless Intelligence. Secure Connectivity.**

NRSuite PRO is a modular, rootless Android wireless security research and ESP32 companion hardware management toolkit built with **Kotlin**, **Jetpack Compose**, **Material 3**, **MVVM + Clean Architecture**, **Room**, **DataStore**, **Android Keystore**, and **WorkManager**.

## Architecture & Modules

- `com.example.MainActivity` & `com.example.ui.theme` — Edge-to-edge entry point, Space Grotesk + Plus Jakarta Sans + JetBrains Mono typography, and Dark Obsidian / AMOLED Black / Daylight / System themes.
- `com.nrsuite.pro.core` — Android Keystore AES-256-GCM encryption, OUI vendor lookup, hardware capability detection, runtime permission helpers, privacy log sanitizer, and WorkManager periodic maintenance.
- `com.nrsuite.pro.data` — Room database (`RuntimeLogEntity`, `TrustedNetworkEntity`, `BleDeviceHistoryEntity`, `IrRemoteEntity`, `SshProfileEntity`, `SessionHistoryEntity`), DataStore preferences, and repositories.
- `com.nrsuite.pro.dashboard` — Live Wi-Fi, BLE, Internet, USB/ESP32, Battery, App Uptime, Hardware Capability Matrix, and Recent Logs.
- `com.nrsuite.pro.wifi` — Passive 2.4/5 GHz Wi-Fi reconnaissance, channel density chart, side-by-side comparison, Trusted BSSID baseline, passive Rogue AP & WPS advisories, and offline JSON report export.
- `com.nrsuite.pro.wifiscanner` — `ConnectivityManager` OS network interface inspector (`NetworkCallback`, `NetworkCapabilities`, `LinkProperties`) paired with nearby Wi-Fi access-point scanning.
- `com.nrsuite.pro.ble` — BLE advertisement scanner, passive tracker privacy alerts, GATT service/characteristic inspector, and Room device history.
- `com.nrsuite.pro.devices` — USB Host serial transceiver (CDC-ACM, CP210x, CH340, FTDI), ESP32/S2/S3/C3/C5 discovery, `0xAA55` CRC16-CCITT framing protocol, heartbeat, and Serial Monitor.
- `com.nrsuite.pro.pcap` — Offline binary `.pcap` / `.pcapng` parser, protocol distribution statistics, and metadata report export.
- `com.nrsuite.pro.ir` — Flipper Zero `.ir` parser, remote library, favorites, and ConsumerIR / ESP32 IR dispatch with explicit authorization confirmation.
- `com.nrsuite.pro.firmware` — SHA-256 verification, ESP-IDF `.bin` / `.uf2` / `.elf` header parsing, chip compatibility checks, USB bootloader detection, and recovery guide.
- `com.nrsuite.pro.sensors` — Live Accelerometer/Gyroscope/Magnetometer telemetry, full `SensorManager` inventory, and HLK-LD2450 24 GHz mmWave radar binary frame parser.
- `com.nrsuite.pro.terminal` — Multi-session SSH client (`JSch` + `BouncyCastle` Ed25519/RSA) with mandatory strict host-key verification and Android Keystore encrypted private keys.
- `com.nrsuite.pro.storage` — SAF-based workspace manager (`pcap/`, `firmware/`, `reports/`, `exports/`, `ir/`), safe deletion, and USB mass storage discovery.
- `com.nrsuite.pro.logs` — Searchable, filterable runtime/audit logs with JSON/CSV SAF export.

## Android Permissions (Least-Privilege)

- `ACCESS_FINE_LOCATION`, `ACCESS_COARSE_LOCATION`, `NEARBY_WIFI_DEVICES` — Required by Android OS for passive Wi-Fi BSSID/SSID scans.
- `BLUETOOTH_SCAN`, `BLUETOOTH_CONNECT` (plus legacy `BLUETOOTH`/`BLUETOOTH_ADMIN` up to API 30) — BLE scanning and GATT characteristic inspection.
- `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`, `CHANGE_WIFI_STATE` — Connectivity state, passive Wi-Fi scan triggers, and SSH sessions.
- `TRANSMIT_IR` — Optional built-in Android `ConsumerIrManager` transmission (only when hardware exists and user authorizes).
- Zero broad storage permissions (`READ_EXTERNAL_STORAGE` / `READ_MEDIA_*`); all user files use Android Storage Access Framework (`OpenDocument` / `CreateDocument`).

## Build, ZIP Export & Signed Release APK

1. Export the project as ZIP (or open the root directory directly) in **Android Studio** (AGP 9.1+, JDK 17+).
2. Build Debug APK:
   ```bash
   ./gradlew assembleDebug
   ```
   Output APK: `app/build/outputs/apk/debug/app-debug.apk`
3. Build Signed Release APK:
   Use **Android Studio → Build → Generate Signed App Bundle / APK → APK**, or configure signing environment variables (`KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD`) and run:
   ```bash
   ./gradlew assembleRelease
   ```
   Output Signed APK: `app/build/outputs/apk/release/app-release.apk`
4. Run local JVM domain unit tests:
   ```bash
   ./gradlew :app:testDebugUnitTest --tests "com.nrsuite.pro.NrSuiteDomainTests"
   ```

## Troubleshooting

- **Wi-Fi scan returns empty list**: Ensure both app Location/Nearby Wi-Fi permissions AND the Android system Location quick-setting toggle are enabled. Android 9+ enforces OS scan throttling (4 foreground scans per 2 minutes).
- **ESP32 not detected over USB**: Verify your smartphone supports USB OTG Host (`PackageManager.FEATURE_USB_HOST`), use a data-capable USB-C OTG cable (not charge-only), and approve the Android USB permission prompt.
- **SSH host key rejected**: NRSuite PRO enforces `StrictHostKeyChecking=yes`. If a server's host key legitimately changed after OS reinstallation, remove and re-add the profile after out-of-band fingerprint verification.
