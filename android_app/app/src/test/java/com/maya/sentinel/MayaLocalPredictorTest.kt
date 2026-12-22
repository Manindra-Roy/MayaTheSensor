package com.maya.sentinel

import com.maya.sentinel.ai.MayaLocalPredictor
import com.maya.sentinel.data.MayaHistoryPoint
import com.maya.sentinel.data.MayaTelemetry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MayaLocalPredictorTest {
    @Test
    fun moldRisk_scalesWithHighHumidityAndTightDewMargin() {
        val dry = MayaLocalPredictor.computeMoldRisk(24f, 40f, 9f)
        val humid = MayaLocalPredictor.computeMoldRisk(25f, 82f, 21.7f)
        assertEquals(0, dry)
        assertTrue(humid >= 60)
    }

    @Test
    fun linearTrend_detectsRisingSlopeAndProjects30m() {
        val hist = (0..5).map { i ->
            MayaHistoryPoint(
                tsSec = i * 300L, // every 5 min -> 25 min total
                airTempC = 24.0f + i * 0.5f, // +6.0 C/hr
                humidityPct = 50f,
                probeTempC = 24f,
                flags = 1
            )
        }
        val (slopeHr, pred30m) = MayaLocalPredictor.computeLinearTrend(hist, 26.5f)
        assertEquals(6.0f, slopeHr, 0.1f)
        assertEquals(29.5f, pred30m, 0.1f)
    }

    @Test
    fun anomalyDetector_flagsHeatSpikeOverStableBaseline() {
        val baseline = (0..11).map { i ->
            MayaHistoryPoint(i * 30L, 24.0f + (i % 2) * 0.1f, 50f, 24f, 1)
        } + MayaHistoryPoint(360L, 32.5f, 50f, 24f, 1)

        val current = MayaTelemetry(airTempC = 32.5f, humidityPct = 50f, dewPointC = 21f)
        val (score, label) = MayaLocalPredictor.computeAnomaly(current, baseline)
        assertTrue(score >= 70)
        assertEquals("RAPID_HEAT_SPIKE", label)
    }

    @Test
    fun newtonCoolingEta_estimatesPositiveCountdownWhenCooling() {
        val eta = MayaLocalPredictor.computeNewtonEtaSec(
            probeTempC = 70f,
            airTempC = 25f,
            targetC = 58f,
            rateCPerMin = -2.2f
        )
        assertTrue(eta in 180..720)
        assertEquals(0, MayaLocalPredictor.computeNewtonEtaSec(57.5f, 25f, 58f, -0.5f))
    }
}
