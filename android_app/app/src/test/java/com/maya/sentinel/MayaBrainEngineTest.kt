package com.maya.sentinel

import com.maya.sentinel.ai.MayaBrainEngine
import com.maya.sentinel.ai.MayaGeminiClient
import com.maya.sentinel.data.MayaTelemetry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MayaBrainEngineTest {
    @Test
    fun processOffline_extractsMultiIntentHardwareCommands() {
        val res = MayaBrainEngine.processOffline(
            prompt = "Arm sentinel and set volume to 35%",
            telemetry = MayaTelemetry(),
            hasLiveData = true,
            rulesCount = 3
        )
        assertEquals("LOCAL EDGE", res.engineTag)
        assertEquals(2, res.toolCalls.size)
        assertEquals("mode", res.toolCalls[0].cmd)
        assertEquals("1", res.toolCalls[0].value)
        assertEquals("volume", res.toolCalls[1].cmd)
        assertEquals("35", res.toolCalls[1].value)
    }

    @Test
    fun processOffline_parsesCoffeeTargetAndAnalyticalQueries() {
        val targetCmd = MayaBrainEngine.processOffline(
            prompt = "Set coffee target to 62",
            telemetry = MayaTelemetry(),
            hasLiveData = true,
            rulesCount = 3
        )
        assertEquals(1, targetCmd.toolCalls.size)
        assertEquals("set_coffee_target", targetCmd.toolCalls[0].cmd)
        assertEquals("62", targetCmd.toolCalls[0].value)

        val etaQuery = MayaBrainEngine.processOffline(
            prompt = "What is my coffee ETA?",
            telemetry = MayaTelemetry(probeValid = true, probeTempC = 66f, probeEtaSec = 195),
            hasLiveData = true,
            rulesCount = 3
        )
        assertTrue(etaQuery.toolCalls.isEmpty())
        assertTrue(etaQuery.reply.contains("3m 15s"))
    }

    @Test
    fun geminiClient_buildSystemContext_omitsDefaultTelemetryWhenOffline() {
        val ctx = MayaGeminiClient().buildSystemContext(
            t = MayaTelemetry(),
            hasLiveData = false,
            activeRulesCount = 3
        )
        assertTrue(ctx.contains("OFFLINE"))
        assertFalse(ctx.contains("25.0C"))
        assertFalse(ctx.contains("50.0%"))
        assertFalse(ctx.contains("Comfort: 90%"))
    }
}
