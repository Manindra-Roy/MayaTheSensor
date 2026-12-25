package com.maya.sentinel.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maya.sentinel.data.MayaMood
import com.maya.sentinel.ui.theme.LocalMayaColors
import com.maya.sentinel.ui.theme.MayaColors
import com.maya.sentinel.ui.theme.TabularNumStyle
import com.maya.sentinel.ui.theme.moodAuraColor

val MayaChamferShape = CutCornerShape(
    topStart = 6.dp,
    topEnd = 18.dp,
    bottomEnd = 6.dp,
    bottomStart = 18.dp
)

val MayaTileChamferShape = CutCornerShape(
    topStart = 4.dp,
    topEnd = 13.dp,
    bottomEnd = 4.dp,
    bottomStart = 13.dp
)

@Composable
fun MoodAuraBackground(
    mood: MayaMood,
    content: @Composable BoxScope.() -> Unit
) {
    val palette = LocalMayaColors.current
    val aura by animateColorAsState(
        targetValue = moodAuraColor(mood),
        animationSpec = tween(durationMillis = 700),
        label = "aura"
    )
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.ObsidianBg)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Subtle mood-reactive top radial bloom
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(aura, Color.Transparent),
                    center = Offset(size.width * 0.5f, size.height * 0.04f),
                    radius = size.width * 0.90f
                ),
                radius = size.width * 0.90f,
                center = Offset(size.width * 0.5f, size.height * 0.04f)
            )
            // Faint Signal Vermilion bottom-right ambient accent
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(palette.SignalOrange.copy(alpha = if (palette.isDark) 0.09f else 0.06f), Color.Transparent),
                    center = Offset(size.width * 0.94f, size.height * 0.82f),
                    radius = size.width * 0.62f
                ),
                radius = size.width * 0.62f,
                center = Offset(size.width * 0.94f, size.height * 0.82f)
            )
            // Architectural dot-matrix coordinate grid
            val step = 24.dp.toPx()
            val dotR = 0.9.dp.toPx()
            var y = step * 0.5f
            while (y < size.height) {
                var x = step * 0.5f
                while (x < size.width) {
                    drawCircle(
                        color = palette.GridDot,
                        radius = dotR,
                        center = Offset(x, y)
                    )
                    x += step
                }
                y += step
            }
        }
        content()
    }
}

@Composable
fun ObsidianGlassCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 22.dp,
    borderColor: Brush = Brush.verticalGradient(
        colors = listOf(MayaColors.SpecularHighlight, MayaColors.HairlineBorder)
    ),
    containerColor: Color = Color.Unspecified,
    accentGlow: Color? = null,
    contentPadding: Dp = 15.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val chamfer = (cornerRadius * 0.78f).coerceAtLeast(10.dp)
    val shape = CutCornerShape(
        topStart = 6.dp,
        topEnd = chamfer,
        bottomEnd = 6.dp,
        bottomStart = chamfer
    )
    val bgModifier = if (containerColor != Color.Unspecified) {
        Modifier.background(containerColor)
    } else {
        Modifier.background(
            Brush.verticalGradient(
                colors = listOf(MayaColors.SurfaceTop, MayaColors.SurfaceBottom)
            )
        )
    }
    val tickColor = (accentGlow ?: MayaColors.AccentCyanBright).copy(alpha = 0.45f)

    Column(
        modifier = modifier
            .clip(shape)
            .then(bgModifier)
            .drawWithContent {
                if (accentGlow != null) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(accentGlow.copy(alpha = 0.13f), Color.Transparent),
                            center = Offset(size.width * 0.14f, size.height * 0.14f),
                            radius = size.maxDimension * 0.65f
                        ),
                        radius = size.maxDimension * 0.65f,
                        center = Offset(size.width * 0.14f, size.height * 0.14f)
                    )
                }
                drawContent()
                // Crisp L-shaped reticle corner ticks
                val t = 8.dp.toPx()
                val sw = 1.25.dp.toPx()
                val ins = 1.dp.toPx()
                // Top-left L
                drawLine(tickColor, Offset(ins, ins), Offset(ins + t, ins), sw)
                drawLine(tickColor, Offset(ins, ins), Offset(ins, ins + t), sw)
                // Bottom-right L
                drawLine(tickColor, Offset(size.width - ins, size.height - ins), Offset(size.width - ins - t, size.height - ins), sw)
                drawLine(tickColor, Offset(size.width - ins, size.height - ins), Offset(size.width - ins, size.height - ins - t), sw)
            }
            .border(width = 0.85.dp, brush = borderColor, shape = shape)
            .padding(contentPadding),
        content = content
    )
}

@Composable
fun SectionHeader(
    title: String,
    icon: ImageVector? = null,
    accent: Color = MayaColors.TextMuted,
    codeTag: String? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            if (codeTag != null) {
                Text(
                    text = codeTag,
                    color = MayaColors.SignalOrange,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.5.sp
                )
            }
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(13.5.dp)
                )
            }
            Text(
                text = title,
                color = MayaColors.TextSecondary,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.9.sp
            )
        }
        if (trailing != null) {
            trailing()
        }
    }
}

@Composable
fun LuminousCtaButton(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val bgBrush = if (enabled) {
        Brush.horizontalGradient(listOf(MayaColors.SignalOrange, MayaColors.SignalOrangeEnd))
    } else {
        Brush.horizontalGradient(listOf(MayaColors.DisabledBtnBg, MayaColors.DisabledBtnBg))
    }
    val fgColor = if (enabled) Color.White else MayaColors.TextMuted
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .alpha(if (enabled) 1f else 0.72f)
            .clip(MayaTileChamferShape)
            .background(bgBrush)
            .border(
                width = 0.9.dp,
                brush = Brush.verticalGradient(listOf(MayaColors.SpecularHighlight, MayaColors.HairlineBorder)),
                shape = MayaTileChamferShape
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fgColor,
                modifier = Modifier.size(17.dp)
            )
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = text.uppercase(),
            color = fgColor,
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.8.sp
        )
    }
}

@Composable
fun StatusChip(
    text: String,
    color: Color = MayaColors.AccentEmerald,
    modifier: Modifier = Modifier,
    showDot: Boolean = false
) {
    val shape = CutCornerShape(
        topStart = 3.dp,
        topEnd = 8.dp,
        bottomEnd = 3.dp,
        bottomStart = 8.dp
    )
    Row(
        modifier = modifier
            .clip(shape)
            .background(color.copy(alpha = 0.14f))
            .border(0.8.dp, color.copy(alpha = 0.36f), shape)
            .padding(horizontal = 8.dp, vertical = 3.5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (showDot) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .background(color)
            )
        }
        Text(
            text = text,
            color = color,
            fontFamily = FontFamily.Monospace,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.5.sp,
            maxLines = 1
        )
    }
}

@Composable
fun AnimatedMetricBar(
    progress: Float,
    colors: List<Color>,
    modifier: Modifier = Modifier
) {
    val anim by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(450),
        label = "metricBar"
    )
    val palette = LocalMayaColors.current
    val cStart = colors.firstOrNull() ?: palette.AccentCyan
    val cEnd = colors.lastOrNull() ?: palette.AccentCyanBright

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(9.dp)
    ) {
        val cells = 16
        val gap = 2.5.dp.toPx()
        val cellW = (size.width - gap * (cells - 1)) / cells
        val cellH = 6.dp.toPx()
        val topY = (size.height - cellH) / 2f
        val litCount = (anim * cells).toInt().coerceIn(if (anim > 0f) 1 else 0, cells)

        for (i in 0 until cells) {
            val x = i * (cellW + gap)
            val frac = i.toFloat() / (cells - 1).coerceAtLeast(1)
            val cellColor = lerp(cStart, cEnd, frac)
            val active = i < litCount
            drawRoundRect(
                color = if (active) cellColor else palette.SubtleTrack,
                topLeft = Offset(x, topY),
                size = Size(cellW, cellH),
                cornerRadius = CornerRadius(1.5.dp.toPx(), 1.5.dp.toPx())
            )
        }
    }
}

@Composable
fun ComfortRingGauge(score: Int, hasData: Boolean = true) {
    val clamped = score.coerceIn(0, 100)
    val sweep by animateFloatAsState(
        targetValue = if (hasData) (clamped / 100f) * 360f else 0f,
        animationSpec = tween(500),
        label = "comfortSweep"
    )
    val ringColor = when {
        !hasData -> MayaColors.TextDim
        clamped >= 75 -> MayaColors.AccentEmerald
        clamped >= 45 -> MayaColors.AccentYellow
        else -> MayaColors.AccentRose
    }
    val shape = CutCornerShape(
        topStart = 4.dp,
        topEnd = 12.dp,
        bottomEnd = 4.dp,
        bottomStart = 12.dp
    )

    val palette = LocalMayaColors.current
    Row(
        modifier = Modifier
            .height(42.dp)
            .clip(shape)
            .background(palette.GlassSurface2)
            .border(0.85.dp, ringColor.copy(alpha = if (hasData) 0.36f else 0.24f), shape)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Canvas(modifier = Modifier.size(24.dp)) {
            val strokePx = 2.8.dp.toPx()
            val inset = strokePx / 2f + 1.dp.toPx()
            val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
            val arcOffset = Offset(inset, inset)
            val stroke = Stroke(width = strokePx, cap = StrokeCap.Round)

            drawArc(
                color = palette.SubtleTrack,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = arcOffset,
                size = arcSize,
                style = stroke
            )
            if (sweep > 0f) {
                drawArc(
                    color = ringColor,
                    startAngle = -90f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = arcOffset,
                    size = arcSize,
                    style = stroke
                )
            }
        }
        Column(verticalArrangement = Arrangement.Center) {
            Text(
                text = "AI INDEX",
                color = MayaColors.TextMuted,
                fontFamily = FontFamily.Monospace,
                fontSize = 7.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp,
                lineHeight = 8.sp
            )
            Text(
                text = if (hasData) "$clamped%" else "--%",
                style = TabularNumStyle.copy(
                    color = if (hasData) MayaColors.TextPrimary else MayaColors.TextMuted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                    lineHeight = 14.sp
                )
            )
        }
    }
}

private data class DockItem(
    val indexCode: String,
    val title: String,
    val icon: ImageVector
)

@Composable
fun FloatingBottomDock(
    selectedTab: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    hasAppUpdate: Boolean = false
) {
    val haptics = LocalHapticFeedback.current
    val items = remember {
        listOf(
            DockItem("01", "CORE", Icons.Rounded.Radar),
            DockItem("02", "BRAIN", Icons.Rounded.Psychology),
            DockItem("03", "SCOPE", Icons.AutoMirrored.Rounded.ShowChart),
            DockItem("04", "SYNTH", Icons.Rounded.GraphicEq),
            DockItem("05", "SYS", Icons.Rounded.Tune)
        )
    }

    val dockShape = CutCornerShape(
        topStart = 8.dp,
        topEnd = 20.dp,
        bottomEnd = 8.dp,
        bottomStart = 20.dp
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    0.0f to Color.Transparent,
                    0.35f to MayaColors.ObsidianBg.copy(alpha = 0.90f),
                    1.0f to MayaColors.ObsidianBg
                )
            )
            .navigationBarsPadding()
            .padding(start = 12.dp, end = 12.dp, top = 22.dp, bottom = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(66.dp)
                .clip(dockShape)
                .background(MayaColors.DockSurface)
                .border(
                    width = 0.9.dp,
                    brush = Brush.verticalGradient(
                        listOf(MayaColors.DockBorderTop, MayaColors.DockBorderBottom)
                    ),
                    shape = dockShape
                )
                .padding(5.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEachIndexed { idx, item ->
                val active = idx == selectedTab
                val itemShape = CutCornerShape(
                    topStart = 4.dp,
                    topEnd = 11.dp,
                    bottomEnd = 4.dp,
                    bottomStart = 11.dp
                )
                val ledColor = when (idx) {
                    0 -> MayaColors.AccentCyanBright
                    1 -> MayaColors.AccentIndigo
                    else -> MayaColors.SignalOrange
                }
                val fg by animateColorAsState(
                    targetValue = if (active) MayaColors.TextPrimary else MayaColors.TextMuted,
                    animationSpec = tween(220),
                    label = "dockFg"
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp)
                        .clip(itemShape)
                        .then(
                            if (active) {
                                Modifier
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(
                                                ledColor.copy(alpha = 0.16f),
                                                MayaColors.ActiveTileBottom
                                            )
                                        )
                                    )
                                    .border(
                                        width = 0.75.dp,
                                        color = ledColor.copy(alpha = 0.38f),
                                        shape = itemShape
                                    )
                            } else Modifier
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            if (!active) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelect(idx)
                            }
                        }
                        .padding(top = 4.dp, bottom = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Box(
                        modifier = Modifier
                            .width(20.dp)
                            .height(2.5.dp)
                            .clip(RoundedCornerShape(1.dp))
                            .background(if (active) ledColor else MayaColors.SubtleTrack)
                    )
                    Box {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = item.title,
                            tint = if (active) ledColor else fg,
                            modifier = Modifier.size(18.dp)
                        )
                        if (idx == 4 && hasAppUpdate) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .align(Alignment.TopEnd)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(MayaColors.AccentEmerald)
                                    .border(1.dp, MayaColors.DockSurface, RoundedCornerShape(4.dp))
                            )
                        }
                    }
                    Text(
                        text = "${item.indexCode} ${item.title}",
                        color = fg,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 8.sp,
                        fontWeight = if (active) FontWeight.ExtraBold else FontWeight.Medium,
                        letterSpacing = 0.2.sp,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
