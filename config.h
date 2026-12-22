#pragma once
#include <Arduino.h>

// ============================================================================
//  M.A.Y.A. — Multi-Sensor Autonomous Yielding Assistant
//  "MAYA Sentinel AI" — Hardware Pinout & System Configuration v3.0.0
//  Board: ESP32-WROOM-32 (38-Pin CP2102 Type-C NodeMCU)
// ============================================================================

#define MAYA_DEVICE_NAME    "MAYA Sentinel AI"
#define MAYA_VERSION        "4.0.0"
#define MAYA_MDNS_HOSTNAME  "maya"   // Access locally at http://maya.local

// ----------------------------------------------------------------------------
// 1. DEFAULT HARDWARE PIN DEFINITIONS (38-Pin ESP32 WROOM)
// ----------------------------------------------------------------------------
// 0.96" Dual-Color OLED (Yellow top 16px, Blue bottom 48px) via Hardware I2C
#define PIN_OLED_SDA        21
#define PIN_OLED_SCL        22

// DHT22 (AM2302) Air Temperature & Humidity Sensor
// NOTE: Avoid GPIO 0/2 strapping pins where possible if modifying wiring.
#define PIN_DHT22           4
#define DHT_TYPE            DHT22

// DS18B20 Waterproof Temperature Probe (1-Wire, auto-scans safe GPIOs)
#define PIN_DS18B20         18

// HC-SR501 PIR Motion Sensor (Interrupt-driven for zero missed motion pulses)
#define PIN_PIR             27

// PAM8403 5V Audio Amplifier (Connected to ESP32 8-Bit Hardware DAC1)
#define PIN_AUDIO_DAC       25

// Onboard Status LED & BOOT Button (Mode Switch / Silence Alarm)
// NOTE: Do NOT wire external sensors to GPIO 0 or GPIO 2!
#define PIN_STATUS_LED      2
#define PIN_BOOT_BTN        0

// ----------------------------------------------------------------------------
// 2. WIFI & CLOUD ACCESS CONFIGURATION
// ----------------------------------------------------------------------------
#define DEFAULT_WIFI_SSID   "YOUR_WIFI_SSID"
#define DEFAULT_WIFI_PASS   "YOUR_WIFI_PASSWORD"

// Free Global Cloud MQTT Broker (Works anywhere over 4G/5G without port-forwarding!)
#define MQTT_BROKER         "broker.emqx.io"
#define MQTT_PORT           1883
#define DEFAULT_CLOUD_ID    "maya-sentinel-7788"

// Free Instant Mobile Push Notifications via ntfy.sh
#define NTFY_SERVER         "https://ntfy.sh"
#define DEFAULT_NTFY_ENABLED true

// ----------------------------------------------------------------------------
// 3. STABILITY, TIMING & BUFFER TUNING
// ----------------------------------------------------------------------------
#define MAYA_WDT_TIMEOUT_SEC          15
#define MAYA_OLED_FRAME_MS            66      // ~15 FPS cap for silky animations
#define MAYA_I2C_CLOCK_HZ             400000  // 400 kHz Fast Mode I2C for SSD1306
#define MAYA_SENSOR_INTERVAL_MS       2000
#define MAYA_PROBE_RESCAN_INTERVAL_MS 30000   // Background retry when probe disconnected
#define MAYA_MQTT_BUF_SIZE            2048    // Avoids PubSubClient 256B silent truncation
#define MAYA_HISTORY_CAP              60      // 60 samples x 30s = 30 min on-device history
#define MAYA_HISTORY_INTERVAL_MS      30000
#define MAYA_PIR_DEBOUNCE_US          250000  // 250ms ISR glitch rejection
#define MAYA_ANOMALY_PUSH_COOLDOWN_MS 300000UL // 5 min cooldown for anomaly push alerts
#define MAYA_ANOMALY_ALERT_THRESHOLD  75       // 0-100 anomaly score threshold

// ----------------------------------------------------------------------------
// 4. OPERATING MODES & INTELLIGENCE THRESHOLDS
// ----------------------------------------------------------------------------
enum MayaMode : uint8_t {
    MODE_COMPANION = 0,   // Smart Desk Companion (Animated eyes, drink/coffee coach, comfort AI)
    MODE_SENTINEL  = 1,   // Away Room Security Guardian (PIR Intruder Alarm + Instant Cloud Push)
    MODE_LAB_PROBE = 2,   // Precision Probe & Thermal Delta Station (Aquarium / Plant / Liquid)
    MODE_AUTO      = 3    // Auto-Smart: Switches from Companion -> Sentinel after 30m of no motion
};

enum MayaMood : uint8_t {
    MOOD_HAPPY     = 0,
    MOOD_CURIOUS   = 1,
    MOOD_SLEEPY    = 2,
    MOOD_HOT       = 3,
    MOOD_COLD      = 4,
    MOOD_ALERT     = 5,
    MOOD_LOVE      = 6
};

// Default Smart Thresholds (Adjustable live from the Mobile App)
#define DEFAULT_COFFEE_READY_TEMP_C   58.0f   // Perfect drinking temperature alert
#define DEFAULT_ROOM_HIGH_TEMP_C      34.0f   // High heat alert
#define DEFAULT_ROOM_LOW_TEMP_C       14.0f   // Cold room alert
#define DEFAULT_HIGH_HUMIDITY_PCT     75.0f   // Mold/muggy risk threshold
#define DEFAULT_OLED_SLEEP_SEC        180     // Turn off OLED after 3 min of no motion (in Companion mode)
#define DEFAULT_AUTO_ARM_SEC          1800    // Auto-arm Sentinel mode after 30 min away
