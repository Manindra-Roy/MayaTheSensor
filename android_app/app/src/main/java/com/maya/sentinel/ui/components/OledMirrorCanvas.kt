package com.maya.sentinel.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maya.sentinel.data.MayaMood
import com.maya.sentinel.data.MayaTelemetry
import com.maya.sentinel.ui.theme.DarkMayaPalette
import com.maya.sentinel.ui.theme.MayaColors
import com.maya.sentinel.ui.theme.TabularNumStyle
import com.maya.sentinel.ui.theme.moodAccentColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

@Composable
fun OledMirrorCanvas(
    telemetry: MayaTelemetry,
    onTapGreet: () -> Unit,
    modifier: Modifier = Modifier,
    hasLiveData: Boolean = true
) {
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    var targetPx by remember { mutableFloatStateOf(0f) }
    var targetPy by remember { mutableFloatStateOf(0f) }
    var userTouchNorm by remember { mutableStateOf<Offset?>(null) }
    var rippleCenter by remember { mutableStateOf<Offset?>(null) }
    val rippleAnim = remember { Animatable(1f) }
    var isBlinking by remember { mutableStateOf(false) }
    var animTick by remember { mutableIntStateOf(0) }

    val infTransition = rememberInfiniteTransition(label = "orbitalCore")
    val radarAngle by infTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "radarSweep"
    )
    val dialShift by infTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 28000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "dialShift"
    )

    val activeTargetX = userTouchNorm?.x ?: targetPx
    val activeTargetY = userTouchNorm?.y ?: targetPy

    val px by animateFloatAsState(
        targetValue = activeTargetX,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.72f),
        label = "px"
    )
    val py by animateFloatAsState(
        targetValue = activeTargetY,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.72f),
        label = "py"
    )

    val openness by animateFloatAsState(
        targetValue = if (isBlinking) 0.08f else 1f,
        animationSpec = tween(durationMillis = 90),
        label = "eyeOpenness"
    )

    // Natural randomized saccades only when connected to hardware
    LaunchedEffect(hasLiveData) {
        if (!hasLiveData) {
            targetPx = 0f
            targetPy = 0f
            return@LaunchedEffect
        }
        while (true) {
            delay(Random.nextLong(1200L, 2400L))
            if (userTouchNorm == null) {
                targetPx = Random.nextFloat() * 2f - 1f
                targetPy = (Random.nextFloat() * 2f - 1f) * 0.6f
            }
        }
    }

    // Natural blink + occasional double-blink only when connected to hardware
    LaunchedEffect(hasLiveData) {
        if (!hasLiveData) {
            isBlinking = false
            return@LaunchedEffect
        }
        while (true) {
            delay(Random.nextLong(2400L, 4800L))
            isBlinking = true
            delay(115L)
            isBlinking = false
            if (Random.nextInt(5) == 0) {
                delay(160L)
                isBlinking = true
                delay(105L)
                isBlinking = false
            }
        }
    }

    // Subtle 12Hz pulse clock
    LaunchedEffect(Unit) {
        while (true) {
            delay(85L)
            animTick = (animTick + 1) % 1000
        }
    }

    // Inside the physical 0.96" OLED viewport we always use luminous dark-glass phosphors
    val oled = DarkMayaPalette
    val moodAccent = moodAccentColor(telemetry.mood)
    val oledMoodAccent = when (telemetry.mood) {
        MayaMood.ALERT -> oled.AccentRose
        MayaMood.HOT -> oled.SignalOrange
        MayaMood.COLD -> oled.AccentCyanBright
        MayaMood.CURIOUS -> oled.AccentIndigo
        MayaMood.LOVE -> oled.AccentPink
        MayaMood.SLEEPY -> oled.SleepyAccent
        MayaMood.HAPPY -> oled.AccentCyanBright
    }
    val radarColor = if (telemetry.alarm || telemetry.motion) oled.SignalOrange else oled.AccentCyanBright

    ObsidianGlassCard(
        modifier = modifier.fillMaxWidth(),
        accentGlow = if (hasLiveData) moodAccent else null,
        contentPadding = 14.dp
    ) {
        SectionHeader(
            title = "BIOMETRIC GAZE & RADAR",
            codeTag = "CORE//01",
            accent = if (hasLiveData) moodAccent else MayaColors.TextDim,
            trailing = {
                StatusChip(
                    text = if (hasLiveData) telemetry.mood.label else "OFFLINE",
                    color = if (hasLiveData) moodAccent else MayaColors.TextMuted,
                    showDot = hasLiveData
                )
            }
        )

        Spacer(Modifier.height(10.dp))

        val viewportShape = CutCornerShape(
            topStart = 5.dp,
            topEnd = 16.dp,
            bottomEnd = 5.dp,
            bottomStart = 16.dp
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(244.dp)
                .clip(viewportShape)
                .background(oled.ScopeBg)
                .border(1.1.dp, MayaColors.OledBezelBorder, viewportShape)
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        var downPos: Offset? = null
                        var maxDist = 0f
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull() ?: continue
                            val pos = change.position
                            val normX = ((pos.x - size.width / 2f) / (size.width * 0.35f)).coerceIn(-1f, 1f)
                            val normY = ((pos.y - size.height / 2f) / (size.height * 0.35f)).coerceIn(-1f, 1f)

                            when (event.type) {
                                PointerEventType.Press -> {
                                    downPos = pos
                                    maxDist = 0f
                                    userTouchNorm = Offset(normX, normY)
                                    rippleCenter = pos
                                    scope.launch {
                                        rippleAnim.snapTo(0f)
                                        rippleAnim.animateTo(1f, tween(520))
                                    }
                                }
                                PointerEventType.Move -> {
                                    if (change.isConsumed) {
                                        downPos = null
                                        userTouchNorm = null
                                    } else if (change.pressed) {
                                        userTouchNorm = Offset(normX, normY)
                                        val start = downPos
                                        if (start != null) {
                                            val d = hypot(pos.x - start.x, pos.y - start.y)
                                            if (d > maxDist) maxDist = d
                                        }
                                    }
                                }
                                PointerEventType.Release, PointerEventType.Exit -> {
                                    if (downPos != null && !change.isConsumed && maxDist < 22f) {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        isBlinking = true
                                        onTapGreet()
                                    }
                                    downPos = null
                                    userTouchNorm = null
                                }
                            }
                        }
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val center = Offset(cx, cy)

                // 1. Subtle blueprint crosshairs & 4 corner reticle L-brackets
                drawLine(Color.White.copy(alpha = 0.04f), Offset(0f, cy), Offset(size.width, cy), 0.75.dp.toPx())
                drawLine(Color.White.copy(alpha = 0.04f), Offset(cx, 0f), Offset(cx, size.height), 0.75.dp.toPx())
                val brk = 10.dp.toPx()
                val pad = 7.dp.toPx()
                val brkColor = oled.AccentCyanBright.copy(alpha = 0.32f)
                val brkW = 1.dp.toPx()
                // Top-left, Top-right, Bottom-left, Bottom-right
                drawLine(brkColor, Offset(pad, pad), Offset(pad + brk, pad), brkW)
                drawLine(brkColor, Offset(pad, pad), Offset(pad, pad + brk), brkW)
                drawLine(brkColor, Offset(size.width - pad, pad), Offset(size.width - pad - brk, pad), brkW)
                drawLine(brkColor, Offset(size.width - pad, pad), Offset(size.width - pad, pad + brk), brkW)
                drawLine(brkColor, Offset(pad, size.height - pad), Offset(pad + brk, size.height - pad), brkW)
                drawLine(brkColor, Offset(pad, size.height - pad), Offset(pad, size.height - pad - brk), brkW)
                drawLine(brkColor, Offset(size.width - pad, size.height - pad), Offset(size.width - pad - brk, size.height - pad), brkW)
                drawLine(brkColor, Offset(size.width - pad, size.height - pad), Offset(size.width - pad, size.height - pad - brk), brkW)

                // 2. Outer Rotating 60-Tick Compass Bezel (96.dp) — static when offline
                val compassR = 96.dp.toPx()
                val effectiveDialShift = if (hasLiveData) dialShift else 0f
                drawCircle(
                    color = Color.White.copy(alpha = 0.06f),
                    radius = compassR,
                    center = center,
                    style = Stroke(width = 0.8.dp.toPx())
                )
                for (i in 0 until 60) {
                    val deg = i * 6f + effectiveDialShift
                    val rad = (deg * PI / 180.0).toFloat()
                    val isMajor = i % 5 == 0
                    val inner = compassR - (if (isMajor) 5.5.dp.toPx() else 2.8.dp.toPx())
                    val p1 = Offset(cx + cos(rad) * inner, cy + sin(rad) * inner)
                    val p2 = Offset(cx + cos(rad) * compassR, cy + sin(rad) * compassR)
                    drawLine(
                        color = if (isMajor && hasLiveData) radarColor.copy(alpha = 0.42f) else Color.White.copy(alpha = 0.14f),
                        start = p1,
                        end = p2,
                        strokeWidth = if (isMajor) 1.2.dp.toPx() else 0.7.dp.toPx()
                    )
                }

                // 3. Rotating Radar Sonar Sweep Cone (active only with live telemetry)
                if (hasLiveData) {
                    val sweepR = 90.dp.toPx()
                    drawArc(
                        brush = Brush.radialGradient(
                            colors = listOf(radarColor.copy(alpha = 0.16f), Color.Transparent),
                            center = center,
                            radius = sweepR
                        ),
                        startAngle = radarAngle,
                        sweepAngle = 48f,
                        useCenter = true,
                        topLeft = Offset(cx - sweepR, cy - sweepR),
                        size = Size(sweepR * 2f, sweepR * 2f)
                    )
                    val leadRad = ((radarAngle + 48f) * PI / 180.0).toFloat()
                    drawLine(
                        color = radarColor.copy(alpha = 0.48f),
                        start = center,
                        end = Offset(cx + cos(leadRad) * sweepR, cy + sin(leadRad) * sweepR),
                        strokeWidth = 1.dp.toPx()
                    )
                }

                // 4. Dual Curved Telemetry Arcs flanking the core (radius = 83.dp)
                val arcR = 83.dp.toPx()
                val arcTopLeft = Offset(cx - arcR, cy - arcR)
                val arcSize = Size(arcR * 2f, arcR * 2f)
                val arcStroke = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)

                // Left Thermal Arc (132 deg -> +96 deg)
                drawArc(
                    color = Color.White.copy(alpha = 0.08f),
                    startAngle = 132f,
                    sweepAngle = 96f,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = arcStroke
                )
                if (hasLiveData && telemetry.dhtValid) {
                    val tempProg = (telemetry.airTempC / 45f).coerceIn(0.05f, 1f)
                    drawArc(
                        brush = Brush.verticalGradient(listOf(oled.SignalOrange, oled.AccentCyanBright)),
                        startAngle = 132f,
                        sweepAngle = 96f * tempProg,
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = arcSize,
                        style = arcStroke
                    )
                }

                // Right Humidity Arc (+48 deg -> -96 deg, fills bottom-to-top)
                drawArc(
                    color = Color.White.copy(alpha = 0.08f),
                    startAngle = 48f,
                    sweepAngle = -96f,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = arcStroke
                )
                if (hasLiveData && telemetry.dhtValid) {
                    val humProg = (telemetry.humidityPct / 100f).coerceIn(0.05f, 1f)
                    drawArc(
                        brush = Brush.verticalGradient(listOf(oled.AccentCyanBright, oled.AccentEmerald)),
                        startAngle = 48f,
                        sweepAngle = -96f * humProg,
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = arcSize,
                        style = arcStroke
                    )
                }

                // 5. Center Sculpted Eye Lens (126.dp x 78.dp)
                val lensW = 126.dp.toPx()
                val lensH = 78.dp.toPx()
                val lensTopLeft = Offset(cx - lensW / 2f, cy - lensH / 2f)
                drawRoundRect(
                    color = Color(0xFF020305),
                    topLeft = lensTopLeft,
                    size = Size(lensW, lensH),
                    cornerRadius = CornerRadius(18.dp.toPx(), 18.dp.toPx())
                )
                drawRoundRect(
                    color = if (hasLiveData) oledMoodAccent.copy(alpha = 0.34f) else Color.White.copy(alpha = 0.14f),
                    topLeft = lensTopLeft,
                    size = Size(lensW, lensH),
                    cornerRadius = CornerRadius(18.dp.toPx(), 18.dp.toPx()),
                    style = Stroke(width = 1.dp.toPx())
                )

                // 6. Expressive 7-Mood Eyes inside Center Lens (calm standby line when offline)
                drawOledEyes(
                    mood = if (hasLiveData) telemetry.mood else MayaMood.SLEEPY,
                    openness = if (hasLiveData) openness else 0.08f,
                    pxNorm = px,
                    pyNorm = py,
                    tick = animTick
                )

                // 7. Subtle dot-matrix pixel grid overlay across center lens
                val pxStep = 5.dp.toPx()
                var gy = lensTopLeft.y + 4.dp.toPx()
                while (gy < lensTopLeft.y + lensH - 2.dp.toPx()) {
                    drawLine(
                        color = Color.Black.copy(alpha = 0.24f),
                        start = Offset(lensTopLeft.x + 2.dp.toPx(), gy),
                        end = Offset(lensTopLeft.x + lensW - 2.dp.toPx(), gy),
                        strokeWidth = 0.7.dp.toPx()
                    )
                    gy += pxStep
                }

                // 8. Holographic Touch-Ripple Ring
                val rOrigin = rippleCenter
                val rProg = rippleAnim.value
                if (rOrigin != null && rProg < 0.99f) {
                    val radius = (10.dp.toPx() + rProg * 68.dp.toPx())
                    val alpha = (1f - rProg).coerceIn(0f, 1f) * 0.75f
                    drawCircle(
                        color = oled.AccentCyanBright.copy(alpha = alpha),
                        radius = radius,
                        center = rOrigin,
                        style = Stroke(width = 1.6.dp.toPx())
                    )
                }
            }

            // Top HUD bar inside viewport (uses bright OLED phosphors on #030406 glass in all themes)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when {
                        !hasLiveData -> "STANDBY"
                        telemetry.alarm -> "!! INTRUDER !!"
                        else -> telemetry.effMode.shortTag
                    },
                    color = when {
                        !hasLiveData -> oled.TextMuted
                        telemetry.alarm && animTick % 4 < 2 -> oled.AccentRose
                        else -> oled.AccentYellow
                    },
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 10.5.sp
                )
                Text(
                    text = if (!hasLiveData) {
                        "LINK:OFFLINE"
                    } else {
                        (if (telemetry.motion) "PIR:MOTION" else "PIR:IDLE") +
                            "  " + (if (telemetry.wifiOk) "WIFI" else "AP")
                    },
                    color = when {
                        !hasLiveData -> oled.TextMuted
                        telemetry.motion -> oled.SignalOrange
                        else -> oled.AccentYellow.copy(alpha = 0.85f)
                    },
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp
                )
            }

            // Left Thermal Wing HUD Readout
            Column(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 12.dp),
                horizontalAlignment = Alignment.Start
            ) {
                Text(
                    text = "AIR",
                    color = oled.TextMuted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp
                )
                Text(
                    text = if (hasLiveData) "${"%.1f".format(telemetry.airTempC)}°" else "--.-°",
                    style = TabularNumStyle.copy(
                        color = if (hasLiveData) oled.AccentCyanBright else oled.TextMuted,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                )
            }

            // Right Humidity Wing HUD Readout
            Column(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 12.dp),
                horizontalAlignment = Alignment.End
            ) {
                Text(
                    text = "HUM",
                    color = oled.TextMuted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp
                )
                Text(
                    text = if (hasLiveData) "${"%.0f".format(telemetry.humidityPct)}%" else "--%",
                    style = TabularNumStyle.copy(
                        color = if (hasLiveData) oled.AccentEmerald else oled.TextMuted,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                )
            }

            // Bottom HUD Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (hasLiveData) "128×64 SYNC" else "OLED // STANDBY",
                    color = oled.TextMuted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = when {
                        !hasLiveData -> "CONNECT ESP32 TO SYNC"
                        telemetry.probeValid -> "PROBE ${"%.1f".format(telemetry.probeTempC)}°C"
                        else -> "DRAG GAZE • TAP CHIME"
                    },
                    color = when {
                        !hasLiveData -> oled.TextMuted
                        telemetry.probeValid -> oled.AccentYellow
                        else -> oled.AccentCyanBright.copy(alpha = 0.72f)
                    },
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.4.sp
                )
            }
        }
    }
}

private fun DrawScope.drawOledEyes(
    mood: MayaMood,
    openness: Float,
    pxNorm: Float,
    pyNorm: Float,
    tick: Int
) {
    val eyeW = 36.dp.toPx()
    val eyeH = 28.dp.toPx()
    val gap = 18.dp.toPx()
    val shiverX = if (mood == MayaMood.COLD && openness > 0.5f) (if (tick % 2 == 0) -1.8.dp.toPx() else 1.8.dp.toPx()) else 0f

    val totalW = eyeW * 2 + gap
    val leftX = (size.width - totalW) / 2f + shiverX
    val rightX = leftX + eyeW + gap
    val eyeY = (size.height - eyeH) / 2f

    val oled = DarkMayaPalette
    val isAlert = mood == MayaMood.ALERT
    val primaryGlow = if (isAlert) oled.AccentRose else oled.AccentCyan
    val brightGlow = if (isAlert) oled.DangerRoseText else oled.AccentCyanBright
    val bgBlack = Color(0xFF020305)

    if (openness < 0.22f) {
        val barH = 3.5.dp.toPx()
        val barY = eyeY + eyeH / 2f - barH / 2f
        listOf(leftX, rightX).forEach { x ->
            drawRoundRect(primaryGlow.copy(alpha = 0.28f), Offset(x - 2.dp.toPx(), barY - 2.dp.toPx()), Size(eyeW + 4.dp.toPx(), barH + 4.dp.toPx()), CornerRadius(barH))
            drawRoundRect(brightGlow, Offset(x, barY), Size(eyeW, barH), CornerRadius(barH))
        }
        return
    }

    if (mood == MayaMood.LOVE) {
        val haloStroke = Stroke(width = 9.dp.toPx(), cap = StrokeCap.Round)
        val stroke = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round)
        listOf(leftX, rightX).forEach { x ->
            val p = Path().apply {
                moveTo(x + 3.dp.toPx(), eyeY + eyeH * 0.65f)
                quadraticBezierTo(
                    x + eyeW / 2f, eyeY + 2.dp.toPx(),
                    x + eyeW - 3.dp.toPx(), eyeY + eyeH * 0.65f
                )
            }
            drawPath(p, color = oled.AccentPink.copy(alpha = 0.24f), style = haloStroke)
            drawPath(p, color = brightGlow, style = stroke)
        }
        return
    }

    listOf(leftX, rightX).forEachIndexed { idx, x ->
        val scale = if (mood == MayaMood.CURIOUS && idx == 1) 0.86f else 1f
        val w = eyeW * scale
        val h = (eyeH * scale * openness).coerceAtLeast(4.dp.toPx())
        val ox = x + (eyeW - w) / 2f
        val oy = eyeY + (eyeH - h) / 2f

        // Multi-pass outer bloom
        listOf(7.dp.toPx() to 0.08f, 4.dp.toPx() to 0.16f, 2.dp.toPx() to 0.24f).forEach { (pad, alpha) ->
            drawRoundRect(
                color = primaryGlow.copy(alpha = alpha),
                topLeft = Offset(ox - pad, oy - pad),
                size = Size(w + pad * 2f, h + pad * 2f),
                cornerRadius = CornerRadius(10.dp.toPx() + pad * 0.5f)
            )
        }

        drawRoundRect(
            brush = Brush.verticalGradient(
                colors = listOf(brightGlow, primaryGlow),
                startY = oy,
                endY = oy + h
            ),
            topLeft = Offset(ox, oy),
            size = Size(w, h),
            cornerRadius = CornerRadius(10.dp.toPx())
        )

        // Pupil + dual catchlights
        if (openness > 0.45f) {
            val pupilR = if (mood == MayaMood.CURIOUS && idx == 0) 6.8.dp.toPx() else 5.5.dp.toPx()
            val pupilCx = ox + w / 2f + pxNorm * 6.dp.toPx()
            val pupilCy = oy + h / 2f + pyNorm * 4.dp.toPx() * openness
            drawCircle(bgBlack, radius = pupilR, center = Offset(pupilCx, pupilCy))
            drawCircle(
                Color.White.copy(alpha = 0.94f),
                radius = 1.9.dp.toPx(),
                center = Offset(pupilCx - 2.dp.toPx(), pupilCy - 2.dp.toPx())
            )
            drawCircle(
                Color(0xFFE0F2FE).copy(alpha = 0.72f),
                radius = 0.9.dp.toPx(),
                center = Offset(pupilCx + 1.8.dp.toPx(), pupilCy + 1.6.dp.toPx())
            )
        }

        // Mood eyelid overlays
        when (mood) {
            MayaMood.SLEEPY -> {
                drawRect(bgBlack, Offset(ox - 1f, oy - 1f), Size(w + 2f, h * 0.52f))
            }
            MayaMood.HOT -> {
                drawRect(bgBlack, Offset(ox - 1f, oy - 1f), Size(w + 2f, h * 0.34f))
            }
            MayaMood.ALERT -> {
                val brow = Path().apply {
                    if (idx == 0) {
                        moveTo(ox - 2f, oy - 2f)
                        lineTo(ox + w + 2f, oy - 2f)
                        lineTo(ox + w + 2f, oy + h * 0.44f)
                    } else {
                        moveTo(ox - 2f, oy - 2f)
                        lineTo(ox + w + 2f, oy - 2f)
                        lineTo(ox - 2f, oy + h * 0.44f)
                    }
                    close()
                }
                drawPath(brow, color = bgBlack)
            }
            else -> Unit
        }
    }

    // Sweat drop for HOT
    if (mood == MayaMood.HOT) {
        val dropY = eyeY + 3.dp.toPx() + ((tick % 12) / 12f) * 10.dp.toPx()
        val dropX = rightX + eyeW + 7.dp.toPx()
        val drop = Path().apply {
            moveTo(dropX, dropY)
            lineTo(dropX - 2.5.dp.toPx(), dropY + 6.dp.toPx())
            lineTo(dropX + 2.5.dp.toPx(), dropY + 6.dp.toPx())
            close()
        }
        drawPath(drop, color = oled.AccentCyanBright)
        drawCircle(oled.AccentCyanBright, radius = 2.5.dp.toPx(), center = Offset(dropX, dropY + 6.dp.toPx()))
    }

    // Floating Zzz bar cue for SLEEPY
    if (mood == MayaMood.SLEEPY) {
        val floatY = eyeY - 1.dp.toPx() - (sin(tick * 0.25) * 3.0).toFloat().dp.toPx()
        val zx = rightX + eyeW + 6.dp.toPx()
        val zPath = Path().apply {
            moveTo(zx, floatY)
            lineTo(zx + 6.dp.toPx(), floatY)
            lineTo(zx, floatY + 7.dp.toPx())
            lineTo(zx + 6.dp.toPx(), floatY + 7.dp.toPx())
        }
        drawPath(zPath, color = oled.AccentIndigo, style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round))
    }
}
