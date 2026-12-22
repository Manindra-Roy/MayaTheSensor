package com.maya.sentinel

import com.maya.sentinel.data.AppThemeMode
import com.maya.sentinel.data.GainMode
import com.maya.sentinel.data.MayaHistoryPoint
import com.maya.sentinel.data.MayaMode
import com.maya.sentinel.data.MayaMood
import com.maya.sentinel.data.MayaPinDiag
import com.maya.sentinel.data.MayaSettings
import com.maya.sentinel.data.MayaTelemetry
import com.maya.sentinel.data.MayaWifiNet
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MayaModelsTest {
    @Test
    fun telemetryFromJson_parsesAllFieldsAndClampsOutOfRange() {
        val json = JSONObject(
            """
            {
              "device": "MAYA Sentinel AI",
              "version": "3.0.0",
              "cloudId": "maya-lab-01",
              "uptime": 1234,
              "mode": 1,
              "effMode": 2,
              "mood": 5,
              "airTemp": 26.4,
              "humidity": 128.0,
              "heatIndex": 27.1,
              "dewPoint": 16.5,
              "probeTemp": 57.8,
              "dhtValid": true,
              "probeValid": true,
              "probePin": 19,
              "pirPin": 27,
              "oneWireDiag": "OK",
              "tempDelta": 31.4,
              "probeRate": -0.42,
              "comfort": 145,
              "motion": true,
              "motionCount": 14,
              "idleSec": 3,
              "alarm": true,
              "drinkStatus": "Ready",
              "insight": "Motion detected",
              "volume": -20,
              "muted": true,
              "gainMode": 2,
              "wifiOk": true,
              "cloudOk": true,
              "rssi": -54,
              "ssid": "LabNet",
              "ip": "192.168.1.50",
              "apIp": "192.168.4.1",
              "oledOk": true,
              "oledAddr": 60,
              "oledPage": 9,
              "oledLocked": true,
              "oledAsleep": false,
              "freeHeap": 180000,
              "minFreeHeap": 140000,
              "resetReason": "POWERON",
              "coffeeTarget": 60.0,
              "highTempAlert": 35.0,
              "lowTempAlert": 12.0,
              "highHumidity": 80,
              "oledSleepSec": 240,
              "autoArmSec": 900,
              "ntfyEnabled": false,
              "probeEtaSec": 215,
              "airSlopeHr": 1.25,
              "predTemp30m": 27.0,
              "moldRisk": 42,
              "anomalyScore": 18,
              "anomalyLabel": "NOMINAL",
              "occupancyPct": 85,
              "presenceState": "ACTIVE_DESK",
              "autoArmEtaSec": 600,
              "thermalTrend": "RISING"
            }
            """.trimIndent()
        )

        val t = MayaTelemetry.fromJson(json)
        assertEquals("maya-lab-01", t.cloudId)
        assertEquals(1234L, t.uptimeSec)
        assertEquals(MayaMode.SENTINEL, t.mode)
        assertEquals(MayaMode.LAB_PROBE, t.effMode)
        assertEquals(MayaMood.ALERT, t.mood)
        assertEquals(26.4f, t.airTempC, 0.01f)
        assertEquals(100.0f, t.humidityPct, 0.01f) // clamped
        assertEquals(100, t.comfortScore) // clamped
        assertEquals(0, t.volume) // clamped
        assertEquals(3, t.oledPage) // clamped
        assertEquals(GainMode.HIGH_BOOST, t.gainMode)
        assertTrue(t.alarm)
        assertTrue(t.probeValid)
        assertTrue(t.hasEdgeAiMetrics)
        assertEquals(215, t.probeEtaSec)
        assertEquals(1.25f, t.airSlopeCPerHr, 0.01f)
        assertEquals(27.0f, t.predTemp30m, 0.01f)
        assertEquals(42, t.moldRiskScore)
        assertEquals(18, t.anomalyScore)
        assertEquals(85, t.occupancyPct)
        assertEquals("ACTIVE_DESK", t.presenceState)
        assertEquals("RISING", t.thermalTrend)
        assertEquals(60.0f, t.settings.coffeeTarget, 0.01f)
        assertFalse(t.settings.ntfyEnabled)
    }

    @Test
    fun telemetryFromJson_handlesNanAndUnknownEnumsSafely() {
        val json = JSONObject()
            .put("mode", 99)
            .put("mood", -4)
            .put("gainMode", 42)
            .put("airTemp", "NaN")
            .put("humidity", "Infinity")

        val t = MayaTelemetry.fromJson(json)
        assertEquals(MayaMode.COMPANION, t.mode)
        assertEquals(MayaMood.HAPPY, t.mood)
        assertEquals(GainMode.STUDIO_CLEAN, t.gainMode)
        assertEquals(25.0f, t.airTempC, 0.01f)
        assertEquals(50.0f, t.humidityPct, 0.01f)
    }

    @Test
    fun historyDiagAndWifiParsers_skipMalformedRows() {
        val histJson = JSONObject().apply {
            put(
                "samples",
                JSONArray().apply {
                    put(JSONArray().put(10).put(24.5).put(52.0).put(55.1).put(3))
                    put(JSONArray().put(11).put(24.6)) // too short, skipped
                }
            )
        }
        val hist = MayaHistoryPoint.listFromJson(histJson)
        assertEquals(1, hist.size)
        assertEquals(10L, hist[0].tsSec)
        assertEquals(24.5f, hist[0].airTempC, 0.01f)

        val diagJson = JSONObject(
            """{"pins":[{"gpio":18,"present":true,"valid":true,"tempC":58.2,"wave":"1010","diag":"OK"}]}"""
        )
        val pins = MayaPinDiag.listFromJson(diagJson)
        assertEquals(1, pins.size)
        assertEquals(18, pins[0].gpio)
        assertTrue(pins[0].valid)

        val wifiJson = JSONObject(
            """{"networks":[{"ssid":"Home","rssi":-45,"enc":true},{"ssid":"","rssi":-80,"enc":false}]}"""
        )
        val nets = MayaWifiNet.listFromJson(wifiJson)
        assertEquals(1, nets.size)
        assertEquals("Home", nets[0].ssid)
    }

    @Test
    fun settingsValidation_andCloudIdRules() {
        assertTrue(MayaSettings().validate().isEmpty())

        val bad = MayaSettings(
            coffeeTarget = 10.0f,
            highTempAlert = 18.0f,
            lowTempAlert = 22.0f,
            highHumidity = 99.5f,
            oledSleepSec = 5,
            autoArmSec = 30
        )
        val errors = bad.validate()
        assertTrue(errors.size >= 6)

        val sanitized = bad.sanitized()
        assertTrue(sanitized.validate().isEmpty())
        assertTrue(sanitized.lowTempAlert < sanitized.highTempAlert)

        assertTrue(MayaSettings.isValidCloudId("maya-sentinel-7788"))
        assertTrue(MayaSettings.isValidCloudId("maya_01"))
        assertFalse(MayaSettings.isValidCloudId("abc"))
        assertFalse(MayaSettings.isValidCloudId("bad/id space"))
    }

    @Test
    fun appThemeMode_parsesKnownAndUnknownIdsSafely() {
        assertEquals(AppThemeMode.SYSTEM, AppThemeMode.fromId("system"))
        assertEquals(AppThemeMode.DARK, AppThemeMode.fromId("DARK"))
        assertEquals(AppThemeMode.LIGHT, AppThemeMode.fromId("light"))
        assertEquals(AppThemeMode.SYSTEM, AppThemeMode.fromId("invalid_mode"))
        assertEquals(AppThemeMode.SYSTEM, AppThemeMode.fromId(null))
    }
}
