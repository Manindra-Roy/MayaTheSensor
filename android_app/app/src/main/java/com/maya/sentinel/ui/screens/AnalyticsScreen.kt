package com.maya.sentinel.ui.screens

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maya.sentinel.data.MayaHistoryPoint
import com.maya.sentinel.data.MayaTelemetry
import com.maya.sentinel.ui.components.MayaTileChamferShape
import com.maya.sentinel.ui.components.ObsidianGlassCard
import com.maya.sentinel.ui.components.SectionHeader
import com.maya.sentinel.ui.components.StatusChip
import com.maya.sentinel.ui.components.TelemetryChartCanvas
import com.maya.sentinel.ui.theme.LocalMayaColors
import com.maya.sentinel.ui.theme.MayaColors
import com.maya.sentinel.ui.theme.TabularNumStyle

@Composable
fun AnalyticsScreen(
    telemetry: MayaTelemetry,
    history: List<MayaHistoryPoint>,
    hasLiveData: Boolean = true,
    onSyncHistory: () -> Unit
) {
    val airMin = history.minOfOrNull { it.airTempC }
    val airMax = history.maxOfOrNull { it.airTempC }
    val humAvg = if (history.isNotEmpty()) history.map { it.humidityPct }.average().toFloat() else null

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 114.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Card 1: Digital Storage Scope
        item {
            ObsidianGlassCard {
                SectionHeader(
                    title = "DIGITAL STORAGE SCOPE",
                    codeTag = "SCP//01",
                    icon = Icons.AutoMirrored.Rounded.ShowChart,
                    accent = MayaColors.AccentCyanBright,
                    trailing = {
                        StatusChip(
                            text = "SYNC",
                            color = MayaColors.AccentCyanBright,
                            modifier = Modifier.clickable(onClick = onSyncHistory)
                        )
                    }
                )
                Spacer(Modifier.height(12.dp))

                TelemetryChartCanvas(
                    history = history,
                    predTemp30m = if (hasLiveData) telemetry.predTemp30m else null,
                    airSlopeCPerHr = telemetry.airSlopeCPerHr
                )

                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min)
                        .clip(MayaTileChamferShape)
                        .background(MayaColors.GlassSurface2)
                        .border(0.85.dp, MayaColors.HairlineBorder, MayaTileChamferShape)
                        .padding(vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SummaryStatCol(
                        label = "AIR MIN / MAX",
                        value = if (airMin != null && airMax != null) "${"%.1f".format(airMin)} / ${"%.1f".format(airMax)}°" else "-- / --",
                        valueColor = MayaColors.AccentCyanBright,
                        modifier = Modifier.weight(1.25f)
                    )
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .fillMaxHeight()
                            .background(MayaColors.SubtleDivider)
                    )
                    SummaryStatCol(
                        label = "RH AVG",
                        value = if (humAvg != null) "${"%.1f".format(humAvg)}%" else "--%",
                        valueColor = MayaColors.AccentEmerald,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .fillMaxHeight()
                            .background(MayaColors.SubtleDivider)
                    )
                    SummaryStatCol(
                        label = "SAMPLES",
                        value = "${history.size}",
                        valueColor = MayaColors.TextPrimary,
                        modifier = Modifier.weight(0.75f)
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "DRAG ACROSS SCOPE FOR VERNIER TIMESTAMP READOUT",
                    color = MayaColors.TextDim,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.5.sp,
                    letterSpacing = 0.4.sp
                )
            }
        }

        // Card 2: 2D Psychrometric Bio-Comfort Crosshair Map
        item {
            PsychrometricMapCard(telemetry = telemetry, history = history, hasLiveData = hasLiveData)
        }

        // Card 3: Environmental Physics Breakdown
        item {
            ObsidianGlassCard {
                SectionHeader(
                    title = "ENVIRONMENTAL PHYSICS",
                    codeTag = "PHY//03",
                    icon = Icons.Rounded.Science,
                    accent = MayaColors.AccentIndigo,
                    trailing = {
                        StatusChip(
                            text = if (hasLiveData) "LIVE" else "STANDBY",
                            color = if (hasLiveData) MayaColors.AccentCyanBright else MayaColors.TextMuted,
                            showDot = hasLiveData
                        )
                    }
                )
                Spacer(Modifier.height(10.dp))

                PhysicsRow(
                    "Apparent Temp (Heat Index)",
                    if (hasLiveData) "${"%.1f".format(telemetry.heatIndexC)}°C" else "--",
                    if (hasLiveData) MayaColors.AccentCyanBright else MayaColors.TextMuted
                )
                PhysicsRow(
                    "Dew Point Condensation",
                    if (hasLiveData) "${"%.1f".format(telemetry.dewPointC)}°C" else "--",
                    if (hasLiveData) MayaColors.AccentEmerald else MayaColors.TextMuted
                )
                PhysicsRow(
                    "Probe Thermal Delta (ΔT)",
                    if (hasLiveData) "${if (telemetry.tempDeltaC >= 0) "+" else ""}${"%.1f".format(telemetry.tempDeltaC)}°C" else "--",
                    if (hasLiveData) MayaColors.SignalOrange else MayaColors.TextMuted
                )
                PhysicsRow(
                    "Probe Cooling Rate (dT/dt)",
                    if (hasLiveData) "${if (telemetry.probeRateCPerMin >= 0) "+" else ""}${"%.2f".format(telemetry.probeRateCPerMin)}°C/m" else "--",
                    if (hasLiveData) MayaColors.AccentYellow else MayaColors.TextMuted
                )
                PhysicsRow(
                    "Motion Events / Room Idle",
                    if (hasLiveData) "${telemetry.motionCount} / ${telemetry.idleSec}s" else "--",
                    if (hasLiveData) MayaColors.TextPrimary else MayaColors.TextMuted,
                    showDivider = false
                )
            }
        }
    }
}

@Composable
private fun PsychrometricMapCard(
    telemetry: MayaTelemetry,
    history: List<MayaHistoryPoint>,
    hasLiveData: Boolean
) {
    val inOptimal = telemetry.airTempC in 20f..27f && telemetry.humidityPct in 35f..65f
    val zoneStatus = when {
        !hasLiveData -> "AWAITING LINK"
        inOptimal -> "OPTIMAL ZONE"
        telemetry.airTempC > 27f && telemetry.humidityPct > 65f -> "MUGGY / WARM"
        telemetry.airTempC > 27f -> "WARM ZONE"
        telemetry.airTempC < 20f -> "COOL ZONE"
        telemetry.humidityPct > 65f -> "HUMID ZONE"
        else -> "DRY ZONE"
    }
    val reticleColor = when {
        !hasLiveData -> MayaColors.TextMuted
        inOptimal -> MayaColors.AccentEmerald
        else -> MayaColors.SignalOrange
    }

    val pulseAnim = rememberInfiniteTransition(label = "psyPulse")
    val pulseR by pulseAnim.animateFloat(
        initialValue = 6f,
        targetValue = 18f,
        animationSpec = infiniteRepeatable(tween(1300), RepeatMode.Restart),
        label = "reticleRing"
    )
    val pulseAlpha by pulseAnim.animateFloat(
        initialValue = 0.7f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(tween(1300), RepeatMode.Restart),
        label = "reticleAlpha"
    )

    val mapShape = CutCornerShape(topStart = 5.dp, topEnd = 15.dp, bottomEnd = 5.dp, bottomStart = 15.dp)

    ObsidianGlassCard(accentGlow = if (hasLiveData) reticleColor else null) {
        SectionHeader(
            title = "PSYCHROMETRIC COMFORT RADAR",
            codeTag = "BIO//02",
            icon = Icons.Rounded.Radar,
            accent = reticleColor,
            trailing = {
                StatusChip(
                    text = zoneStatus,
                    color = reticleColor,
                    showDot = hasLiveData
                )
            }
        )
        Spacer(Modifier.height(10.dp))

        val palette = LocalMayaColors.current
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(170.dp)
                .clip(mapShape)
                .background(palette.ScopeBg)
                .border(0.85.dp, palette.ScopeBorder, mapShape)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val pad = 18.dp.toPx()
                val w = size.width - pad * 2f
                val h = size.height - pad * 2f

                fun mapPt(temp: Float, hum: Float): Offset {
                    val nx = ((temp - 10f) / 30f).coerceIn(0f, 1f)
                    val ny = 1f - (hum / 100f).coerceIn(0f, 1f)
                    return Offset(pad + nx * w, pad + ny * h)
                }

                // Grid lines (10°, 20°, 30°, 40° vertical; 25%, 50%, 75% horizontal)
                val dash = PathEffect.dashPathEffect(floatArrayOf(5f, 5f))
                listOf(10f, 20f, 30f, 40f).forEach { t ->
                    val x = mapPt(t, 50f).x
                    drawLine(palette.ScopeGridH, Offset(x, pad), Offset(x, size.height - pad), 0.75.dp.toPx(), pathEffect = dash)
                }
                listOf(25f, 50f, 75f).forEach { rh ->
                    val y = mapPt(25f, rh).y
                    drawLine(palette.ScopeGridH, Offset(pad, y), Offset(size.width - pad, y), 0.75.dp.toPx(), pathEffect = dash)
                }

                // Optimal Comfort Zone box (20..27°C, 35..65% RH)
                val topLeft = mapPt(20f, 65f)
                val botRight = mapPt(27f, 35f)
                val boxSize = Size(botRight.x - topLeft.x, botRight.y - topLeft.y)
                drawRect(
                    color = palette.AccentEmerald.copy(alpha = if (hasLiveData) 0.13f else 0.07f),
                    topLeft = topLeft,
                    size = boxSize
                )
                drawRect(
                    color = palette.AccentEmerald.copy(alpha = if (hasLiveData) 0.45f else 0.25f),
                    topLeft = topLeft,
                    size = boxSize,
                    style = Stroke(width = 1.dp.toPx(), pathEffect = dash)
                )

                if (hasLiveData) {
                    // Historical comet trail
                    if (history.size > 1) {
                        val pts = history.takeLast(24)
                        pts.forEachIndexed { idx, pt ->
                            val frac = (idx + 1).toFloat() / pts.size
                            val pos = mapPt(pt.airTempC, pt.humidityPct)
                            drawCircle(
                                color = palette.AccentCyanBright.copy(alpha = frac * 0.45f),
                                radius = (1.5f + frac * 1.5f).dp.toPx(),
                                center = pos
                            )
                        }
                    }

                    // Live coordinate crosshair reticle
                    val live = mapPt(telemetry.airTempC, telemetry.humidityPct)
                    drawLine(reticleColor.copy(alpha = 0.45f), Offset(pad, live.y), Offset(size.width - pad, live.y), 0.9.dp.toPx(), pathEffect = dash)
                    drawLine(reticleColor.copy(alpha = 0.45f), Offset(live.x, pad), Offset(live.x, size.height - pad), 0.9.dp.toPx(), pathEffect = dash)
                    drawCircle(reticleColor.copy(alpha = pulseAlpha), pulseR.dp.toPx(), live, style = Stroke(1.3.dp.toPx()))
                    drawCircle(reticleColor.copy(alpha = 0.25f), 8.dp.toPx(), live)
                    drawCircle(reticleColor, 4.dp.toPx(), live)
                }
            }

            if (!hasLiveData) {
                Text(
                    text = "STANDBY // CONNECT DEVICE FOR BIO-MAP",
                    color = MayaColors.TextMuted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            Text(
                text = "OPTIMAL 20–27°C / 35–65%",
                color = MayaColors.AccentEmerald.copy(alpha = 0.85f),
                fontFamily = FontFamily.Monospace,
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 10.dp, top = 6.dp)
            )
            Text(
                text = "TEMP 10°→40°C",
                color = MayaColors.TextDim,
                fontFamily = FontFamily.Monospace,
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 10.dp, bottom = 5.dp)
            )
        }

        Spacer(Modifier.height(10.dp))
        Text(
            text = if (hasLiveData) {
                "${"%.1f".format(telemetry.airTempC)}°C × ${"%.0f".format(telemetry.humidityPct)}% RH • $zoneStatus"
            } else {
                "--.-°C × --% RH • AWAITING TELEMETRY"
            },
            style = TabularNumStyle.copy(
                color = if (hasLiveData) MayaColors.TextSecondary else MayaColors.TextMuted,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        )
    }
}

@Composable
private fun SummaryStatCol(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(horizontal = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            color = MayaColors.TextMuted,
            fontFamily = FontFamily.Monospace,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.5.sp,
            maxLines = 1
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = value,
            style = TabularNumStyle.copy(
                color = valueColor,
                fontFamily = FontFamily.Monospace,
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PhysicsRow(
    label: String,
    value: String,
    valueColor: Color,
    showDivider: Boolean = true
) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                color = MayaColors.TextSecondary,
                fontSize = 12.5.sp,
                modifier = Modifier.weight(1f)
            )
            Box(
                modifier = Modifier
                    .clip(CutCornerShape(topStart = 2.dp, topEnd = 7.dp, bottomEnd = 2.dp, bottomStart = 7.dp))
                    .background(MayaColors.SubtleSurface)
                    .padding(horizontal = 9.dp, vertical = 4.dp)
            ) {
                Text(
                    text = value,
                    style = TabularNumStyle.copy(
                        color = valueColor,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
        }
        if (showDivider) {
            HorizontalDivider(color = MayaColors.SubtleDivider)
        }
    }
}
