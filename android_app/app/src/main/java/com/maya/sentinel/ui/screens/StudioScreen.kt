package com.maya.sentinel.ui.screens

import androidx.compose.animation.core.Animatable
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maya.sentinel.data.GainMode
import com.maya.sentinel.data.MayaTelemetry
import com.maya.sentinel.ui.components.MayaTileChamferShape
import com.maya.sentinel.ui.components.ObsidianGlassCard
import com.maya.sentinel.ui.components.SectionHeader
import com.maya.sentinel.ui.components.StatusChip
import com.maya.sentinel.ui.theme.LocalMayaColors
import com.maya.sentinel.ui.theme.MayaColors
import com.maya.sentinel.ui.theme.TabularNumStyle
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

private data class SoundPadSpec(
    val code: String,
    val title: String,
    val sub: String,
    val cmd: String,
    val icon: ImageVector,
    val danger: Boolean = false
)

@Composable
fun StudioScreen(
    telemetry: MayaTelemetry,
    hasLiveData: Boolean = false,
    isConnected: Boolean = false,
    onSelectOledPage: (String) -> Unit,
    onWakeOled: () -> Unit,
    onPlaySound: (String) -> Unit,
    onSetVolume: (Int) -> Unit,
    onToggleMute: () -> Unit,
    onSelectGainMode: (GainMode) -> Unit,
    onStopAudio: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    var sliderVal by remember { mutableFloatStateOf(telemetry.volume.toFloat()) }
    var isDragging by remember { mutableStateOf(false) }
    var activePadCmd by remember { mutableStateOf<String?>(null) }
    var triggerNonce by remember { mutableIntStateOf(0) }
    val triggerEnvelope = remember { Animatable(0f) }

    LaunchedEffect(triggerNonce) {
        if (triggerNonce > 0) {
            triggerEnvelope.snapTo(1f)
            triggerEnvelope.animateTo(0f, animationSpec = tween(durationMillis = 1500, easing = LinearEasing))
            activePadCmd = null
        }
    }

    LaunchedEffect(telemetry.volume) {
        if (!isDragging) {
            sliderVal = telemetry.volume.toFloat()
        }
    }

    val waveAnim = rememberInfiniteTransition(label = "synthWave")
    val phase by waveAnim.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "synthPhase"
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 114.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Physical 0.96" OLED Remote
        item {
            ObsidianGlassCard {
                SectionHeader(
                    title = "0.96\" OLED DISPLAY REMOTE",
                    codeTag = "OLED//01",
                    icon = Icons.Rounded.Tv,
                    accent = MayaColors.AccentCyanBright,
                    trailing = {
                        StatusChip(
                            text = "WAKE",
                            color = MayaColors.AccentCyanBright,
                            modifier = Modifier.clickable {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onWakeOled()
                            }
                        )
                    }
                )

                Spacer(Modifier.height(12.dp))

                val pages = listOf(
                    Triple("Auto", "CYC", "auto"),
                    Triple("Eyes", "P1", "0"),
                    Triple("Gauge", "P2", "1"),
                    Triple("Probe", "P3", "2"),
                    Triple("Sys", "P4", "3")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MayaTileChamferShape)
                        .background(MayaColors.GlassSurface2)
                        .border(0.85.dp, MayaColors.HairlineBorder, MayaTileChamferShape)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    pages.forEachIndexed { idx, (label, sub, arg) ->
                        val active = hasLiveData && (if (arg == "auto") !telemetry.oledLocked else (telemetry.oledLocked && telemetry.oledPage == (idx - 1)))
                        SegmentedTile(
                            title = label,
                            sub = sub,
                            active = active,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectOledPage(arg)
                            }
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                Text(
                    text = if (hasLiveData) {
                        "400 kHz I2C OLED (~15 FPS) // AUTO-SLEEP ${telemetry.settings.oledSleepSec}s"
                    } else {
                        "400 kHz I2C OLED // CONNECT ESP32 TO SYNC"
                    },
                    color = MayaColors.TextMuted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp
                )
            }
        }

        // Teenage-Engineering Inspired Synth Deck + Live 50kHz Trigger Monitor
        item {
            val triggerActive = isConnected && !telemetry.muted && triggerEnvelope.value > 0.02f && activePadCmd != null
            ObsidianGlassCard(accentGlow = if (triggerActive && activePadCmd == "siren") MayaColors.SignalOrange else if (hasLiveData) MayaColors.AccentCyanBright else null) {
                SectionHeader(
                    title = "PAM8403 50KHZ AUDIO SYNTH",
                    codeTag = "DAC//02",
                    icon = Icons.Rounded.GraphicEq,
                    accent = MayaColors.AccentCyanBright,
                    trailing = {
                        StatusChip(
                            text = when {
                                !hasLiveData -> "OFFLINE"
                                telemetry.muted -> "MUTED"
                                else -> telemetry.gainMode.label.uppercase()
                            },
                            color = when {
                                !hasLiveData -> MayaColors.TextMuted
                                telemetry.muted -> MayaColors.AccentRose
                                else -> MayaColors.AccentEmerald
                            },
                            showDot = hasLiveData
                        )
                    }
                )

                Spacer(Modifier.height(12.dp))

                // 50kHz Synth Envelope Monitor (74.dp) — shows wave ONLY during actual TX trigger
                val scopeShape = CutCornerShape(topStart = 4.dp, topEnd = 13.dp, bottomEnd = 4.dp, bottomStart = 13.dp)
                val gainScale = when (telemetry.gainMode) {
                    GainMode.SOFT_NIGHT -> 0.55f
                    GainMode.STUDIO_CLEAN -> 0.80f
                    GainMode.HIGH_BOOST -> 1.0f
                }
                val amp = if (!triggerActive) 0f else (sliderVal / 100f).coerceIn(0.12f, 1f) * gainScale * triggerEnvelope.value
                val waveColor = when {
                    !hasLiveData -> MayaColors.TextMuted
                    telemetry.muted -> MayaColors.AccentRose
                    triggerActive && activePadCmd == "siren" -> MayaColors.SignalOrange
                    else -> MayaColors.AccentCyanBright
                }
                val palette = LocalMayaColors.current
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(74.dp)
                        .clip(scopeShape)
                        .background(palette.ScopeBg)
                        .border(0.85.dp, palette.ScopeBorder, scopeShape)
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val midY = size.height / 2f
                        val dash = PathEffect.dashPathEffect(floatArrayOf(5f, 5f))
                        drawLine(palette.ScopeGridH, Offset(0f, midY), Offset(size.width, midY), 0.75.dp.toPx(), pathEffect = dash)
                        listOf(0.25f, 0.5f, 0.75f).forEach { fx ->
                            drawLine(palette.ScopeGridV, Offset(size.width * fx, 0f), Offset(size.width * fx, size.height), 0.75.dp.toPx(), pathEffect = dash)
                        }

                        if (!triggerActive) {
                            drawLine(
                                color = if (hasLiveData && telemetry.muted) palette.AccentRose.copy(alpha = 0.65f) else palette.TextDim.copy(alpha = 0.45f),
                                start = Offset(10.dp.toPx(), midY),
                                end = Offset(size.width - 10.dp.toPx(), midY),
                                strokeWidth = 1.4.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))
                            )
                        } else {
                            val steps = 90
                            val path = Path()
                            val maxAmp = (size.height * 0.38f) * amp
                            val cmd = activePadCmd ?: "chime"
                            for (i in 0..steps) {
                                val u = i.toFloat() / steps
                                val x = u * size.width
                                val sample = when (cmd) {
                                    "chime" -> sin(u * 5f * PI.toFloat() + phase) * exp(-u * 0.9f)
                                    "coffee_melody" -> sin(u * 7f * PI.toFloat() - phase) * (0.45f + 0.55f * abs(sin(u * 3f * PI.toFloat())))
                                    "boot_chime" -> {
                                        val stepFreq = 4f + ((u * 4f).toInt() * 2.5f)
                                        sin(u * stepFreq * PI.toFloat() - phase)
                                    }
                                    "zen_bell" -> (sin(u * 4f * PI.toFloat() + phase) * 0.65f + sin(u * 6f * PI.toFloat() + phase) * 0.35f) * exp(-u * 1.1f)
                                    "r2_trill" -> sin(u * (8f + 5f * sin(u * 4f * PI.toFloat())) * PI.toFloat() - phase)
                                    else -> {
                                        val p = (u * 5f + phase / (2f * PI.toFloat())) % 1f
                                        (p * 2f - 1f)
                                    }
                                }
                                val y = midY - sample * maxAmp
                                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                            }
                            drawPath(path, waveColor.copy(alpha = 0.25f), style = Stroke(5.dp.toPx(), cap = StrokeCap.Round))
                            drawPath(path, waveColor, style = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round))
                        }
                    }

                    Text(
                        text = when {
                            !hasLiveData -> "DAC // OFFLINE"
                            telemetry.muted -> "DAC // MUTED"
                            triggerActive && activePadCmd != null -> "TX TRIGGER // ${activePadCmd!!.uppercase()}"
                            else -> "DAC // IDLE — TAP PAD TO TRIGGER"
                        },
                        color = waveColor,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(start = 10.dp, top = 5.dp)
                    )
                    Text(
                        text = if (hasLiveData) telemetry.gainMode.dacSpec else "NO LINK",
                        color = MayaColors.TextMuted,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 8.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(end = 10.dp, top = 5.dp)
                    )
                }

                Spacer(Modifier.height(12.dp))

                // 6 Pocket-Operator Keycaps (2 rows x 3 cols)
                val sounds = remember {
                    listOf(
                        listOf(
                            SoundPadSpec("P01", "Greet Chirp", "GLIDE", "chime", Icons.Rounded.MusicNote),
                            SoundPadSpec("P02", "Coffee Song", "MARIMBA", "coffee_melody", Icons.Rounded.LocalCafe),
                            SoundPadSpec("P03", "Boot Chime", "ARP", "boot_chime", Icons.Rounded.Bolt)
                        ),
                        listOf(
                            SoundPadSpec("P04", "Zen Bell", "FIFTHS", "zen_bell", Icons.Rounded.Spa),
                            SoundPadSpec("P05", "R2 Trill", "FM CHIRP", "r2_trill", Icons.Rounded.GraphicEq),
                            SoundPadSpec("P06", "Siren Test", "ALERT", "siren", Icons.Rounded.NotificationsActive, danger = true)
                        )
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    sounds.forEach { row ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Max),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            row.forEach { pad ->
                                PocketOperatorKeycap(
                                    spec = pad,
                                    selected = triggerActive && activePadCmd == pad.cmd,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight(),
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        if (isConnected) {
                                            activePadCmd = pad.cmd
                                            triggerNonce++
                                        }
                                        onPlaySound(pad.cmd)
                                    }
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                // Hero Volume Strip + Mute Icon Toggle + Slider
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MayaTileChamferShape)
                        .background(MayaColors.GlassSurface2)
                        .border(0.85.dp, MayaColors.HairlineBorder, MayaTileChamferShape)
                        .padding(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            val muteShape = CutCornerShape(topStart = 3.dp, topEnd = 9.dp, bottomEnd = 3.dp, bottomStart = 9.dp)
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(muteShape)
                                    .background(
                                        when {
                                            !hasLiveData -> MayaColors.SubtleSurface
                                            telemetry.muted -> MayaColors.AccentRose.copy(alpha = 0.20f)
                                            else -> MayaColors.AccentCyanBright.copy(alpha = 0.14f)
                                        }
                                    )
                                    .border(
                                        0.85.dp,
                                        when {
                                            !hasLiveData -> MayaColors.HairlineBorder
                                            telemetry.muted -> MayaColors.AccentRose.copy(alpha = 0.50f)
                                            else -> MayaColors.AccentCyanBright.copy(alpha = 0.35f)
                                        },
                                        muteShape
                                    )
                                    .clickable {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onToggleMute()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (telemetry.muted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                                    contentDescription = if (telemetry.muted) "Unmute" else "Mute",
                                    tint = when {
                                        !hasLiveData -> MayaColors.TextDim
                                        telemetry.muted -> MayaColors.AccentRose
                                        else -> MayaColors.AccentCyanBright
                                    },
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = "MASTER OUTPUT",
                                    color = MayaColors.TextMuted,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.7.sp
                                )
                                Text(
                                    text = if (hasLiveData) "${sliderVal.roundToInt()}%" else "--%",
                                    style = TabularNumStyle.copy(
                                        color = if (!hasLiveData) MayaColors.TextMuted else if (telemetry.muted) MayaColors.AccentRose else MayaColors.TextPrimary,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 21.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            StudioPillAction(label = "-10", enabled = hasLiveData) {
                                val next = (sliderVal.roundToInt() - 10).coerceIn(0, 100)
                                sliderVal = next.toFloat()
                                onSetVolume(next)
                            }
                            StudioPillAction(label = "+10", enabled = hasLiveData) {
                                val next = (sliderVal.roundToInt() + 10).coerceIn(0, 100)
                                sliderVal = next.toFloat()
                                onSetVolume(next)
                            }
                        }
                    }

                    Spacer(Modifier.height(4.dp))
                    Slider(
                        value = if (hasLiveData) sliderVal else 0f,
                        enabled = hasLiveData,
                        onValueChange = {
                            isDragging = true
                            sliderVal = it
                        },
                        onValueChangeFinished = {
                            isDragging = false
                            onSetVolume(sliderVal.roundToInt())
                        },
                        valueRange = 0f..100f,
                        colors = SliderDefaults.colors(
                            thumbColor = MayaColors.SignalOrange,
                            activeTrackColor = MayaColors.AccentCyanBright,
                            inactiveTrackColor = MayaColors.SubtleTrack,
                            disabledThumbColor = MayaColors.TextDim,
                            disabledActiveTrackColor = MayaColors.SubtleTrack,
                            disabledInactiveTrackColor = MayaColors.SubtleTrack
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Spacer(Modifier.height(10.dp))

                // Quick Volume Presets Segmented Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MayaTileChamferShape)
                        .background(MayaColors.GlassSurface2)
                        .border(0.85.dp, MayaColors.HairlineBorder, MayaTileChamferShape)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(
                        15 to "WHISPER",
                        40 to "DESK",
                        65 to "SWEET",
                        100 to "FULL"
                    ).forEach { (vol, sub) ->
                        SegmentedTile(
                            title = "$vol%",
                            sub = sub,
                            active = hasLiveData && !telemetry.muted && telemetry.volume == vol,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                sliderVal = vol.toFloat()
                                onSetVolume(vol)
                            }
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))
                Text(
                    text = "PREAMP GAIN // ANTI-CLIPPING HEADROOM",
                    color = MayaColors.TextMuted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.7.sp
                )
                Spacer(Modifier.height(8.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MayaTileChamferShape)
                        .background(MayaColors.GlassSurface2)
                        .border(0.85.dp, MayaColors.HairlineBorder, MayaTileChamferShape)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    GainMode.entries.forEach { gm ->
                        SegmentedTile(
                            title = gm.label,
                            sub = gm.dacSpec,
                            active = hasLiveData && telemetry.gainMode == gm,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectGainMode(gm)
                            }
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onStopAudio()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MayaColors.AccentRose.copy(alpha = 0.18f),
                        contentColor = MayaColors.DangerRoseText
                    ),
                    shape = MayaTileChamferShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                        .border(0.85.dp, MayaColors.AccentRose.copy(alpha = 0.45f), MayaTileChamferShape)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.StopCircle,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "KILL AUDIO OUTPUT",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 12.sp,
                        letterSpacing = 0.7.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun PocketOperatorKeycap(
    spec: SoundPadSpec,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val shape = CutCornerShape(topStart = 4.dp, topEnd = 12.dp, bottomEnd = 4.dp, bottomStart = 12.dp)
    val accent = if (spec.danger) MayaColors.SignalOrange else MayaColors.AccentCyanBright
    val borderBrush = when {
        spec.danger -> Brush.verticalGradient(listOf(MayaColors.SignalOrange.copy(alpha = 0.55f), MayaColors.SignalOrange.copy(alpha = 0.18f)))
        selected -> Brush.verticalGradient(listOf(accent.copy(alpha = 0.65f), accent.copy(alpha = 0.22f)))
        else -> Brush.verticalGradient(listOf(MayaColors.SpecularHighlight, MayaColors.HairlineBorder))
    }
    val bgBrush = when {
        spec.danger -> Brush.verticalGradient(listOf(MayaColors.DangerTileStart, MayaColors.DangerTileEnd))
        selected -> Brush.verticalGradient(listOf(accent.copy(alpha = 0.16f), MayaColors.GlassSurface2))
        else -> Brush.verticalGradient(listOf(MayaColors.TileTop, MayaColors.GlassSurface2))
    }

    Column(
        modifier = modifier
            .clip(shape)
            .background(bgBrush)
            .border(0.85.dp, borderBrush, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = spec.code,
                color = if (selected || spec.danger) accent else MayaColors.TextDim,
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .background(if (selected) accent else MayaColors.SubtleTrack)
            )
        }
        Spacer(Modifier.height(7.dp))
        Icon(
            imageVector = spec.icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(17.dp)
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = spec.title,
            style = TabularNumStyle.copy(
                color = if (spec.danger) MayaColors.DangerText else MayaColors.TextPrimary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1
        )
        Text(
            text = spec.sub,
            color = MayaColors.TextMuted,
            fontFamily = FontFamily.Monospace,
            fontSize = 8.5.sp,
            maxLines = 1
        )
    }
}

@Composable
private fun SegmentedTile(
    title: String,
    sub: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val shape = CutCornerShape(topStart = 3.dp, topEnd = 9.dp, bottomEnd = 3.dp, bottomStart = 9.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .then(
                if (active) {
                    Modifier
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    MayaColors.AccentCyanBright.copy(alpha = 0.18f),
                                    MayaColors.ActiveTileBottom
                                )
                            )
                        )
                        .border(0.8.dp, MayaColors.AccentCyanBright.copy(alpha = 0.45f), shape)
                } else Modifier
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = title,
            style = TabularNumStyle.copy(
                color = if (active) MayaColors.TextPrimary else MayaColors.TextSecondary,
                fontSize = 11.5.sp,
                fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold
            ),
            maxLines = 1
        )
        Spacer(Modifier.height(1.dp))
        Text(
            text = sub,
            color = if (active) MayaColors.AccentCyanBright else MayaColors.TextMuted,
            fontFamily = FontFamily.Monospace,
            fontSize = 8.5.sp,
            maxLines = 1
        )
    }
}

@Composable
private fun StudioPillAction(
    label: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val shape = CutCornerShape(topStart = 3.dp, topEnd = 8.dp, bottomEnd = 3.dp, bottomStart = 8.dp)
    Text(
        text = label,
        color = if (enabled) MayaColors.TextPrimary else MayaColors.TextDim,
        fontFamily = FontFamily.Monospace,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier
            .alpha(if (enabled) 1f else 0.45f)
            .clip(shape)
            .background(MayaColors.SubtleSurface)
            .border(0.85.dp, MayaColors.HairlineBorder, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 7.dp)
    )
}
