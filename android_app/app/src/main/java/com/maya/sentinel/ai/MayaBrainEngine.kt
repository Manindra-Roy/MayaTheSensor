package com.maya.sentinel.ai

import com.maya.sentinel.data.BrainToolCall
import com.maya.sentinel.data.MayaTelemetry
import java.util.Locale

data class BrainResponse(
    val reply: String,
    val engineTag: String,
    val toolCalls: List<BrainToolCall> = emptyList()
)

/**
 * 100% offline NLU & command dispatcher.
 * Supports multi-intent control commands + real-time telemetry briefings with zero network dependency.
 */
object MayaBrainEngine {
    private val volRegex = Regex("""\b(?:volume|vol)\s*(?:to|at|=)?\s*(\d{1,3})\b""")
    private val pctRegex = Regex("""\b(\d{1,3})\s*%""")
    private val coffeeTargetRegex = Regex("""\b(?:coffee|drink|target)\s*(?:temp|to|at|=)?\s*(\d{2})\b""")

    fun processOffline(
        prompt: String,
        telemetry: MayaTelemetry,
        hasLiveData: Boolean,
        rulesCount: Int
    ): BrainResponse {
        val raw = prompt.trim()
        val q = raw.lowercase(Locale.ROOT)
        if (q.isEmpty()) {
            return BrainResponse(
                reply = "Ask me for a room briefing, coffee ETA, mold audit, or tell me to arm Sentinel / adjust volume.",
                engineTag = "LOCAL EDGE"
            )
        }

        val calls = mutableListOf<BrainToolCall>()

        // 1. Hardware control intent extraction (multi-intent supported)
        if (q.contains("disarm") || q.contains("stand down") || q.contains("stop alarm")) {
            calls += BrainToolCall("disarm", "", "mode=COMPANION")
        } else {
            when {
                q.contains("sentinel") || Regex("""\barm\b""").containsMatchIn(q) ->
                    calls += BrainToolCall("mode", "1", "mode=SENTINEL")
                q.contains("companion") || q.contains("desk mode") ->
                    calls += BrainToolCall("mode", "0", "mode=COMPANION")
                q.contains("lab probe") || q.contains("lab mode") ->
                    calls += BrainToolCall("mode", "2", "mode=LAB_PROBE")
                q.contains("auto mode") || q.contains("auto-ai") || q.contains("auto arm") ->
                    calls += BrainToolCall("mode", "3", "mode=AUTO")
            }
        }

        if (q.contains("unmute") || q.contains("sound on")) {
            calls += BrainToolCall("mute", "0", "mute=OFF")
        } else if (q.contains("mute") || q.contains("quiet mode")) {
            calls += BrainToolCall("mute", "1", "mute=ON")
        }

        val volMatch = volRegex.find(q) ?: if (q.contains("volume") || q.contains("vol") || q.contains("audio")) pctRegex.find(q) else null
        if (volMatch != null) {
            val v = volMatch.groupValues[1].toIntOrNull()?.coerceIn(0, 100)
            if (v != null) {
                calls += BrainToolCall("volume", v.toString(), "vol=$v%")
            }
        } else if (q.contains("louder") || q.contains("turn up")) {
            val next = (telemetry.volume + 15).coerceIn(0, 100)
            calls += BrainToolCall("volume", next.toString(), "vol=$next%")
        } else if (q.contains("quieter") || q.contains("softer") || q.contains("turn down")) {
            val next = (telemetry.volume - 15).coerceIn(0, 100)
            calls += BrainToolCall("volume", next.toString(), "vol=$next%")
        }

        when {
            q.contains("soft night") || q.contains("whisper gain") ->
                calls += BrainToolCall("gain_mode", "0", "gain=SOFT_NIGHT")
            q.contains("studio clean") || q.contains("studio gain") ->
                calls += BrainToolCall("gain_mode", "1", "gain=STUDIO_CLEAN")
            q.contains("high boost") || q.contains("boost gain") ->
                calls += BrainToolCall("gain_mode", "2", "gain=HIGH_BOOST")
        }

        when {
            q.contains("stop audio") || q.contains("silence") ->
                calls += BrainToolCall("stop_audio", "", "audio=STOP")
            q.contains("coffee song") || q.contains("marimba") ->
                calls += BrainToolCall("coffee_melody", "", "sfx=COFFEE")
            q.contains("boot chime") ->
                calls += BrainToolCall("boot_chime", "", "sfx=BOOT")
            q.contains("zen bell") || q.contains("zen") ->
                calls += BrainToolCall("zen_bell", "", "sfx=ZEN")
            q.contains("r2") || q.contains("trill") ->
                calls += BrainToolCall("r2_trill", "", "sfx=R2_TRILL")
            q.contains("siren") ->
                calls += BrainToolCall("siren", "", "sfx=SIREN")
            q.contains("chime") || q.contains("greet") ->
                calls += BrainToolCall("chime", "", "sfx=CHIME")
        }

        when {
            q.contains("wake oled") || q.contains("wake screen") ->
                calls += BrainToolCall("oled_wake", "", "oled=WAKE")
            q.contains("oled eyes") -> calls += BrainToolCall("oled_page", "0", "oled=EYES")
            q.contains("oled gauge") -> calls += BrainToolCall("oled_page", "1", "oled=GAUGES")
            q.contains("oled probe") -> calls += BrainToolCall("oled_page", "2", "oled=PROBE")
            q.contains("oled sys") -> calls += BrainToolCall("oled_page", "3", "oled=SYSTEM")
            q.contains("oled auto") -> calls += BrainToolCall("oled_page", "auto", "oled=AUTO")
        }

        if (q.contains("rescan") || q.contains("re-scan") || q.contains("scan bus")) {
            calls += BrainToolCall("rescan", "", "hw=RESCAN")
        }
        if (q.contains("test push") || q.contains("send push")) {
            calls += BrainToolCall("test_push", "", "push=TEST")
        }

        if (q.contains("coffee") || q.contains("target")) {
            val targetMatch = coffeeTargetRegex.find(q)
            if (targetMatch != null && (q.contains("set") || q.contains("target") || q.contains("to"))) {
                val c = targetMatch.groupValues[1].toIntOrNull()?.coerceIn(25, 95)
                if (c != null) {
                    calls += BrainToolCall("set_coffee_target", c.toString(), "coffeeTarget=${c}C")
                }
            }
        }

        if (calls.isNotEmpty()) {
            val summary = calls.joinToString(", ") { it.label }
            return BrainResponse(
                reply = "Executed locally: $summary.",
                engineTag = "LOCAL EDGE",
                toolCalls = calls
            )
        }

        // 2. Analytical telemetry & prediction briefings
        if (!hasLiveData) {
            return BrainResponse(
                reply = "No live ESP32 telemetry link yet. Check LAN URL (${telemetry.ip.ifBlank { "maya.local" }}) or Cloud MQTT in 05 SYS. $rulesCount autonomous rules armed.",
                engineTag = "LOCAL EDGE"
            )
        }

        val reply = when {
            q.contains("coffee") || q.contains("drink") || q.contains("probe") || q.contains("eta") -> {
                if (!telemetry.probeValid) {
                    "DS18B20 probe is offline on GPIO ${telemetry.probePin}. Connect probe with 4.7k pull-up for live drink ETA."
                } else if (telemetry.probeEtaSec == 0) {
                    "Drink is READY at ${"%.1f".format(telemetry.probeTempC)}°C (target ${"%.0f".format(telemetry.settings.coffeeTarget)}°C)."
                } else if (telemetry.probeEtaSec > 0) {
                    val m = telemetry.probeEtaSec / 60
                    val s = telemetry.probeEtaSec % 60
                    "Probe at ${"%.1f".format(telemetry.probeTempC)}°C (${"%.2f".format(telemetry.probeRateCPerMin)}°C/m). Newton ETA to ${"%.0f".format(telemetry.settings.coffeeTarget)}°C: ~${m}m ${s}s."
                } else {
                    "Probe reading ${"%.1f".format(telemetry.probeTempC)}°C (${telemetry.drinkStatus}). Delta vs air: ${"%+.1f".format(telemetry.tempDeltaC)}°C."
                }
            }
            q.contains("forecast") || q.contains("trend") || q.contains("predict") || q.contains("30m") -> {
                "Air temp is ${"%.1f".format(telemetry.airTempC)}°C (${telemetry.thermalTrend}, ${"%+.2f".format(telemetry.airSlopeCPerHr)}°C/hr). Projected 30m temp: ${"%.1f".format(telemetry.predTemp30m)}°C."
            }
            q.contains("mold") || q.contains("humid") || q.contains("anomaly") || q.contains("risk") || q.contains("audit") -> {
                "Anomaly index: ${telemetry.anomalyScore}% (${telemetry.anomalyLabel}). Mold/condensation risk: ${telemetry.moldRiskScore}% at ${"%.0f".format(telemetry.humidityPct)}% RH (Dew point ${"%.1f".format(telemetry.dewPointC)}°C)."
            }
            q.contains("radar") || q.contains("motion") || q.contains("presence") || q.contains("occ") -> {
                "Presence: ${telemetry.presenceState} (${telemetry.occupancyPct}% 10m occupancy). ${telemetry.motionCount} PIR hits, idle ${telemetry.idleSec}s."
            }
            q.contains("health") || q.contains("heap") || q.contains("wifi") || q.contains("sys") -> {
                val heapKb = if (telemetry.freeHeap > 0) "${"%.1f".format(telemetry.freeHeap / 1024f)} KB" else "--"
                "MCU v${telemetry.version} | Heap: $heapKb | Reset: ${telemetry.resetReason} | WiFi: ${telemetry.rssi} dBm | Rules: $rulesCount active."
            }
            else -> {
                val probeNote = if (telemetry.probeValid) " Probe ${"%.1f".format(telemetry.probeTempC)}°C." else ""
                "Room ${"%.1f".format(telemetry.airTempC)}°C, ${"%.0f".format(telemetry.humidityPct)}% RH (Comfort ${telemetry.comfortScore}%, Mold ${telemetry.moldRiskScore}%). 30m forecast: ${"%.1f".format(telemetry.predTemp30m)}°C (${telemetry.thermalTrend}). Anomaly ${telemetry.anomalyScore}%. Presence ${telemetry.presenceState}.$probeNote"
            }
        }

        return BrainResponse(
            reply = reply,
            engineTag = "LOCAL EDGE"
        )
    }
}
