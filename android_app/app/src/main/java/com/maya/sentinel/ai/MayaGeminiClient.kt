package com.maya.sentinel.ai

import com.maya.sentinel.data.BrainToolCall
import com.maya.sentinel.data.MayaTelemetry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Lightweight pure-OkHttp Gemini REST client with structured function calling
 * for live hardware control + telemetry-grounded reasoning.
 */
class MayaGeminiClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .build()

    suspend fun ask(
        apiKey: String,
        model: String,
        prompt: String,
        telemetry: MayaTelemetry,
        hasLiveData: Boolean,
        activeRulesCount: Int
    ): Result<BrainResponse> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanKey = apiKey.trim()
            if (cleanKey.isEmpty()) error("Missing Gemini API key")
            val cleanModel = model.trim().ifEmpty { "gemini-2.5-flash" }

            val sysPrompt = buildSystemContext(telemetry, hasLiveData, activeRulesCount)
            val bodyJson = JSONObject().apply {
                put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", sysPrompt))))
                put("contents", JSONArray().put(JSONObject().apply {
                    put("role", "user")
                    put("parts", JSONArray().put(JSONObject().put("text", prompt)))
                }))
                put("tools", JSONArray().put(JSONObject().put("functionDeclarations", buildToolDeclarations())))
                put("generationConfig", JSONObject().apply {
                    put("temperature", 0.35)
                    put("maxOutputTokens", 360)
                })
            }

            val req = Request.Builder()
                .url("https://generativelanguage.googleapis.com/v1beta/models/$cleanModel:generateContent?key=$cleanKey")
                .post(bodyJson.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            client.newCall(req).execute().use { resp ->
                val raw = resp.body?.string() ?: error("Empty Gemini response")
                if (!resp.isSuccessful) {
                    val errMsg = runCatching {
                        JSONObject(raw).optJSONObject("error")?.optString("message")
                    }.getOrNull()
                    error(errMsg ?: "Gemini HTTP ${resp.code}")
                }
                parseGeminiResponse(JSONObject(raw))
            }
        }
    }

    internal fun buildSystemContext(
        t: MayaTelemetry,
        hasLiveData: Boolean,
        activeRulesCount: Int
    ): String {
        if (!hasLiveData) {
            return """
                You are M.A.Y.A. Sentinel AI v4.0, a concise environmental & security hardware assistant running on an ESP32-WROOM-32.
                Be brief (2-4 sentences max).
                Link: OFFLINE (No live ESP32 telemetry received yet).
                CRITICAL: Do NOT invent or assume any temperature, humidity, probe, comfort, or motion readings. Inform the user that the ESP32 Sentinel is currently offline.
                Active Automation Rules: $activeRulesCount
            """.trimIndent()
        }
        val etaStr = when {
            !t.probeValid -> "OFFLINE"
            t.probeEtaSec == 0 -> "READY"
            t.probeEtaSec > 0 -> "${t.probeEtaSec}s"
            else -> "N/A"
        }
        return """
            You are M.A.Y.A. Sentinel AI v4.0, a concise cyber-tactile environmental & security hardware assistant running on an ESP32-WROOM-32.
            Be brief (2-4 sentences max), precise, and grounded strictly in the live telemetry below. Use tool calls whenever the user asks to change device state.
            Link: LIVE | Mode: ${t.mode.label} (Effective: ${t.effMode.label}) | Mood: ${t.mood.label}
            Air: ${"%.1f".format(t.airTempC)}C (Feels ${"%.1f".format(t.heatIndexC)}C, Dew ${"%.1f".format(t.dewPointC)}C)
            Humidity: ${"%.1f".format(t.humidityPct)}% | Comfort: ${t.comfortScore}% | Mold Risk: ${t.moldRiskScore}%
            30m Forecast: ${"%.1f".format(t.predTemp30m)}C (${t.thermalTrend}, ${"%+.2f".format(t.airSlopeCPerHr)}C/hr)
            Anomaly: ${t.anomalyScore}% (${t.anomalyLabel})
            Probe: ${if (t.probeValid) "${"%.1f".format(t.probeTempC)}C (${t.drinkStatus}, ETA=$etaStr)" else "Offline"}
            Radar: ${if (t.motion) "MOTION" else "QUIET"} | Presence: ${t.presenceState} (${t.occupancyPct}% occ, idle ${t.idleSec}s) | Alarm: ${t.alarm}
            Audio: ${t.volume}% muted=${t.muted} gain=${t.gainMode.label} | Active Automation Rules: $activeRulesCount
        """.trimIndent()
    }

    private fun buildToolDeclarations(): JSONArray {
        fun fn(name: String, desc: String, props: JSONObject, required: List<String> = emptyList()): JSONObject {
            return JSONObject().apply {
                put("name", name)
                put("description", desc)
                put("parameters", JSONObject().apply {
                    put("type", "OBJECT")
                    put("properties", props)
                    if (required.isNotEmpty()) put("required", JSONArray(required))
                })
            }
        }

        return JSONArray().apply {
            put(fn(
                "set_mode",
                "Switch M.A.Y.A. operating mode: 0=Companion, 1=Sentinel Security, 2=Lab Probe, 3=Auto-AI",
                JSONObject().put("mode_id", JSONObject().put("type", "INTEGER").put("description", "0, 1, 2, or 3")),
                listOf("mode_id")
            ))
            put(fn("disarm_alarm", "Disarm active intruder alarm and return to Companion mode", JSONObject()))
            put(fn(
                "set_volume",
                "Set PAM8403 speaker volume percentage (0-100)",
                JSONObject().put("percent", JSONObject().put("type", "INTEGER")),
                listOf("percent")
            ))
            put(fn(
                "set_mute",
                "Mute or unmute speaker audio",
                JSONObject().put("muted", JSONObject().put("type", "BOOLEAN")),
                listOf("muted")
            ))
            put(fn(
                "play_sound",
                "Play a synthesized sound on the ESP32 DAC",
                JSONObject().put("sound", JSONObject().put("type", "STRING").put("description", "chime, coffee_melody, boot_chime, zen_bell, r2_trill, or siren")),
                listOf("sound")
            ))
            put(fn(
                "set_oled_page",
                "Set 0.96-inch OLED page: auto, 0 (Eyes), 1 (Gauges), 2 (Probe), or 3 (System)",
                JSONObject().put("page", JSONObject().put("type", "STRING")),
                listOf("page")
            ))
            put(fn("rescan_hardware", "Rescan I2C OLED and 1-Wire DS18B20 probe buses", JSONObject()))
        }
    }

    private fun parseGeminiResponse(root: JSONObject): BrainResponse {
        val candidates = root.optJSONArray("candidates") ?: error("No Gemini candidates")
        val content = candidates.optJSONObject(0)?.optJSONObject("content") ?: error("Empty Gemini content")
        val parts = content.optJSONArray("parts") ?: JSONArray()

        val textParts = mutableListOf<String>()
        val calls = mutableListOf<BrainToolCall>()

        for (i in 0 until parts.length()) {
            val part = parts.optJSONObject(i) ?: continue
            val text = part.optString("text", "").trim()
            if (text.isNotEmpty()) textParts += text

            val fc = part.optJSONObject("functionCall")
            if (fc != null) {
                val name = fc.optString("name", "")
                val args = fc.optJSONObject("args") ?: JSONObject()
                mapFunctionCall(name, args)?.let { calls += it }
            }
        }

        val reply = if (textParts.isNotEmpty()) {
            textParts.joinToString("\n")
        } else if (calls.isNotEmpty()) {
            "Executed via Gemini: ${calls.joinToString(", ") { it.label }}."
        } else {
            "Telemetry reviewed. No changes required."
        }

        return BrainResponse(
            reply = reply,
            engineTag = "GEMINI LIVE",
            toolCalls = calls
        )
    }

    private fun mapFunctionCall(name: String, args: JSONObject): BrainToolCall? {
        return when (name) {
            "set_mode" -> {
                val id = args.optInt("mode_id", 0).coerceIn(0, 3)
                val tag = when (id) { 1 -> "SENTINEL"; 2 -> "LAB_PROBE"; 3 -> "AUTO"; else -> "COMPANION" }
                BrainToolCall("mode", id.toString(), "mode=$tag")
            }
            "disarm_alarm" -> BrainToolCall("disarm", "", "mode=COMPANION")
            "set_volume" -> {
                val pct = args.optInt("percent", 65).coerceIn(0, 100)
                BrainToolCall("volume", pct.toString(), "vol=$pct%")
            }
            "set_mute" -> {
                val m = args.optBoolean("muted", false)
                BrainToolCall("mute", if (m) "1" else "0", if (m) "mute=ON" else "mute=OFF")
            }
            "play_sound" -> {
                val s = args.optString("sound", "chime")
                val allowed = setOf("chime", "coffee_melody", "boot_chime", "zen_bell", "r2_trill", "siren")
                val safe = if (s in allowed) s else "chime"
                BrainToolCall(safe, "", "sfx=${safe.uppercase()}")
            }
            "set_oled_page" -> {
                val p = args.optString("page", "auto")
                val safe = if (p in setOf("auto", "0", "1", "2", "3")) p else "auto"
                BrainToolCall("oled_page", safe, "oled=${safe.uppercase()}")
            }
            "rescan_hardware" -> BrainToolCall("rescan", "", "hw=RESCAN")
            else -> null
        }
    }
}
