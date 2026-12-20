package com.dasein.poryadok.ui.common

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.runtime.*
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.collectLatest

private val dateTween = tween<Float>(124, easing = CubicBezierEasing(.24f, .20f, .36f, 1f))

/** Координата следует за пальцем напрямую. Прокручивается только сменившаяся часть даты. */
internal class DateRoll {
    // Два разворота до следующего кадра могут привести к тому же индексу.
    // Отслеживаем сам переход, чтобы не оставить текст между двумя датами.
    private class Change(val from: Int, val to: Int)
    private var change by mutableStateOf(Change(-1, -1))
    val from get() = change.from
    val to get() = change.to
    private var motionAllowed = true
    var progress by mutableFloatStateOf(1f)
        private set

    fun move(old: Int, next: Int) {
        if (old == next) return
        val reversing = next == from && to == old
        change = Change(if (!motionAllowed || old < 0 || next < 0) next else old, next)
        progress = when {
            from == to -> 1f
            reversing -> 1f - progress
            else -> 0f
        }
    }

    @Composable
    fun AnimateChanges() {
        val enabled = LocalMotion.current
        SideEffect { motionAllowed = enabled }
        LaunchedEffect(this@DateRoll, enabled) {
            snapshotFlow { change }.collectLatest { target ->
                if (!enabled || target.from == target.to || progress >= 1f) {
                    progress = 1f
                } else {
                    // Новый замер прерывает переход, не вставая в очередь за предыдущими.
                    animate(progress, 1f, animationSpec = dateTween) { value, _ ->
                        if (change === target) progress = value
                    }
                }
            }
        }
    }
}

internal fun DrawScope.drawChartDate(
    meter: TextMeasurer, roll: DateRoll, cursor: Float, bottom: Float,
    ink: Color, surface: Color, dateAt: (Int) -> String,
) {
    if (roll.to < 0) return
    val date = dateAt(roll.to)
    if (date.isBlank()) return
    val old = if (roll.progress < 1f && roll.from >= 0) dateAt(roll.from).ifBlank { date } else date
    val t = if (old == date) 1f else roll.progress
    val dark = surface.luminance() < .4f
    val style = TextStyle(color = ink, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
    val pad = 11.dp.toPx()
    val bounds = Constraints(maxWidth = (size.width - 2 * pad).toInt().coerceAtLeast(1))
    fun measure(s: String) = meter.measure(s, style, maxLines = 1, constraints = bounds)
    val current = measure(date)
    val previous = if (t == 1f) current else measure(old)
    val textW = previous.size.width + (current.size.width - previous.size.width) * t
    val w = (textW + pad * 2).coerceIn(0f, size.width)
    val h = maxOf(21.dp.toPx(), current.size.height + 5.dp.toPx())
    val x = (cursor - w / 2).coerceIn(0f, size.width - w)
    val top = minOf(bottom + 2.5.dp.toPx(), size.height - h - 2.dp.toPx())
    val origin = Offset(x, top)
    val box = Size(w, h)
    val radius = CornerRadius(h / 2)
    val base = surface.copy(alpha = 1f)

    // Мягкая тень без размытия всего графика. В тёмной теме край ловит свет по диагонали.
    for (i in 8 downTo 1) {
        val spread = i * .72.dp.toPx()
        val alpha = (if (dark) .052f else .018f) * (9 - i) / 8f
        drawRoundRect(Color.Black.copy(alpha), origin + Offset(-spread, 1.dp.toPx() - spread * .42f),
            Size(w + 2 * spread, h + 2 * spread), CornerRadius(h / 2 + spread))
    }
    val tint = if (dark) ink else Color.White
    val fill = Brush.verticalGradient(listOf(
        lerp(base, tint, if (dark) .075f else .88f),
        lerp(base, tint, if (dark) .035f else .68f),
        lerp(base, tint, if (dark) .095f else .52f),
    ), top, top + h)
    drawRoundRect(fill, origin, box, radius)
    val rim = Brush.linearGradient(
        if (dark) listOf(Color.White.copy(.65f), Color.White.copy(.16f), Color.White.copy(.42f))
        else listOf(Color.White, Color.White.copy(.40f), ink.copy(.06f)),
        origin, origin + Offset(w, h),
    )
    drawRoundRect(rim, origin, box, radius, style = Stroke(.75.dp.toPx()))

    val centerX = x + w / 2
    val centerY = top + h / 2
    if (t >= 1f) {
        drawText(current, topLeft = Offset(centerX - current.size.width / 2f, centerY - current.size.height / 2f))
        return
    }
    val direction = if (roll.to > roll.from) 1f else -1f
    val distance = direction * (h - 3.dp.toPx())
    clipRect(x, top + 1.dp.toPx(), x + w, top + h - 1.dp.toPx()) {
        fun slide(a: String, b: String, left: Float) {
            val next = measure(b)
            if (a == b) {
                drawText(next, topLeft = Offset(left, centerY - next.size.height / 2f))
                return
            }
            val prev = measure(a)
            drawText(prev, topLeft = Offset(left, centerY - prev.size.height / 2f - distance * t))
            drawText(next, topLeft = Offset(left, centerY - next.size.height / 2f + distance * (1f - t)))
        }
        val left = centerX - textW / 2
        if (' ' in date && ' ' in old) {
            val a = old.substringBefore(' ')
            val b = date.substringBefore(' ')
            val start = measure("$a ").size.width
            val end = measure("$b ").size.width
            slide(a, b, left)
            slide(old.substringAfter(' '), date.substringAfter(' '), left + start + (end - start) * t)
        } else {
            slide(old, date, left)
        }
    }
}
