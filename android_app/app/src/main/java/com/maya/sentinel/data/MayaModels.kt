package com.maya.sentinel.data

import org.json.JSONArray
import org.json.JSONObject

private fun JSONObject.optFiniteFloat(key: String, fallback: Float): Float {
    if (!has(key) || isNull(key)) return fallback
    val d = optDouble(key, fallback.toDouble())
    return if (d.isFinite()) d.toFloat() else fallback
}

private fun JSONArray.optFiniteFloat(index: Int, fallback: Float): Float {
    if (index !in 0 until length() || isNull(index)) return fallback
    val d = optDouble(index, fallback.toDouble())
    return if (d.isFinite()) d.toFloat() else fallback
}

enum class MayaMode(
    val id: Int,
    val label: String,
    val shortTag: String,
    val badge: String,
    val description: String
) {
    COMPANION(0, "Companion", "COMPANION", "DESK", "Expressive OLED eyes & room comfort AI"),
    SENTINEL(1, "Sentinel", "SENTINEL", "ARM", "PIR intruder siren + instant phone push"),
    LAB_PROBE(2, "Lab Probe", "LAB PROBE", "DELTA", "Thermal differential & cooling rate"),
    AUTO(3, "Auto-AI", "AUTO-AI", "SMART", "Auto-arms Sentinel after idle period");

    companion object {
        fun fromId(id: Int): MayaMode = entries.firstOrNull { it.id == id } ?: COMPANION
    }
}

enum class MayaMood(val id: Int, val label: String) {
    HAPPY(0, "HAPPY"),
    CURIOUS(1, "CURIOUS"),
    SLEEPY(2, "SLEEPY"),
    HOT(3, "HOT"),
    COLD(4, "COLD"),
    ALERT(5, "ALERT"),
    LOVE(6, "LOVE");

    companion object {
        fun fromId(id: Int): MayaMood = entries.firstOrNull { it.id == id } ?: HAPPY
    }
}

enum class GainMode(val id: Int, val label: String, val dacSpec: String) {
    SOFT_NIGHT(0, "Soft Night", "±22 DAC"),
    STUDIO_CLEAN(1, "Studio Clean", "±58 DAC"),
    HIGH_BOOST(2, "High Boost", "±110 DAC");

    companion object {
        fun fromId(id: Int): GainMode = entries.firstOrNull { it.id == id } ?: STUDIO_CLEAN
    }
}

enum class ConnectionSource(val label: String) {
    OFFLINE("OFFLINE"),
    LOCAL_WIFI("LOCAL"),
    CLOUD_MQTT("CLOUD MQTT")
}

enum class AppThemeMode(val id: String, val label: String, val spec: String) {
    SYSTEM("system", "Auto", "SYS"),
    DARK("dark", "Dark", "OBSIDIAN"),
    LIGHT("light", "Light", "TITANIUM");

    companion object {
        fun fromId(id: String?): AppThemeMode =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: SYSTEM
    }
}

data class MayaSettings(
    val coffeeTarget: Float = 58.0f,
    val highTempAlert: Float = 34.0f,
    val lowTempAlert: Float = 14.0f,
    val highHumidity: Float = 75.0f,
    val oledSleepSec: Int = 180,
    val autoArmSec: Int = 1800,
    val ntfyEnabled: Boolean = true
) {
    fun validate(): List<String> {
        val errors = mutableListOf<String>()
        if (!coffeeTarget.isFinite() || coffeeTarget !in 25.0f..95.0f) {
            errors += "Coffee target must be 25–95°C"
        }
        if (!highTempAlert.isFinite() || highTempAlert !in 20.0f..55.0f) {
            errors += "High heat alert must be 20–55°C"
        }
        if (!lowTempAlert.isFinite() || lowTempAlert !in -5.0f..25.0f) {
            errors += "Cold alert must be -5–25°C"
        }
        if (lowTempAlert.isFinite() && highTempAlert.isFinite() && lowTempAlert >= highTempAlert) {
            errors += "Cold alert must be below High heat alert"
        }
        if (!highHumidity.isFinite() || highHumidity !in 40.0f..98.0f) {
            errors += "High humidity must be 40–98%"
        }
        if (oledSleepSec !in 15..3600) {
            errors += "OLED sleep must be 15–3600s"
        }
        if (autoArmSec !in 60..14400) {
            errors += "Auto-arm must be 60–14400s"
        }
        return errors
    }

    fun sanitized(): MayaSettings {
        val safeHi = if (highTempAlert.isFinite()) highTempAlert.coerceIn(20.0f, 55.0f) else 34.0f
        val safeLo = if (lowTempAlert.isFinite()) lowTempAlert.coerceIn(-5.0f, (safeHi - 1.0f).coerceAtMost(25.0f)) else 14.0f
        return copy(
            coffeeTarget = if (coffeeTarget.isFinite()) coffeeTarget.coerceIn(25.0f, 95.0f) else 58.0f,
            highTempAlert = safeHi,
            lowTempAlert = safeLo,
            highHumidity = if (highHumidity.isFinite()) highHumidity.coerceIn(40.0f, 98.0f) else 75.0f,
            oledSleepSec = oledSleepSec.coerceIn(15, 3600),
            autoArmSec = autoArmSec.coerceIn(60, 14400)
        )
    }

    companion object {
        fun isValidCloudId(id: String): Boolean {
            return id.length in 4..48 && id.all { it.isLetterOrDigit() || it == '-' || it == '_' }
        }
    }
}

data class MayaTelemetry(
    val device: String = "MAYA Sentinel AI",
    val version: String = "4.1.2",
    val cloudId: String = "maya-sentinel-7788",
    val uptimeSec: Long = 0L,
    val mode: MayaMode = MayaMode.COMPANION,
    val effMode: MayaMode = MayaMode.COMPANION,
    val mood: MayaMood = MayaMood.HAPPY,
    val airTempC: Float = 25.0f,
    val humidityPct: Float = 50.0f,
    val heatIndexC: Float = 25.0f,
    val dewPointC: Float = 14.0f,
    val probeTempC: Float = 25.0f,
    val dhtValid: Boolean = true,
    val probeValid: Boolean = false,
    val probePin: Int = 18,
    val pirPin: Int = 27,
    val oneWireDiag: String = "Scanning...",
    val tempDeltaC: Float = 0.0f,
    val probeRateCPerMin: Float = 0.0f,
    val comfortScore: Int = 90,
    // v4.0 Edge AI Predictions
    val hasEdgeAiMetrics: Boolean = false,
    val probeEtaSec: Int = -1,
    val airSlopeCPerHr: Float = 0.0f,
    val predTemp30m: Float = 25.0f,
    val moldRiskScore: Int = 0,
    val anomalyScore: Int = 0,
    val anomalyLabel: String = "NOMINAL",
    val occupancyPct: Int = 0,
    val presenceState: String = "VACANT",
    val autoArmEtaSec: Int = -1,
    val thermalTrend: String = "STABLE",
    // Activity & System
    val motion: Boolean = false,
    val motionCount: Long = 0L,
    val idleSec: Long = 0L,
    val alarm: Boolean = false,
    val drinkStatus: String = "Probe Standby",
    val insight: String = "Connecting to M.A.Y.A. Sentinel AI...",
    val volume: Int = 65,
    val muted: Boolean = false,
    val gainMode: GainMode = GainMode.STUDIO_CLEAN,
    val wifiOk: Boolean = false,
    val cloudOk: Boolean = false,
    val rssi: Int = 0,
    val ssid: String = "",
    val ip: String = "",
    val apIp: String = "192.168.4.1",
    val oledOk: Boolean = true,
    val oledAddr: Int = 0x3C,
    val oledPage: Int = 0,
    val oledLocked: Boolean = false,
    val oledAsleep: Boolean = false,
    val freeHeap: Long = 0L,
    val minFreeHeap: Long = 0L,
    val resetReason: String = "UNKNOWN",
    val settings: MayaSettings = MayaSettings()
) {
    companion object {
        fun fromJson(j: JSONObject): MayaTelemetry {
            val hasEdge = j.has("anomalyScore") || j.has("moldRisk") || j.has("predTemp30m")
            val air = j.optFiniteFloat("airTemp", 25.0f)
            return MayaTelemetry(
                device = j.optString("device", "MAYA Sentinel AI"),
                version = j.optString("version", "4.1.2"),
                cloudId = j.optString("cloudId", "maya-sentinel-7788"),
                uptimeSec = j.optLong("uptime", 0L).coerceAtLeast(0L),
                mode = MayaMode.fromId(j.optInt("mode", 0)),
                effMode = MayaMode.fromId(j.optInt("effMode", j.optInt("mode", 0))),
                mood = MayaMood.fromId(j.optInt("mood", 0)),
                airTempC = air,
                humidityPct = j.optFiniteFloat("humidity", 50.0f).coerceIn(0f, 100f),
                heatIndexC = j.optFiniteFloat("heatIndex", air),
                dewPointC = j.optFiniteFloat("dewPoint", 14.0f),
                probeTempC = j.optFiniteFloat("probeTemp", air),
                dhtValid = j.optBoolean("dhtValid", true),
                probeValid = j.optBoolean("probeValid", false),
                probePin = j.optInt("probePin", 18),
                pirPin = j.optInt("pirPin", 27),
                oneWireDiag = j.optString("oneWireDiag", ""),
                tempDeltaC = j.optFiniteFloat("tempDelta", 0.0f),
                probeRateCPerMin = j.optFiniteFloat("probeRate", 0.0f),
                comfortScore = j.optInt("comfort", 90).coerceIn(0, 100),
                hasEdgeAiMetrics = hasEdge,
                probeEtaSec = j.optInt("probeEtaSec", -1),
                airSlopeCPerHr = j.optFiniteFloat("airSlopeHr", 0.0f),
                predTemp30m = j.optFiniteFloat("predTemp30m", air),
                moldRiskScore = j.optInt("moldRisk", 0).coerceIn(0, 100),
                anomalyScore = j.optInt("anomalyScore", 0).coerceIn(0, 100),
                anomalyLabel = j.optString("anomalyLabel", "NOMINAL"),
                occupancyPct = j.optInt("occupancyPct", 0).coerceIn(0, 100),
                presenceState = j.optString("presenceState", "VACANT"),
                autoArmEtaSec = j.optInt("autoArmEtaSec", -1),
                thermalTrend = j.optString("thermalTrend", "STABLE"),
                motion = j.optBoolean("motion", false),
                motionCount = j.optLong("motionCount", 0L).coerceAtLeast(0L),
                idleSec = j.optLong("idleSec", 0L).coerceAtLeast(0L),
                alarm = j.optBoolean("alarm", false),
                drinkStatus = j.optString("drinkStatus", "Standby"),
                insight = j.optString("insight", "All systems nominal."),
                volume = j.optInt("volume", 65).coerceIn(0, 100),
                muted = j.optBoolean("muted", false),
                gainMode = GainMode.fromId(j.optInt("gainMode", 1)),
                wifiOk = j.optBoolean("wifiOk", false),
                cloudOk = j.optBoolean("cloudOk", false),
                rssi = j.optInt("rssi", 0),
                ssid = j.optString("ssid", ""),
                ip = j.optString("ip", ""),
                apIp = j.optString("apIp", "192.168.4.1"),
                oledOk = j.optBoolean("oledOk", true),
                oledAddr = j.optInt("oledAddr", 0x3C),
                oledPage = j.optInt("oledPage", 0).coerceIn(0, 3),
                oledLocked = j.optBoolean("oledLocked", false),
                oledAsleep = j.optBoolean("oledAsleep", false),
                freeHeap = j.optLong("freeHeap", 0L).coerceAtLeast(0L),
                minFreeHeap = j.optLong("minFreeHeap", 0L).coerceAtLeast(0L),
                resetReason = j.optString("resetReason", "UNKNOWN"),
                settings = MayaSettings(
                    coffeeTarget = j.optFiniteFloat("coffeeTarget", 58.0f),
                    highTempAlert = j.optFiniteFloat("highTempAlert", 34.0f),
                    lowTempAlert = j.optFiniteFloat("lowTempAlert", 14.0f),
                    highHumidity = j.optFiniteFloat("highHumidity", 75.0f),
                    oledSleepSec = j.optInt("oledSleepSec", 180),
                    autoArmSec = j.optInt("autoArmSec", 1800),
                    ntfyEnabled = j.optBoolean("ntfyEnabled", true)
                ).sanitized()
            )
        }
    }
}

data class MayaHistoryPoint(
    val tsSec: Long,
    val airTempC: Float,
    val humidityPct: Float,
    val probeTempC: Float,
    val flags: Int
) {
    companion object {
        fun listFromJson(j: JSONObject): List<MayaHistoryPoint> {
            val arr = j.optJSONArray("samples") ?: return emptyList()
            val out = ArrayList<MayaHistoryPoint>(arr.length())
            for (i in 0 until arr.length()) {
                val row: JSONArray = arr.optJSONArray(i) ?: continue
                if (row.length() < 4) continue
                out.add(
                    MayaHistoryPoint(
                        tsSec = row.optLong(0, 0L),
                        airTempC = row.optFiniteFloat(1, 25.0f),
                        humidityPct = row.optFiniteFloat(2, 50.0f).coerceIn(0f, 100f),
                        probeTempC = row.optFiniteFloat(3, 25.0f),
                        flags = row.optInt(4, 0)
                    )
                )
            }
            return out
        }
    }
}

data class MayaPinDiag(
    val gpio: Int,
    val idlePU: Int,
    val extPull: Int,
    val lowDrv: Int,
    val present: Boolean,
    val valid: Boolean,
    val tempC: Float,
    val wave: String,
    val diag: String
) {
    companion object {
        fun listFromJson(j: JSONObject): List<MayaPinDiag> {
            val arr = j.optJSONArray("pins") ?: return emptyList()
            val out = ArrayList<MayaPinDiag>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                out.add(
                    MayaPinDiag(
                        gpio = o.optInt("gpio", 0),
                        idlePU = o.optInt("idlePU", 0),
                        extPull = o.optInt("extPull", 0),
                        lowDrv = o.optInt("lowDrv", 0),
                        present = o.optBoolean("present", false),
                        valid = o.optBoolean("valid", false),
                        tempC = o.optFiniteFloat("tempC", 0.0f),
                        wave = o.optString("wave", ""),
                        diag = o.optString("diag", "")
                    )
                )
            }
            return out
        }
    }
}

data class MayaWifiNet(
    val ssid: String,
    val rssi: Int,
    val encrypted: Boolean
) {
    companion object {
        fun listFromJson(j: JSONObject): List<MayaWifiNet> {
            val arr = j.optJSONArray("networks") ?: return emptyList()
            val out = ArrayList<MayaWifiNet>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val ssid = o.optString("ssid", "")
                if (ssid.isNotEmpty()) {
                    out.add(
                        MayaWifiNet(
                            ssid = ssid,
                            rssi = o.optInt("rssi", -90),
                            encrypted = o.optBoolean("enc", true)
                        )
                    )
                }
            }
            return out
        }
    }
}

data class BrainToolCall(
    val cmd: String,
    val value: String,
    val label: String
)

data class BrainMessage(
    val id: Long,
    val isUser: Boolean,
    val text: String,
    val engineTag: String,
    val executedTools: List<String> = emptyList(),
    val timestampMs: Long = System.currentTimeMillis()
)

enum class RuleMetric(val label: String, val unit: String) {
    AIR_TEMP("Air Temp", "°C"),
    HUMIDITY("Humidity", "%"),
    PROBE_TEMP("Probe Temp", "°C"),
    MOLD_RISK("Mold Risk", "%"),
    ANOMALY_SCORE("Anomaly", "%"),
    IDLE_SEC("Idle Time", "s"),
    NIGHT_HOURS("Night 22–07h", "h")
}

enum class RuleOperator(val symbol: String) {
    GTE(">="),
    LTE("<=")
}

data class AutomationRule(
    val id: String,
    val name: String,
    val metric: RuleMetric,
    val operator: RuleOperator,
    val threshold: Float,
    val actionCmd: String,
    val actionVal: String,
    val actionLabel: String,
    val enabled: Boolean = true,
    val cooldownSec: Int = 300,
    val lastTriggeredMs: Long = 0L,
    val builtIn: Boolean = false
)

enum class EventSeverity {
    INFO,
    ACTION,
    WARN,
    CRITICAL
}

data class IntelligenceEvent(
    val id: Long,
    val timestampMs: Long,
    val severity: EventSeverity,
    val tag: String,
    val title: String,
    val detail: String
)
