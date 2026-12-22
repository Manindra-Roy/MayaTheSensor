package com.maya.sentinel.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maya.sentinel.data.MayaHistoryPoint
import com.maya.sentinel.ui.theme.LocalMayaColors
import com.maya.sentinel.ui.theme.MayaColors
import com.maya.sentinel.ui.theme.TabularNumStyle
import kotlin.math.roundToInt

@Composable
fun TelemetryChartCanvas(
    history: List<MayaHistoryPoint>,
    modifier: Modifier = Modifier,
    predTemp30m: Float? = null,
    airSlopeCPerHr: Float = 0f
) {
    var showAir by remember { mutableStateOf(true) }
    var showHum by remember { mutableStateOf(true) }
    var showProbe by remember { mutableStateOf(true) }
    var scrubIdx by remember { mutableIntStateOf(-1) }

    val hasForecast = history.isNotEmpty() && predTemp30m != null
    val allTemps = remember(history, showAir, showProbe, predTemp30m) {
        buildList {
            if (showAir) {
                history.forEach { add(it.airTempC) }
                if (predTemp30m != null) add(predTemp30m)
            }
            if (showProbe) history.forEach { add(it.probeTempC) }
        }
    }
    val tMin = if (allTemps.isNotEmpty()) (allTemps.min() - 2f) else 15f
    val tMax = if (allTemps.isNotEmpty()) (allTemps.max() + 2f) else 40f

    val palette = LocalMayaColors.current
    val scopeShape = CutCornerShape(
        topStart = 5.dp,
        topEnd = 15.dp,
        bottomEnd = 5.dp,
        bottomStart = 15.dp
    )

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp)
                .clip(scopeShape)
                .background(palette.ScopeBg)
                .border(0.85.dp, palette.ScopeBorder, scopeShape)
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(history.size, hasForecast) {
                        detectTapGestures(
                            onPress = { pos ->
                                if (history.isNotEmpty()) {
                                    val plotW = if (hasForecast) size.width * 0.82f else size.width.toFloat()
                                    val ratio = (pos.x / plotW.coerceAtLeast(1f)).coerceIn(0f, 1f)
                                    scrubIdx = (ratio * (history.size - 1)).roundToInt()
                                    tryAwaitRelease()
                                    scrubIdx = -1
                                }
                            }
                        )
                    }
                    .pointerInput(history.size, hasForecast) {
                        detectDragGestures(
                            onDragStart = { pos ->
                                if (history.isNotEmpty()) {
                                    val plotW = if (hasForecast) size.width * 0.82f else size.width.toFloat()
                                    val ratio = (pos.x / plotW.coerceAtLeast(1f)).coerceIn(0f, 1f)
                                    scrubIdx = (ratio * (history.size - 1)).roundToInt()
                                }
                            },
                            onDrag = { change, _ ->
                                if (history.isNotEmpty()) {
                                    val plotW = if (hasForecast) size.width * 0.82f else size.width.toFloat()
                                    val ratio = (change.position.x / plotW.coerceAtLeast(1f)).coerceIn(0f, 1f)
                                    scrubIdx = (ratio * (history.size - 1)).roundToInt()
                                }
                            },
                            onDragEnd = { scrubIdx = -1 },
                            onDragCancel = { scrubIdx = -1 }
                        )
                    }
            ) {
                val padV = 22.dp.toPx()
                val usableH = size.height - padV * 2f
                val dashGrid = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))

                // Oscilloscope graticule grid (horizontal & vertical)
                listOf(0.2f, 0.5f, 0.8f).forEach { frac ->
                    val y = size.height * frac
                    drawLine(
                        color = palette.ScopeGridH,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 0.75.dp.toPx(),
                        pathEffect = dashGrid
                    )
                }
                listOf(0.25f, 0.5f, 0.75f).forEach { frac ->
                    val x = size.width * frac
                    drawLine(
                        color = palette.ScopeGridV,
                        start = Offset(x, 0f),
                        end = Offset(x, size.height),
                        strokeWidth = 0.75.dp.toPx(),
                        pathEffect = dashGrid
                    )
                }

                // Corner reticle L-brackets
                val brk = 8.dp.toPx()
                val ins = 6.dp.toPx()
                val brkColor = palette.AccentCyanBright.copy(alpha = 0.35f)
                val sw = 1.dp.toPx()
                drawLine(brkColor, Offset(ins, ins), Offset(ins + brk, ins), sw)
                drawLine(brkColor, Offset(ins, ins), Offset(ins, ins + brk), sw)
                drawLine(brkColor, Offset(size.width - ins, size.height - ins), Offset(size.width - ins - brk, size.height - ins), sw)
                drawLine(brkColor, Offset(size.width - ins, size.height - ins), Offset(size.width - ins, size.height - ins - brk), sw)

                if (history.isEmpty()) return@Canvas

                val plotW = if (hasForecast) size.width * 0.82f else size.width

                if (hasForecast) {
                    drawRect(
                        color = palette.AccentIndigo.copy(alpha = 0.08f),
                        topLeft = Offset(plotW, 0f),
                        size = Size(size.width - plotW, size.height)
                    )
                    drawLine(
                        color = palette.AccentIndigo.copy(alpha = 0.40f),
                        start = Offset(plotW, 0f),
                        end = Offset(plotW, size.height),
                        strokeWidth = 0.9.dp.toPx(),
                        pathEffect = dashGrid
                    )
                }

                fun mapPoints(values: List<Float>, minV: Float, maxV: Float): List<Offset> {
                    if (values.size == 1) {
                        val norm = ((values[0] - minV) / (maxV - minV).coerceAtLeast(0.5f)).coerceIn(0f, 1f)
                        val y = (size.height - padV) - norm * usableH
                        return listOf(Offset(0f, y), Offset(plotW, y))
                    }
                    return values.mapIndexed { i, v ->
                        val x = (i.toFloat() / (values.size - 1)) * plotW
                        val norm = ((v - minV) / (maxV - minV).coerceAtLeast(0.5f)).coerceIn(0f, 1f)
                        val y = (size.height - padV) - norm * usableH
                        Offset(x, y)
                    }
                }

                fun smoothPath(pts: List<Offset>): Path {
                    val p = Path()
                    if (pts.isEmpty()) return p
                    p.moveTo(pts.first().x, pts.first().y)
                    for (i in 1 until pts.size) {
                        val prev = pts[i - 1]
                        val cur = pts[i]
                        val midX = (prev.x + cur.x) / 2f
                        p.cubicTo(midX, prev.y, midX, cur.y, cur.x, cur.y)
                    }
                    return p
                }

                if (showHum) {
                    val pts = mapPoints(history.map { it.humidityPct }, 0f, 100f)
                    val line = smoothPath(pts)
                    val fill = Path().apply {
                        addPath(line)
                        lineTo(pts.last().x, size.height)
                        lineTo(pts.first().x, size.height)
                        close()
                    }
                    drawPath(
                        path = fill,
                        brush = Brush.verticalGradient(
                            0.0f to palette.AccentEmerald.copy(alpha = 0.24f),
                            0.65f to palette.AccentEmerald.copy(alpha = 0.05f),
                            1.0f to Color.Transparent
                        )
                    )
                    drawPath(line, palette.AccentEmerald.copy(alpha = 0.22f), style = Stroke(6.dp.toPx(), cap = StrokeCap.Round))
                    drawPath(line, palette.AccentEmerald, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
                }

                if (showAir) {
                    val pts = mapPoints(history.map { it.airTempC }, tMin, tMax)
                    val line = smoothPath(pts)
                    val fill = Path().apply {
                        addPath(line)
                        lineTo(pts.last().x, size.height)
                        lineTo(pts.first().x, size.height)
                        close()
                    }
                    drawPath(
                        path = fill,
                        brush = Brush.verticalGradient(
                            0.0f to palette.AccentCyanBright.copy(alpha = 0.30f),
                            0.65f to palette.AccentCyanBright.copy(alpha = 0.06f),
                            1.0f to Color.Transparent
                        )
                    )
                    drawPath(line, palette.AccentCyanBright.copy(alpha = 0.24f), style = Stroke(6.dp.toPx(), cap = StrokeCap.Round))
                    drawPath(line, palette.AccentCyanBright, style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round))

                    if (hasForecast && predTemp30m != null) {
                        val lastPt = pts.last()
                        val predNorm = ((predTemp30m - tMin) / (tMax - tMin).coerceAtLeast(0.5f)).coerceIn(0f, 1f)
                        val predY = (size.height - padV) - predNorm * usableH
                        val predEnd = Offset(size.width - 6.dp.toPx(), predY)
                        drawLine(
                            color = palette.AccentIndigo,
                            start = lastPt,
                            end = predEnd,
                            strokeWidth = 2.dp.toPx(),
                            cap = StrokeCap.Round,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))
                        )
                        drawCircle(palette.AccentIndigo.copy(alpha = 0.35f), 7.dp.toPx(), predEnd)
                        drawCircle(palette.AccentCyanBright, 3.5.dp.toPx(), predEnd)
                    }
                }

                if (showProbe) {
                    val pts = mapPoints(history.map { it.probeTempC }, tMin, tMax)
                    val line = smoothPath(pts)
                    drawPath(
                        path = line,
                        color = palette.SignalOrange.copy(alpha = 0.18f),
                        style = Stroke(5.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f)))
                    )
                    drawPath(
                        path = line,
                        color = palette.AccentYellow,
                        style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f)))
                    )
                }

                // Vernier scrubbing crosshair & glowing halos
                if (scrubIdx in history.indices) {
                    val x = if (history.size > 1) {
                        (scrubIdx.toFloat() / (history.size - 1)) * plotW
                    } else plotW / 2f
                    drawLine(
                        color = palette.SignalOrange.copy(alpha = 0.75f),
                        start = Offset(x, 0f),
                        end = Offset(x, size.height),
                        strokeWidth = 1.2.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f))
                    )
                    val sample = history[scrubIdx]
                    if (showAir) {
                        val norm = ((sample.airTempC - tMin) / (tMax - tMin).coerceAtLeast(0.5f)).coerceIn(0f, 1f)
                        val y = (size.height - padV) - norm * usableH
                        drawCircle(palette.AccentCyanBright.copy(alpha = 0.35f), 8.dp.toPx(), Offset(x, y))
                        drawCircle(palette.AccentCyanBright, 4.dp.toPx(), Offset(x, y))
                    }
                    if (showHum) {
                        val norm = (sample.humidityPct / 100f).coerceIn(0f, 1f)
                        val y = (size.height - padV) - norm * usableH
                        drawCircle(palette.AccentEmerald.copy(alpha = 0.35f), 8.dp.toPx(), Offset(x, y))
                        drawCircle(palette.AccentEmerald, 4.dp.toPx(), Offset(x, y))
                    }
                    if (showProbe) {
                        val norm = ((sample.probeTempC - tMin) / (tMax - tMin).coerceAtLeast(0.5f)).coerceIn(0f, 1f)
                        val y = (size.height - padV) - norm * usableH
                        drawCircle(palette.AccentYellow.copy(alpha = 0.35f), 7.dp.toPx(), Offset(x, y))
                        drawCircle(palette.AccentYellow, 3.5.dp.toPx(), Offset(x, y))
                    }
                }
            }

            if (history.isEmpty()) {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ShowChart,
                        contentDescription = null,
                        tint = MayaColors.AccentCyanBright.copy(alpha = 0.55f),
                        modifier = Modifier.size(26.dp)
                    )
                    Text(
                        text = "CH1–CH3 // STANDBY — AWAITING TELEMETRY",
                        color = MayaColors.TextMuted,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.5.sp
                    )
                }
            } else {
                if (hasForecast && predTemp30m != null) {
                    Text(
                        text = "+30M ${"%.1f".format(predTemp30m)}°",
                        style = TabularNumStyle.copy(
                            color = MayaColors.AccentIndigo,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(end = 8.dp, top = 7.dp)
                    )
                }
                Text(
                    text = "${"%.0f".format(tMax)}°",
                    style = TabularNumStyle.copy(
                        color = MayaColors.TextMuted,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 10.dp, top = 8.dp)
                )
                Text(
                    text = "${"%.0f".format(tMin)}°",
                    style = TabularNumStyle.copy(
                        color = MayaColors.TextMuted,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 10.dp, bottom = 8.dp)
                )
            }

            // Vernier Cursor Readout Pill
            if (scrubIdx in history.indices) {
                val p = history[scrubIdx]
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                        .clip(CutCornerShape(topStart = 3.dp, topEnd = 8.dp, bottomEnd = 3.dp, bottomStart = 8.dp))
                        .background(MayaColors.ToastSurface)
                        .border(0.85.dp, MayaColors.CyanBorder, CutCornerShape(topStart = 3.dp, topEnd = 8.dp, bottomEnd = 3.dp, bottomStart = 8.dp))
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "A:${"%.1f".format(p.airTempC)}°",
                        style = TabularNumStyle.copy(color = MayaColors.AccentCyanBright, fontFamily = FontFamily.Monospace, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = "H:${"%.0f".format(p.humidityPct)}%",
                        style = TabularNumStyle.copy(color = MayaColors.AccentEmerald, fontFamily = FontFamily.Monospace, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = "P:${"%.1f".format(p.probeTempC)}°",
                        style = TabularNumStyle.copy(color = MayaColors.AccentYellow, fontFamily = FontFamily.Monospace, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Hardware Channel Toggle Keys
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ChannelToggleKey("CH1:AIR", MayaColors.AccentCyanBright, showAir) { showAir = !showAir }
            ChannelToggleKey("CH2:RH", MayaColors.AccentEmerald, showHum) { showHum = !showHum }
            ChannelToggleKey("CH3:PRB", MayaColors.AccentYellow, showProbe) { showProbe = !showProbe }
            if (hasForecast) {
                Text(
                    text = "${"%+.1f".format(airSlopeCPerHr)}°/h",
                    style = TabularNumStyle.copy(
                        color = MayaColors.AccentIndigo,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
        }
    }
}

@Composable
private fun ChannelToggleKey(
    label: String,
    color: Color,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val shape = CutCornerShape(
        topStart = 3.dp,
        topEnd = 8.dp,
        bottomEnd = 3.dp,
        bottomStart = 8.dp
    )
    Row(
        modifier = Modifier
            .alpha(if (enabled) 1f else 0.42f)
            .clip(shape)
            .background(if (enabled) color.copy(alpha = 0.14f) else MayaColors.SubtleSurface)
            .border(0.85.dp, if (enabled) color.copy(alpha = 0.40f) else MayaColors.HairlineBorder, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .background(color)
        )
        Text(
            text = label,
            color = if (enabled) MayaColors.TextPrimary else MayaColors.TextMuted,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
        )
    }
}
