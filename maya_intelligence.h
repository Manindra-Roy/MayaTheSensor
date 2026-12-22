#pragma once
#include <Arduino.h>
#include <math.h>
#include "config.h"

// ============================================================================
//  M.A.Y.A. On-Device Edge AI, History & Environmental Physics v4.0.0
// ============================================================================

struct MayaHistorySample {
    uint32_t tsSec;
    int16_t  airTempX10;
    uint16_t humX10;
    int16_t  probeTempX10;
    uint8_t  flags; // bit 0: dhtValid, bit 1: probeValid, bit 2: motion, bit 3: alarm
};

class MayaHistoryBuffer {
private:
    MayaHistorySample samples[MAYA_HISTORY_CAP];
    uint16_t head  = 0;
    uint16_t total = 0;

public:
    void clear() {
        head = 0;
        total = 0;
    }

    void push(uint32_t tsSec, float airC, float humPct, float probeC,
              bool dhtOk, bool probeOk, bool motion, bool alarm) {
        MayaHistorySample &s = samples[head];
        s.tsSec        = tsSec;
        s.airTempX10   = isnan(airC) ? 0 : (int16_t)lroundf(constrain(airC, -50.0f, 125.0f) * 10.0f);
        s.humX10       = isnan(humPct) ? 0 : (uint16_t)lroundf(constrain(humPct, 0.0f, 100.0f) * 10.0f);
        s.probeTempX10 = isnan(probeC) ? 0 : (int16_t)lroundf(constrain(probeC, -55.0f, 125.0f) * 10.0f);
        s.flags        = (dhtOk ? 0x01 : 0)
                       | (probeOk ? 0x02 : 0)
                       | (motion ? 0x04 : 0)
                       | (alarm ? 0x08 : 0);

        head = (head + 1) % MAYA_HISTORY_CAP;
        if (total < MAYA_HISTORY_CAP) total++;
    }

    uint16_t count() const { return total; }

    // Chronological order: idx 0 = oldest, idx count()-1 = newest
    const MayaHistorySample& get(uint16_t idx) const {
        if (total < MAYA_HISTORY_CAP) {
            return samples[idx % total];
        }
        uint16_t pos = (head + idx) % MAYA_HISTORY_CAP;
        return samples[pos];
    }
};

struct MayaTelemetry {
    // Raw sensor readings
    float airTempC        = 25.0f;
    float humidityPct     = 50.0f;
    float probeTempC      = 25.0f;
    bool  dhtValid        = false;
    bool  probeValid      = false;
    bool  motionDetected  = false;

    // Hardware diagnostic pins, addresses & health
    int     dhtPin          = PIN_DHT22;
    int     probePin        = PIN_DS18B20;
    int     pirPin          = PIN_PIR;
    uint8_t oledAddr        = 0x3C;
    bool    oledOk          = false;
    uint8_t oledPage        = 0;
    bool    oledLocked      = false;
    bool    oledAsleep      = false;
    uint8_t dhtConsecFails  = 0;
    uint8_t probeConsecFails= 0;

    // Connectivity & MCU Health
    int32_t  wifiRssi       = 0;
    bool     wifiOk         = false;
    bool     cloudOk        = false;
    uint32_t freeHeap       = 0;
    uint32_t minFreeHeap    = 0;
    String   resetReason    = "UNKNOWN";

    // Derived AI / Physics metrics
    float heatIndexC      = 25.0f;
    float dewPointC       = 13.9f;
    float tempDeltaC      = 0.0f;   // Probe - Air Temp
    float probeRateCPerMin= 0.0f;   // Rate of temperature change on probe
    uint8_t comfortScore  = 90;     // 0 - 100%

    // v4.0 Edge Intelligence Predictions
    int32_t  probeEtaSec        = -1;         // -1 = N/A, 0 = ready, >0 = countdown sec
    float    airSlopeCPerHr     = 0.0f;       // Linear regression slope (C/hr)
    float    predTemp30m        = 25.0f;      // Projected room temp in 30 min
    uint8_t  moldRiskScore      = 0;          // 0 - 100%
    uint8_t  anomalyScore       = 0;          // 0 - 100%
    String   anomalyLabel       = "NOMINAL";  // Pure ASCII
    uint8_t  occupancyPct       = 0;          // 0 - 100% over 10m window
    String   presenceState      = "VACANT";   // ACTIVE_DESK | SETTLED | LEAVING | VACANT
    int32_t  autoArmEtaSec      = -1;         // Countdown to Sentinel in MODE_AUTO
    String   thermalTrend       = "STABLE";   // RISING | FALLING | STABLE
    bool     anomalyAlertActive = false;

    // Activity & Security state
    uint32_t motionCount       = 0;
    uint32_t lastMotionMs      = 0;
    uint32_t secondsSinceMotion= 0;
    bool     intruderAlarm     = false;
    bool     coffeeAlertActive = false;
    bool     coffeeCoolingTrack= false;

    // Human-readable AI insight (Pure ASCII for clean JSON & OLED rendering)
    String   aiInsight         = "All systems nominal. Room is comfortable.";
    String   drinkStatus       = "Probe Standby";
};

class MayaIntelligence {
private:
    float    prevProbeTempC    = NAN;
    uint32_t prevProbeTimeMs   = 0;
    float    newtonKPerMin     = 0.0f;

    // Streaming EWMA Z-score anomaly detector
    bool     statsInit         = false;
    uint16_t statsSamples      = 0;
    float    meanTemp          = 25.0f;
    float    varTemp           = 0.25f;
    float    meanHum           = 50.0f;
    float    varHum            = 4.0f;

    // Sliding 10-minute PIR occupancy buckets (20 x 30s)
    uint32_t occBuckets        = 0;
    uint32_t lastBucketShiftMs = 0;

    void updateNewtonCooling(MayaTelemetry &t, float coffeeTargetC, float dtMin) {
        if (!t.probeValid) {
            t.probeEtaSec = -1;
            newtonKPerMin = 0.0f;
            return;
        }
        if (dtMin > 0.01f && !isnan(prevProbeTempC) &&
            t.probeTempC > t.airTempC + 3.0f &&
            prevProbeTempC > t.airTempC + 3.0f &&
            t.probeTempC < prevProbeTempC - 0.03f) {
            float ratio = (t.probeTempC - t.airTempC) / (prevProbeTempC - t.airTempC);
            if (ratio > 0.1f && ratio < 1.0f) {
                float kInst = constrain(-logf(ratio) / dtMin, 0.005f, 0.8f);
                newtonKPerMin = (newtonKPerMin <= 0.001f) ? kInst : (0.75f * newtonKPerMin + 0.25f * kInst);
            }
        }

        if (t.coffeeCoolingTrack && t.probeTempC <= coffeeTargetC && t.probeTempC >= coffeeTargetC - 4.0f) {
            t.probeEtaSec = 0;
        } else if (t.probeTempC > coffeeTargetC && coffeeTargetC > t.airTempC + 1.0f && newtonKPerMin > 0.004f) {
            float etaMin = logf((t.probeTempC - t.airTempC) / (coffeeTargetC - t.airTempC)) / newtonKPerMin;
            int32_t etaSec = (int32_t)lroundf(etaMin * 60.0f);
            t.probeEtaSec = constrain(etaSec, 1, 7200);
        } else {
            t.probeEtaSec = -1;
        }
    }

    void updateAnomalyStats(MayaTelemetry &t) {
        if (!t.dhtValid) {
            t.anomalyScore = 0;
            t.anomalyLabel = "NOMINAL";
            t.anomalyAlertActive = false;
            return;
        }

        if (!statsInit) {
            statsInit = true;
            meanTemp = t.airTempC;
            meanHum = t.humidityPct;
            statsSamples = 1;
            t.anomalyScore = 0;
            t.anomalyLabel = "NOMINAL";
            t.anomalyAlertActive = false;
            return;
        }

        float stdTemp = fmaxf(sqrtf(varTemp), 0.45f);
        float stdHum  = fmaxf(sqrtf(varHum), 2.0f);
        float zTemp   = (t.airTempC - meanTemp) / stdTemp;
        float zHum    = (t.humidityPct - meanHum) / stdHum;
        float dewMargin = t.airTempC - t.dewPointC;

        uint8_t score = 0;
        String label = "NOMINAL";

        if (statsSamples >= 10) {
            float absZT = fabsf(zTemp);
            float absZH = fabsf(zHum);
            float maxZ = fmaxf(absZT, absZH);
            int32_t rawScore = (int32_t)lroundf((maxZ - 1.5f) * 28.0f);
            score = (uint8_t)constrain(rawScore, 0, 100);

            if (dewMargin <= 2.5f && score < 70) {
                score = 72;
                label = "CONDENSATION_RISK";
            } else if (score >= 45) {
                if (absZT >= absZH) {
                    label = (zTemp >= 0.0f) ? "RAPID_HEAT_SPIKE" : "RAPID_COOL_DROP";
                } else {
                    label = (zHum >= 0.0f) ? "HUMIDITY_SURGE" : "RAPID_DRY_DROP";
                }
            }
        }

        // EWMA baseline update (dampened when a spike is active so baseline doesn't drift immediately)
        float alpha = (score >= 60) ? 0.015f : 0.05f;
        float dt = t.airTempC - meanTemp;
        float dh = t.humidityPct - meanHum;
        meanTemp += alpha * dt;
        varTemp   = (1.0f - alpha) * varTemp + alpha * (dt * dt);
        meanHum  += alpha * dh;
        varHum    = (1.0f - alpha) * varHum + alpha * (dh * dh);
        if (statsSamples < 65000) statsSamples++;

        t.anomalyScore = score;
        t.anomalyLabel = label;
        t.anomalyAlertActive = (score >= MAYA_ANOMALY_ALERT_THRESHOLD);
    }

    void updateClimateForecast(MayaTelemetry &t, const MayaHistoryBuffer &hist) {
        uint16_t cnt = hist.count();
        if (cnt < 4 || !t.dhtValid) {
            t.airSlopeCPerHr = 0.0f;
            t.predTemp30m = t.airTempC;
            t.thermalTrend = "STABLE";
            return;
        }

        double sumX = 0.0, sumY = 0.0, sumXX = 0.0, sumXY = 0.0;
        uint16_t validN = 0;
        uint32_t baseTs = hist.get(0).tsSec;
        uint32_t lastTs = baseTs;

        for (uint16_t i = 0; i < cnt; i++) {
            const MayaHistorySample &s = hist.get(i);
            if ((s.flags & 0x01) == 0) continue;
            if (s.tsSec < baseTs) continue;
            double xHr = (double)(s.tsSec - baseTs) / 3600.0;
            double yC  = (double)s.airTempX10 / 10.0;
            sumX += xHr;
            sumY += yC;
            sumXX += xHr * xHr;
            sumXY += xHr * yC;
            lastTs = s.tsSec;
            validN++;
        }

        if (validN < 4 || (lastTs - baseTs) < 60UL) {
            t.airSlopeCPerHr = 0.0f;
            t.predTemp30m = t.airTempC;
            t.thermalTrend = "STABLE";
            return;
        }

        double denom = (double)validN * sumXX - (sumX * sumX);
        if (fabs(denom) < 1e-6) {
            t.airSlopeCPerHr = 0.0f;
            t.predTemp30m = t.airTempC;
            t.thermalTrend = "STABLE";
            return;
        }

        float slope = (float)(((double)validN * sumXY - sumX * sumY) / denom);
        slope = constrain(slope, -12.0f, 12.0f);
        t.airSlopeCPerHr = slope;
        t.predTemp30m    = constrain(t.airTempC + slope * 0.5f, -20.0f, 70.0f);
        if (slope >= 0.45f) t.thermalTrend = "RISING";
        else if (slope <= -0.45f) t.thermalTrend = "FALLING";
        else t.thermalTrend = "STABLE";
    }

    void updateOccupancy(MayaTelemetry &t, uint32_t nowMs, MayaMode configuredMode, uint32_t autoArmSec) {
        if (lastBucketShiftMs == 0) {
            lastBucketShiftMs = nowMs;
        }
        while (nowMs - lastBucketShiftMs >= 30000UL) {
            lastBucketShiftMs += 30000UL;
            occBuckets = (occBuckets << 1) & 0xFFFFFUL;
        }
        if (t.motionDetected || t.secondsSinceMotion < 30) {
            occBuckets |= 0x01UL;
        }

        uint8_t activeBuckets = (uint8_t)__builtin_popcount(occBuckets & 0xFFFFFUL);
        t.occupancyPct = (uint8_t)constrain((int)activeBuckets * 5, 0, 100);

        if (t.motionDetected || t.secondsSinceMotion < 20) {
            t.presenceState = "ACTIVE_DESK";
        } else if (t.secondsSinceMotion < 180) {
            t.presenceState = "SETTLED";
        } else if (t.secondsSinceMotion < 600) {
            t.presenceState = "LEAVING";
        } else {
            t.presenceState = "VACANT";
        }

        if (configuredMode == MODE_AUTO && t.secondsSinceMotion < autoArmSec) {
            t.autoArmEtaSec = (int32_t)(autoArmSec - t.secondsSinceMotion);
        } else {
            t.autoArmEtaSec = -1;
        }
    }

public:
    // Sanity & single-sample glitch rejection for DHT22
    static bool isPlausibleDhtReading(float tempC, float humPct, bool hasPrev, float prevTempC) {
        if (isnan(tempC) || isnan(humPct)) return false;
        if (tempC < -40.0f || tempC > 80.0f) return false;
        if (humPct < 0.0f || humPct > 100.0f) return false;
        if (hasPrev && fabsf(tempC - prevTempC) > 15.0f) return false;
        return true;
    }

    static float computeDewPoint(float tempC, float humidity) {
        if (isnan(tempC) || isnan(humidity) || humidity <= 0.0f) return tempC;
        const float a = 17.27f;
        const float b = 237.7f;
        float alpha = ((a * tempC) / (b + tempC)) + logf(constrain(humidity, 1.0f, 100.0f) / 100.0f);
        float denom = a - alpha;
        if (fabsf(denom) < 0.001f) return tempC;
        return (b * alpha) / denom;
    }

    static float computeHeatIndex(float tempC, float humidity) {
        if (isnan(tempC) || isnan(humidity)) return tempC;
        float tempF = tempC * 1.8f + 32.0f;
        float hiF = 0.5f * (tempF + 61.0f + ((tempF - 68.0f) * 1.2f) + (humidity * 0.094f));
        if (hiF >= 80.0f) {
            hiF = -42.379f + 2.04901523f * tempF + 10.14333127f * humidity
                - 0.22475541f * tempF * humidity - 0.00683783f * tempF * tempF
                - 0.05481717f * humidity * humidity + 0.00122874f * tempF * tempF * humidity
                + 0.00085282f * tempF * humidity * humidity
                - 0.00000199f * tempF * tempF * humidity * humidity;
        }
        return (hiF - 32.0f) / 1.8f;
    }

    static uint8_t computeComfortScore(float tempC, float humidity) {
        if (isnan(tempC) || isnan(humidity)) return 50;
        float score = 100.0f;
        if (tempC < 21.0f) score -= (21.0f - tempC) * 5.5f;
        else if (tempC > 26.0f) score -= (tempC - 26.0f) * 6.5f;

        if (humidity < 35.0f) score -= (35.0f - humidity) * 1.2f;
        else if (humidity > 60.0f) score -= (humidity - 60.0f) * 1.5f;

        if (score < 0.0f) score = 0.0f;
        if (score > 100.0f) score = 100.0f;
        return (uint8_t)roundf(score);
    }

    static uint8_t computeMoldRisk(float tempC, float humPct, float dewPointC) {
        if (isnan(tempC) || isnan(humPct)) return 0;
        float risk = 0.0f;
        if (humPct > 60.0f) risk += (humPct - 60.0f) * 1.9f;
        float margin = tempC - dewPointC;
        if (margin < 5.0f) risk += (5.0f - margin) * 8.0f;
        if (tempC >= 18.0f && tempC <= 32.0f && humPct >= 65.0f) risk += 10.0f;
        return (uint8_t)constrain((int)lroundf(risk), 0, 100);
    }

    MayaMood evaluate(MayaTelemetry &t, MayaMode activeMode, MayaMode configuredMode,
                      const MayaHistoryBuffer &hist,
                      float coffeeTargetC, float highTempAlertC,
                      float lowTempAlertC, float highHumidityPct, uint32_t autoArmSec) {
        uint32_t now = millis();

        if (t.dhtValid) {
            t.heatIndexC    = computeHeatIndex(t.airTempC, t.humidityPct);
            t.dewPointC     = computeDewPoint(t.airTempC, t.humidityPct);
            t.comfortScore  = computeComfortScore(t.airTempC, t.humidityPct);
            t.moldRiskScore = computeMoldRisk(t.airTempC, t.humidityPct, t.dewPointC);
        }

        if (t.probeValid && t.dhtValid) {
            t.tempDeltaC = t.probeTempC - t.airTempC;
        } else {
            t.tempDeltaC = 0.0f;
        }

        float dtMin = 0.0f;
        if (t.probeValid) {
            if (!isnan(prevProbeTempC) && (now - prevProbeTimeMs >= 10000UL)) {
                dtMin = (float)(now - prevProbeTimeMs) / 60000.0f;
                if (dtMin > 0.01f) {
                    t.probeRateCPerMin = (t.probeTempC - prevProbeTempC) / dtMin;
                    updateNewtonCooling(t, coffeeTargetC, dtMin);
                }
                prevProbeTempC = t.probeTempC;
                prevProbeTimeMs = now;
            } else if (isnan(prevProbeTempC)) {
                prevProbeTempC = t.probeTempC;
                prevProbeTimeMs = now;
                t.probeEtaSec = -1;
            } else {
                updateNewtonCooling(t, coffeeTargetC, 0.0f);
            }
        } else {
            t.probeRateCPerMin = 0.0f;
            t.probeEtaSec = -1;
            newtonKPerMin = 0.0f;
            prevProbeTempC = NAN;
        }

        updateAnomalyStats(t);
        updateClimateForecast(t, hist);
        updateOccupancy(t, now, configuredMode, autoArmSec);

        // Smart Coffee / Drink / Probe Assistant logic
        if (t.probeValid) {
            if (t.probeTempC >= coffeeTargetC + 5.0f) {
                t.coffeeCoolingTrack = true;
                if (t.probeEtaSec > 0) {
                    t.drinkStatus = "Cooling (" + String(t.probeTempC, 1) + " C | ETA " + String((t.probeEtaSec + 30) / 60) + "m)";
                } else {
                    t.drinkStatus = "Cooling (" + String(t.probeTempC, 1) + " C)";
                }
            } else if (t.coffeeCoolingTrack && t.probeTempC <= coffeeTargetC && t.probeTempC >= (coffeeTargetC - 4.0f)) {
                t.coffeeAlertActive = true;
                t.coffeeCoolingTrack = false;
                t.probeEtaSec = 0;
                t.drinkStatus = "Ready to Drink! (" + String(t.probeTempC, 1) + " C)";
            } else if (t.probeTempC > 42.0f) {
                t.drinkStatus = "Warm Liquid (" + String(t.probeTempC, 1) + " C)";
            } else if (t.probeTempC < 14.0f) {
                t.drinkStatus = "Chilled (" + String(t.probeTempC, 1) + " C)";
            } else {
                t.drinkStatus = "Active (" + String(t.probeTempC, 1) + " C | GPIO " + String(t.probePin) + ")";
            }
        } else {
            t.drinkStatus = "Check GPIO " + String(t.probePin) + " + 4.7k Pullup";
        }

        // Priority-Ranked Natural-Language Edge AI Insight (Pure ASCII)
        if (t.intruderAlarm) {
            t.aiInsight = "INTRUDER ALERT! Unauthorized motion detected in Sentinel Mode!";
            return MOOD_ALERT;
        }

        if (t.coffeeAlertActive) {
            t.aiInsight = "Your drink reached ideal temperature (" + String(t.probeTempC, 1) + " C)! Enjoy!";
            return MOOD_LOVE;
        }

        if (t.anomalyScore >= 70) {
            t.aiInsight = "Anomaly " + t.anomalyLabel + " (" + String(t.anomalyScore) + "%): Air " +
                          String(t.airTempC, 1) + " C, RH " + String(t.humidityPct, 0) + "%.";
            return MOOD_ALERT;
        }

        if (t.probeValid && t.probeEtaSec > 0) {
            int mins = t.probeEtaSec / 60;
            int secs = t.probeEtaSec % 60;
            t.aiInsight = "Drink cooling: " + String(t.probeTempC, 1) + " C -> " + String(coffeeTargetC, 0) +
                          " C in ~" + String(mins) + "m " + String(secs) + "s.";
            return MOOD_CURIOUS;
        }

        if (t.dhtValid && t.airTempC >= highTempAlertC) {
            t.aiInsight = "High heat (" + String(t.airTempC, 1) + " C, feels " + String(t.heatIndexC, 1) +
                          " C). 30m forecast: " + String(t.predTemp30m, 1) + " C.";
            return MOOD_HOT;
        }

        if (t.dhtValid && t.airTempC <= lowTempAlertC) {
            t.aiInsight = "Chilly room (" + String(t.airTempC, 1) + " C). 30m forecast: " +
                          String(t.predTemp30m, 1) + " C.";
            return MOOD_COLD;
        }

        if (t.dhtValid && (t.moldRiskScore >= 65 || t.humidityPct >= highHumidityPct)) {
            t.aiInsight = "Humidity " + String(t.humidityPct, 0) + "% (Mold risk " + String(t.moldRiskScore) +
                          "%, Dew " + String(t.dewPointC, 1) + " C). Ventilate room.";
            return MOOD_HOT;
        }

        if (activeMode == MODE_SENTINEL) {
            t.aiInsight = "Sentinel armed (" + t.presenceState + "). Occupancy " + String(t.occupancyPct) + "%.";
            return MOOD_CURIOUS;
        }

        if (activeMode == MODE_LAB_PROBE) {
            if (t.probeValid) {
                t.aiInsight = "Lab Probe: " + String(t.probeTempC, 1) + " C (Delta " + String(t.tempDeltaC, 1) +
                              " C, " + String(t.probeRateCPerMin, 2) + " C/m).";
            } else {
                t.aiInsight = "Lab Probe Mode: Awaiting DS18B20 on GPIO " + String(t.probePin) + ".";
            }
            return MOOD_CURIOUS;
        }

        if (t.motionDetected) {
            t.aiInsight = "Presence " + t.presenceState + " (" + String(t.occupancyPct) + "% occ) | Comfort " +
                          String(t.comfortScore) + "% | 30m: " + String(t.predTemp30m, 1) + " C.";
            return MOOD_HAPPY;
        }

        if (t.secondsSinceMotion > 90) {
            t.aiInsight = "Quiet (" + String(t.secondsSinceMotion) + "s, " + t.presenceState + "). Comfort " +
                          String(t.comfortScore) + "% | 30m: " + String(t.predTemp30m, 1) + " C.";
            return MOOD_SLEEPY;
        }

        t.aiInsight = "Comfort " + String(t.comfortScore) + "% | Trend " + t.thermalTrend +
                      " -> " + String(t.predTemp30m, 1) + " C | Mold " + String(t.moldRiskScore) + "%.";
        return MOOD_HAPPY;
    }
};
