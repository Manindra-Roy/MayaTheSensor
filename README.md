# M.A.Y.A. Sentinel AI (v4.1.0)

**M.A.Y.A.** (*Multi-Sensor Autonomous Yielding Assistant*) is an ESP32-WROOM-32 smart desk companion, environmental monitor, and away-room security sentinel with an embedded gzipped Progressive Web App (PWA) and a native Jetpack Compose Android companion app.

## Repository Structure

- **`MayaTheSensor.ino`** & **`config.h`** — ESP32-WROOM-32 firmware (watchdog-hardened, non-blocking FreeRTOS audio & push alerts, mDNS, OTA updates, MQTT telemetry, on-device 30-minute history buffer).
- **`maya_intelligence.h`** — Comfort, thermal delta, and anomaly-scoring engine.
- **`maya_audio.h`** — 8-bit hardware DAC1 audio cues and intruder siren for PAM8403 amplifier.
- **`maya_faces.h`** — Animated expressions for the 0.96" dual-color SSD1306 OLED.
- **`mobile_app/index.html`** -> **`maya_web_app.h`** — Embedded gzipped Obsidian Glass PWA served directly from the ESP32 at `http://maya.local`.
- **`android_app/`** — Native Android app (`com.maya.sentinel`, Kotlin, Jetpack Compose, `minSdk 26`, `targetSdk 35`) with AI Brain (Gemini client + local predictor + TTS + automation rules), MQTT cloud sync, and local discovery.
- **`maya.ps1`** — PowerShell control script for UI syncing, firmware builds, USB flashing, OTA updates, diagnostics, and Android builds/tests.

## Key Capabilities

- **4 Operating Modes:** `Companion` (animated desk eyes, drink/coffee temperature coach, comfort AI), `Sentinel` (PIR intruder alarm with instant cloud push), `Lab Probe` (precision DS18B20 probe & thermal delta station), and `Auto` (auto-arms Sentinel after 30 minutes without motion).
- **Local & Cloud Connectivity:** Access locally at `http://maya.local` (mDNS) or remotely anywhere via MQTT (`broker.emqx.io`).
- **Push Alerts:** Instant mobile alerts via `ntfy.sh` with cooldown protection.
- **Native Android AI Brain & In-App Updates:** Optional Gemini integration, on-device local predictor, Text-to-Speech feedback, customizable automation rules, and a built-in GitHub Releases updater with SHA-256 verification and automatic update checks (`SYS//08 APP UPDATES`).

## Hardware Pinout (ESP32-WROOM-32, 38-Pin)

| Component | ESP32 Pin | Notes |
| --- | --- | --- |
| 0.96" Dual-Color OLED (SSD1306) SDA | `GPIO 21` | 400 kHz Hardware I2C |
| 0.96" Dual-Color OLED (SSD1306) SCL | `GPIO 22` | 400 kHz Hardware I2C |
| DHT22 (AM2302) Temp & Humidity | `GPIO 4` | Air temperature & humidity |
| DS18B20 Waterproof Temp Probe | `GPIO 18` | 1-Wire (auto-scans safe GPIOs) |
| HC-SR501 PIR Motion Sensor | `GPIO 27` | Interrupt-driven with 250 ms debounce |
| PAM8403 5V Audio Amplifier | `GPIO 25` | 8-bit Hardware DAC1 |
| Onboard Status LED | `GPIO 2` | Strapping pin — do not attach external sensors |
| BOOT Button | `GPIO 0` | Mode switch / silence alarm |

## Installation from GitHub Releases

Download the assets from the [v4.1.0 Release](https://github.com/Manindra-Roy/MayaTheSensor/releases/tag/v4.1.0) and verify their hashes against `SHA256SUMS.txt`.

### 1. Android App
- Install `maya-sentinel-v4.1.0-release.apk` on Android 8.0+ (`minSdk 26`).
- Future releases can be checked, downloaded, SHA-256 verified, and installed directly inside the app via **System (`05 SYS`) → `SYS//08 APP UPDATES`**.

### 2. ESP32 Firmware (OTA Update)
- Upload `MayaTheSensor-v4.1.0-ota.bin` directly to an existing M.A.Y.A. device via `http://maya.local/api/ota` or from the web/Android UI.

### 3. ESP32 Firmware (Full USB Flash)
- Flash `MayaTheSensor-v4.1.0-merged.bin` starting at address `0x0` using `esptool`:
  ```powershell
  esptool --chip esp32 --port COM3 --baud 460800 write_flash 0x0 MayaTheSensor-v4.1.0-merged.bin
  ```

## WiFi & Cloud Setup

`config.h` ships with placeholders (`YOUR_WIFI_SSID` and `YOUR_WIFI_PASSWORD`) so no personal credentials are stored in the repository.

- **Option A — Configure over USB Serial (recommended after flashing):**
  ```powershell
  .\maya.ps1 wifi "YOUR_WIFI_SSID" "YOUR_WIFI_PASSWORD"
  ```
- **Option B — Set before compiling:** Edit `DEFAULT_WIFI_SSID` and `DEFAULT_WIFI_PASS` in `config.h`, then build and flash.

You can also customize the Cloud MQTT ID (`DEFAULT_CLOUD_ID`) from the web UI, Android app, or `config.h`.

## Building from Source

Use the PowerShell helper script from the repository root:

```powershell
.\maya.ps1 sync-ui          # Gzip mobile_app/index.html -> maya_web_app.h
.\maya.ps1 build            # Sync UI + compile ESP32 firmware into .build/
.\maya.ps1 upload           # Sync UI + compile & flash via USB (-Port COM3)
.\maya.ps1 ota              # Sync UI + compile & push OTA (-DeviceHost maya.local)
.\maya.ps1 doctor           # Check toolchain, COM ports & UI sync status
.\maya.ps1 monitor          # Open live USB serial monitor (115200 baud)
.\maya.ps1 android-build    # Build debug APK (app-debug.apk)
.\maya.ps1 android-test     # Run Android unit tests & Lint
.\maya.ps1 android-release  # Build minified R8 release APK
```

### Android Release Signing

`android_app/app/build.gradle.kts` reads signing credentials from either environment variables (`MAYA_KEYSTORE_PATH`, `MAYA_KEYSTORE_PASSWORD`, `MAYA_KEY_ALIAS`, `MAYA_KEY_PASSWORD`) or a gitignored `android_app/keystore.properties` file:

```properties
storeFile=maya-release.jks
storePassword=<your-store-password>
keyAlias=<your-key-alias>
keyPassword=<your-key-password>
```

> Keystore files (`*.jks`, `*.keystore`) and `android_app/keystore.properties` are excluded via `.gitignore` and should never be committed. Back up your release keystore safely so future app updates can be signed with the same key.
