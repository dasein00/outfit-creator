package com.dasein.poryadok.ui.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.graphics.Brush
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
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
    ColumnPlot(values, emptyList(), labels, color, color, modifier, height, format, bubble,
        highlight = highlight, target = target, thin = thin)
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
    ColumnPlot(a, b, labels, colorA, colorB, modifier, height, format, bubble, showA, showB)
}

@Composable
private fun ColumnPlot(
    a: List<Float>, b: List<Float>, labels: List<String>, colorA: Color, colorB: Color,
    modifier: Modifier, height: Dp, format: (Float) -> String, bubble: ((Int) -> String)?,
    showA: Boolean = true, showB: Boolean = false, highlight: Int = -1,
    target: Float? = null, thin: Boolean = false,
) {
    val n = maxOf(a.size, b.size)
    if (n == 0 || !showA && !showB) return
    val extra = LocalExtra.current
    val ink = MaterialTheme.colorScheme.onSurface
    val surface = MaterialTheme.colorScheme.surface
    val meter = rememberTextMeasurer(cacheSize = 48)
    val axis = TextStyle(fontSize = 10.sp, color = extra.dim)
    val z = rememberChartZoom(labels to n)
    val ticks = axisTicks(maxOf(if (showA) a.maxOrNull() ?: 0f else 0f,
        if (showB) b.maxOrNull() ?: 0f else 0f, target ?: 0f))
    val limit = ticks.last()
    val scaleLabels = ticks.map { meter.measure(axisNumber(it), axis) }
    val left = scaleLabels.maxOf { it.size.width } + with(LocalDensity.current) { 7.dp.toPx() }
    val dateWidth = labels.maxOfOrNull { meter.measure(it, axis).size.width } ?: 0
    val topInset = if (thin && bubble != null) 76.dp else if (showA && showB) 62.dp else 43.dp
    Canvas(modifier.fillMaxWidth().height(height + topInset + 31.dp)
        .chartGestures(z, n, left, (n / 4f).coerceAtLeast(1f)) { o ->
            ((o.x - left + z.shift) * n / (z.width * z.scale)).toInt().coerceIn(0, n - 1)
        }) {
        val top = topInset.toPx()
        val bottom = size.height - 31.dp.toPx()
        val slot = z.width * z.scale / n
        val both = showA && showB
        val width = minOf(slot * (if (both) .34f else .62f), (if (thin) 9.dp else 28.dp).toPx())
        val sel = z.selected
        val step = kotlin.math.ceil((dateWidth + 10.dp.toPx()) / slot).toInt().coerceAtLeast(1)
        fun x(i: Int) = z.x(left, (i + .5f) / n)
        fun y(value: Float) = bottom - (bottom - top) * value / limit
        ticks.forEachIndexed { i, t ->
            val label = scaleLabels[i]
            drawText(label, topLeft = Offset(left - 7.dp.toPx() - label.size.width, y(t) - label.size.height / 2))
            drawLine(extra.dim.copy(.15f), Offset(left,y(t)), Offset(size.width,y(t)), .7.dp.toPx())
        }
        fun bar(value: Float, color: Color, center: Float, alpha: Float) {
            if (value <= 0f) return
            val start = y(value)
            drawRoundRect(Brush.verticalGradient(listOf(color.copy(alpha), color.copy(.22f * alpha)), start, bottom),
                Offset(center - width / 2, start), Size(width, bottom - start), CornerRadius(width * .32f))
            if (sel < 0 && slot > 22.dp.toPx()) {
                val label = meter.measure(barValueLabel(value, limit, z.scale >= 1.8f), axis)
                if (label.size.width <= (if (both) width else slot - 4.dp.toPx()))
                    drawText(label, topLeft = Offset(center - label.size.width / 2, start - label.size.height - 3.dp.toPx()))
            }
        }
        clipRect(left, 0f, size.width, size.height) {
            var taken = left
            for (i in 0 until n) {
                val cx = x(i)
                if (cx < left - slot || cx > size.width + slot) continue
                val alpha = when {
                    sel >= 0 -> if (sel == i) 1f else .29f
                    highlight >= 0 && i != highlight -> .64f
                    else -> 1f
                }
                val offset = if (both) width * .59f else 0f
                if (showA) bar(a.getOrNull(i) ?: 0f, colorA, cx - offset, alpha)
                if (showB) bar(b.getOrNull(i) ?: 0f, colorB, cx + offset, alpha)
                if (i % step == 0 && i in labels.indices && cx in left..size.width &&
                    (sel < 0 || kotlin.math.abs(cx - z.cursorX) > dateWidth + 26.dp.toPx())) {
                    val label = meter.measure(labels[i], axis)
                    val lx = (cx - label.size.width / 2).coerceIn(left, maxOf(left, size.width - label.size.width))
                    if (lx >= taken) {
                        drawText(label, topLeft = Offset(lx, bottom + 7.dp.toPx()))
                        taken = lx + label.size.width + 5.dp.toPx()
                    }
                }
            }
        }
        if (target != null) drawLine(extra.dim, Offset(left,y(target)), Offset(size.width,y(target)),
            1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
        if (sel in 0 until n) {
            val va = if (showA) a.getOrNull(sel) ?: 0f else 0f
            val vb = if (showB) b.getOrNull(sel) ?: 0f else 0f
            val date = labels.getOrNull(sel).orEmpty()
            val info = bubble?.invoke(sel) ?: listOfNotNull(date, if (showA) format(va) else null,
                if (showB) format(vb) else null).joinToString(" · ")
            chartBubble(meter, info, Offset(x(sel), y(maxOf(va,vb))), ink, surface, z, bottom,
                if (showA) colorA else colorB, colorB) { labels.getOrNull(it).orEmpty() }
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
    val all = series.flatMap { s -> s.points.filterNotNull() }
    if (all.isEmpty()) return
    val n = series.maxOf { it.points.size }.coerceAtLeast(1)
    val z = rememberChartZoom(pointLabels to n)
    val available = (0 until n).filter { i -> series.any { it.points.getOrNull(i) != null } }
    var lo = all.min()
    var hi = all.max()
    if (hi - lo < 1f) { hi += .5f; lo -= .5f }
    val pad = (hi - lo) * .12f
    lo -= pad; hi += pad
    val inset = if (series.size > 1) 68.dp else 50.dp
    val topPad = with(LocalDensity.current) { inset.toPx() }
    Column(modifier.fillMaxWidth()) {
        Canvas(
            Modifier.fillMaxWidth().height(height + inset + 31.dp)
                .chartGestures(z, n, 0f, (n / 4f).coerceAtLeast(1f)) { o ->
                    nearestSample(available, ((o.x + z.shift) / (z.width * z.scale)) * (n - 1))
                },
        ) {
            val w = size.width
            val h = size.height - topPad - 31.dp.toPx()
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
                    if (!s.dashed) {
                        trendArea(s.points.mapIndexedNotNull { i, v -> v?.let { Offset(x(i), y(it)) } }, topPad + h, s.color)
                        s.points.forEachIndexed { i, v ->
                            if (v != null && (available.size <= 12 || i == available.last() || i == z.selected))
                                chartDot(s.color, 2.5.dp.toPx(), Offset(x(i),y(v)), i, i == z.selected)
                        }
                        return@forEach
                    }
                    val path = Path()
                    var started = false
                    s.points.forEachIndexed { i, v ->
                        if (v == null) return@forEachIndexed
                        val px = x(i); val py = y(v)
                        if (!started) { path.moveTo(px, py); started = true } else path.lineTo(px, py)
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
                val vals = series.mapNotNull { s -> s.points.getOrNull(sel)?.let { v -> (if (s.name.isNotBlank()) "${s.name} " else "") + format(v) } }
                val top = series.mapNotNull { it.points.getOrNull(sel) }.maxOrNull()?.let { y(it) } ?: topPad
                if (vals.isNotEmpty()) {
                    fun dateAt(i: Int) = pointLabels.getOrNull(i) ?: labels.takeIf { it.size == n }?.getOrNull(i).orEmpty()
                    val date = dateAt(sel)
                    val rows = listOf(date).filter { it.isNotBlank() } + vals
                    chartBubble(measurer, bubble?.invoke(sel) ?: rows.joinToString(" · "), Offset(px, top),
                        onSurface, surface, z, topPad + h, series.first { it.points.getOrNull(sel) != null }.color,
                        series.last().color, ::dateAt)
                }
            } else {
                val entries = if (pointLabels.size == n) pointLabels else labels
                var taken = 0f
                entries.forEachIndexed { i, date ->
                    val cx = if (entries.size == n) x(i) else z.x(0f, i / (entries.size - 1f).coerceAtLeast(1f))
                    if (cx !in 0f..w) return@forEachIndexed
                    val label = measurer.measure(date, TextStyle(color = dim, fontSize = 10.sp))
                    val lx = (cx - label.size.width / 2).coerceIn(0f, maxOf(0f, w - label.size.width))
                    if (lx >= taken) {
                        drawText(label, topLeft = Offset(lx, topPad + h + 7.dp.toPx()))
                        taken = lx + label.size.width + 12.dp.toPx()
                    }
                }
            }
        }
    }
}

internal fun nearestSample(indices: List<Int>, position: Float): Int =
    indices.minByOrNull { kotlin.math.abs(it - position) } ?: -1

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
    val scroll = rememberScrollState(initial = Int.MAX_VALUE)
    Canvas(modifier.fillMaxWidth().horizontalScroll(scroll).widthIn(min = (weeks * 15).dp).height(105.dp)) {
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

@Composable
fun HourlyBarChart(
    values: List<Float>,
    color: Color,
    modifier: Modifier = Modifier,
    height: Dp = 150.dp,
    title: (Int) -> String,
    subtitle: (Int) -> String,
) {
    BarChart(values, values.indices.map { "%02d:00".format(it) }, color, modifier, height,
        thin = true, bubble = { title(it) + " · " + subtitle(it) })
}
