# Focus 3 TPMS Info App

A lightweight, 100% Free & Open Source (FOSS) Android app for reading and displaying real-time per-wheel tire pressure (TPMS) on a **Ford Focus 3** via an ELM327-compatible OBD-II adapter (such as the Vgate vLinker FD+).

Built with Kotlin, Jetpack Compose, and Material 3, targeting distribution on **F-Droid**.

## Features (Planned & In Progress)

- Real-time 4-wheel tire pressure display (`LF`, `RF`, `RR`, `LR`)
- Adaptive layout for both **phone portrait** and **Android car head-unit landscape**
- Bluetooth Classic (SPP/RFCOMM) OBD-II adapter support
- Built-in `MockObdTransport` simulator for offline development and testing without a car
- Configurable units (`BAR` / `PSI`), pressure warning thresholds, and raw OBD debug log
- 100% FOSS: zero proprietary SDKs, no Google Play Services, no trackers or analytics

## Verified Ford Focus 3 TPMS PIDs

Verified against Torque Pro configuration in [`docs/torque-pro-focus3-tpms.csv`](docs/torque-pro-focus3-tpms.csv):

- **ECU Header:** `726` (Ford BCM)
- **PIDs (UDS Mode `22`):**
  - Front Left (`LF`): `222813`
  - Front Right (`RF`): `222814`
  - Rear Right (`RR`): `222815`
  - Rear Left (`LR`): `222816`
- **Formulas:**
  - `BAR = ((A * 256) + B + 22) / 300`
  - `PSI = ((A * 256) + B + 22) * 0.145 / 3`

## Building from Source

### Requirements
- Android SDK (`compileSdk 37`, `minSdk 26`, `targetSdk 37`)
- JDK 17+ (JDK 17 or 21 recommended for Android Gradle Plugin)

### Build & Test
```bash
./gradlew testDebugUnitTest
./gradlew assembleDebug
```

## License

This project is licensed under the **GNU General Public License v3.0 or later** (`GPL-3.0-or-later`). See [LICENSE](LICENSE) for details.
