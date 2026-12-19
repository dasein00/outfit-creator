package com.dasein.poryadok.ui.common

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dasein.poryadok.ui.theme.LocalExtra
import kotlin.math.*

internal data class RingPart(val title: String, val value: Double, val color: Color)

internal fun sectorAt(parts: List<RingPart>, dx: Float, dy: Float): Int {
    val total = parts.sumOf { it.value }
    if (total <= 0 || dx == 0f && dy == 0f) return -1
    val fraction = (atan2(dx.toDouble(), -dy.toDouble()) / (2 * PI) + 1) % 1
    var cumulative = 0.0
    return parts.indexOfFirst {
        cumulative += it.value
        cumulative > fraction * total
    }
}

@Composable
internal fun BreakdownRing(
    parts: List<RingPart>, title: String, selected: Int, onSelect: (Int) -> Unit,
    format: (Double) -> String,
) {
    val extra = LocalExtra.current
    val total = parts.sumOf { it.value }
    val active = parts.getOrNull(selected)
    val caption = active?.title ?: title
    val value = format(active?.value ?: total)
    val motion = LocalMotion.current
    val duration = if (motion) Motion.Quick else 0
    val focus = parts.indices.map { i ->
        key(i) { animateFloatAsState(if (selected == i) 1f else 0f, Motion.ease(duration), label = "Сектор") }
    }
    val fade = animateFloatAsState(if (active != null) .38f else 1f, Motion.ease(duration), label = "Фон кольца")
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(Modifier.size(218.dp).traceChart(parts.size, selected, "$caption, $value", onSelect, wheel = true) { pos, bounds ->
            val dx = pos.x - bounds.width / 2f
            val dy = pos.y - bounds.height / 2f
            val radius = min(bounds.width, bounds.height) * .45f
            if (hypot(dx, dy) in radius * .62f..radius * 1.12f) sectorAt(parts, dx, dy) else -1
        }, contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val r = size.minDimension * .45f
                val inner = r * .68f
                if (total <= 0.0) {
                    drawCircle(extra.line, (r + inner) / 2, style = Stroke(r - inner))
                    return@Canvas
                }
                var start = -90f
                parts.forEachIndexed { i, part ->
                    if (part.value <= 0.0) return@forEachIndexed
                    val sweep = (360.0 * part.value / total).toFloat()
                    val k = focus[i].value
                    val color = part.color.copy(alpha = fade.value + (1f - fade.value) * k)
                    if (sweep >= 360f) {
                        drawCircle(color, (r + inner) / 2 + k * 2.dp.toPx(), style = Stroke(r - inner + k * 4.dp.toPx()))
                    } else {
                        val mid = (start + sweep / 2) * PI / 180
                        val at = center + Offset(cos(mid).toFloat(), sin(mid).toFloat()) * (k * 6.dp.toPx())
                        val gap = min(1.6f, sweep * .12f)
                        val path = Path().apply {
                            arcTo(Rect(at, r + k * 2.dp.toPx()), start + gap / 2, sweep - gap, true)
                            arcTo(Rect(at, inner), start + sweep - gap / 2, gap - sweep, false)
                            close()
                        }
                        drawIntoCanvas { canvas ->
                            val paint = Paint().apply {
                                this.color = color
                                pathEffect = PathEffect.cornerPathEffect(min(3.dp.toPx(), inner * sweep * .004f))
                            }
                            canvas.drawPath(path, paint)
                        }
                    }
                    start += sweep
                }
            }
            Column(Modifier.fillMaxWidth(.54f), horizontalAlignment = Alignment.CenterHorizontally) {
                AnimatedNumber(value) {
                    FitText(it, Modifier.fillMaxWidth(), fontSize = 23.sp, fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center)
                }
                FitText(caption, Modifier.fillMaxWidth(), color = extra.dim, fontSize = 12.sp,
                    textAlign = TextAlign.Center)
                if (active != null && total > 0) Text("%.1f".format(active.value * 100 / total).replace('.', ',') + "%",
                    color = extra.dim, fontSize = 12.sp)
            }
        }
    }
}
