package com.maya.sentinel.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.DeviceThermostat
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maya.sentinel.data.ConnectionSource
import com.maya.sentinel.data.MayaMode
import com.maya.sentinel.data.MayaTelemetry
import com.maya.sentinel.ui.components.MayaTileChamferShape
import com.maya.sentinel.ui.components.ObsidianGlassCard
import com.maya.sentinel.ui.components.OledMirrorCanvas
import com.maya.sentinel.ui.components.SectionHeader
import com.maya.sentinel.ui.components.StatusChip
import com.maya.sentinel.ui.theme.LocalMayaColors
import com.maya.sentinel.ui.theme.MayaColors
import com.maya.sentinel.ui.theme.TabularNumStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private enum class SensorGaugeKind {
    THERMAL_RULER,
    HUMIDITY_WAVE,
    PROBE_TARGET,
    RADAR_SONAR
}

@Composable
fun OverviewScreen(
    telemetry: MayaTelemetry,
    hasLiveData: Boolean = true,
    connectionSource: ConnectionSource = ConnectionSource.OFFLINE,
    isDiscovering: Boolean = false,
    isRefreshing: Boolean = false,
    onTapGreet: () -> Unit,
    onDisarm: () -> Unit,
    onSelectMode: (MayaMode) -> Unit,
    onOpenBrain: () -> Unit = {},
    onOpenAnalytics: () -> Unit,
    onAutoDiscover: () -> Unit = {},
    onOpenSystem: () -> Unit = {}
) {
    val haptics = LocalHapticFeedback.current
    val palette = LocalMayaColors.current

    val infTransition = rememberInfiniteTransition(label = "overviewAnim")
    val animPhase by infTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "overviewPhase"
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 114.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Intruder Alert Takeover Banner
        item {
            AnimatedVisibility(visible = hasLiveData && telemetry.alarm) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MayaTileChamferShape)
                        .background(Brush.linearGradient(listOf(Color(0xEBBE123C), Color(0xEBFF3366))))
                        .border(0.9.dp, Color(0xAAFCA5A5), MayaTileChamferShape)
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(26.dp)
                        )
                        Column {
                            Text(
                                text = "INTRUDER MOTION DETECTED",
                                color = Color.White,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Black
                            )
                            Text(
                                text = "HC-SR501 radar triggered in Sentinel Mode",
                                color = Color.White.copy(alpha = 0.88f),
                                fontSize = 11.sp
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onDisarm()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFFBE123C)),
                        shape = RoundedCornerShape(6.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text("DISARM", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp)
                    }
                }
            }
        }

        // Hero Interactive Orbital Sentinel Core + Neural Insight Waveform Bar + Quick Connect Strip
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OledMirrorCanvas(
                    telemetry = telemetry,
                    onTapGreet = onTapGreet,
                    hasLiveData = hasLiveData
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MayaTileChamferShape)
                        .background(
                            Brush.verticalGradient(
                                listOf(MayaColors.SurfaceTop, MayaColors.SurfaceBottom)
                            )
                        )
                        .border(0.85.dp, MayaColors.HairlineBorder, MayaTileChamferShape)
                        .padding(horizontal = 13.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(11.dp)
                ) {
                    // 7-bar neural equalizer (live waveform only when connected)
                    Canvas(
                        modifier = Modifier
                            .width(26.dp)
                            .height(20.dp)
                    ) {
                        val bars = 7
                        val gap = 1.8.dp.toPx()
                        val bw = (size.width - gap * (bars - 1)) / bars
                        for (i in 0 until bars) {
                            val normH = if (hasLiveData) {
                                0.28f + 0.72f * (0.5f + 0.5f * sin(animPhase * 2f + i * 0.9f))
                            } else {
                                0.22f
                            }
                            val bh = size.height * normH
                            val top = (size.height - bh) / 2f
                            val c = if (!hasLiveData) palette.SubtleTrack
                            else if (i % 2 == 0) palette.AccentCyanBright else palette.SignalOrange
                            drawRoundRect(
                                color = c,
                                topLeft = Offset(i * (bw + gap), top),
                                size = Size(bw, bh),
                                cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx())
                            )
                        }
                    }

                    val displayInsight = when {
                        hasLiveData -> telemetry.insight
                        isRefreshing || isDiscovering -> "Searching for M.A.Y.A. Sentinel..."
                        else -> "Device offline — tap SCAN or open 05 SYS to connect ESP32."
                    }
                    Text(
                        text = buildAnnotatedString {
                            withStyle(
                                SpanStyle(
                                    color = MayaColors.SignalOrange,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 11.sp
                                )
                            ) {
                                append("AI // ")
                            }
                            withStyle(
                                SpanStyle(
                                    color = MayaColors.TextSecondary,
                                    fontSize = 12.5.sp
                                )
                            ) {
                                append(displayInsight)
                            }
                        },
                        lineHeight = 17.sp,
                        modifier = Modifier.weight(1f)
                    )
                    StatusChip(
                        text = "BRAIN →",
                        color = MayaColors.AccentIndigo,
                        modifier = Modifier.clickable(onClick = onOpenBrain)
                    )
                }

                // Predictive Edge Intelligence Ribbon
                if (hasLiveData) {
                    val etaTag = when {
                        telemetry.probeValid && telemetry.probeEtaSec == 0 -> "READY!"
                        telemetry.probeValid && telemetry.probeEtaSec > 0 -> "${telemetry.probeEtaSec / 60}m"
                        else -> "${telemetry.occupancyPct}% OCC"
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MayaTileChamferShape)
                            .background(MayaColors.GlassSurface2)
                            .border(0.85.dp, MayaColors.HairlineBorder, MayaTileChamferShape)
                            .clickable(onClick = onOpenBrain)
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "30M ${"%.1f".format(telemetry.predTemp30m)}°",
                            color = MayaColors.AccentCyanBright,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "MOLD ${telemetry.moldRiskScore}%",
                            color = if (telemetry.moldRiskScore >= 65) MayaColors.SignalOrange else MayaColors.AccentEmerald,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "ANOM ${telemetry.anomalyScore}%",
                            color = if (telemetry.anomalyScore >= 70) MayaColors.AccentRose else MayaColors.TextSecondary,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (telemetry.probeValid && telemetry.probeEtaSec >= 0) "ETA $etaTag" else etaTag,
                            color = MayaColors.AccentYellow,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Quick Connect Strip when no telemetry has been received yet
                AnimatedVisibility(visible = !hasLiveData && connectionSource == ConnectionSource.OFFLINE) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MayaTileChamferShape)
                            .background(MayaColors.GlassSurface2)
                            .border(0.85.dp, MayaColors.SignalOrange.copy(alpha = 0.38f), MayaTileChamferShape)
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Radar,
                                contentDescription = null,
                                tint = MayaColors.SignalOrange,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "OFFLINE // NO DEVICE LINK",
                                color = MayaColors.TextSecondary,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            StatusChip(
                                text = if (isDiscovering) "SCAN..." else "SCAN",
                                color = MayaColors.AccentEmerald,
                                modifier = Modifier.clickable(enabled = !isDiscovering, onClick = onAutoDiscover)
                            )
                            StatusChip(
                                text = "SETUP →",
                                color = MayaColors.AccentCyanBright,
                                modifier = Modifier.clickable(onClick = onOpenSystem)
                            )
                        }
                    }
                }
            }
        }

        // 4-Sensor Bespoke Instrument Deck (2x2)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SensorInstrumentCard(
                        codeTag = "S01",
                        title = "AIR TEMP",
                        icon = Icons.Rounded.Thermostat,
                        accentColor = MayaColors.AccentCyanBright,
                        statusOk = hasLiveData && telemetry.dhtValid,
                        dotColorOverride = if (!hasLiveData) MayaColors.TextDim else null,
                        valueNumber = when {
                            !hasLiveData -> "--.-"
                            telemetry.dhtValid -> "%.1f".format(telemetry.airTempC)
                            else -> "ERR"
                        },
                        valueUnit = if (!hasLiveData || telemetry.dhtValid) "°C" else "",
                        valueColor = if (hasLiveData) MayaColors.TextPrimary else MayaColors.TextMuted,
                        subLabel = if (hasLiveData) "Feels ${"%.1f".format(telemetry.heatIndexC)}°C" else "Awaiting link...",
                        progress = if (hasLiveData && telemetry.dhtValid) (telemetry.airTempC / 45f) else 0f,
                        hasReading = hasLiveData && telemetry.dhtValid,
                        gaugeKind = SensorGaugeKind.THERMAL_RULER,
                        animPhase = animPhase,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                    SensorInstrumentCard(
                        codeTag = "S02",
                        title = "HUMIDITY",
                        icon = Icons.Rounded.WaterDrop,
                        accentColor = MayaColors.AccentEmerald,
                        statusOk = hasLiveData && telemetry.dhtValid,
                        dotColorOverride = if (!hasLiveData) MayaColors.TextDim else null,
                        valueNumber = when {
                            !hasLiveData -> "--.-"
                            telemetry.dhtValid -> "%.1f".format(telemetry.humidityPct)
                            else -> "ERR"
                        },
                        valueUnit = if (!hasLiveData || telemetry.dhtValid) "%" else "",
                        valueColor = if (hasLiveData) MayaColors.TextPrimary else MayaColors.TextMuted,
                        subLabel = if (hasLiveData) "Dew ${"%.1f".format(telemetry.dewPointC)}°C" else "Awaiting link...",
                        progress = if (hasLiveData && telemetry.dhtValid) (telemetry.humidityPct / 100f) else 0f,
                        hasReading = hasLiveData && telemetry.dhtValid,
                        gaugeKind = SensorGaugeKind.HUMIDITY_WAVE,
                        animPhase = animPhase,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SensorInstrumentCard(
                        codeTag = "S03",
                        title = "PROBE",
                        icon = Icons.Rounded.DeviceThermostat,
                        accentColor = MayaColors.AccentYellow,
                        statusOk = hasLiveData && telemetry.probeValid,
                        dotColorOverride = if (!hasLiveData) MayaColors.TextDim else null,
                        valueNumber = when {
                            !hasLiveData -> "--.-"
                            telemetry.probeValid -> "%.1f".format(telemetry.probeTempC)
                            else -> "N/A"
                        },
                        valueUnit = if (!hasLiveData || telemetry.probeValid) "°C" else "",
                        valueColor = if (hasLiveData) MayaColors.TextPrimary else MayaColors.TextMuted,
                        subLabel = if (hasLiveData) telemetry.drinkStatus else "Awaiting link...",
                        progress = if (hasLiveData && telemetry.probeValid) (telemetry.probeTempC / 90f) else 0f,
                        hasReading = hasLiveData && telemetry.probeValid,
                        targetMark = (telemetry.settings.coffeeTarget / 90f).coerceIn(0.15f, 0.9f),
                        gaugeKind = SensorGaugeKind.PROBE_TARGET,
                        animPhase = animPhase,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                    SensorInstrumentCard(
                        codeTag = "S04",
                        title = "RADAR",
                        icon = Icons.Rounded.Sensors,
                        accentColor = if (hasLiveData && telemetry.motion) MayaColors.SignalOrange else MayaColors.AccentIndigo,
                        statusOk = hasLiveData,
                        dotColorOverride = when {
                            !hasLiveData -> MayaColors.TextDim
                            telemetry.motion -> MayaColors.SignalOrange
                            else -> MayaColors.AccentEmerald
                        },
                        valueNumber = when {
                            !hasLiveData -> "STANDBY"
                            telemetry.motion -> "MOTION"
                            else -> "QUIET"
                        },
                        valueUnit = "",
                        valueColor = when {
                            !hasLiveData -> MayaColors.TextMuted
                            telemetry.motion -> MayaColors.SignalOrange
                            else -> MayaColors.TextPrimary
                        },
                        subLabel = if (hasLiveData) "${telemetry.motionCount} hits • ${telemetry.idleSec}s" else "Awaiting link...",
                        progress = if (hasLiveData && telemetry.motion) 1f else 0f,
                        hasReading = hasLiveData,
                        gaugeKind = SensorGaugeKind.RADAR_SONAR,
                        animPhase = animPhase,
                        motionActive = hasLiveData && telemetry.motion,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
            }
        }

        // Mechanical Latching Mode Deck
        item {
            ObsidianGlassCard {
                SectionHeader(
                    title = "OPERATING MATRIX",
                    codeTag = "MOD//01",
                    icon = Icons.Rounded.Shield,
                    accent = MayaColors.AccentCyanBright,
                    trailing = {
                        StatusChip(
                            text = if (hasLiveData) telemetry.mode.shortTag else "OFFLINE",
                            color = when {
                                !hasLiveData -> MayaColors.TextMuted
                                telemetry.mode == MayaMode.SENTINEL -> MayaColors.SignalOrange
                                else -> MayaColors.AccentCyanBright
                            },
                            showDot = hasLiveData
                        )
                    }
                )

                Spacer(Modifier.height(12.dp))

                val modes = listOf(
                    listOf(MayaMode.COMPANION to "M01", MayaMode.SENTINEL to "M02"),
                    listOf(MayaMode.LAB_PROBE to "M03", MayaMode.AUTO to "M04")
                )

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    modes.forEach { pair ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Max),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            pair.forEach { (mode, mCode) ->
                                val active = hasLiveData && telemetry.mode == mode
                                val isSentinel = mode == MayaMode.SENTINEL
                                val accent = if (isSentinel) MayaColors.SignalOrange else MayaColors.AccentCyanBright
                                val modeIcon = when (mode) {
                                    MayaMode.COMPANION -> Icons.Rounded.AutoAwesome
                                    MayaMode.SENTINEL -> Icons.Rounded.Shield
                                    MayaMode.LAB_PROBE -> Icons.Rounded.Science
                                    MayaMode.AUTO -> Icons.Rounded.AutoMode
                                }
                                val switchShape = CutCornerShape(
                                    topStart = 4.dp,
                                    topEnd = 14.dp,
                                    bottomEnd = 4.dp,
                                    bottomStart = 14.dp
                                )
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(switchShape)
                                        .background(
                                            if (active) {
                                                Brush.verticalGradient(
                                                    listOf(accent.copy(alpha = 0.16f), MayaColors.GlassSurface2)
                                                )
                                            } else {
                                                Brush.verticalGradient(listOf(MayaColors.GlassSurface2, MayaColors.GlassSurface2))
                                            }
                                        )
                                        .border(
                                            0.85.dp,
                                            if (active) accent.copy(alpha = 0.65f) else MayaColors.HairlineBorder,
                                            switchShape
                                        )
                                        .clickable {
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            onSelectMode(mode)
                                        }
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .width(26.dp)
                                                    .height(3.dp)
                                                    .clip(RoundedCornerShape(1.dp))
                                                    .background(if (active) accent else MayaColors.SubtleTrack)
                                            )
                                            Text(
                                                text = mCode,
                                                color = if (active) accent else MayaColors.TextDim,
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 9.5.sp,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                                        ) {
                                            Icon(
                                                imageVector = modeIcon,
                                                contentDescription = null,
                                                tint = if (active) accent else MayaColors.TextMuted,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = mode.label,
                                                color = MayaColors.TextPrimary,
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = mode.description,
                                        color = MayaColors.TextMuted,
                                        fontSize = 11.sp,
                                        lineHeight = 14.5.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Flight-Deck Telemetry Tape
        item {
            ObsidianGlassCard {
                SectionHeader(
                    title = "THERMAL PHYSICS",
                    codeTag = "VEC//02",
                    icon = Icons.AutoMirrored.Rounded.ShowChart,
                    accent = MayaColors.AccentCyanBright,
                    trailing = {
                        Text(
                            text = "SCOPE [→]",
                            color = MayaColors.AccentCyanBright,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(onClick = onOpenAnalytics)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min)
                        .clip(MayaTileChamferShape)
                        .background(MayaColors.GlassSurface2)
                        .border(0.85.dp, MayaColors.HairlineBorder, MayaTileChamferShape)
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MiniPhysicsCol(
                        label = "ΔT PROBE",
                        value = if (!hasLiveData) "--" else "${if (telemetry.tempDeltaC >= 0) "+" else ""}${"%.1f".format(telemetry.tempDeltaC)}°C",
                        color = if (hasLiveData) MayaColors.AccentCyanBright else MayaColors.TextMuted,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .fillMaxHeight()
                            .background(MayaColors.SubtleDivider)
                    )
                    MiniPhysicsCol(
                        label = "dT/dt",
                        value = if (!hasLiveData) "--" else "${if (telemetry.probeRateCPerMin >= 0) "+" else ""}${"%.2f".format(telemetry.probeRateCPerMin)}/m",
                        color = if (hasLiveData) MayaColors.AccentYellow else MayaColors.TextMuted,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .fillMaxHeight()
                            .background(MayaColors.SubtleDivider)
                    )
                    MiniPhysicsCol(
                        label = "DAC OUT",
                        value = if (!hasLiveData) "--" else if (telemetry.muted) "MUTED" else "${telemetry.volume}%",
                        color = when {
                            !hasLiveData -> MayaColors.TextMuted
                            telemetry.muted -> MayaColors.AccentRose
                            else -> MayaColors.AccentEmerald
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun SensorInstrumentCard(
    codeTag: String,
    title: String,
    icon: ImageVector,
    accentColor: Color,
    statusOk: Boolean,
    valueNumber: String,
    valueUnit: String,
    subLabel: String,
    progress: Float,
    gaugeKind: SensorGaugeKind,
    animPhase: Float,
    modifier: Modifier = Modifier,
    hasReading: Boolean = true,
    targetMark: Float = 0.64f,
    motionActive: Boolean = false,
    dotColorOverride: Color? = null,
    valueColor: Color = MayaColors.TextPrimary
) {
    val dotColor = dotColorOverride ?: if (statusOk) MayaColors.AccentEmerald else MayaColors.SignalOrange

    ObsidianGlassCard(
        modifier = modifier,
        accentGlow = if (hasReading) accentColor else null,
        contentPadding = 13.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = codeTag,
                    color = accentColor,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor.copy(alpha = 0.85f),
                    modifier = Modifier.size(13.5.dp)
                )
                Text(
                    text = title,
                    color = MayaColors.TextMuted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.7.sp
                )
            }
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(dotColor)
            )
        }

        Spacer(Modifier.height(10.dp))

        val annotatedValue = buildAnnotatedString {
            withStyle(
                SpanStyle(
                    color = valueColor,
                    fontSize = if (valueUnit.isEmpty()) 21.sp else 27.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.7).sp
                )
            ) {
                append(valueNumber)
            }
            if (valueUnit.isNotEmpty()) {
                withStyle(
                    SpanStyle(
                        color = MayaColors.TextMuted,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                ) {
                    append(valueUnit)
                }
            }
        }
        Text(
            text = annotatedValue,
            style = TabularNumStyle,
            maxLines = 1
        )

        Spacer(Modifier.height(2.dp))
        Text(
            text = subLabel,
            style = TabularNumStyle.copy(
                color = MayaColors.TextMuted,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Medium
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        Spacer(Modifier.height(10.dp))

        // Bespoke 32.dp Canvas Micro-Instrument (strictly reflects live sensor state)
        val palette = LocalMayaColors.current
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(32.dp)
        ) {
            when (gaugeKind) {
                SensorGaugeKind.THERMAL_RULER -> {
                    val ticks = 14
                    val gap = 3.dp.toPx()
                    val tw = (size.width - gap * (ticks - 1)) / ticks
                    val lit = if (hasReading) (progress.coerceIn(0f, 1f) * ticks).toInt().coerceAtLeast(1) else 0
                    for (i in 0 until ticks) {
                        val frac = i.toFloat() / (ticks - 1)
                        val barH = if (i % 4 == 0) size.height * 0.85f else size.height * 0.56f
                        val c = lerp(palette.AccentCyanBright, palette.SignalOrange, frac)
                        drawRoundRect(
                            color = if (i < lit) c else palette.SubtleTrack,
                            topLeft = Offset(i * (tw + gap), size.height - barH),
                            size = Size(tw, barH),
                            cornerRadius = CornerRadius(1.2.dp.toPx(), 1.2.dp.toPx())
                        )
                    }
                }
                SensorGaugeKind.HUMIDITY_WAVE -> {
                    drawLine(palette.SubtleTrack, Offset(0f, size.height - 1f), Offset(size.width, size.height - 1f), 1.dp.toPx())
                    if (hasReading) {
                        val level = progress.coerceIn(0.1f, 0.95f)
                        val baseY = size.height * (1f - level * 0.72f)
                        val wave1 = Path()
                        val wave2 = Path()
                        val steps = 32
                        for (i in 0..steps) {
                            val f = i.toFloat() / steps
                            val x = f * size.width
                            val y1 = baseY + sin(f * 3f * PI.toFloat() + animPhase) * 3.5.dp.toPx()
                            val y2 = baseY + 2.dp.toPx() + sin(f * 2.5f * PI.toFloat() - animPhase * 1.2f) * 2.8.dp.toPx()
                            if (i == 0) {
                                wave1.moveTo(x, y1)
                                wave2.moveTo(x, y2)
                            } else {
                                wave1.lineTo(x, y1)
                                wave2.lineTo(x, y2)
                            }
                        }
                        drawPath(wave2, palette.AccentCyanBright.copy(alpha = 0.35f), style = Stroke(1.4.dp.toPx(), cap = StrokeCap.Round))
                        drawPath(wave1, palette.AccentEmerald, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
                    } else {
                        val midY = size.height * 0.65f
                        drawLine(palette.SubtleTrack, Offset(0f, midY), Offset(size.width, midY), 1.5.dp.toPx(), cap = StrokeCap.Round)
                    }
                }
                SensorGaugeKind.PROBE_TARGET -> {
                    val cy = size.height / 2f
                    drawLine(palette.SubtleTrack, Offset(0f, cy), Offset(size.width, cy), 2.dp.toPx(), cap = StrokeCap.Round)
                    if (hasReading) {
                        val valX = (progress.coerceIn(0.03f, 0.97f)) * size.width
                        drawLine(palette.AccentYellow, Offset(0f, cy), Offset(valX, cy), 2.5.dp.toPx(), cap = StrokeCap.Round)
                        val tgtX = targetMark * size.width
                        drawLine(palette.SignalOrange, Offset(tgtX, cy - 9.dp.toPx()), Offset(tgtX, cy + 9.dp.toPx()), 1.4.dp.toPx())
                        drawCircle(palette.SignalOrange.copy(alpha = 0.25f), 6.dp.toPx(), Offset(tgtX, cy))
                        drawCircle(palette.AccentYellow, 3.5.dp.toPx(), Offset(valX, cy))
                    }
                }
                SensorGaugeKind.RADAR_SONAR -> {
                    val cx = 16.dp.toPx()
                    val cy = size.height / 2f
                    val maxR = 14.dp.toPx()
                    val rColor = if (!hasReading) palette.TextDim else if (motionActive) palette.SignalOrange else palette.AccentIndigo
                    listOf(0.4f, 0.72f, 1.0f).forEach { f ->
                        drawCircle(palette.SubtleTrack, maxR * f, Offset(cx, cy), style = Stroke(0.8.dp.toPx()))
                    }
                    if (hasReading) {
                        val endX = cx + cos(animPhase) * maxR
                        val endY = cy + sin(animPhase) * maxR
                        drawLine(rColor, Offset(cx, cy), Offset(endX, endY), 1.5.dp.toPx(), cap = StrokeCap.Round)
                    }
                    drawCircle(rColor, 2.2.dp.toPx(), Offset(cx, cy))
                    if (hasReading && motionActive) {
                        drawCircle(palette.SignalOrange, 3.dp.toPx(), Offset(cx + maxR * 0.55f, cy - maxR * 0.4f))
                    }
                    val barStart = cx + maxR + 10.dp.toPx()
                    val barW = (size.width - barStart).coerceAtLeast(10f)
                    val segs = 8
                    val sGap = 2.dp.toPx()
                    val sw = (barW - sGap * (segs - 1)) / segs
                    for (i in 0 until segs) {
                        val activeSeg = when {
                            !hasReading -> false
                            motionActive -> true
                            else -> (i == ((animPhase / (2f * PI.toFloat())) * segs).toInt() % segs)
                        }
                        drawRoundRect(
                            color = if (activeSeg) rColor else palette.SubtleTrack,
                            topLeft = Offset(barStart + i * (sw + sGap), cy - 3.dp.toPx()),
                            size = Size(sw, 6.dp.toPx()),
                            cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx())
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniPhysicsCol(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(horizontal = 8.dp),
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
                color = color,
                fontFamily = FontFamily.Monospace,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.ExtraBold
            ),
            maxLines = 1
        )
    }
}
