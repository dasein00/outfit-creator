package com.dasein.poryadok.ui.common

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dasein.poryadok.ui.theme.LocalExtra
import kotlin.math.*

internal data class HourBand(val label: String, val values: List<Int>)

private fun hourTitle(i: Int) = i.toString().padStart(2, '0') + ":00"

@Composable
internal fun HourWheel(day: Long, bands: List<HourBand>, unit: String) {
    val extra = LocalExtra.current
    val colors = plotColors()
    val axis = rememberTextMeasurer(cacheSize = 12)
    val motion = LocalMotion.current
    var selected by remember(day, unit) { mutableIntStateOf(-1) }
    val totals = List(24) { h -> bands.sumOf { it.values[h] } }
    val peak = totals.max().coerceAtLeast(1)
    val total = totals.getOrNull(selected) ?: totals.sum()
    val unitLabel = if (unit == "шаги") com.dasein.poryadok.logic.plural(total, "шаг", "шага", "шагов") else unit
    val caption = if (selected < 0) "По часам" else hourTitle(selected)
    val fade by animateFloatAsState(if (selected < 0) 1f else .28f,
        Motion.ease(if (motion) Motion.Quick else 0), label = "hour selection")
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.widthIn(max = 340.dp).fillMaxWidth().aspectRatio(1.13f), contentAlignment = Alignment.Center) {
            Canvas(Modifier.matchParentSize().traceChart(24, selected, "$caption, $total $unitLabel",
                { selected = it }, wheel = true) { pos, bounds ->
                val delta = pos - Offset(bounds.width / 2f, bounds.height / 2f)
                if (delta.getDistance() in bounds.height * .163f..bounds.height * .51f)
                    hourIndex(delta.x, delta.y) else -1
            }) {
                val r = size.height * .392f
                val hole = r * .46f
                val range = r - hole
                val dash = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 3.dp.toPx()))
                fun at(hour: Int, radius: Float): Offset {
                    val a = hour * PI / 12
                    return center + Offset(sin(a).toFloat(), -cos(a).toFloat()) * radius
                }
                for (i in 0..4) drawCircle(extra.dim.copy(alpha = .21f), hole + range * i / 4f,
                    style = Stroke(.7.dp.toPx(), pathEffect = dash))
                for (h in 0..23) {
                    if (h % 3 == 0) {
                        val label = axis.measure(hourTitle(h), TextStyle(fontSize = 10.sp, color = extra.dim,
                            fontWeight = if (selected == h) FontWeight.Bold else FontWeight.Normal))
                        val p = at(h, size.height * .456f)
                        drawText(label, topLeft = Offset(
                            (p.x - label.size.width / 2f).coerceIn(0f, max(0f, size.width - label.size.width)),
                            (p.y - label.size.height / 2f).coerceIn(0f, max(0f, size.height - label.size.height))))
                    }
                    val angle = h * 15f - 90f
                    if (h == selected) {
                        drawLine(extra.dim.copy(.54f), at(h, hole), at(h, r + 4.dp.toPx()), 1.dp.toPx())
                    }
                    var radius = hole
                    bands.forEachIndexed { index, band ->
                        val length = range * band.values[h] / peak
                        if (length > 0) {
                            val mid = radius + length / 2
                            drawArc(colors[index].copy(alpha = if (h == selected) 1f else fade),
                                angle - 6.6f, 13.2f, false, center - Offset(mid, mid), Size(mid * 2, mid * 2),
                                style = Stroke(length))
                            radius += length
                        }
                    }
                    if (h == selected) drawCircle(colors.first(), 2.dp.toPx(), at(h, r + 4.dp.toPx()))
                }
            }
            Column(Modifier.fillMaxWidth(.296f), horizontalAlignment = Alignment.CenterHorizontally) {
                AnimatedNumber(chartNumber(total.toFloat())) { value ->
                    FitText(value, Modifier.fillMaxWidth(), fontWeight = FontWeight.SemiBold, fontSize = 23.sp,
                        textAlign = TextAlign.Center)
                }
                FitText(caption, color = extra.dim, fontSize = 12.sp)
                Text(unitLabel, fontSize = 11.sp, color = extra.dim)
            }
        }
        bands.forEachIndexed { i, band ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Dot(colors[i], 8.dp)
                Text(band.label, Modifier.weight(1f).padding(horizontal = 8.dp), color = extra.dim, fontSize = 13.sp)
                Text(chartNumber((band.values.getOrNull(selected) ?: band.values.sum()).toFloat()),
                    fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
