package com.maya.sentinel.ai

import com.maya.sentinel.data.MayaHistoryPoint
import com.maya.sentinel.data.MayaMode
import com.maya.sentinel.data.MayaTelemetry
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Pure-Kotlin fallback edge-AI predictor.
 * Computes 30-min climate trend, Newton's Law drink ETA, mold/condensation risk,
 * and Z-score anomalies from history whenever connected to v3.0.0 firmware.
 */
object MayaLocalPredictor {
    fun computeMoldRisk(tempC: Float, humPct: Float, dewPointC: Float): Int {
        if (!tempC.isFinite() || !humPct.isFinite()) return 0
        var risk = 0f
        if (humPct > 60f) risk += (humPct - 60f) * 1.9f
        val margin = tempC - dewPointC
        if (margin < 5f) risk += (5f - margin) * 8f
        if (tempC in 18f..32f && humPct >= 65f) risk += 10f
        return risk.roundToInt().coerceIn(0, 100)
    }

    fun computeLinearTrend(history: List<MayaHistoryPoint>, currentTempC: Float): Pair<Float, Float> {
        val valid = history.filter { (it.flags and 0x01) != 0 || it.flags == 0 }
        if (valid.size < 4) return 0f to currentTempC

        val baseTs = valid.first().tsSec
        val lastTs = valid.last().tsSec
        if (lastTs - baseTs < 60L) return 0f to currentTempC

        var sumX = 0.0
        var sumY = 0.0
        var sumXX = 0.0
        var sumXY = 0.0
        for (p in valid) {
            val xHr = (p.tsSec - baseTs).toDouble() / 3600.0
            val yC = p.airTempC.toDouble()
            sumX += xHr
            sumY += yC
            sumXX += xHr * xHr
            sumXY += xHr * yC
        }

        val n = valid.size.toDouble()
        val denom = n * sumXX - sumX * sumX
        if (abs(denom) < 1e-6) return 0f to currentTempC

        val slope = (((n * sumXY - sumX * sumY) / denom).toFloat()).coerceIn(-12f, 12f)
        val pred30m = (currentTempC + slope * 0.5f).coerceIn(-20f, 70f)
        return slope to pred30m
    }

    fun computeAnomaly(current: MayaTelemetry, history: List<MayaHistoryPoint>): Pair<Int, String> {
        val dewMargin = current.airTempC - current.dewPointC
        if (history.size < 8) {
            return if (dewMargin <= 2.5f) 72 to "CONDENSATION_RISK" else 0 to "NOMINAL"
        }

        val baseline = history.dropLast(1).takeLast(30)
        val meanT = baseline.map { it.airTempC.toDouble() }.average()
        val meanH = baseline.map { it.humidityPct.toDouble() }.average()
        val varT = baseline.map { (it.airTempC - meanT) * (it.airTempC - meanT) }.average()
        val varH = baseline.map { (it.humidityPct - meanH) * (it.humidityPct - meanH) }.average()

        val stdT = max(sqrt(varT), 0.45)
        val stdH = max(sqrt(varH), 2.0)
        val zT = (current.airTempC - meanT) / stdT
        val zH = (current.humidityPct - meanH) / stdH

        val maxZ = max(abs(zT), abs(zH))
        var score = ((maxZ - 1.5) * 28.0).roundToInt().coerceIn(0, 100)
        var label = "NOMINAL"

        if (dewMargin <= 2.5f && score < 70) {
            score = 72
            label = "CONDENSATION_RISK"
        } else if (score >= 45) {
            label = if (abs(zT) >= abs(zH)) {
                if (zT >= 0) "RAPID_HEAT_SPIKE" else "RAPID_COOL_DROP"
            } else {
                if (zH >= 0) "HUMIDITY_SURGE" else "RAPID_DRY_DROP"
            }
        }
        return score to label
    }

    fun computeNewtonEtaSec(
        probeTempC: Float,
        airTempC: Float,
        targetC: Float,
        rateCPerMin: Float
    ): Int {
        if (!probeTempC.isFinite() || !airTempC.isFinite()) return -1
        if (probeTempC <= targetC && probeTempC >= targetC - 4f) return 0
        if (probeTempC <= targetC || targetC <= airTempC + 1f) return -1
        if (rateCPerMin >= -0.05f) return -1

        val excess = probeTempC - airTempC
        if (excess <= 1f) return -1
        val kPerMin = (-rateCPerMin / excess).coerceIn(0.004f, 0.8f)
        val etaMin = ln((probeTempC - airTempC) / (targetC - airTempC)) / kPerMin
        return (etaMin * 60f).roundToInt().coerceIn(1, 7200)
    }

    fun enrichTelemetry(t: MayaTelemetry, history: List<MayaHistoryPoint>): MayaTelemetry {
        if (t.hasEdgeAiMetrics) return t

        val (slopeHr, pred30m) = computeLinearTrend(history, t.airTempC)
        val mold = computeMoldRisk(t.airTempC, t.humidityPct, t.dewPointC)
        val (anomScore, anomLabel) = computeAnomaly(t, history)
        val etaSec = if (t.probeValid) {
            computeNewtonEtaSec(t.probeTempC, t.airTempC, t.settings.coffeeTarget, t.probeRateCPerMin)
        } else -1

        val trend = when {
            slopeHr >= 0.45f -> "RISING"
            slopeHr <= -0.45f -> "FALLING"
            else -> "STABLE"
        }

        val presence = when {
            t.motion || t.idleSec < 20L -> "ACTIVE_DESK"
            t.idleSec < 180L -> "SETTLED"
            t.idleSec < 600L -> "LEAVING"
            else -> "VACANT"
        }

        val autoArmEta = if (t.mode == MayaMode.AUTO && t.idleSec < t.settings.autoArmSec) {
            (t.settings.autoArmSec - t.idleSec).toInt()
        } else -1

        return t.copy(
            probeEtaSec = etaSec,
            airSlopeCPerHr = slopeHr,
            predTemp30m = pred30m,
            moldRiskScore = mold,
            anomalyScore = anomScore,
            anomalyLabel = anomLabel,
            presenceState = presence,
            autoArmEtaSec = autoArmEta,
            thermalTrend = trend
        )
    }

    fun forecastCurve(currentTempC: Float, predTemp30m: Float, steps: Int = 6): List<Float> {
        if (steps <= 1) return listOf(currentTempC, predTemp30m)
        return (0..steps).map { idx ->
            val frac = idx.toFloat() / steps
            currentTempC + (predTemp30m - currentTempC) * frac
        }
    }
}
