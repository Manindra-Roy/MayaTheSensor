// ============================================================================
//  M.A.Y.A. — Multi-Sensor Autonomous Yielding Assistant ("MAYA Sentinel AI")
//  Version 3.0.0 — Watchdog-Hardened, Non-Blocking FreeRTOS Audio/Push +
//                  Gzipped Obsidian Glass PWA + 2KB MQTT Telemetry + History
//  Target MCU : ESP32-WROOM-32 (38-Pin CP2102 Type-C NodeMCU)
// ============================================================================

#include <Arduino.h>
#include <Wire.h>
#include <WiFi.h>
#include <WiFiClientSecure.h>
#include <WebServer.h>
#include <ESPmDNS.h>
#include <HTTPClient.h>
#include <Preferences.h>
#include <PubSubClient.h>
#include <ArduinoJson.h>
#include <DHT.h>
#include <OneWire.h>
#include <Update.h>
#include <esp_task_wdt.h>
#include <esp_system.h>
#include <esp_timer.h>
#include "driver/gpio.h"
#include "soc/gpio_struct.h"

#include "config.h"
#include "maya_intelligence.h"
#include "maya_audio.h"
#include "maya_faces.h"
#include "maya_web_app.h"

// ----------------------------------------------------------------------------
// Global Hardware & Engine Instances
// ----------------------------------------------------------------------------
DHT               dht(PIN_DHT22, DHT_TYPE);

MayaTelemetry     telemetry;
MayaHistoryBuffer historyBuf;
MayaIntelligence  aiEngine;
MayaAudio         audio;
MayaDisplay       display;
Preferences       prefs;

WebServer         webServer(80);
WiFiClient        espClient;
PubSubClient      mqttClient(espClient);

// Configurable Persistent State
MayaMode          configuredMode   = MODE_COMPANION;
MayaMode          effectiveMode    = MODE_COMPANION;
MayaMood          currentMood      = MOOD_HAPPY;

String            wifiSsid         = DEFAULT_WIFI_SSID;
String            wifiPass         = DEFAULT_WIFI_PASS;
String            cloudId          = DEFAULT_CLOUD_ID;
float             coffeeTargetC    = DEFAULT_COFFEE_READY_TEMP_C;
float             highTempAlertC   = DEFAULT_ROOM_HIGH_TEMP_C;
float             lowTempAlertC    = DEFAULT_ROOM_LOW_TEMP_C;
float             highHumidityPct  = DEFAULT_HIGH_HUMIDITY_PCT;
uint32_t          oledSleepSec     = DEFAULT_OLED_SLEEP_SEC;
uint32_t          autoArmSec       = DEFAULT_AUTO_ARM_SEC;
bool              ntfyEnabled      = DEFAULT_NTFY_ENABLED;

// Non-blocking Loop Timers & Rollover-Safe Flags
uint32_t          lastSensorReadMs = 0;
uint32_t          lastProbeScanMs  = 0;
uint32_t          lastHistoryMs    = 0;
bool              historySeeded    = false;
uint32_t          lastWifiCheckMs  = 0;
uint8_t           wifiRetryCount   = 0;
uint32_t          lastMqttPubMs    = 0;
uint32_t          lastMqttRetryMs  = 0;
uint32_t          lastSirenMs      = 0;
uint32_t          lastPushAlertMs  = 0;
bool              hasPushedAlert   = false;
uint32_t          lastAnomalyPushMs= 0;
bool              hasPushedAnomaly = false;
uint32_t          lastGreetingMs   = 0;
bool              hasGreeted       = false;
volatile bool     mdnsNeedsStart   = false;

String            lastOneWireDiag  = "Not scanned yet";
int               probeVccPin      = -1;
int               probeGndPin      = -1;

// ----------------------------------------------------------------------------
// Async Push Notification Worker (Core 0, Non-Blocking)
// ----------------------------------------------------------------------------
struct PushNotificationItem {
    char title[72];
    char body[220];
    char priority[16];
};
static QueueHandle_t pushQueue      = nullptr;
static TaskHandle_t  pushTaskHandle = nullptr;

// ----------------------------------------------------------------------------
// Hardware Interrupt for HC-SR501 PIR Motion Sensor (250ms Glitch Debounce)
// ----------------------------------------------------------------------------
static portMUX_TYPE pirMux         = portMUX_INITIALIZER_UNLOCKED;
volatile bool       pirIrqTriggered= false;
volatile uint32_t   pirIrqCount    = 0;
volatile int64_t    lastPirIrqUs   = 0;

void IRAM_ATTR onPirRisingEdge() {
    int64_t nowUs = esp_timer_get_time();
    portENTER_CRITICAL_ISR(&pirMux);
    if ((nowUs - lastPirIrqUs) >= MAYA_PIR_DEBOUNCE_US) {
        lastPirIrqUs = nowUs;
        pirIrqTriggered = true;
        pirIrqCount++;
    }
    portEXIT_CRITICAL_ISR(&pirMux);
}

// ----------------------------------------------------------------------------
// Helpers: Reset Reason, Watchdog & CORS
// ----------------------------------------------------------------------------
String getResetReasonText() {
    switch (esp_reset_reason()) {
        case ESP_RST_POWERON:   return "POWERON";
        case ESP_RST_EXT:       return "EXT_PIN";
        case ESP_RST_SW:        return "SW_REBOOT";
        case ESP_RST_PANIC:     return "PANIC";
        case ESP_RST_INT_WDT:   return "INT_WDT";
        case ESP_RST_TASK_WDT:  return "TASK_WDT";
        case ESP_RST_WDT:       return "OTHER_WDT";
        case ESP_RST_DEEPSLEEP: return "DEEPSLEEP";
        case ESP_RST_BROWNOUT:  return "BROWNOUT";
        case ESP_RST_SDIO:      return "SDIO";
        default:                return "UNKNOWN";
    }
}

void initWatchdog() {
#if defined(ESP_IDF_VERSION_MAJOR) && ESP_IDF_VERSION_MAJOR >= 5
    esp_task_wdt_config_t wdtCfg = {
        .timeout_ms = MAYA_WDT_TIMEOUT_SEC * 1000,
        .idle_core_mask = 0,
        .trigger_panic = true
    };
    if (esp_task_wdt_reconfigure(&wdtCfg) != ESP_OK) {
        esp_task_wdt_init(&wdtCfg);
    }
    if (esp_task_wdt_status(NULL) != ESP_OK) {
        esp_task_wdt_add(NULL);
    }
#else
    esp_task_wdt_init(MAYA_WDT_TIMEOUT_SEC, true);
    esp_task_wdt_add(NULL);
#endif
}

inline void feedWatchdog() {
    esp_task_wdt_reset();
}

void sendCorsHeaders() {
    webServer.sendHeader("Access-Control-Allow-Origin", "*");
    webServer.sendHeader("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
    webServer.sendHeader("Access-Control-Allow-Headers", "Content-Type");
}

// ============================================================================
//  Direct Critical-Section 1-Wire Bit-Bang Driver for ESP32 (WiFi-IRQ Safe!)
// ============================================================================
static portMUX_TYPE oneWireMux = portMUX_INITIALIZER_UNLOCKED;

static inline void initPinOpenDrain1Wire(int pin) {
    pinMode(pin, OUTPUT);
    digitalWrite(pin, LOW);
    gpio_set_direction((gpio_num_t)pin, GPIO_MODE_INPUT_OUTPUT);
    gpio_pullup_en((gpio_num_t)pin);
    gpio_pulldown_dis((gpio_num_t)pin);
}

static inline void odDriveLow(int pin) {
    if (pin < 32) {
        GPIO.out_w1tc = (1UL << pin);
        GPIO.enable_w1ts = (1UL << pin);
    } else {
        GPIO.out1_w1tc.val = (1UL << (pin - 32));
        GPIO.enable1_w1ts.val = (1UL << (pin - 32));
    }
}

static inline void odReleaseHighZ(int pin) {
    if (pin < 32) {
        GPIO.enable_w1tc = (1UL << pin);
    } else {
        GPIO.enable1_w1tc.val = (1UL << (pin - 32));
    }
}

static inline void odDriveStrongHigh(int pin) {
    if (pin < 32) {
        GPIO.out_w1ts = (1UL << pin);
        GPIO.enable_w1ts = (1UL << pin);
    } else {
        GPIO.out1_w1ts.val = (1UL << (pin - 32));
        GPIO.enable1_w1ts.val = (1UL << (pin - 32));
    }
}

static inline int fastPinRead(int pin) {
    if (pin < 32) {
        return (GPIO.in >> pin) & 1U;
    } else {
        return (GPIO.in1.val >> (pin - 32)) & 1U;
    }
}

bool esp32OneWireReset(int pin, int &outFirstLowUs, int &outLowDurationUs,
                       int &outIdleBefore, int &outExtPullup, int &outDrivenLowLevel,
                       String *outWave = nullptr) {
    if (outWave != nullptr) {
        pinMode(pin, INPUT_PULLDOWN);
        delayMicroseconds(40);
        outExtPullup = digitalRead(pin);
    } else {
        outExtPullup = 1;
    }

    initPinOpenDrain1Wire(pin);
    odDriveStrongHigh(pin);
    delayMicroseconds(2000);
    odReleaseHighZ(pin);
    delayMicroseconds(20);
    outIdleBefore = fastPinRead(pin);
    if (outIdleBefore == LOW) {
        outFirstLowUs = 0;
        outLowDurationUs = 999;
        outDrivenLowLevel = 0;
        return false;
    }

    odDriveLow(pin);
    delayMicroseconds(250);
    outDrivenLowLevel = fastPinRead(pin);
    delayMicroseconds(250);

    int firstLow = -1;
    int lowCount = 0;

    if (outWave != nullptr) {
        // Full 260us waveform capture only during explicit /api/diag oscilloscope requests
        char waveBuf[68];
        int wIdx = 0;
        portENTER_CRITICAL(&oneWireMux);
        odDriveStrongHigh(pin);
        delayMicroseconds(1);
        odReleaseHighZ(pin);
        delayMicroseconds(3);

        for (int t = 4; t <= 260; t += 4) {
            int v = fastPinRead(pin);
            if (wIdx < 65) waveBuf[wIdx++] = v ? '1' : '0';
            if (v == LOW) {
                if (firstLow < 0) firstLow = t;
                lowCount += 4;
            }
            delayMicroseconds(4);
        }
        portEXIT_CRITICAL(&oneWireMux);
        waveBuf[wIdx] = '\0';
        *outWave = String(waveBuf);
        delayMicroseconds(240);
    } else {
        // Short WiFi-friendly critical section (~75us max) for routine polling
        portENTER_CRITICAL(&oneWireMux);
        odDriveStrongHigh(pin);
        delayMicroseconds(1);
        odReleaseHighZ(pin);
        delayMicroseconds(14);
        for (int t = 15; t <= 90; t += 5) {
            if (fastPinRead(pin) == LOW) {
                if (firstLow < 0) firstLow = t;
                lowCount += 5;
            }
            delayMicroseconds(5);
        }
        portEXIT_CRITICAL(&oneWireMux);

        // Sample remainder outside spinlock for presence end duration
        for (int t = 95; t <= 260; t += 5) {
            if (fastPinRead(pin) == LOW) {
                if (firstLow < 0) firstLow = t;
                lowCount += 5;
            }
            delayMicroseconds(5);
        }
        delayMicroseconds(240);
    }

    outFirstLowUs    = firstLow;
    outLowDurationUs = lowCount;
    return (outDrivenLowLevel == 0 && firstLow >= 8 && lowCount >= 12 && lowCount <= 240);
}

void esp32OneWireWriteBit(int pin, uint8_t bitVal) {
    portENTER_CRITICAL(&oneWireMux);
    odDriveLow(pin);
    if (bitVal & 1) {
        delayMicroseconds(6);
        odReleaseHighZ(pin);
        delayMicroseconds(64);
    } else {
        delayMicroseconds(60);
        odReleaseHighZ(pin);
        delayMicroseconds(10);
    }
    portEXIT_CRITICAL(&oneWireMux);
}

uint8_t esp32OneWireReadBit(int pin) {
    uint8_t r = 0;
    portENTER_CRITICAL(&oneWireMux);
    odDriveLow(pin);
    delayMicroseconds(3);
    odReleaseHighZ(pin);
    delayMicroseconds(10);
    r = (uint8_t)fastPinRead(pin);
    portEXIT_CRITICAL(&oneWireMux);
    delayMicroseconds(52);
    return r;
}

void esp32OneWireWriteByte(int pin, uint8_t v, bool strongPullup = false) {
    for (uint8_t mask = 0x01; mask; mask <<= 1) {
        esp32OneWireWriteBit(pin, (v & mask) ? 1 : 0);
    }
    if (strongPullup) {
        odDriveStrongHigh(pin);
    }
}

uint8_t esp32OneWireReadByte(int pin) {
    uint8_t r = 0;
    for (uint8_t mask = 0x01; mask; mask <<= 1) {
        if (esp32OneWireReadBit(pin)) r |= mask;
    }
    return r;
}

bool readDS18B20Safe(int pin, float &outTempC, String &outDiag) {
    int firstLow = -1, lowDur = 0, idleBefore = 0, extPull = 0, lowVerify = 0;
    bool present = esp32OneWireReset(pin, firstLow, lowDur, idleBefore, extPull, lowVerify, nullptr);
    if (!present) {
        delayMicroseconds(300);
        present = esp32OneWireReset(pin, firstLow, lowDur, idleBefore, extPull, lowVerify, nullptr);
    }

    if (!present) {
        outDiag = "G" + String(pin) + ":Idle=" + String(idleBefore ? "HI" : "LO") +
                  " L=" + String(firstLow) + "/" + String(lowDur) + "us";
        return false;
    }

    esp32OneWireWriteByte(pin, 0xCC);
    esp32OneWireWriteByte(pin, 0xBE);
    uint8_t sp[9];
    bool allFF = true;
    bool all00 = true;
    for (int i = 0; i < 9; i++) {
        sp[i] = esp32OneWireReadByte(pin);
        if (sp[i] != 0xFF) allFF = false;
        if (sp[i] != 0x00) all00 = false;
    }

    // Trigger next conversion non-blockingly with strong pull-up
    int d1, d2, d3, d4, d5;
    if (esp32OneWireReset(pin, d1, d2, d3, d4, d5)) {
        esp32OneWireWriteByte(pin, 0xCC);
        esp32OneWireWriteByte(pin, 0x44, true);
    }

    if (allFF || all00) {
        outDiag = "G" + String(pin) + ":Pres(" + String(firstLow) + "us) SP=" + String(allFF ? "FF" : "00");
        return false;
    }

    uint8_t crc = OneWire::crc8(sp, 8);
    if (crc != sp[8]) {
        char hexErr[40];
        snprintf(hexErr, sizeof(hexErr), "CRC %02X!=%02X", crc, sp[8]);
        outDiag = "G" + String(pin) + ":" + String(hexErr);
        return false;
    }

    int16_t raw = (int16_t)((sp[1] << 8) | sp[0]);
    float tempC = (float)raw / 16.0f;

    // Non-blocking power-on 85.0C default handling: conversion already triggered above, read on next cycle
    if (tempC == 85.0f) {
        outDiag = "G" + String(pin) + ":Warming up (85C POR)";
        return false;
    }

    if (tempC > -55.0f && tempC < 125.0f) {
        char okBuf[52];
        snprintf(okBuf, sizeof(okBuf), "G%d:OK %.2fC CRC=%02X", pin, tempC, sp[8]);
        outDiag = String(okBuf);
        outTempC = tempC;
        return true;
    }
    outDiag = "G" + String(pin) + ":OutOfRange";
    return false;
}

String buildPinDiagJson() {
    const int testPins[] = { 18, 19, 5, 23, 17, 16, 14, 13, 26, 32, 33 };
    const int inputOnlyPins[] = { 34, 35, 36, 39 };
    JsonDocument doc;
    JsonArray arr = doc["pins"].to<JsonArray>();

    for (int p : testPins) {
        feedWatchdog();
        JsonObject o = arr.add<JsonObject>();
        o["gpio"] = p;

        float tempC = 0.0f;
        String diag = "";
        String wave = "";
        int firstLow = -1, lowDur = 0, idlePU = 0, extPull = 0, lowVerify = 0;
        bool present = esp32OneWireReset(p, firstLow, lowDur, idlePU, extPull, lowVerify, &wave);
        bool ok = false;
        if (present) {
            ok = readDS18B20Safe(p, tempC, diag);
        } else {
            diag = "IdlePU=" + String(idlePU) + " ExtPull=" + String(extPull) +
                   " LowDrv=" + String(lowVerify) + " FirstLow=" + String(firstLow) + "us Dur=" + String(lowDur) + "us";
        }
        OneWire ow(p);
        bool owPresent = (ow.reset() == 1);

        o["idlePU"]    = idlePU;
        o["extPull"]   = extPull;
        o["lowDrv"]    = lowVerify;
        o["present"]   = present;
        o["owLib"]     = owPresent;
        o["valid"]     = ok;
        o["tempC"]     = tempC;
        o["wave"]      = wave;
        o["diag"]      = diag;
    }

    const int triPins[] = { 18, 19, 5, 23 };
    JsonArray diodes = doc["diodes"].to<JsonArray>();
    for (int i = 0; i < 4; i++) {
        for (int j = 0; j < 4; j++) {
            if (i == j) continue;
            int lowP = triPins[i];
            int highP = triPins[j];
            pinMode(lowP, OUTPUT);
            digitalWrite(lowP, LOW);
            pinMode(highP, INPUT_PULLUP);
            delayMicroseconds(100);
            int val = digitalRead(highP);
            pinMode(lowP, INPUT_PULLUP);
            if (val == LOW) {
                diodes.add("GPIO " + String(highP) + " pulled LOW by GPIO " + String(lowP));
            }
        }
    }

    const int groups[2][3] = { {18, 19, 5}, {18, 19, 23} };
    const int perms[6][3] = {
        {0, 1, 2}, {0, 2, 1}, {1, 0, 2},
        {1, 2, 0}, {2, 0, 1}, {2, 1, 0}
    };
    JsonArray permArr = doc["threePinScan"].to<JsonArray>();
    for (int g = 0; g < 2; g++) {
        for (int k = 0; k < 6; k++) {
            feedWatchdog();
            int vccP = groups[g][perms[k][0]];
            int gndP = groups[g][perms[k][1]];
            int dqP  = groups[g][perms[k][2]];

            pinMode(gndP, OUTPUT);
            digitalWrite(gndP, LOW);
            pinMode(vccP, OUTPUT);
            digitalWrite(vccP, HIGH);
            delay(3);

            int fLow = -1, lDur = 0, iPU = 0, ePull = 0, lDrv = 0;
            String w = "";
            bool pres = esp32OneWireReset(dqP, fLow, lDur, iPU, ePull, lDrv, &w);
            if (pres) {
                float tC = 0.0f;
                String dg = "";
                bool ok = readDS18B20Safe(dqP, tC, dg);
                JsonObject po = permArr.add<JsonObject>();
                po["vcc"] = vccP;
                po["gnd"] = gndP;
                po["dq"]  = dqP;
                po["ok"]  = ok;
                po["tempC"] = tC;
                po["diag"]  = dg;
                po["wave"]  = w;
                if (ok) {
                    probeVccPin = vccP;
                    probeGndPin = gndP;
                    telemetry.probePin = dqP;
                    telemetry.probeTempC = tC;
                    telemetry.probeValid = true;
                    telemetry.probeConsecFails = 0;
                    lastOneWireDiag = dg + " [VCC=" + String(vccP) + " GND=" + String(gndP) + "]";
                    String out;
                    serializeJsonPretty(doc, out);
                    return out;
                }
            }
            pinMode(vccP, INPUT_PULLUP);
            pinMode(gndP, INPUT_PULLUP);
        }
    }

    JsonObject adcObj = doc["adcMilliVolts"].to<JsonObject>();
    pinMode(32, INPUT_PULLUP); delayMicroseconds(100);
    adcObj["gpio32_pullup_mV"] = analogReadMilliVolts(32);
    pinMode(32, INPUT_PULLDOWN); delayMicroseconds(100);
    adcObj["gpio32_pulldown_mV"] = analogReadMilliVolts(32);

    JsonArray inArr = doc["inputOnlyPins"].to<JsonArray>();
    for (int p : inputOnlyPins) {
        JsonObject io = inArr.add<JsonObject>();
        pinMode(p, INPUT);
        delayMicroseconds(20);
        io["gpio"] = p;
        io["level"] = digitalRead(p);
    }

    String out;
    serializeJsonPretty(doc, out);
    return out;
}

// Scan safe ESP32 GPIOs for DS18B20 Waterproof Probe
void scanAndInitDS18B20() {
    const int candidatePins[] = { 18, 19, 5, 23, 17, 16, 14, 13, 26, 32, 33 };
    const int numPins = sizeof(candidatePins) / sizeof(candidatePins[0]);

    String report = "";
    for (int i = 0; i < numPins; i++) {
        feedWatchdog();
        int pin = candidatePins[i];
        float t = 25.0f;
        String diag = "";
        if (readDS18B20Safe(pin, t, diag)) {
            telemetry.probePin   = pin;
            telemetry.probeTempC = t;
            telemetry.probeValid = true;
            telemetry.probeConsecFails = 0;
            lastOneWireDiag      = diag;
            Serial.printf("[1-WIRE SCAN] FOUND on GPIO %d -> %s\n", pin, diag.c_str());
            return;
        }
        if (pin == 18 || pin == 19) {
            if (report.length() > 0) report += " | ";
            report += diag;
        }
    }

    const int groups[2][3] = { {18, 19, 5}, {18, 19, 23} };
    const int perms[6][3] = {
        {0, 1, 2}, {0, 2, 1}, {1, 0, 2},
        {1, 2, 0}, {2, 0, 1}, {2, 1, 0}
    };
    for (int g = 0; g < 2; g++) {
        for (int k = 0; k < 6; k++) {
            feedWatchdog();
            int vP = groups[g][perms[k][0]];
            int gP = groups[g][perms[k][1]];
            int dP = groups[g][perms[k][2]];
            pinMode(gP, OUTPUT); digitalWrite(gP, LOW);
            pinMode(vP, OUTPUT); digitalWrite(vP, HIGH);
            delay(3);
            float t = 25.0f;
            String d3 = "";
            if (readDS18B20Safe(dP, t, d3)) {
                probeVccPin          = vP;
                probeGndPin          = gP;
                telemetry.probePin   = dP;
                telemetry.probeTempC = t;
                telemetry.probeValid = true;
                telemetry.probeConsecFails = 0;
                lastOneWireDiag      = d3 + " [VCC=" + String(vP) + " GND=" + String(gP) + "]";
                Serial.printf("[1-WIRE 3-PIN AUTO] FOUND on DQ=%d (VCC=%d, GND=%d) -> %s\n", dP, vP, gP, d3.c_str());
                return;
            }
            pinMode(vP, INPUT_PULLUP);
            pinMode(gP, INPUT_PULLUP);
        }
    }

    if (report.length() > 92) report = report.substring(0, 92);
    lastOneWireDiag = report;
    Serial.printf("[1-WIRE SCAN] Not found: %s\n", report.c_str());
}

void scanI2CBus() {
    bool foundOled = false;
    for (uint8_t addr = 1; addr < 127; addr++) {
        Wire.beginTransmission(addr);
        if (Wire.endTransmission() == 0) {
            if (addr == 0x3C || addr == 0x3D) {
                telemetry.oledAddr = addr;
                foundOled = true;
            }
            Serial.printf("[I2C SCAN] Found device at 0x%02X\n", addr);
        }
    }
    telemetry.oledOk = foundOled;
}

// ----------------------------------------------------------------------------
// Async Push Notification Worker (Core 0)
// ----------------------------------------------------------------------------
void pushWorkerTask(void* param) {
    (void)param;
    PushNotificationItem item;
    while (true) {
        if (xQueueReceive(pushQueue, &item, portMAX_DELAY) == pdTRUE) {
            if (WiFi.status() == WL_CONNECTED && ntfyEnabled) {
                WiFiClientSecure client;
                client.setInsecure();
                client.setTimeout(5);
                HTTPClient http;
                String url = String(NTFY_SERVER) + "/" + cloudId + "-alerts";
                if (http.begin(client, url)) {
                    http.setConnectTimeout(3500);
                    http.setTimeout(4500);
                    http.addHeader("Title", item.title);
                    http.addHeader("Priority", item.priority);
                    http.addHeader("Tags", "robot,warning");
                    int code = http.POST((uint8_t*)item.body, strlen(item.body));
                    http.end();
                    Serial.printf("[CLOUD PUSH] Sent (HTTP %d): %s\n", code, item.title);
                }
            }
        }
    }
}

void sendPushNotification(const String &title, const String &message, const String &priority = "high") {
    if (!ntfyEnabled || WiFi.status() != WL_CONNECTED || pushQueue == nullptr) return;
    PushNotificationItem item;
    memset(&item, 0, sizeof(item));
    strlcpy(item.title, title.c_str(), sizeof(item.title));
    strlcpy(item.body, message.c_str(), sizeof(item.body));
    strlcpy(item.priority, priority.c_str(), sizeof(item.priority));
    xQueueSend(pushQueue, &item, 0);
}

// ----------------------------------------------------------------------------
// Telemetry & History JSON Builders
// ----------------------------------------------------------------------------
String buildTelemetryJson() {
    telemetry.wifiOk      = (WiFi.status() == WL_CONNECTED);
    telemetry.wifiRssi    = telemetry.wifiOk ? WiFi.RSSI() : 0;
    telemetry.cloudOk     = mqttClient.connected();
    telemetry.oledPage    = display.getPage();
    telemetry.oledLocked  = display.isLocked();
    telemetry.oledAsleep  = display.isAsleep();
    telemetry.freeHeap    = ESP.getFreeHeap();
    telemetry.minFreeHeap = ESP.getMinFreeHeap();

    String boundedDiag = lastOneWireDiag;
    if (boundedDiag.length() > 96) boundedDiag = boundedDiag.substring(0, 96);

    JsonDocument doc;
    doc["device"]        = MAYA_DEVICE_NAME;
    doc["version"]       = MAYA_VERSION;
    doc["cloudId"]       = cloudId;
    doc["uptime"]        = millis() / 1000UL;
    doc["mode"]          = (int)configuredMode;
    doc["effMode"]       = (int)effectiveMode;
    doc["mood"]          = (int)currentMood;
    doc["airTemp"]       = serialized(String(telemetry.airTempC, 1));
    doc["humidity"]      = serialized(String(telemetry.humidityPct, 1));
    doc["heatIndex"]     = serialized(String(telemetry.heatIndexC, 1));
    doc["dewPoint"]      = serialized(String(telemetry.dewPointC, 1));
    doc["probeTemp"]     = serialized(String(telemetry.probeTempC, 1));
    doc["dhtValid"]      = telemetry.dhtValid;
    doc["probeValid"]    = telemetry.probeValid;
    doc["probePin"]      = telemetry.probePin;
    doc["pirPin"]        = telemetry.pirPin;
    doc["oneWireDiag"]   = boundedDiag;
    doc["tempDelta"]     = serialized(String(telemetry.tempDeltaC, 1));
    doc["probeRate"]     = serialized(String(telemetry.probeRateCPerMin, 2));
    doc["comfort"]       = telemetry.comfortScore;
    doc["motion"]        = telemetry.motionDetected;
    doc["motionCount"]   = telemetry.motionCount;
    doc["idleSec"]       = telemetry.secondsSinceMotion;
    doc["alarm"]         = telemetry.intruderAlarm;
    doc["drinkStatus"]   = telemetry.drinkStatus;
    doc["insight"]       = telemetry.aiInsight;
    doc["volume"]        = audio.getVolume();
    doc["muted"]         = audio.isMuted();
    doc["gainMode"]      = audio.getGainMode();

    // Extended v3.0.0 System & Settings Telemetry
    doc["wifiOk"]        = telemetry.wifiOk;
    doc["cloudOk"]       = telemetry.cloudOk;
    doc["rssi"]          = telemetry.wifiRssi;
    doc["ssid"]          = telemetry.wifiOk ? WiFi.SSID() : wifiSsid;
    doc["ip"]            = telemetry.wifiOk ? WiFi.localIP().toString() : WiFi.softAPIP().toString();
    doc["apIp"]          = WiFi.softAPIP().toString();
    doc["oledOk"]        = telemetry.oledOk;
    doc["oledAddr"]      = telemetry.oledAddr;
    doc["oledPage"]      = telemetry.oledPage;
    doc["oledLocked"]    = telemetry.oledLocked;
    doc["oledAsleep"]    = telemetry.oledAsleep;
    doc["freeHeap"]      = telemetry.freeHeap;
    doc["minFreeHeap"]   = telemetry.minFreeHeap;
    doc["resetReason"]   = telemetry.resetReason;

    doc["coffeeTarget"]  = serialized(String(coffeeTargetC, 1));
    doc["highTempAlert"] = serialized(String(highTempAlertC, 1));
    doc["lowTempAlert"]  = serialized(String(lowTempAlertC, 1));
    doc["highHumidity"]  = serialized(String(highHumidityPct, 0));
    doc["oledSleepSec"]  = oledSleepSec;
    doc["autoArmSec"]    = autoArmSec;
    doc["ntfyEnabled"]   = ntfyEnabled;

    // v4.0 Edge Intelligence Predictions
    doc["probeEtaSec"]   = telemetry.probeEtaSec;
    doc["airSlopeHr"]    = serialized(String(telemetry.airSlopeCPerHr, 2));
    doc["predTemp30m"]   = serialized(String(telemetry.predTemp30m, 1));
    doc["moldRisk"]      = telemetry.moldRiskScore;
    doc["anomalyScore"]  = telemetry.anomalyScore;
    doc["anomalyLabel"]  = telemetry.anomalyLabel;
    doc["occupancyPct"]  = telemetry.occupancyPct;
    doc["presenceState"] = telemetry.presenceState;
    doc["autoArmEtaSec"] = telemetry.autoArmEtaSec;
    doc["thermalTrend"]  = telemetry.thermalTrend;

    String out;
    serializeJson(doc, out);
    return out;
}

String buildHistoryJson() {
    JsonDocument doc;
    doc["intervalSec"] = MAYA_HISTORY_INTERVAL_MS / 1000;
    doc["uptime"]      = millis() / 1000UL;
    JsonArray arr = doc["samples"].to<JsonArray>();
    uint16_t cnt = historyBuf.count();
    for (uint16_t i = 0; i < cnt; i++) {
        const MayaHistorySample &s = historyBuf.get(i);
        JsonArray row = arr.add<JsonArray>();
        row.add(s.tsSec);
        row.add((float)s.airTempX10 / 10.0f);
        row.add((float)s.humX10 / 10.0f);
        row.add((float)s.probeTempX10 / 10.0f);
        row.add(s.flags);
    }
    String out;
    serializeJson(doc, out);
    return out;
}

// ----------------------------------------------------------------------------
// Command Execution (HTTP, MQTT & Serial CLI)
// ----------------------------------------------------------------------------
void executeCommand(const String &cmd, const String &val) {
    Serial.printf("[CMD] cmd='%s' val='%s'\n", cmd.c_str(), val.c_str());

    if (cmd == "mode") {
        int m = val.toInt();
        if (m >= 0 && m <= 3) {
            configuredMode = (MayaMode)m;
            effectiveMode  = (configuredMode == MODE_AUTO) ? MODE_COMPANION : configuredMode;
            if (telemetry.intruderAlarm) {
                telemetry.intruderAlarm = false;
                audio.stopAll();
            }
            prefs.putUChar("mode", (uint8_t)configuredMode);
            display.setSleep(false);
            display.forceRender();
            audio.playModeSwitchBeep(effectiveMode);
        }
    } else if (cmd == "disarm") {
        telemetry.intruderAlarm = false;
        audio.stopAll();
        configuredMode = MODE_COMPANION;
        effectiveMode  = MODE_COMPANION;
        prefs.putUChar("mode", (uint8_t)configuredMode);
        display.setSleep(false);
        display.forceRender();
        audio.playModeSwitchBeep(MODE_COMPANION);
    } else if (cmd == "oled_page") {
        display.setSleep(false);
        if (val == "auto") {
            display.setPage(0, false);
        } else {
            display.setPage((uint8_t)val.toInt(), true);
        }
        display.forceRender();
    } else if (cmd == "oled_wake") {
        display.setSleep(false);
        display.forceRender();
    } else if (cmd == "volume") {
        uint8_t v = (uint8_t)constrain(val.toInt(), 0, 100);
        audio.setVolume(v);
        if (v > 0 && audio.isMuted()) {
            audio.setMuted(false);
            prefs.putBool("muted", false);
        }
        prefs.putUChar("vol", v);
        audio.playPreviewTick();
    } else if (cmd == "mute") {
        bool m = (val == "toggle") ? !audio.isMuted() : (val.toInt() != 0 || val == "true");
        audio.setMuted(m);
        prefs.putBool("muted", m);
        if (!m) audio.playPreviewTick();
    } else if (cmd == "gain_mode") {
        uint8_t g = (uint8_t)constrain(val.toInt(), 0, 2);
        audio.setGainMode(g);
        prefs.putUChar("gain", g);
        audio.playZenBell();
    } else if (cmd == "stop_audio") {
        audio.stopAll();
    } else if (cmd == "rescan") {
        scanI2CBus();
        display.setAvailable(telemetry.oledOk);
        scanAndInitDS18B20();
        display.forceRender();
        audio.playGreetingChirp();
    } else if (cmd == "chime") {
        audio.playGreetingChirp();
    } else if (cmd == "coffee_melody") {
        audio.playCoffeeReadyMelody();
    } else if (cmd == "boot_chime") {
        audio.playBootChime();
    } else if (cmd == "zen_bell") {
        audio.playZenBell();
    } else if (cmd == "r2_trill") {
        audio.playR2Trill();
    } else if (cmd == "siren") {
        audio.playIntruderSirenBurst();
    } else if (cmd == "test_push") {
        sendPushNotification(
            "MAYA Sentinel AI v" MAYA_VERSION " - Test Alert",
            "Remote link verified! Air: " + String(telemetry.airTempC, 1) + " C, Humidity: " +
            String(telemetry.humidityPct, 0) + "%, Probe: " +
            (telemetry.probeValid ? String(telemetry.probeTempC, 1) + " C" : "N/A"),
            "default"
        );
    } else if (cmd == "reboot") {
        audio.stopAll();
        delay(150);
        ESP.restart();
    }
}

void onMqttMessage(char* topic, byte* payload, unsigned int length) {
    (void)topic;
    String msg;
    msg.reserve(length + 1);
    for (unsigned int i = 0; i < length; i++) msg += (char)payload[i];

    JsonDocument doc;
    if (deserializeJson(doc, msg) == DeserializationError::Ok) {
        String cmd = doc["cmd"].isNull() ? "" : doc["cmd"].as<String>();
        String val = doc["val"].isNull() ? "" : doc["val"].as<String>();
        executeCommand(cmd, val);
    }
}

// ----------------------------------------------------------------------------
// WiFi, mDNS & Cloud MQTT Resilience
// ----------------------------------------------------------------------------
void onWiFiEvent(WiFiEvent_t event) {
    if (event == ARDUINO_EVENT_WIFI_STA_GOT_IP) {
        mdnsNeedsStart = true;
    }
}

void setupWiFi() {
    WiFi.onEvent(onWiFiEvent);
    WiFi.mode(WIFI_AP_STA);
    WiFi.setAutoReconnect(true);
    WiFi.persistent(false);
    WiFi.setSleep(false); // Low-latency <15ms web responses

    String apName = "MAYA-Sentinel-AI";
    WiFi.softAP(apName.c_str());
    Serial.printf("[WIFI] Hotspot '%s' active at http://%s\n", apName.c_str(), WiFi.softAPIP().toString().c_str());

    if (wifiSsid.length() > 0) {
        Serial.printf("[WIFI] Connecting to router SSID: '%s'...\n", wifiSsid.c_str());
        WiFi.begin(wifiSsid.c_str(), wifiPass.c_str());
        uint32_t start = millis();
        while (WiFi.status() != WL_CONNECTED && (millis() - start < 9000UL)) {
            feedWatchdog();
            delay(200);
            Serial.print(".");
        }
        Serial.println();
        if (WiFi.status() == WL_CONNECTED) {
            Serial.printf("[WIFI] Connected! http://%s (or http://%s.local)\n",
                          WiFi.localIP().toString().c_str(), MAYA_MDNS_HOSTNAME);
            mdnsNeedsStart = true;
        }
    }
}

void maintainWiFiAndCloud() {
    uint32_t now = millis();

    if (mdnsNeedsStart && WiFi.status() == WL_CONNECTED) {
        mdnsNeedsStart = false;
        MDNS.end();
        if (MDNS.begin(MAYA_MDNS_HOSTNAME)) {
            MDNS.addService("http", "tcp", 80);
            Serial.printf("[mDNS] http://%s.local active\n", MAYA_MDNS_HOSTNAME);
        }
    }

    if (WiFi.status() != WL_CONNECTED && wifiSsid.length() > 0) {
        uint32_t backoffMs = (wifiRetryCount == 0) ? 15000UL : (wifiRetryCount == 1 ? 30000UL : 60000UL);
        if (now - lastWifiCheckMs >= backoffMs) {
            lastWifiCheckMs = now;
            if (wifiRetryCount >= 3) {
                Serial.println("[WIFI] Hard reconnect cycle...");
                WiFi.disconnect(false);
                WiFi.begin(wifiSsid.c_str(), wifiPass.c_str());
                wifiRetryCount = 0;
            } else {
                Serial.printf("[WIFI] Reconnect attempt %u...\n", wifiRetryCount + 1);
                WiFi.reconnect();
                wifiRetryCount++;
            }
        }
        return;
    }

    wifiRetryCount = 0;

    if (mqttClient.connected()) {
        mqttClient.loop();
        return;
    }

    if (now - lastMqttRetryMs < 8000UL) return;
    lastMqttRetryMs = now;

    String clientId = "esp32-" + cloudId + "-" + String((uint32_t)(ESP.getEfuseMac() & 0xFFFF), HEX);
    if (mqttClient.connect(clientId.c_str())) {
        String cmdTopic = "maya/" + cloudId + "/cmd";
        mqttClient.subscribe(cmdTopic.c_str());
        Serial.printf("[CLOUD MQTT] Connected to %s! Subscribed to %s\n", MQTT_BROKER, cmdTopic.c_str());
    }
}

// ----------------------------------------------------------------------------
// Web Server & REST API
// ----------------------------------------------------------------------------
void applySettingsFromJsonOrArgs(const JsonDocument *doc) {
    auto getArg = [&](const char* key) -> String {
        if (doc != nullptr && !(*doc)[key].isNull()) return (*doc)[key].as<String>();
        if (webServer.hasArg(key)) return webServer.arg(key);
        return "";
    };

    String v;
    v = getArg("coffeeTarget");
    if (v.length() > 0) {
        coffeeTargetC = constrain(v.toFloat(), 25.0f, 95.0f);
        prefs.putFloat("coffeeC", coffeeTargetC);
    }
    v = getArg("highTempAlert");
    if (v.length() > 0) {
        highTempAlertC = constrain(v.toFloat(), 20.0f, 55.0f);
        prefs.putFloat("hiTempC", highTempAlertC);
    }
    v = getArg("lowTempAlert");
    if (v.length() > 0) {
        lowTempAlertC = constrain(v.toFloat(), -5.0f, 25.0f);
        prefs.putFloat("loTempC", lowTempAlertC);
    }
    v = getArg("highHumidity");
    if (v.length() > 0) {
        highHumidityPct = constrain(v.toFloat(), 40.0f, 98.0f);
        prefs.putFloat("hiHum", highHumidityPct);
    }
    v = getArg("oledSleepSec");
    if (v.length() > 0) {
        oledSleepSec = (uint32_t)constrain(v.toInt(), 15, 3600);
        prefs.putUInt("oledSlp", oledSleepSec);
    }
    v = getArg("autoArmSec");
    if (v.length() > 0) {
        autoArmSec = (uint32_t)constrain(v.toInt(), 60, 14400);
        prefs.putUInt("autoArm", autoArmSec);
    }
    v = getArg("ntfyEnabled");
    if (v.length() > 0) {
        ntfyEnabled = (v == "1" || v == "true" || v == "on");
        prefs.putBool("ntfyEn", ntfyEnabled);
    }
    v = getArg("cloudId");
    if (v.length() >= 4 && v.length() <= 48) {
        cloudId = v;
        prefs.putString("cloudId", cloudId);
        mqttClient.disconnect();
    }
}

void setupWebServer() {
    webServer.onNotFound([]() {
        sendCorsHeaders();
        if (webServer.method() == HTTP_OPTIONS) {
            webServer.send(204);
        } else {
            webServer.send(404, "application/json", "{\"error\":\"not_found\"}");
        }
    });

    webServer.on("/", HTTP_GET, []() {
        webServer.sendHeader("Content-Encoding", "gzip");
        webServer.sendHeader("Cache-Control", "no-cache");
        webServer.send_P(200, "text/html; charset=utf-8",
                         (const char*)MAYA_PWA_HTML_GZ, MAYA_PWA_HTML_GZ_LEN);
    });

    webServer.on("/api/status", HTTP_GET, []() {
        sendCorsHeaders();
        webServer.send(200, "application/json", buildTelemetryJson());
    });

    webServer.on("/api/history", HTTP_GET, []() {
        sendCorsHeaders();
        webServer.send(200, "application/json", buildHistoryJson());
    });

    webServer.on("/api/diag", HTTP_GET, []() {
        sendCorsHeaders();
        webServer.send(200, "application/json", buildPinDiagJson());
    });

    webServer.on("/api/cmd", HTTP_ANY, []() {
        sendCorsHeaders();
        if (webServer.method() == HTTP_OPTIONS) { webServer.send(204); return; }
        String cmd = webServer.arg("cmd");
        String val = webServer.arg("val");
        executeCommand(cmd, val);
        webServer.send(200, "application/json", "{\"ok\":true}");
    });

    webServer.on("/api/settings", HTTP_ANY, []() {
        sendCorsHeaders();
        if (webServer.method() == HTTP_OPTIONS) { webServer.send(204); return; }

        if (webServer.method() == HTTP_POST) {
            JsonDocument doc;
            bool hasJson = false;
            if (webServer.hasArg("plain")) {
                String body = webServer.arg("plain");
                if (body.length() > 0 && deserializeJson(doc, body) == DeserializationError::Ok) {
                    hasJson = true;
                }
            }
            applySettingsFromJsonOrArgs(hasJson ? &doc : nullptr);
            display.forceRender();
        }

        JsonDocument out;
        out["ok"]            = true;
        out["coffeeTarget"]  = coffeeTargetC;
        out["highTempAlert"] = highTempAlertC;
        out["lowTempAlert"]  = lowTempAlertC;
        out["highHumidity"]  = highHumidityPct;
        out["oledSleepSec"]  = oledSleepSec;
        out["autoArmSec"]    = autoArmSec;
        out["ntfyEnabled"]   = ntfyEnabled;
        out["cloudId"]       = cloudId;
        String resp;
        serializeJson(out, resp);
        webServer.send(200, "application/json", resp);
    });

    webServer.on("/api/wifi/scan", HTTP_GET, []() {
        sendCorsHeaders();
        feedWatchdog();
        int n = WiFi.scanNetworks(false, false);
        feedWatchdog();

        JsonDocument doc;
        JsonArray arr = doc["networks"].to<JsonArray>();
        if (n > 0) {
            // Sort indices by RSSI descending and deduplicate SSIDs
            int indices[32];
            int count = (n > 32) ? 32 : n;
            for (int i = 0; i < count; i++) indices[i] = i;
            for (int i = 0; i < count - 1; i++) {
                for (int j = i + 1; j < count; j++) {
                    if (WiFi.RSSI(indices[j]) > WiFi.RSSI(indices[i])) {
                        int tmp = indices[i]; indices[i] = indices[j]; indices[j] = tmp;
                    }
                }
            }

            int added = 0;
            for (int i = 0; i < count && added < 12; i++) {
                String ssid = WiFi.SSID(indices[i]);
                if (ssid.length() == 0) continue;
                bool dup = false;
                for (JsonObject existing : arr) {
                    if (existing["ssid"] == ssid) { dup = true; break; }
                }
                if (dup) continue;
                JsonObject o = arr.add<JsonObject>();
                o["ssid"] = ssid;
                o["rssi"] = WiFi.RSSI(indices[i]);
                o["enc"]  = (WiFi.encryptionType(indices[i]) != WIFI_AUTH_OPEN);
                added++;
            }
        }
        WiFi.scanDelete();
        String resp;
        serializeJson(doc, resp);
        webServer.send(200, "application/json", resp);
    });

    webServer.on("/api/wifi", HTTP_ANY, []() {
        sendCorsHeaders();
        if (webServer.method() == HTTP_OPTIONS) { webServer.send(204); return; }
        String s = webServer.arg("ssid");
        String p = webServer.arg("pass");
        if (s.length() == 0 && webServer.hasArg("plain")) {
            JsonDocument doc;
            if (deserializeJson(doc, webServer.arg("plain")) == DeserializationError::Ok) {
                s = doc["ssid"] | "";
                p = doc["pass"] | "";
            }
        }
        if (s.length() > 0) {
            wifiSsid = s;
            wifiPass = p;
            prefs.putString("ssid", wifiSsid);
            prefs.putString("pass", wifiPass);
            webServer.send(200, "application/json", "{\"ok\":true,\"msg\":\"Connecting to WiFi...\"}");
            delay(150);
            WiFi.disconnect(false);
            WiFi.begin(wifiSsid.c_str(), wifiPass.c_str());
            wifiRetryCount = 0;
        } else {
            webServer.send(400, "application/json", "{\"ok\":false,\"msg\":\"Missing SSID\"}");
        }
    });

    webServer.on("/api/ota", HTTP_POST, []() {
        sendCorsHeaders();
        bool err = Update.hasError();
        JsonDocument doc;
        doc["ok"] = !err;
        if (err) doc["error"] = Update.errorString();
        String resp;
        serializeJson(doc, resp);
        webServer.send(err ? 500 : 200, "application/json", resp);
        if (!err) {
            delay(300);
            ESP.restart();
        }
    }, []() {
        HTTPUpload& upload = webServer.upload();
        feedWatchdog();
        if (upload.status == UPLOAD_FILE_START) {
            audio.stopAll();
            Serial.printf("[OTA] Receiving firmware: %s\n", upload.filename.c_str());
            if (!Update.begin(UPDATE_SIZE_UNKNOWN)) {
                Update.printError(Serial);
            }
        } else if (upload.status == UPLOAD_FILE_WRITE) {
            if (Update.write(upload.buf, upload.currentSize) != upload.currentSize) {
                Update.printError(Serial);
            }
        } else if (upload.status == UPLOAD_FILE_END) {
            if (!Update.end(true)) {
                Update.printError(Serial);
            } else {
                Serial.printf("[OTA] Update success (%u bytes)\n", upload.totalSize);
            }
        }
    });

    webServer.begin();
}

// ----------------------------------------------------------------------------
// USB Serial CLI
// ----------------------------------------------------------------------------
void handleSerialCommands() {
    if (!Serial.available()) return;
    String line = Serial.readStringUntil('\n');
    line.trim();
    if (line.length() == 0) return;

    if (line.startsWith("WIFI ")) {
        int firstSpace = line.indexOf(' ');
        int secondSpace = line.indexOf(' ', firstSpace + 1);
        if (secondSpace > firstSpace) {
            wifiSsid = line.substring(firstSpace + 1, secondSpace);
            wifiPass = line.substring(secondSpace + 1);
            prefs.putString("ssid", wifiSsid);
            prefs.putString("pass", wifiPass);
            WiFi.begin(wifiSsid.c_str(), wifiPass.c_str());
        }
    } else if (line.startsWith("VOL ")) {
        executeCommand("volume", line.substring(4));
    } else if (line.equalsIgnoreCase("STATUS")) {
        Serial.println(buildTelemetryJson());
    } else if (line.equalsIgnoreCase("HEAP")) {
        Serial.printf("[HEAP] Free=%u B, MinFree=%u B, Reset=%s\n",
                      ESP.getFreeHeap(), ESP.getMinFreeHeap(), telemetry.resetReason.c_str());
    } else if (line.equalsIgnoreCase("DIAG")) {
        Serial.println(buildPinDiagJson());
    } else if (line.equalsIgnoreCase("RESCAN")) {
        executeCommand("rescan", "");
    } else if (line.equalsIgnoreCase("ARM")) {
        executeCommand("mode", "1");
    } else if (line.equalsIgnoreCase("DISARM")) {
        executeCommand("disarm", "");
    } else if (line.equalsIgnoreCase("CHIME")) {
        executeCommand("chime", "");
    } else if (line.equalsIgnoreCase("PUSH")) {
        executeCommand("test_push", "");
    } else if (line.equalsIgnoreCase("REBOOT")) {
        executeCommand("reboot", "");
    } else if (line.equalsIgnoreCase("HELP")) {
        Serial.println("Commands: STATUS | HEAP | DIAG | RESCAN | ARM | DISARM | CHIME | PUSH | VOL <0-100> | WIFI <SSID> <PASS> | REBOOT");
    }
}

// ----------------------------------------------------------------------------
// Setup & Main Loop
// ----------------------------------------------------------------------------
void setup() {
    Serial.begin(115200);
    delay(150);
    telemetry.resetReason = getResetReasonText();

    Serial.println("\n=======================================================");
    Serial.printf("  M.A.Y.A. SENTINEL AI v%s — Reset: %s\n", MAYA_VERSION, telemetry.resetReason.c_str());
    Serial.println("=======================================================");

    initWatchdog();

    pinMode(PIN_PIR, INPUT_PULLDOWN);
    attachInterrupt(digitalPinToInterrupt(PIN_PIR), onPirRisingEdge, RISING);

    pinMode(PIN_STATUS_LED, OUTPUT);
    pinMode(PIN_BOOT_BTN, INPUT_PULLUP);

    prefs.begin("maya", false);
    wifiSsid        = prefs.getString("ssid", DEFAULT_WIFI_SSID);
    wifiPass        = prefs.getString("pass", DEFAULT_WIFI_PASS);
    if (wifiSsid.length() == 0) {
        wifiSsid = DEFAULT_WIFI_SSID;
        wifiPass = DEFAULT_WIFI_PASS;
    }
    cloudId         = prefs.getString("cloudId", DEFAULT_CLOUD_ID);
    configuredMode  = (MayaMode)prefs.getUChar("mode", (uint8_t)MODE_COMPANION);
    if (configuredMode > MODE_AUTO) configuredMode = MODE_COMPANION;
    effectiveMode   = (configuredMode == MODE_AUTO) ? MODE_COMPANION : configuredMode;

    coffeeTargetC   = prefs.getFloat("coffeeC", DEFAULT_COFFEE_READY_TEMP_C);
    highTempAlertC  = prefs.getFloat("hiTempC", DEFAULT_ROOM_HIGH_TEMP_C);
    lowTempAlertC   = prefs.getFloat("loTempC", DEFAULT_ROOM_LOW_TEMP_C);
    highHumidityPct = prefs.getFloat("hiHum", DEFAULT_HIGH_HUMIDITY_PCT);
    oledSleepSec    = prefs.getUInt("oledSlp", DEFAULT_OLED_SLEEP_SEC);
    autoArmSec      = prefs.getUInt("autoArm", DEFAULT_AUTO_ARM_SEC);
    ntfyEnabled     = prefs.getBool("ntfyEn", DEFAULT_NTFY_ENABLED);

    Wire.begin(PIN_OLED_SDA, PIN_OLED_SCL);
    Wire.setClock(MAYA_I2C_CLOCK_HZ);
    scanI2CBus();
    display.begin(telemetry.oledOk);

    audio.begin();
    audio.setVolume(prefs.getUChar("vol", 65));
    audio.setMuted(prefs.getBool("muted", false));
    audio.setGainMode(prefs.getUChar("gain", (uint8_t)GAIN_STUDIO_CLEAN));
    audio.playBootChime();

    pushQueue = xQueueCreate(4, sizeof(PushNotificationItem));
    if (pushQueue != nullptr) {
        xTaskCreatePinnedToCore(pushWorkerTask, "maya_push", 6144, nullptr, 1, &pushTaskHandle, 0);
    }

    dht.begin();
    scanAndInitDS18B20();
    lastProbeScanMs = millis();

    telemetry.lastMotionMs = millis();

    setupWiFi();
    setupWebServer();

    mqttClient.setBufferSize(MAYA_MQTT_BUF_SIZE);
    mqttClient.setKeepAlive(30);
    mqttClient.setSocketTimeout(4);
    mqttClient.setServer(MQTT_BROKER, MQTT_PORT);
    mqttClient.setCallback(onMqttMessage);

    Serial.printf("[READY] Maya Sentinel AI v%s online! Free Heap: %u B\n",
                  MAYA_VERSION, ESP.getFreeHeap());
}

void loop() {
    feedWatchdog();
    uint32_t now = millis();

    // 1. Handle BOOT Button Press (Short: Page flip, Long >600ms: Mode cycle, Alarm: Disarm)
    static bool lastBtn = HIGH;
    static uint32_t btnDownMs = 0;
    bool btn = digitalRead(PIN_BOOT_BTN);
    if (lastBtn == HIGH && btn == LOW) {
        btnDownMs = now;
    } else if (lastBtn == LOW && btn == HIGH) {
        uint32_t heldMs = now - btnDownMs;
        if (telemetry.intruderAlarm) {
            executeCommand("disarm", "");
        } else if (heldMs > 600) {
            uint8_t nextMode = ((uint8_t)configuredMode + 1) % 4;
            executeCommand("mode", String(nextMode));
        } else if (heldMs > 30) {
            display.setSleep(false);
            display.nextPage();
        }
    }
    lastBtn = btn;

    // 2. Process HC-SR501 PIR Motion Sensor (Atomic ISR Read + Debounced)
    bool pirPinHigh = (digitalRead(PIN_PIR) == HIGH);
    bool newMotionEvent = false;
    portENTER_CRITICAL(&pirMux);
    if (pirIrqTriggered) {
        pirIrqTriggered = false;
        newMotionEvent = true;
    }
    portEXIT_CRITICAL(&pirMux);

    if (newMotionEvent || pirPinHigh) {
        telemetry.lastMotionMs = now;
    }
    bool motionActive = (pirPinHigh || ((now - telemetry.lastMotionMs) < 3000UL && telemetry.motionCount > 0));
    telemetry.motionDetected = motionActive;
    digitalWrite(PIN_STATUS_LED, motionActive ? HIGH : LOW);

    if (newMotionEvent) {
        telemetry.motionCount++;
        if (display.isAsleep()) {
            display.setSleep(false);
        }

        if (effectiveMode == MODE_SENTINEL) {
            telemetry.intruderAlarm = true;
            display.forceRender();
            if (!hasPushedAlert || (now - lastPushAlertMs > 15000UL)) {
                hasPushedAlert = true;
                lastPushAlertMs = now;
                sendPushNotification(
                    "MAYA SECURITY ALERT: Motion in Room!",
                    "HC-SR501 detected movement in your room while away! Air Temp: " +
                    String(telemetry.airTempC, 1) + " C, Humidity: " + String(telemetry.humidityPct, 0) + "%.",
                    "urgent"
                );
            }
        } else if (effectiveMode == MODE_COMPANION) {
            if (!hasGreeted || (now - lastGreetingMs > 180000UL)) {
                hasGreeted = true;
                lastGreetingMs = now;
                audio.playGreetingChirp();
            }
        }
    }

    telemetry.secondsSinceMotion = (now - telemetry.lastMotionMs) / 1000UL;

    // 3. Auto-Smart Mode State Machine & OLED Power-Saving
    if (configuredMode == MODE_AUTO) {
        effectiveMode = (telemetry.secondsSinceMotion >= autoArmSec) ? MODE_SENTINEL : MODE_COMPANION;
    } else {
        effectiveMode = configuredMode;
    }

    if (effectiveMode == MODE_COMPANION && !telemetry.intruderAlarm) {
        if (telemetry.secondsSinceMotion >= oledSleepSec) {
            display.setSleep(true);
        }
    }

    // 4. Read DHT22 & DS18B20 Sensors every MAYA_SENSOR_INTERVAL_MS (2.0s)
    if (now - lastSensorReadMs >= MAYA_SENSOR_INTERVAL_MS) {
        lastSensorReadMs = now;

        float tAir = dht.readTemperature();
        float hAir = dht.readHumidity();
        if (MayaIntelligence::isPlausibleDhtReading(tAir, hAir, telemetry.dhtValid, telemetry.airTempC)) {
            telemetry.airTempC       = tAir;
            telemetry.humidityPct    = hAir;
            telemetry.dhtValid       = true;
            telemetry.dhtConsecFails = 0;
        } else {
            if (telemetry.dhtConsecFails < 255) telemetry.dhtConsecFails++;
            if (telemetry.dhtConsecFails >= 5) {
                telemetry.dhtValid = false;
            }
        }

        // Probe read on known pin (no brute-force scan every 2s!)
        float tProbe = 0.0f;
        String diag = "";
        if (probeVccPin >= 0 && probeGndPin >= 0) {
            pinMode(probeGndPin, OUTPUT); digitalWrite(probeGndPin, LOW);
            pinMode(probeVccPin, OUTPUT); digitalWrite(probeVccPin, HIGH);
        }

        if (readDS18B20Safe(telemetry.probePin, tProbe, diag)) {
            telemetry.probeTempC       = tProbe;
            telemetry.probeValid       = true;
            telemetry.probeConsecFails = 0;
            lastOneWireDiag            = diag;
        } else {
            if (telemetry.probeConsecFails < 255) telemetry.probeConsecFails++;
            if (telemetry.probeConsecFails >= 3) {
                telemetry.probeValid = false;
                lastOneWireDiag = diag;
                if (probeVccPin >= 0) { pinMode(probeVccPin, INPUT_PULLUP); probeVccPin = -1; }
                if (probeGndPin >= 0) { pinMode(probeGndPin, INPUT_PULLUP); probeGndPin = -1; }
            }

            // Background multi-pin recovery at most once every 30s when probe is offline
            if (!telemetry.probeValid && (now - lastProbeScanMs >= MAYA_PROBE_RESCAN_INTERVAL_MS)) {
                lastProbeScanMs = now;
                scanAndInitDS18B20();
            }
        }

        currentMood = aiEngine.evaluate(
            telemetry, effectiveMode, configuredMode, historyBuf,
            coffeeTargetC, highTempAlertC, lowTempAlertC, highHumidityPct, autoArmSec
        );

        if (telemetry.anomalyAlertActive && !telemetry.intruderAlarm) {
            if (!hasPushedAnomaly || (now - lastAnomalyPushMs >= MAYA_ANOMALY_PUSH_COOLDOWN_MS)) {
                hasPushedAnomaly = true;
                lastAnomalyPushMs = now;
                sendPushNotification(
                    "MAYA Anomaly: " + telemetry.anomalyLabel,
                    telemetry.aiInsight,
                    "high"
                );
            }
        }

        if (telemetry.coffeeAlertActive) {
            telemetry.coffeeAlertActive = false;
            audio.playCoffeeReadyMelody();
            sendPushNotification(
                "MAYA Drink Coach: Perfect Temp!",
                "Your cup reached the ideal temperature (" + String(telemetry.probeTempC, 1) + " C)!",
                "default"
            );
        }

        // Seed history immediately once valid sensor data exists, then every 30s
        if ((!historySeeded && (telemetry.dhtValid || telemetry.probeValid)) ||
            (now - lastHistoryMs >= MAYA_HISTORY_INTERVAL_MS)) {
            historySeeded = true;
            lastHistoryMs = now;
            historyBuf.push(
                now / 1000UL,
                telemetry.airTempC,
                telemetry.humidityPct,
                telemetry.probeValid ? telemetry.probeTempC : telemetry.airTempC,
                telemetry.dhtValid,
                telemetry.probeValid,
                telemetry.motionDetected,
                telemetry.intruderAlarm
            );
        }
    }

    // 5. Intruder Siren Pulse when Alarm is Active (Non-blocking enqueue)
    if (telemetry.intruderAlarm && (now - lastSirenMs >= 1200UL)) {
        lastSirenMs = now;
        audio.playIntruderSirenBurst();
    }

    // 6. Render 0.96" Dual-Color OLED UI (15 FPS capped inside MayaDisplay)
    bool wifiOk  = (WiFi.status() == WL_CONNECTED);
    bool cloudOk = mqttClient.connected();
    telemetry.wifiOk      = wifiOk;
    telemetry.wifiRssi    = wifiOk ? WiFi.RSSI() : 0;
    telemetry.cloudOk     = cloudOk;
    telemetry.freeHeap    = ESP.getFreeHeap();
    telemetry.minFreeHeap = ESP.getMinFreeHeap();
    display.render(telemetry, effectiveMode, currentMood, wifiOk, cloudOk);

    // 7. Handle Web Server, Cloud MQTT Sync, and Serial CLI
    webServer.handleClient();
    maintainWiFiAndCloud();
    if (cloudOk && (now - lastMqttPubMs >= 2500UL)) {
        lastMqttPubMs = now;
        String topic = "maya/" + cloudId + "/telemetry";
        String payload = buildTelemetryJson();
        mqttClient.publish(topic.c_str(), payload.c_str());
    }
    handleSerialCommands();
}
