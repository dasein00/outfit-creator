package com.dasein.poryadok.ui.finance

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.dasein.poryadok.logic.Money
import com.dasein.poryadok.ui.common.*
import com.dasein.poryadok.ui.theme.LocalExtra
import java.util.Locale
import kotlin.math.*

internal data class FinancePoint(val label: String, val period: String, val amount: Double, val count: Int = 0)

/** Суммы храним в Double даже при близких значениях на графике крупного остатка. */
internal data class PlotRange(val low: Double, val high: Double) {
    fun ratio(value: Double) = ((value - low) / (high - low)).toFloat().coerceIn(0f, 1f)
}

internal fun plotRange(points: List<FinancePoint>, bars: Boolean): PlotRange {
    val low = if (bars) 0.0 else points.minOf { it.amount }
    val high = points.maxOf { it.amount }
    val pad = if (high == low) max(.5, abs(high) * .05) else (high - low) * .09
    return PlotRange(if (bars) 0.0 else low - pad, high + pad)
}

private fun moneyTick(value: Double, span: Double): String {
    if (value == 0.0) return "0"
    val (divisor, suffix) = when {
        span >= 1e9 -> 1e9 to " млрд"
        span >= 1e6 -> 1e6 to " млн"
        span >= 1e3 -> 1e3 to " тыс"
        else -> 1.0 to ""
    }
    val digits = when {
        span / divisor >= 80 -> 0
        span / divisor >= 8 -> 1
        else -> 2
    }
    val text = String.format(Locale.US, "%." + digits + "f", value / divisor)
    return (if (digits > 0) text.trimEnd('0').trimEnd('.') else text).replace('.', ',') + suffix
}

/** Касательные в экстремумах горизонтальны, кривая не уходит за фактический минимум и максимум. */
private fun smoothPath(points: List<Offset>): Path = Path().apply {
    moveTo(points.first().x, points.first().y)
    fun slope(i: Int): Float {
        val left = points[i].y - points[maxOf(0, i - 1)].y
        val right = points[minOf(points.lastIndex, i + 1)].y - points[i].y
        return if (left * right <= 0f) 0f else 2f * left * right / (left + right)
    }
    for (i in 1..points.lastIndex) {
        val a = points[i - 1]
        val b = points[i]
        val dx = (b.x - a.x) / 3
        cubicTo(a.x + dx, a.y + slope(i - 1) / 3, b.x - dx, b.y - slope(i) / 3, b.x, b.y)
    }
}

@Composable
internal fun FinancePlot(points: List<FinancePoint>, currency: String, composed: Boolean = false) {
    if (points.size < 2) return
    val extra = LocalExtra.current
    val colors = plotColors()
    val blue = colors[0]
    val orange = colors[1]
    val ink = MaterialTheme.colorScheme.onSurface
    val surface = MaterialTheme.colorScheme.surface.copy(alpha = 1f)
    val motion = LocalMotion.current
    val meter = rememberTextMeasurer(cacheSize = 32)
    val density = LocalDensity.current
    val axis = TextStyle(color = extra.dim, fontSize = 10.sp)
    val n = points.size
    val range = remember(points) { plotRange(points, composed) }
    val span = range.high - range.low
    val countTop = points.maxOf { it.count }.coerceAtLeast(1)
    val countStep = ceil(countTop / 4.0).toInt()
    val countDivisions = min(4, ceil(countTop.toDouble() / countStep).toInt())
    val labels = remember(range) { (0..4).map { moneyTick(range.low + it * span / 4, span) } }
    val zoom = rememberChartZoom(points)
    val index = zoom.selected
    val selected = points.getOrNull(index)
    val dim by animateFloatAsState(if (selected == null) 1f else .3f,
        Motion.ease(if (motion) Motion.Quick else 0), label = "plot focus")
    val name = if (composed) "Расходы" else "Капитал"
    val focus = selected ?: points.last()
    val summary = focus.period + ", " + name + " " + Money.format(focus.amount, currency) +
        if (composed) ", операций: " + focus.count else ""
    val pad = with(density) { 8.dp.toPx() }
    val left = (labels.maxOf { meter.measure(it, axis).size.width } + pad).coerceAtMost(with(density) { 90.dp.toPx() })
    val right = if (composed) meter.measure((countStep * countDivisions).toString(), axis).size.width + pad else pad
    val slotCount = if (composed) n else n - 1
    fun pick(pos: Offset): Int {
        val fraction = (pos.x - left + zoom.shift) / (zoom.width * zoom.scale)
        return (fraction * slotCount - if (composed) .5f else 0f).roundToInt().coerceIn(0, n - 1)
    }
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End)) {
            Dot(blue, 7.dp)
            Text("$name, $currency", color = extra.dim, fontSize = 12.sp)
            if (composed) {
                Spacer(Modifier.width(4.dp))
                Dot(orange, 7.dp)
                Text("Операции", color = extra.dim, fontSize = 12.sp)
            }
        }
        Canvas(Modifier.fillMaxWidth().height(if (composed) 216.dp else 184.dp)
            .onSizeChanged { zoom.width = (it.width - left - right).coerceAtLeast(1f); zoom.clamp() }
            .chartGestures(zoom, points, left, (n / 4f).coerceAtLeast(1f), ::pick)
            .traceChart(n, index, summary, { zoom.selected = it },
                enabled = zoom.scale == 1f) { pos, _ -> pick(pos) }) {
            val top = pad * 2
            val bottom = size.height - pad * 3.8f
            val height = bottom - top
            val end = size.width - right
            val slot = zoom.width * zoom.scale / slotCount
            val xs = points.indices.map { left + slot * (it + if (composed) .5f else 0f) - zoom.shift }
            val ys = points.map { bottom - height * range.ratio(it.amount) }
            val line = points.indices.map { i ->
                Offset(xs[i], if (composed) bottom - height * points[i].count / (countStep * countDivisions) else ys[i])
            }
            val path = smoothPath(line)
            labels.forEachIndexed { i, label ->
                val y = bottom - height * i / 4
                val layout = meter.measure(label, axis, constraints = Constraints(maxWidth = (left - pad).roundToInt()), maxLines = 1)
                drawText(layout, topLeft = Offset(left - pad - layout.size.width, y - layout.size.height / 2))
                drawLine(extra.dim.copy(alpha = .14f), Offset(left,y), Offset(end,y), .7.dp.toPx())
            }
            if (composed) for (i in 0..countDivisions) {
                val text = meter.measure((i * countStep).toString(), axis)
                drawText(text, topLeft = Offset(end + pad, bottom - height * i / countDivisions - text.size.height / 2))
            }
            clipRect(left, 0f, end, bottom + 1f) {
                if (composed) {
                    val width = min(slot * .59f, 22.dp.toPx())
                    points.indices.forEach { i ->
                        if (ys[i] >= bottom) return@forEach
                        val alpha = if (index == i) 1f else dim
                        drawRoundRect(Brush.verticalGradient(listOf(blue.copy(.93f * alpha), blue.copy(.20f * alpha)),
                            ys[i], bottom), Offset(xs[i] - width/2, ys[i]), Size(width, bottom - ys[i]),
                            CornerRadius(width * .32f))
                    }
                } else {
                    val area = Path().apply {
                        addPath(path)
                        lineTo(xs.last(), bottom)
                        lineTo(xs.first(), bottom)
                        close()
                    }
                    drawPath(area, Brush.verticalGradient(listOf(blue.copy(.36f), blue.copy(.015f)), top, bottom))
                }
                drawPath(path, if (composed) orange else blue, alpha = dim,
                    style = Stroke(1.7.dp.toPx(), cap = StrokeCap.Round))
            }
            val visible = xs.indices.filter { xs[it] in (left - 1f)..(end + 1f) }
            if (visible.isEmpty()) return@Canvas
            fun labelX(i: Int, active: Boolean) {
                val text = meter.measure(points[i].label, if (active) axis.copy(color = ink, fontWeight = FontWeight.Bold) else axis)
                val x = (xs[i] - text.size.width / 2).coerceIn(pad, max(pad, size.width - text.size.width - pad))
                val y = bottom + pad * 1.7f - text.size.height / 2
                if (active) drawRoundRect(surface, Offset(x-pad,y-pad/2),
                    Size(text.size.width+pad*2, text.size.height+pad), CornerRadius(pad*2))
                drawText(text, topLeft = Offset(x,y))
            }
            if (selected == null || index !in visible) {
                labelX(visible.first(), false)
                labelX(visible.last(), false)
                if (visible.size > 4 && zoom.width > 185.dp.toPx()) labelX(visible[visible.size/2], false)
                if (!composed) drawCircle(blue, 3.dp.toPx(), line[visible.last()])
            } else {
                val x = xs[index]
                drawLine(extra.dim.copy(.54f), Offset(x,top), Offset(x,bottom), 1.dp.toPx())
                fun mark(point: Offset, color: Color) {
                    drawCircle(color.copy(.24f), 8.dp.toPx(), point)
                    drawCircle(color, 3.6.dp.toPx(), point)
                }
                mark(Offset(x,ys[index]), blue)
                if (composed) mark(line[index], orange)
                labelX(index, true)
                val info = listOfNotNull(selected.period, Money.format(selected.amount, currency),
                    if (composed) "Операций: " + selected.count else null)
                val layouts = info.mapIndexed { i, s ->
                    meter.measure(s, TextStyle(color = if (i == 0) extra.dim else ink,
                        fontSize = if (i == 1) 14.sp else 12.sp, fontWeight = if (i == 1) FontWeight.Bold else FontWeight.Normal),
                        constraints = Constraints(maxWidth = (size.width - 6 * pad).toInt().coerceAtLeast(1)))
                }
                val w = layouts.maxOf { it.size.width } + 4 * pad
                val h = layouts.sumOf { it.size.height } + (info.size + 1) * pad
                val bx = (if (x + 2 * pad + w < size.width) x + 2 * pad else x - 2 * pad - w)
                    .coerceIn(1f, max(1f, size.width - w - 1))
                val by = (if (x in bx..(bx+w) && ys[index] < bottom/2) bottom-h else pad).coerceAtLeast(0f)
                val shape = CornerRadius(1.45f * pad)
                drawRoundRect(Color.Black.copy(.1f), Offset(bx,by+pad*.35f), Size(w,h), shape)
                drawRoundRect(surface, Offset(bx,by), Size(w,h), shape)
                drawRoundRect(extra.line, Offset(bx,by), Size(w,h), shape, style = Stroke(1.dp.toPx()))
                var y = by + pad
                layouts.forEachIndexed { i, text ->
                    if (i > 0) drawCircle(colors[i-1], 3.dp.toPx(), Offset(bx+pad*1.5f,y+text.size.height/2))
                    drawText(text, topLeft = Offset(bx + if (i == 0) pad else pad*2.6f, y))
                    y += text.size.height + pad
                }
            }
        }
    }
}
