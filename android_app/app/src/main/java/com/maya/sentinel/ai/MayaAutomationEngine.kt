package com.maya.sentinel.ai

import com.maya.sentinel.data.AutomationRule
import com.maya.sentinel.data.BrainToolCall
import com.maya.sentinel.data.EventSeverity
import com.maya.sentinel.data.IntelligenceEvent
import com.maya.sentinel.data.MayaTelemetry
import com.maya.sentinel.data.RuleMetric
import com.maya.sentinel.data.RuleOperator
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicLong

data class RuleTrigger(
    val updatedRule: AutomationRule,
    val toolCalls: List<BrainToolCall>,
    val event: IntelligenceEvent
)

object MayaAutomationEngine {
    private val eventIdGen = AtomicLong(100L)

    fun defaultRules(): List<AutomationRule> = listOf(
        AutomationRule(
            id = "night_whisper",
            name = "Night Whisper Gain",
            metric = RuleMetric.NIGHT_HOURS,
            operator = RuleOperator.GTE,
            threshold = 1f,
            actionCmd = "gain_mode",
            actionVal = "0",
            actionLabel = "Soft Night Gain",
            enabled = true,
            cooldownSec = 3600,
            builtIn = true
        ),
        AutomationRule(
            id = "heatwave_guard",
            name = "Heatwave Chime Guard",
            metric = RuleMetric.AIR_TEMP,
            operator = RuleOperator.GTE,
            threshold = 34f,
            actionCmd = "zen_bell",
            actionVal = "",
            actionLabel = "Zen Bell Alert",
            enabled = true,
            cooldownSec = 600,
            builtIn = true
        ),
        AutomationRule(
            id = "mold_coach",
            name = "Mold Prevention Alert",
            metric = RuleMetric.MOLD_RISK,
            operator = RuleOperator.GTE,
            threshold = 65f,
            actionCmd = "alert_only",
            actionVal = "",
            actionLabel = "Log High Mold Risk",
            enabled = true,
            cooldownSec = 900,
            builtIn = true
        ),
        AutomationRule(
            id = "vacant_mute",
            name = "Vacant Auto-Mute",
            metric = RuleMetric.IDLE_SEC,
            operator = RuleOperator.GTE,
            threshold = 600f,
            actionCmd = "mute",
            actionVal = "1",
            actionLabel = "Mute Audio",
            enabled = false,
            cooldownSec = 900,
            builtIn = true
        )
    )

    fun serializeRules(rules: List<AutomationRule>): String {
        val arr = JSONArray()
        for (r in rules) {
            arr.put(JSONObject().apply {
                put("id", r.id)
                put("name", r.name)
                put("metric", r.metric.name)
                put("op", r.operator.name)
                put("threshold", r.threshold.toDouble())
                put("cmd", r.actionCmd)
                put("val", r.actionVal)
                put("actionLabel", r.actionLabel)
                put("enabled", r.enabled)
                put("cooldownSec", r.cooldownSec)
                put("lastTriggeredMs", r.lastTriggeredMs)
                put("builtIn", r.builtIn)
            })
        }
        return arr.toString()
    }

    fun deserializeRules(raw: String): List<AutomationRule> {
        if (raw.isBlank()) return defaultRules()
        return runCatching {
            val arr = JSONArray(raw)
            val list = mutableListOf<AutomationRule>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val metric = runCatching { RuleMetric.valueOf(o.optString("metric")) }.getOrNull() ?: continue
                val op = runCatching { RuleOperator.valueOf(o.optString("op")) }.getOrNull() ?: continue
                list += AutomationRule(
                    id = o.optString("id", "rule_$i"),
                    name = o.optString("name", "Custom Rule"),
                    metric = metric,
                    operator = op,
                    threshold = o.optDouble("threshold", 0.0).toFloat(),
                    actionCmd = o.optString("cmd", "alert_only"),
                    actionVal = o.optString("val", ""),
                    actionLabel = o.optString("actionLabel", "Action"),
                    enabled = o.optBoolean("enabled", true),
                    cooldownSec = o.optInt("cooldownSec", 300).coerceIn(30, 86400),
                    lastTriggeredMs = o.optLong("lastTriggeredMs", 0L),
                    builtIn = o.optBoolean("builtIn", false)
                )
            }
            if (list.isEmpty()) defaultRules() else list
        }.getOrElse { defaultRules() }
    }

    fun evaluate(
        rules: List<AutomationRule>,
        telemetry: MayaTelemetry,
        nowMs: Long,
        hourOfDay: Int
    ): Pair<List<AutomationRule>, List<RuleTrigger>> {
        val triggers = mutableListOf<RuleTrigger>()
        val updated = rules.map { rule ->
            if (!rule.enabled) return@map rule
            if (rule.lastTriggeredMs > 0L && (nowMs - rule.lastTriggeredMs) < rule.cooldownSec * 1000L) {
                return@map rule
            }
            if (rule.metric == RuleMetric.PROBE_TEMP && !telemetry.probeValid) {
                return@map rule
            }

            val currentVal = when (rule.metric) {
                RuleMetric.AIR_TEMP -> telemetry.airTempC
                RuleMetric.HUMIDITY -> telemetry.humidityPct
                RuleMetric.PROBE_TEMP -> telemetry.probeTempC
                RuleMetric.MOLD_RISK -> telemetry.moldRiskScore.toFloat()
                RuleMetric.ANOMALY_SCORE -> telemetry.anomalyScore.toFloat()
                RuleMetric.IDLE_SEC -> telemetry.idleSec.toFloat()
                RuleMetric.NIGHT_HOURS -> if (hourOfDay >= 22 || hourOfDay < 7) 1f else 0f
            }

            val matched = when (rule.operator) {
                RuleOperator.GTE -> currentVal >= rule.threshold
                RuleOperator.LTE -> currentVal <= rule.threshold
            }
            if (!matched) return@map rule

            // Safety & idempotency guards: never mute during an active intruder alarm, and skip redundant state commands
            if (rule.actionCmd == "mute" && rule.actionVal == "1" && (telemetry.alarm || telemetry.muted)) {
                return@map rule
            }
            if (rule.actionCmd == "gain_mode" && telemetry.gainMode.id.toString() == rule.actionVal) {
                return@map rule
            }
            if (rule.actionCmd == "mode" && telemetry.mode.id.toString() == rule.actionVal) {
                return@map rule
            }

            val firedRule = rule.copy(lastTriggeredMs = nowMs)
            val calls = if (rule.actionCmd == "alert_only") {
                emptyList()
            } else {
                listOf(BrainToolCall(rule.actionCmd, rule.actionVal, rule.actionLabel))
            }
            val severity = when {
                rule.metric == RuleMetric.ANOMALY_SCORE || rule.metric == RuleMetric.MOLD_RISK -> EventSeverity.WARN
                calls.isNotEmpty() -> EventSeverity.ACTION
                else -> EventSeverity.INFO
            }
            val event = IntelligenceEvent(
                id = eventIdGen.incrementAndGet(),
                timestampMs = nowMs,
                severity = severity,
                tag = "RULE",
                title = rule.name,
                detail = "${rule.metric.label} (${"%.1f".format(currentVal)}${rule.metric.unit}) -> ${rule.actionLabel}"
            )
            triggers += RuleTrigger(firedRule, calls, event)
            firedRule
        }
        return updated to triggers
    }
}
