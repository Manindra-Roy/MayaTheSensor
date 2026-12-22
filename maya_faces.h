#pragma once
#include <Arduino.h>
#include <WiFi.h>
#include <U8g2lib.h>
#include "config.h"
#include "maya_intelligence.h"

// ============================================================================
//  M.A.Y.A. Dual-Color 0.96" OLED UI & Expressive Eye Engine v3.0.0
//  Hardware Split:
//   - Rows 0..15  (Top 16px)    = YELLOW (Status Bar: Mode, PIR Radar, WiFi/CLD)
//   - Rows 16..63 (Bottom 48px) = BLUE   (4-Page Carousel: Eyes, Gauges, Probe, Sys)
// ============================================================================

class MayaDisplay {
private:
    U8G2_SSD1306_128X64_NONAME_F_HW_I2C u8g2;
    bool     oledAvailable   = false;
    bool     displayAsleep   = false;
    uint32_t lastFrameMs     = 0;
    uint32_t lastBlinkMs     = 0;
    uint32_t nextBlinkGapMs  = 3400;
    bool     isBlinking      = false;
    uint8_t  blinkSeq        = 0;

    float    curPx           = 0.0f;
    float    curPy           = 0.0f;
    int8_t   targetPx        = 0;
    int8_t   targetPy        = 0;
    uint32_t lastSaccadeMs   = 0;

    uint8_t  pageIndex       = 0;   // 0=Eyes+Stats, 1=Climate Gauges, 2=Probe, 3=System/Net
    bool     lockPage        = false;
    uint32_t lastPageFlipMs  = 0;
    bool     dirty           = true;

public:
    MayaDisplay() : u8g2(U8G2_R0, /* reset=*/ U8X8_PIN_NONE, /* clock=*/ PIN_OLED_SCL, /* data=*/ PIN_OLED_SDA) {}

    void begin(bool detected = true) {
        oledAvailable = detected;
        if (!oledAvailable) return;
        u8g2.begin();
        u8g2.setBusClock(MAYA_I2C_CLOCK_HZ);
        u8g2.setContrast(255);
        drawSplash();
        lastPageFlipMs = millis();
        lastBlinkMs = millis();
        lastSaccadeMs = millis();
    }

    void setAvailable(bool detected) {
        if (detected && !oledAvailable) {
            begin(true);
        } else {
            oledAvailable = detected;
        }
    }

    bool isAvailable() const { return oledAvailable; }

    void forceRender() { dirty = true; }

    void setSleep(bool sleep) {
        if (!oledAvailable) {
            displayAsleep = sleep;
            return;
        }
        if (sleep != displayAsleep) {
            displayAsleep = sleep;
            u8g2.setPowerSave(sleep ? 1 : 0);
            if (!sleep) dirty = true;
        }
    }

    bool isAsleep() const { return displayAsleep; }
    uint8_t getPage() const { return pageIndex; }
    bool isLocked() const { return lockPage; }

    void nextPage() {
        pageIndex = (pageIndex + 1) % 4;
        lastPageFlipMs = millis();
        dirty = true;
    }

    void setPage(uint8_t p, bool lock = false) {
        pageIndex = p % 4;
        lockPage = lock;
        lastPageFlipMs = millis();
        dirty = true;
    }

    void drawSplash() {
        if (!oledAvailable) return;
        u8g2.clearBuffer();
        u8g2.setFont(u8g2_font_6x12_tf);
        u8g2.drawStr(4, 11, "MAYA SENTINEL AI 4.0");
        u8g2.drawHLine(0, 15, 128);

        drawEyes(MOOD_HAPPY, false, 0, 0);
        u8g2.setFont(u8g2_font_5x8_tf);
        u8g2.drawStr(14, 62, "INITIALIZING CORE...");
        u8g2.sendBuffer();
    }

    // Top 16px Yellow Bar: [MODE] [PIR] [WIFI/CLD] [4 PAGE DOTS]
    void drawTopYellowBar(MayaMode mode, bool wifiOk, bool cloudOk, bool motion, bool alarm) {
        if (alarm) {
            if ((millis() / 240) % 2 == 0) {
                u8g2.drawBox(0, 0, 128, 15);
                u8g2.setDrawColor(0);
                u8g2.setFont(u8g2_font_6x12_tf);
                u8g2.drawStr(8, 12, "!! INTRUDER ALERT !!");
                u8g2.setDrawColor(1);
            } else {
                u8g2.setFont(u8g2_font_6x12_tf);
                u8g2.drawStr(8, 12, "!! INTRUDER ALERT !!");
            }
            return;
        }

        u8g2.setFont(u8g2_font_6x10_tf);
        const char* modeLabel = "COMPANION";
        if (mode == MODE_SENTINEL)  modeLabel = "SENTINEL";
        if (mode == MODE_LAB_PROBE) modeLabel = "LAB PROBE";
        if (mode == MODE_AUTO)      modeLabel = "AUTO-AI";
        u8g2.drawStr(1, 11, modeLabel);

        // Animated PIR Radar Icon at x=66, y=7
        if (motion) {
            u8g2.drawDisc(65, 7, 3);
            if ((millis() / 300) % 2 == 0) u8g2.drawCircle(65, 7, 6);
            else u8g2.drawCircle(65, 7, 5);
        } else {
            u8g2.drawCircle(65, 7, 2);
        }

        // WiFi & Cloud indicator text
        u8g2.setFont(u8g2_font_5x8_tf);
        u8g2.drawStr(76, 10, wifiOk ? "WIFI" : "AP");
        u8g2.drawStr(100, 10, cloudOk ? "CLD" : "---");

        // 4 Page indicator dots on far right (x=122)
        for (uint8_t i = 0; i < 4; i++) {
            uint8_t yPos = 1 + i * 3;
            if (i == pageIndex) u8g2.drawBox(122, yPos, 5, 2);
            else u8g2.drawPixel(124, yPos);
        }

        u8g2.drawHLine(0, 15, 128);
    }

    // Expressive Robot Eyes in Blue Zone (y: 19..45)
    void drawEyes(MayaMood mood, bool blink, int8_t px, int8_t py) {
        int leftX  = 20;
        int rightX = 78;
        const int eyeY   = 19;
        const int eyeW   = 30;
        const int eyeH   = 25;

        if (mood == MOOD_COLD) {
            int8_t shiver = ((millis() / 90) % 2 == 0) ? -1 : 1;
            leftX += shiver;
            rightX += shiver;
        }

        if (blink) {
            u8g2.drawRBox(leftX, eyeY + eyeH / 2 - 2, eyeW, 4, 1);
            u8g2.drawRBox(rightX, eyeY + eyeH / 2 - 2, eyeW, 4, 1);
            return;
        }

        if (mood == MOOD_LOVE) {
            // Joyful upward curved happy arcs (^ ^)
            u8g2.drawRBox(leftX, eyeY + 3, eyeW, 18, 8);
            u8g2.drawRBox(rightX, eyeY + 3, eyeW, 18, 8);
            u8g2.setDrawColor(0);
            u8g2.drawRBox(leftX + 3, eyeY + 10, eyeW - 6, 15, 6);
            u8g2.drawRBox(rightX + 3, eyeY + 10, eyeW - 6, 15, 6);
            u8g2.setDrawColor(1);
            return;
        }

        u8g2.drawRBox(leftX, eyeY, eyeW, eyeH, 7);
        u8g2.drawRBox(rightX, eyeY, eyeW, eyeH, 7);

        u8g2.setDrawColor(0);
        switch (mood) {
            case MOOD_HAPPY: {
                int cxL = leftX + eyeW / 2 + px;
                int cxR = rightX + eyeW / 2 + px;
                int cy  = eyeY + eyeH / 2 + py;
                u8g2.drawDisc(cxL, cy, 5);
                u8g2.drawDisc(cxR, cy, 5);
                u8g2.setDrawColor(1);
                u8g2.drawBox(cxL - 3, cy - 3, 2, 2);
                u8g2.drawBox(cxR - 3, cy - 3, 2, 2);
                break;
            }
            case MOOD_SLEEPY: {
                u8g2.drawBox(leftX, eyeY, eyeW, eyeH / 2 + 2);
                u8g2.drawBox(rightX, eyeY, eyeW, eyeH / 2 + 2);
                u8g2.setDrawColor(1);
                u8g2.setFont(u8g2_font_5x8_tf);
                if ((millis() / 600) % 2 == 0) u8g2.drawStr(113, 27, "z");
                else u8g2.drawStr(115, 24, "Z");
                break;
            }
            case MOOD_HOT: {
                u8g2.drawBox(leftX, eyeY, eyeW, 8);
                u8g2.drawBox(rightX, eyeY, eyeW, 8);
                u8g2.drawDisc(leftX + eyeW / 2 + px, eyeY + 16, 4);
                u8g2.drawDisc(rightX + eyeW / 2 + px, eyeY + 16, 4);
                u8g2.setDrawColor(1);
                // Sweat drop on right temple
                u8g2.drawTriangle(114, 21, 112, 27, 116, 27);
                break;
            }
            case MOOD_ALERT: {
                u8g2.drawTriangle(leftX, eyeY, leftX + eyeW, eyeY, leftX + eyeW, eyeY + 11);
                u8g2.drawTriangle(rightX, eyeY, rightX + eyeW, eyeY, rightX, eyeY + 11);
                u8g2.drawDisc(leftX + eyeW / 2, eyeY + 16, 4);
                u8g2.drawDisc(rightX + eyeW / 2, eyeY + 16, 4);
                break;
            }
            case MOOD_CURIOUS:
            case MOOD_COLD:
            default: {
                u8g2.drawDisc(leftX + eyeW / 2 + px, eyeY + eyeH / 2 + py, 6);
                u8g2.drawDisc(rightX + eyeW / 2 + px, eyeY + eyeH / 2 + py, 4);
                u8g2.setDrawColor(1);
                u8g2.drawPixel(leftX + eyeW / 2 + px - 2, eyeY + eyeH / 2 + py - 2);
                u8g2.drawPixel(rightX + eyeW / 2 + px - 1, eyeY + eyeH / 2 + py - 1);
                break;
            }
        }
        u8g2.setDrawColor(1);
    }

    void render(const MayaTelemetry &t, MayaMode mode, MayaMood mood, bool wifiOk, bool cloudOk) {
        if (!oledAvailable) return;
        if (displayAsleep && !t.intruderAlarm) return;

        uint32_t now = millis();
        if (!dirty && (now - lastFrameMs < MAYA_OLED_FRAME_MS)) return;
        lastFrameMs = now;
        dirty = false;

        // Randomized natural blink + occasional double-blink
        if (!isBlinking && (now - lastBlinkMs > nextBlinkGapMs)) {
            isBlinking = true;
            lastBlinkMs = now;
        } else if (isBlinking && (now - lastBlinkMs > 110)) {
            isBlinking = false;
            lastBlinkMs = now;
            if (blinkSeq == 0 && random(0, 5) == 0) {
                blinkSeq = 1;
                nextBlinkGapMs = 170;
            } else {
                blinkSeq = 0;
                nextBlinkGapMs = (uint32_t)random(2400, 5200);
            }
        }

        // Smooth saccade interpolation
        if (now - lastSaccadeMs > 1500) {
            lastSaccadeMs = now;
            targetPx = (int8_t)random(-4, 5);
            targetPy = (int8_t)random(-2, 3);
        }
        curPx += ((float)targetPx - curPx) * 0.35f;
        curPy += ((float)targetPy - curPy) * 0.35f;

        if (!lockPage && !t.intruderAlarm) {
            uint32_t dur = (pageIndex == 0) ? 5500UL : 3600UL;
            if (now - lastPageFlipMs > dur) {
                lastPageFlipMs = now;
                pageIndex = (pageIndex + 1) % 4;
            }
        }

        u8g2.clearBuffer();
        drawTopYellowBar(mode, wifiOk, cloudOk, t.motionDetected, t.intruderAlarm);

        if (pageIndex == 0 || t.intruderAlarm) {
            // PAGE 0: Expressive Maya Robot Eyes + Live Bottom Telemetry Bar
            drawEyes(mood, isBlinking, (int8_t)lroundf(curPx), (int8_t)lroundf(curPy));
            u8g2.drawHLine(0, 50, 128);
            u8g2.setFont(u8g2_font_6x10_tf);
            char bottomBuf[32];
            if (t.probeValid) {
                snprintf(bottomBuf, sizeof(bottomBuf), "%.1fC %.0f%% | P:%.1fC",
                         t.airTempC, t.humidityPct, t.probeTempC);
            } else {
                snprintf(bottomBuf, sizeof(bottomBuf), "Air:%.1fC  RH:%.0f%%  AI:%u%%",
                         t.airTempC, t.humidityPct, t.comfortScore);
            }
            u8g2.drawStr(2, 62, bottomBuf);
        } else if (pageIndex == 1) {
            // PAGE 1: Large Bold Room Environment Gauges + Trend/Mold + Comfort Bar
            u8g2.setFont(u8g2_font_9x15B_tf);
            char trendCh = '=';
            if (t.thermalTrend == "RISING") trendCh = '^';
            else if (t.thermalTrend == "FALLING") trendCh = 'v';
            char bigLine[26];
            snprintf(bigLine, sizeof(bigLine), "%.1fC%c %.0f%%", t.airTempC, trendCh, t.humidityPct);
            u8g2.drawStr(4, 32, bigLine);

            u8g2.setFont(u8g2_font_6x10_tf);
            char sub1[32], sub2[32];
            if (t.anomalyScore >= 70) {
                snprintf(sub1, sizeof(sub1), "ANOM:%u%% Mld:%u%%", t.anomalyScore, t.moldRiskScore);
            } else {
                snprintf(sub1, sizeof(sub1), "30m:%.1fC Mld:%u%%", t.predTemp30m, t.moldRiskScore);
            }
            snprintf(sub2, sizeof(sub2), "AI:%u%%", t.comfortScore);
            u8g2.drawStr(2, 46, sub1);
            u8g2.drawStr(2, 61, sub2);

            // Comfort horizontal progress bar on bottom right
            u8g2.drawFrame(46, 53, 78, 8);
            uint8_t fillW = (uint8_t)((t.comfortScore * 74UL) / 100UL);
            if (fillW > 0) u8g2.drawBox(48, 55, fillW, 4);
        } else if (pageIndex == 2) {
            // PAGE 2: Probe, Newton Cooling ETA & Radar Card
            u8g2.setFont(u8g2_font_6x10_tf);
            char l1[32], l2[32], l3[32], l4[32];
            if (t.probeValid) {
                snprintf(l1, sizeof(l1), "Probe: %.1fC (GPIO%d)", t.probeTempC, t.probePin);
                snprintf(l2, sizeof(l2), "Delta:%+.1fC  Rate:%+.1f", t.tempDeltaC, t.probeRateCPerMin);
            } else {
                snprintf(l1, sizeof(l1), "Probe: Offline (G%d)", t.probePin);
                snprintf(l2, sizeof(l2), "Check 4.7k to 3.3V");
            }
            if (t.probeValid && t.probeEtaSec == 0) {
                snprintf(l3, sizeof(l3), "DRINK READY! %lu hits", (unsigned long)t.motionCount);
            } else if (t.probeValid && t.probeEtaSec > 0) {
                snprintf(l3, sizeof(l3), "ETA: %ldm%02lds", (long)(t.probeEtaSec / 60), (long)(t.probeEtaSec % 60));
            } else {
                snprintf(l3, sizeof(l3), "PIR G%d: %lu events", t.pirPin, (unsigned long)t.motionCount);
            }
            snprintf(l4, sizeof(l4), "Occ:%u%% | %s", t.occupancyPct, t.presenceState.c_str());

            u8g2.drawStr(2, 27, l1);
            u8g2.drawStr(2, 39, l2);
            u8g2.drawStr(2, 51, l3);
            u8g2.drawStr(2, 63, l4);
        } else {
            // PAGE 3: Network & System Health Card
            u8g2.setFont(u8g2_font_6x10_tf);
            char l1[32], l2[32], l3[32], l4[32];
            String ipStr = wifiOk ? WiFi.localIP().toString() : WiFi.softAPIP().toString();
            snprintf(l1, sizeof(l1), "IP: %s", ipStr.c_str());
            if (wifiOk) {
                snprintf(l2, sizeof(l2), "RSSI: %ld dBm | CLD:%s", (long)t.wifiRssi, cloudOk ? "OK" : "..");
            } else {
                snprintf(l2, sizeof(l2), "AP Mode | CLD: OFF");
            }
            uint32_t upMin = millis() / 60000UL;
            snprintf(l3, sizeof(l3), "Up:%lum Heap:%luKB", (unsigned long)upMin, (unsigned long)(t.freeHeap / 1024UL));
            snprintf(l4, sizeof(l4), "v%s | %s", MAYA_VERSION, t.resetReason.c_str());

            u8g2.drawStr(2, 27, l1);
            u8g2.drawStr(2, 39, l2);
            u8g2.drawStr(2, 51, l3);
            u8g2.drawStr(2, 63, l4);
        }

        u8g2.sendBuffer();
    }
};
