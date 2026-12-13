package com.dasein.poryadok.ui.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import com.dasein.poryadok.ui.common.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dasein.poryadok.ui.theme.LocalExtra
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

@Composable
fun ProgressRing(
    progress: Float,
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 64.dp,
    stroke: Dp = 7.dp,
    content: @Composable () -> Unit = {},
) {
    val track = LocalExtra.current.line
    val fraction = motionProgress(progress)
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val s = stroke.toPx()
            val arc = Size(this.size.width - s, this.size.height - s)
            val tl = Offset(s / 2, s / 2)
            drawArc(track, -90f, 360f, false, tl, arc, style = Stroke(s))
            drawArc(color, -90f, 360f * fraction.value, false, tl, arc, style = Stroke(s, cap = StrokeCap.Round))
        }
        content()
    }
}

/**
 * Столбики; последний (текущий) можно выделить. Касание столбика показывает его значение,
 * двумя пальцами — масштаб, двойное касание — весь период. [format] — как подписать значение (например, «5 432 шага»).
 */
@Composable
fun BarChart(
    values: List<Float>,
    labels: List<String>,
    color: Color,
    modifier: Modifier = Modifier,
    height: Dp = 140.dp,
    highlight: Int = -1,
    target: Float? = null,
    format: (Float) -> String = { chartNumber(it) },
    bubble: ((Int) -> String)? = null,
    thin: Boolean = false,
) {
    val extra = LocalExtra.current
    val dim = extra.dim
    val line = extra.line
    val onSurface = MaterialTheme.colorScheme.onSurface
    val surface = MaterialTheme.colorScheme.surface
    val measurer = rememberTextMeasurer()
    val labelStyle = TextStyle(fontSize = 10.sp, color = dim)
    val bubbleStyle = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    val z = rememberChartZoom(values.size)
    // Ось ординат: «круглые» деления от нуля, слева подписи — видно порядок величин.
    val ticks = axisTicks(max(values.maxOrNull() ?: 0f, target ?: 0f))
    val maxV = ticks.last().coerceAtLeast(1f)
    val tickLabels = ticks.map { axisNumber(it) }
    val axisStyle = TextStyle(fontSize = 9.sp, color = dim)
    val valueStyle = TextStyle(fontSize = 9.sp, color = onSurface, fontWeight = FontWeight.Medium)
    val ax = (tickLabels.maxOfOrNull { measurer.measure(it, axisStyle).size.width } ?: 0) + with(LocalDensity.current) { 6.dp.toPx() }
    val n = values.size.coerceAtLeast(1)
    val labelH = with(LocalDensity.current) { 18.dp.toPx() }
    // Сверху оставлено место под плашку со значением даже над самым высоким столбиком.
    val topPad = with(LocalDensity.current) { 38.dp.toPx() }
    Canvas(
        modifier.fillMaxWidth().height(height + 18.dp + 38.dp)
            .chartGestures(z, values, ax, (n / 4f).coerceAtLeast(1f)) { o ->
                val slot = z.width * z.scale / n
                ((o.x - ax + z.shift) / slot).toInt().takeIf { it in values.indices } ?: -1
            },
    ) {
        val pw = size.width - ax
        z.width = pw
        val h = size.height - labelH - topPad
        val slot = pw * z.scale / n
        val bw = slot * .62f
        val sel = z.selected
        ticks.forEachIndexed { i, t ->
            val y = topPad + h * (1 - t / maxV)
            if (i > 0) drawLine(line.copy(alpha = .6f), Offset(ax, y), Offset(size.width, y), 1f)
            val tl = measurer.measure(tickLabels[i], axisStyle)
            drawText(tl, topLeft = Offset(ax - tl.size.width - 4f, (y - tl.size.height / 2).coerceAtLeast(0f)))
        }
        clipRect(ax, 0f, size.width, size.height) {
            values.forEachIndexed { i, v ->
                val x0 = ax + i * slot - z.shift
                if (x0 + slot < ax || x0 > size.width) return@forEachIndexed
                val bh = h * (v / maxV)
                val active = if (sel >= 0) i == sel else (highlight == -1 || i == highlight)
                if (thin) {
                    // Тонкий скруглённый столбик с градиентом от светлого к насыщенному.
                    val tw = bw.coerceAtMost(9.dp.toPx()).coerceAtLeast(2f)
                    val th = bh.coerceAtLeast(tw)
                    val al = if (active) 1f else .45f
                    val top = topPad + h - th
                    drawRoundRect(
                        androidx.compose.ui.graphics.Brush.verticalGradient(
                            listOf(androidx.compose.ui.graphics.lerp(color, Color.White, .35f).copy(alpha = al), color.copy(alpha = al)), startY = top, endY = topPad + h,
                        ),
                        Offset(x0 + (slot - tw) / 2, top), Size(tw, th), CornerRadius(tw / 2, tw / 2),
                    )
                } else drawRoundRect(
                    if (active) color else color.copy(alpha = .45f), Offset(x0 + (slot - bw) / 2, topPad + h - bh), Size(bw, bh.coerceAtLeast(2f)),
                    CornerRadius(6f, 6f),
                )
                // Значение над столбиком (если помещается в слот).
                if (v > 0f && i != sel) {
                    val vt = measurer.measure(barValueLabel(v, maxV, z.scale >= 1.8f), valueStyle)
                    if (vt.size.width <= slot - 2f) drawText(vt, topLeft = Offset(x0 + (slot - vt.size.width) / 2, (topPad + h - bh.coerceAtLeast(2f) - vt.size.height - 2f).coerceAtLeast(0f)))
                }
            }
            // Подписи под столбиками: все, если помещаются, иначе через одну-две.
            val maxLabelW = labels.maxOfOrNull { measurer.measure(it, labelStyle).size.width } ?: 0
            val every = if (slot <= 0f) 1 else kotlin.math.ceil((maxLabelW + 6f) / slot).toInt().coerceAtLeast(1)
            labels.forEachIndexed { i, l ->
                if (i % every != 0 && i != sel) return@forEachIndexed
                val cx = ax + i * slot - z.shift + slot / 2
                if (cx < ax - slot || cx > size.width + slot) return@forEachIndexed
                val t = measurer.measure(l, if (i == sel) labelStyle.copy(color = onSurface, fontWeight = FontWeight.Bold) else labelStyle)
                drawText(t, topLeft = Offset((cx - t.size.width / 2).coerceIn(ax, (size.width - t.size.width).coerceAtLeast(ax)), topPad + h + 4f))
            }
        }
        if (target != null) {
            val y = topPad + h * (1 - target / maxV)
            drawLine(dim, Offset(ax, y), Offset(size.width, y), 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
        }
        drawLine(line, Offset(ax, topPad + h), Offset(size.width, topPad + h), 2f)
        drawLine(line, Offset(ax, topPad), Offset(ax, topPad + h), 2f)
        if (sel in values.indices) {
            val cx = ax + sel * slot - z.shift + slot / 2
            val top = topPad + h - h * (values[sel] / maxV)
            val label = labels.getOrNull(sel)?.let { "$it · " } ?: ""
            chartBubble(measurer, bubble?.invoke(sel) ?: (label + format(values[sel])), Offset(cx, top), onSurface, surface, bubbleStyle)
        }
    }
}

/**
 * Парные столбики (например, доходы и расходы) по периодам: в каждом слоте два столбика рядом.
 * Касание слота показывает оба значения, двумя пальцами — масштаб, двойное касание — весь период.
 */
@Composable
fun DualBarChart(
    a: List<Float>,
    b: List<Float>,
    labels: List<String>,
    colorA: Color,
    colorB: Color,
    modifier: Modifier = Modifier,
    height: Dp = 150.dp,
    format: (Float) -> String = { chartNumber(it) },
    bubble: ((Int) -> String)? = null,
    showA: Boolean = true,
    showB: Boolean = true,
) {
    val extra = LocalExtra.current
    val dim = extra.dim
    val line = extra.line
    val onSurface = MaterialTheme.colorScheme.onSurface
    val surface = MaterialTheme.colorScheme.surface
    val measurer = rememberTextMeasurer()
    val labelStyle = TextStyle(fontSize = 10.sp, color = dim)
    val bubbleStyle = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    val n = maxOf(a.size, b.size).coerceAtLeast(1)
    // Масштаб — только по видимым рядам: скрыли один — шкала подстраивается под другой.
    val sums = (0 until n).map { maxOf(if (showA) a.getOrElse(it) { 0f } else 0f, if (showB) b.getOrElse(it) { 0f } else 0f) }
    val z = rememberChartZoom(n)
    val ticks = axisTicks(sums.maxOrNull() ?: 0f)
    val maxV = ticks.last().coerceAtLeast(1f)
    val tickLabels = ticks.map { axisNumber(it) }
    val axisStyle = TextStyle(fontSize = 9.sp, color = dim)
    val valueStyle = TextStyle(fontSize = 8.sp, color = onSurface, fontWeight = FontWeight.Medium)
    val ax = (tickLabels.maxOfOrNull { measurer.measure(it, axisStyle).size.width } ?: 0) + with(LocalDensity.current) { 6.dp.toPx() }
    val labelH = with(LocalDensity.current) { 18.dp.toPx() }
    val topPad = with(LocalDensity.current) { 38.dp.toPx() }
    Canvas(
        modifier.fillMaxWidth().height(height + 18.dp + 38.dp)
            .chartGestures(z, sums, ax, (n / 4f).coerceAtLeast(1f)) { o ->
                val slot = z.width * z.scale / n
                ((o.x - ax + z.shift) / slot).toInt().takeIf { it in 0 until n } ?: -1
            },
    ) {
        val pw = size.width - ax
        z.width = pw
        val h = size.height - labelH - topPad
        val slot = pw * z.scale / n
        val bw = slot * .34f
        val gap = slot * .04f
        val sel = z.selected
        ticks.forEachIndexed { i, t ->
            val y = topPad + h * (1 - t / maxV)
            if (i > 0) drawLine(line.copy(alpha = .6f), Offset(ax, y), Offset(size.width, y), 1f)
            val tl = measurer.measure(tickLabels[i], axisStyle)
            drawText(tl, topLeft = Offset(ax - tl.size.width - 4f, (y - tl.size.height / 2).coerceAtLeast(0f)))
        }
        clipRect(ax, 0f, size.width, size.height) {
            (0 until n).forEach { i ->
                val x0 = ax + i * slot - z.shift
                if (x0 + slot < ax || x0 > size.width) return@forEach
                val dimmed = sel >= 0 && i != sel
                val cx = x0 + slot / 2
                val ha = if (showA) h * (a.getOrElse(i) { 0f } / maxV) else 0f
                val hb = if (showB) h * (b.getOrElse(i) { 0f } / maxV) else 0f
                val both = showA && showB
                // Один ряд — столбик по центру и шире.
                val w1 = if (both) bw else slot * .5f
                val xa = if (both) cx - gap - bw else cx - w1 / 2
                val xb = if (both) cx + gap else cx - w1 / 2
                if (ha > 0f) drawRoundRect(if (dimmed) colorA.copy(alpha = .35f) else colorA, Offset(xa, topPad + h - ha), Size(w1, ha.coerceAtLeast(2f)), CornerRadius(5f, 5f))
                if (hb > 0f) drawRoundRect(if (dimmed) colorB.copy(alpha = .35f) else colorB, Offset(xb, topPad + h - hb), Size(w1, hb.coerceAtLeast(2f)), CornerRadius(5f, 5f))
                // Значения над столбиками; в тесном слоте пропускаются (приблизьте график — появятся).
                if (i != sel) {
                    val room = if (both) bw + gap * 2 else slot - 2f
                    listOf(Triple(a.getOrElse(i) { 0f }, ha, xa).takeIf { showA }, Triple(b.getOrElse(i) { 0f }, hb, xb).takeIf { showB }).forEach { e ->
                        if (e == null || e.first <= 0f) return@forEach
                        val vt = measurer.measure(barValueLabel(e.first, maxV, z.scale >= 1.8f), valueStyle)
                        if (vt.size.width <= room) drawText(vt, topLeft = Offset(e.third + w1 / 2 - vt.size.width / 2, (topPad + h - e.second.coerceAtLeast(2f) - vt.size.height - 2f).coerceAtLeast(0f)))
                    }
                }
            }
            val maxLabelW = labels.maxOfOrNull { measurer.measure(it, labelStyle).size.width } ?: 0
            val every = if (slot <= 0f) 1 else kotlin.math.ceil((maxLabelW + 6f) / slot).toInt().coerceAtLeast(1)
            labels.forEachIndexed { i, l ->
                if (i % every != 0 && i != sel) return@forEachIndexed
                val cx = ax + i * slot - z.shift + slot / 2
                if (cx < ax - slot || cx > size.width + slot) return@forEachIndexed
                val t = measurer.measure(l, if (i == sel) labelStyle.copy(color = onSurface, fontWeight = FontWeight.Bold) else labelStyle)
                drawText(t, topLeft = Offset((cx - t.size.width / 2).coerceIn(ax, (size.width - t.size.width).coerceAtLeast(ax)), topPad + h + 4f))
            }
        }
        drawLine(line, Offset(ax, topPad + h), Offset(size.width, topPad + h), 2f)
        drawLine(line, Offset(ax, topPad), Offset(ax, topPad + h), 2f)
        if (sel in 0 until n) {
            val cx = ax + sel * slot - z.shift + slot / 2
            val top = topPad + h - h * (sums[sel] / maxV)
            val label = labels.getOrNull(sel)?.let { "$it · " } ?: ""
            chartBubble(measurer, bubble?.invoke(sel) ?: (label + listOfNotNull(format(a.getOrElse(sel) { 0f }).takeIf { showA }, format(b.getOrElse(sel) { 0f }).takeIf { showB }).joinToString(" / ")), Offset(cx, top), onSurface, surface, bubbleStyle)
        }
    }
}

/** Деления оси: 0 и 3–5 «круглых» значений (1, 2, 2,5, 5 × 10ⁿ), последнее — не меньше максимума. */
fun axisTicks(maxValue: Float, parts: Int = 4): List<Float> {
    if (maxValue <= 0f) return listOf(0f, 1f)
    val raw = maxValue / parts
    val mag = Math.pow(10.0, kotlin.math.floor(kotlin.math.log10(raw.toDouble()))).toFloat()
    val step = listOf(1f, 2f, 2.5f, 5f, 10f).map { it * mag }.first { it >= raw }
    val top = kotlin.math.ceil(maxValue / step) * step
    return generateSequence(0f) { it + step }.takeWhile { it <= top + step / 2 }.toList()
}

/**
 * Значение над столбиком в тех же единицах, что и ось: если ось в тысячах — 2567 пишется «2,6», в миллионах — «1,2»,
 * иначе число как есть («950»). [scaleMax] — верх оси.
 */
fun barValueLabel(v: Float, scaleMax: Float, full: Boolean = false): String {
    // При увеличении — точное значение: 2,9 → 2894.
    if (full) return if (kotlin.math.abs(v - Math.round(v)) < 0.05f) Math.round(v).toString() else "%.1f".format(java.util.Locale.US, v).replace('.', ',')
    fun one(x: Float): String {
        val r = Math.round(x * 10f) / 10f
        return if (r == Math.round(r).toFloat()) Math.round(r).toString() else "%.1f".format(java.util.Locale.US, r).replace('.', ',')
    }
    return when {
        scaleMax >= 1_000_000f -> one(v / 1_000_000f)
        scaleMax >= 1_000f -> one(v / 1_000f)
        else -> chartNumber(v)
    }
}

/** Коротко для оси: 950, 1,5 тыс, 12 тыс, 1,2 млн. */
fun axisNumber(v: Float): String {
    val a = kotlin.math.abs(v)
    fun one(x: Float) = (if (x >= 10f || kotlin.math.abs(x - Math.round(x)) < 0.05f) Math.round(x).toString() else "%.1f".format(java.util.Locale.US, x).replace('.', ','))
    return when {
        a >= 1_000_000f -> one(v / 1_000_000f) + " млн"
        a >= 1_000f -> one(v / 1_000f) + " тыс"
        else -> chartNumber(v)
    }
}

data class Series(val points: List<Float?>, val color: Color, val dashed: Boolean = false, val name: String = "")

/**
 * Линии. Касание показывает значения в ближайшей точке, двумя пальцами — масштаб, двойное касание — сброс.
 * [pointLabels] — подписи точек для подсказки (например, даты), [format] — как подписать значение.
 */
@Composable
fun LineChart(
    series: List<Series>,
    modifier: Modifier = Modifier,
    height: Dp = 160.dp,
    labels: List<String> = emptyList(),
    pointLabels: List<String> = emptyList(),
    format: (Float) -> String = { chartNumber(it) },
    bubble: ((Int) -> String)? = null,
) {
    val extra = LocalExtra.current
    val dim = extra.dim
    val line = extra.line
    val onSurface = MaterialTheme.colorScheme.onSurface
    val surface = MaterialTheme.colorScheme.surface
    val measurer = rememberTextMeasurer()
    val bubbleStyle = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    val all = series.flatMap { s -> s.points.filterNotNull() }
    if (all.isEmpty()) return
    val n = series.maxOf { it.points.size }.coerceAtLeast(1)
    val z = rememberChartZoom(n)
    var lo = all.min()
    var hi = all.max()
    if (hi - lo < 1f) { hi += .5f; lo -= .5f }
    val pad = (hi - lo) * .12f
    lo -= pad; hi += pad
    val topPad = with(LocalDensity.current) { 26.dp.toPx() }
    Column(modifier.fillMaxWidth()) {
        Canvas(
            Modifier.fillMaxWidth().height(height + 26.dp)
                .chartGestures(z, n, 0f, (n / 4f).coerceAtLeast(1f)) { o ->
                    if (n < 2) 0 else (((o.x + z.shift) / (z.width * z.scale)) * (n - 1)).let { Math.round(it) }.coerceIn(0, n - 1)
                },
        ) {
            z.width = size.width
            val w = size.width
            val h = size.height - topPad
            fun x(i: Int) = if (n > 1) z.x(0f, i / (n - 1f)) else w / 2
            fun y(v: Float) = topPad + h * (1 - (v - lo) / (hi - lo))
            // Ось ординат: значение у каждой линии сетки — видно порядок величин.
            drawIntoCanvas { c ->
                val p = android.graphics.Paint().apply { this.color = dim.toArgb(); textSize = 24f; isAntiAlias = true }
                for (k in 0..3) {
                    val yy = topPad + h * k / 3f
                    drawLine(line, Offset(0f, yy), Offset(w, yy), 1.5f)
                    val v = hi - (hi - lo) * k / 3f
                    c.nativeCanvas.drawText(if (hi - lo >= 1000f) axisNumber(v) else chartNumber(v), 4f, yy - 6f, p)
                }
            }
            clipRect(0f, 0f, w, size.height) {
                series.forEach { s ->
                    if (s.points.isEmpty()) return@forEach
                    val path = Path()
                    var started = false
                    s.points.forEachIndexed { i, v ->
                        if (v == null) return@forEachIndexed
                        val px = x(i); val py = y(v)
                        if (!started) { path.moveTo(px, py); started = true } else path.lineTo(px, py)
                        if (!s.dashed) chartDot(s.color, if (i == z.selected) 9f else 5f, Offset(px, py), i, i == z.selected)
                    }
                    drawPath(
                        path, s.color,
                        style = Stroke(
                            width = if (s.dashed) 3f else 5f, cap = StrokeCap.Round,
                            pathEffect = if (s.dashed) PathEffect.dashPathEffect(floatArrayOf(14f, 10f)) else null,
                        ),
                    )
                }
            }
            val sel = z.selected
            if (sel in 0 until n) {
                val px = x(sel)
                drawLine(dim, Offset(px, topPad), Offset(px, size.height), 2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
                val vals = series.mapNotNull { s -> s.points.getOrNull(sel)?.let { v -> (if (s.name.isNotBlank()) "${s.name} " else "") + format(v) } }
                val top = series.mapNotNull { it.points.getOrNull(sel) }.maxOrNull()?.let { y(it) } ?: topPad
                if (vals.isNotEmpty()) {
                    val head = pointLabels.getOrNull(sel)?.let { "$it · " } ?: ""
                    chartBubble(measurer, head + vals.joinToString(" · "), Offset(px, top), onSurface, surface, bubbleStyle)
                }
            }
        }
        if (labels.isNotEmpty() && z.scale <= 1.01f) Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            labels.forEach { Text(it, Modifier.weight(1f), fontSize = 10.sp, color = dim, textAlign = TextAlign.Center, maxLines = 1) }
        }
    }
}

@Composable
fun Donut(slices: List<Pair<Float, Color>>, modifier: Modifier = Modifier, size: Dp = 150.dp, center: @Composable () -> Unit = {}) {
    val track = LocalExtra.current.line
    val total = slices.sumOf { it.first.toDouble() }.toFloat()
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val s = 22.dp.toPx()
            val arc = Size(this.size.width - s, this.size.height - s)
            val tl = Offset(s / 2, s / 2)
            if (total <= 0f) {
                drawArc(track, 0f, 360f, false, tl, arc, style = Stroke(s))
                return@Canvas
            }
            var start = -90f
            slices.forEach { (v, c) ->
                val sweep = 360f * v / total
                drawArc(c, start, (sweep - 1.2f).coerceAtLeast(.5f), false, tl, arc, style = Stroke(s))
                start += sweep
            }
        }
        center()
    }
}

/** Тепловая карта в духе GitHub: столбцы — недели, строки — дни недели. */
@Composable
fun Heatmap(
    values: Map<Long, Float>,
    lastDay: Long,
    weeks: Int,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val empty = LocalExtra.current.line
    Canvas(modifier.fillMaxWidth().height(((weeks.coerceAtMost(26)) * 0 + 7 * 15).dp)) {
        val gap = 3.dp.toPx()
        val cell = ((size.width - gap * (weeks - 1)) / weeks).coerceAtMost((size.height - gap * 6) / 7)
        val lastMonday = com.dasein.poryadok.logic.Dates.weekStart(lastDay)
        for (w in 0 until weeks) {
            val ws = lastMonday - 7L * (weeks - 1 - w)
            for (d in 0 until 7) {
                val day = ws + d
                if (day > lastDay) continue
                val v = values[day] ?: 0f
                val c = if (v <= 0f) empty else color.copy(alpha = .3f + .7f * v.coerceIn(0f, 1f))
                drawRoundRect(c, Offset(w * (cell + gap), d * (cell + gap)), Size(cell, cell), CornerRadius(4f, 4f))
            }
        }
    }
}

/** Радар для «колеса баланса»: значения 0..10. */
@Composable
fun Radar(values: List<Float>, labels: List<String>, color: Color, modifier: Modifier = Modifier, size: Dp = 260.dp) {
    val line = LocalExtra.current.line
    val dim = LocalExtra.current.dim
    val text = MaterialTheme.colorScheme.onSurface
    Canvas(modifier.size(size)) {
        val n = values.size
        val cx = this.size.width / 2
        val cy = this.size.height / 2
        val r = this.size.minDimension / 2 * .72f
        fun pt(i: Int, k: Float) = Offset(
            cx + r * k * cos(2 * PI * i / n - PI / 2).toFloat(),
            cy + r * k * sin(2 * PI * i / n - PI / 2).toFloat(),
        )
        for (ring in 1..5) {
            val p = Path()
            for (i in 0 until n) { val o = pt(i, ring / 5f); if (i == 0) p.moveTo(o.x, o.y) else p.lineTo(o.x, o.y) }
            p.close()
            drawPath(p, line, style = Stroke(1.5f))
        }
        for (i in 0 until n) drawLine(line, Offset(cx, cy), pt(i, 1f), 1.5f)
        val poly = Path()
        values.forEachIndexed { i, v -> val o = pt(i, v / 10f); if (i == 0) poly.moveTo(o.x, o.y) else poly.lineTo(o.x, o.y) }
        poly.close()
        drawPath(poly, color.copy(alpha = .35f))
        drawPath(poly, color, style = Stroke(4f))
        drawIntoCanvas { c ->
            val p = android.graphics.Paint().apply {
                this.color = text.toArgb(); textSize = 28f; isAntiAlias = true; textAlign = android.graphics.Paint.Align.CENTER
            }
            val pv = android.graphics.Paint(p).apply { this.color = dim.toArgb(); textSize = 24f }
            labels.forEachIndexed { i, l ->
                val o = pt(i, 1.22f)
                c.nativeCanvas.drawText(l, o.x, o.y, p)
                c.nativeCanvas.drawText(values[i].toInt().toString(), o.x, o.y + 26f, pv)
            }
        }
    }
}

/**
 * Почасовой график (шаги за день): тонкие скруглённые столбики с градиентом, справа подписи оси и тонкие линии сетки,
 * снизу часы 0, 4, … 24. Нажатие на столбик показывает плашку с двумя строками ([title] и [subtitle]),
 * соединённую с вершиной столбика тонкой вертикальной линией; повторное нажатие скрывает её.
 */
@Composable
fun HourlyBarChart(
    values: List<Float>,
    color: Color,
    modifier: Modifier = Modifier,
    height: Dp = 150.dp,
    title: (Int) -> String,
    subtitle: (Int) -> String,
) {
    val extra = LocalExtra.current
    val dim = extra.dim
    val measurer = rememberTextMeasurer()
    val axisStyle = TextStyle(fontSize = 10.sp, color = dim)
    val boldStyle = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White, textAlign = TextAlign.Center)
    val smallStyle = TextStyle(fontSize = 12.sp, color = Color.White, textAlign = TextAlign.Center)
    var sel by androidx.compose.runtime.remember(values) { androidx.compose.runtime.mutableIntStateOf(-1) }
    val ticks = axisTicks(values.maxOrNull() ?: 0f)
    val maxV = ticks.last().coerceAtLeast(1f)
    val tickLabels = ticks.map { axisNumber(it) }
    val n = values.size.coerceAtLeast(1)
    val d = LocalDensity.current
    val axW = (tickLabels.maxOfOrNull { measurer.measure(it, axisStyle).size.width } ?: 0) + with(d) { 8.dp.toPx() }
    val labelH = with(d) { 18.dp.toPx() }
    val topPad = with(d) { 52.dp.toPx() }
    val light = androidx.compose.ui.graphics.lerp(color, Color.White, .35f)
    Canvas(
        modifier.fillMaxWidth().height(height + 18.dp + 52.dp)
            .androidx_pointerTap(n, axW) { i -> sel = if (i == sel) -1 else i },
    ) {
        val pw = size.width - axW
        val h = size.height - labelH - topPad
        val slot = pw / n
        val bw = (slot * .42f).coerceAtMost(with(d) { 9.dp.toPx() })
        ticks.forEachIndexed { i, t ->
            val y = topPad + h * (1 - t / maxV)
            drawLine(dim.copy(alpha = .25f), Offset(0f, y), Offset(pw, y), 1f)
            val tl = measurer.measure(tickLabels[i], axisStyle)
            drawText(tl, topLeft = Offset(pw + 6f, y - tl.size.height / 2))
        }
        values.forEachIndexed { i, v ->
            if (v <= 0f) return@forEachIndexed
            val bh = (h * (v / maxV)).coerceAtLeast(bw)
            val x = i * slot + (slot - bw) / 2
            val top = topPad + h - bh
            val a = if (sel < 0 || i == sel) 1f else .45f
            drawRoundRect(
                androidx.compose.ui.graphics.Brush.verticalGradient(listOf(light.copy(alpha = a), color.copy(alpha = a)), startY = top, endY = topPad + h),
                Offset(x, top), Size(bw, bh), CornerRadius(bw / 2, bw / 2),
            )
        }
        for (hr in 0..24 step 4) {
            val t = measurer.measure(hr.toString(), axisStyle)
            val cx = hr * slot
            drawText(t, topLeft = Offset((cx - t.size.width / 2).coerceIn(0f, (pw - t.size.width).coerceAtLeast(0f)), topPad + h + 4f))
        }
        if (sel in values.indices) {
            val cx = sel * slot + slot / 2
            val barTop = topPad + h - (h * (values[sel] / maxV)).coerceAtLeast(bw)
            val t1 = measurer.measure(title(sel), boldStyle)
            val t2 = measurer.measure(subtitle(sel), smallStyle)
            val padX = 10.dp.toPx()
            val padY = 6.dp.toPx()
            val w = maxOf(t1.size.width, t2.size.width) + padX * 2
            val bh = t1.size.height + t2.size.height + padY * 2
            val bx = (cx - w / 2).coerceIn(0f, (pw - w).coerceAtLeast(0f))
            val by = 0f
            drawLine(color, Offset(cx, by + bh), Offset(cx, barTop), 1.dp.toPx())
            drawRoundRect(color, Offset(bx, by), Size(w, bh), CornerRadius(12.dp.toPx()))
            drawText(t1, topLeft = Offset(bx + (w - t1.size.width) / 2, by + padY))
            drawText(t2, topLeft = Offset(bx + (w - t2.size.width) / 2, by + padY + t1.size.height))
        }
    }
}

private fun Modifier.androidx_pointerTap(n: Int, axW: Float, onPick: (Int) -> Unit): Modifier =
    pointerInput(n, axW) {
        detectTapGestures { o ->
            val slot = (size.width - axW) / n
            val i = (o.x / slot).toInt()
            onPick(if (o.x <= size.width - axW && i in 0 until n) i else -1)
        }
    }
