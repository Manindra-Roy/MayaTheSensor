package com.maya.sentinel

import com.maya.sentinel.ai.MayaAutomationEngine
import com.maya.sentinel.data.GainMode
import com.maya.sentinel.data.MayaTelemetry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MayaAutomationEngineTest {
    @Test
    fun evaluate_respectsCooldownHysteresisAndSerializesCleanly() {
        val rules = MayaAutomationEngine.defaultRules()
        val hotTelemetry = MayaTelemetry(airTempC = 36.0f, moldRiskScore = 72)

        val (afterFirst, triggers1) = MayaAutomationEngine.evaluate(rules, hotTelemetry, nowMs = 1_000_000L, hourOfDay = 14)
        assertTrue(triggers1.any { it.updatedRule.id == "heatwave_guard" })
        assertTrue(triggers1.any { it.updatedRule.id == "mold_coach" })

        // Within cooldown (30s later) -> should NOT re-trigger
        val (_, triggers2) = MayaAutomationEngine.evaluate(afterFirst, hotTelemetry, nowMs = 1_030_000L, hourOfDay = 14)
        assertTrue(triggers2.none { it.updatedRule.id == "heatwave_guard" })

        // Serialization roundtrip
        val json = MayaAutomationEngine.serializeRules(afterFirst)
        val restored = MayaAutomationEngine.deserializeRules(json)
        assertEquals(afterFirst.size, restored.size)
        assertEquals(afterFirst[1].lastTriggeredMs, restored[1].lastTriggeredMs)
    }

    @Test
    fun evaluate_blocksVacantMuteDuringActiveAlarmAndSkipsRedundantState() {
        val rules = MayaAutomationEngine.defaultRules().map {
            if (it.id == "vacant_mute") it.copy(enabled = true) else it
        }
        val alarmTelemetry = MayaTelemetry(
            idleSec = 900L,
            alarm = true,
            muted = false,
            gainMode = GainMode.SOFT_NIGHT
        )

        val (_, triggersAlarm) = MayaAutomationEngine.evaluate(rules, alarmTelemetry, nowMs = 2_000_000L, hourOfDay = 23)
        assertTrue(triggersAlarm.none { it.updatedRule.id == "vacant_mute" })
        assertTrue(triggersAlarm.none { it.updatedRule.id == "night_whisper" })

        val quietTelemetry = alarmTelemetry.copy(alarm = false)
        val (_, triggersQuiet) = MayaAutomationEngine.evaluate(rules, quietTelemetry, nowMs = 2_100_000L, hourOfDay = 23)
        assertTrue(triggersQuiet.any { it.updatedRule.id == "vacant_mute" })
    }
}
