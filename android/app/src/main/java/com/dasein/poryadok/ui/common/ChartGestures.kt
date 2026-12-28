package com.dasein.poryadok.ui.common

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import kotlin.math.abs

/**
 * Состояние графика: масштаб по горизонтали, сдвиг и выбранная точка.
 * Свайп двигает увеличенный график, удержание ведёт курсор, два пальца меняют масштаб,
 * касание — показать значение, двойное касание — вернуть весь период.
 */
class ChartZoom {
    var scale by mutableFloatStateOf(1f)
    var shift by mutableFloatStateOf(0f)
    /** Ширина области данных в пикселях после разметки. */
    var width by mutableFloatStateOf(1f)
    var selected by mutableIntStateOf(-1)
        private set
    internal var laidOut = false
    internal var startAtEnd = true
    internal var visibleFraction: Float? = null
    internal val dateRoll = DateRoll()

    // Независим от номера замера. Изменения между точками требуют только перерисовки.
    var cursorX by mutableFloatStateOf(Float.NaN)
        private set

    fun select(index: Int, x: Float = Float.NaN) {
        if (index != selected) dateRoll.move(selected, index)
        selected = index
        cursorX = if (index >= 0) x else Float.NaN
    }

    fun clamp() {
        shift = shift.coerceIn(0f, (width * (scale - 1f)).coerceAtLeast(0f))
    }

    fun reset() {
        scale = 1f; shift = 0f; select(-1)
    }

    /** Экранная координата точки [pos] (0..1 по всему периоду) с учётом масштаба. */
    fun x(left: Float, pos: Float): Float = left + pos * width * scale - shift
}

@Composable
fun rememberChartZoom(key: Any?): ChartZoom = remember(key) { ChartZoom() }

/**
 * Жесты графика. [left] — отступ области данных слева в пикселях, [maxScale] — предельное увеличение,
 * [pick] — индекс точки по координате касания (или -1).
 */
@Composable
fun Modifier.chartGestures(
    z: ChartZoom, key: Any?, left: Float, maxScale: Float, right: Float = 0f, pick: (Offset) -> Int,
): Modifier {
    z.dateRoll.AnimateChanges()
    val hit = rememberUpdatedState(pick)
    return onSizeChanged {
        val width = (it.width - left - right).coerceAtLeast(1f)
        if (width != z.width) {
            if (!z.laidOut) {
                z.laidOut = true
                // Leave about two weeks visible on long daily series.
                z.scale = (z.visibleFraction?.let { 1f / it } ?: (maxScale / 3.5f)).coerceIn(1f, maxScale.coerceIn(1f, 8f))
                z.shift = if (z.startAtEnd) width * (z.scale - 1f) else 0f
            } else z.shift *= width / z.width
            z.width = width
            z.clamp()
            z.select(-1)
        }
    }.pointerInput(z, key, left, right, maxScale) {
        var lastTap = 0L
        var lastPos = Offset.Unspecified
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val previous = z.selected
            val previousX = z.cursorX
            val slop = viewConfiguration.touchSlop
            fun follow(position: Offset) {
                val x = position.x.coerceIn(left, left + z.width)
                val index = hit.value(position.copy(x = x))
                if (index >= 0) z.select(index, x)
            }
            follow(down.position)
            var moving = false
            var pan = false
            var pinch = false
            while (true) {
                val event = awaitPointerEvent()
                val fingers = event.changes.count { it.pressed }
                if (fingers >= 2 && maxScale > 1f) {
                    pinch = true
                    lastTap = 0L
                    z.select(-1)
                    val c = event.calculateCentroid(useCurrent = false)
                    if (c.x.isFinite()) {
                        val anchor = (c.x - left + z.shift) / z.scale
                        z.scale = (z.scale * event.calculateZoom()).coerceIn(1f, maxScale)
                        z.shift = anchor * z.scale - (c.x - left) - event.calculatePan().x
                        z.clamp()
                    }
                    event.changes.forEach { it.consume() }
                    continue
                }
                if (pinch) {
                    event.changes.forEach { it.consume() }
                    if (fingers == 0) break
                    continue
                }
                val c = event.changes.firstOrNull { it.id == down.id } ?: break
                val delta = c.position - down.position
                if (c.isConsumed || (!moving && delta.getDistance() >= slop && abs(delta.y) > abs(delta.x))) {
                    if (!moving) z.select(previous, previousX)
                    lastTap = 0L
                    break
                }
                if (!moving && delta.getDistance() >= slop) {
                    moving = true
                    pan = z.scale > 1f && c.uptimeMillis - down.uptimeMillis < viewConfiguration.longPressTimeoutMillis
                }
                if (moving) {
                    c.consume()
                    lastTap = 0L
                }
                if (pan) {
                    z.shift -= c.position.x - c.previousPosition.x
                    z.clamp()
                    follow(Offset(left + z.width / 2f, c.position.y))
                } else follow(c.position)
                if (!c.pressed) {
                    if (!moving) {
                        if (lastTap != 0L && down.uptimeMillis - lastTap <= viewConfiguration.doubleTapTimeoutMillis &&
                            (down.position - lastPos).getDistance() <= 2 * slop) {
                            z.reset()
                            lastTap = 0L
                        } else {
                            if (previous == z.selected) z.select(-1)
                            lastTap = c.uptimeMillis
                            lastPos = c.position
                        }
                        c.consume()
                    }
                    break
                }
            }
        }
    }
}

/** Касательные в экстремумах горизонтальны, кривая не уходит за фактический минимум и максимум. */
internal fun smoothPath(points: List<Offset>): Path = Path().apply {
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

internal fun DrawScope.trendArea(points: List<Offset>, bottom: Float, color: Color) {
    if (points.size < 2) return
    val curve = smoothPath(points)
    val area = Path().apply {
        addPath(curve)
        lineTo(points.last().x, bottom)
        lineTo(points.first().x, bottom)
        close()
    }
    drawPath(area, Brush.verticalGradient(listOf(color.copy(.30f), color.copy(.01f)),
        points.minOf { it.y }.coerceAtMost(bottom - 1f), bottom))
    drawPath(curve, color, style = Stroke(1.8.dp.toPx()))
}

/** Точка остаётся на реальном измерении. Линия и обе плашки привязаны к пальцу. */
internal fun DrawScope.chartBubble(
    measurer: TextMeasurer, text: String, anchor: Offset, ink: Color, surface: Color,
    z: ChartZoom, bottom: Float, accent: Color, secondary: Color = accent,
    dateAt: (Int) -> String,
) {
    val cursor = if (z.cursorX.isFinite()) z.cursorX else anchor.x
    val pad = 8.dp.toPx()
    val bg = surface.copy(alpha = 1f)
    val border = ink.copy(.18f)
    val lines = text.replace(" · ", "\n").lines().filter { it.isNotBlank() }
    if (lines.isEmpty()) return
    val style = TextStyle(fontSize = 11.sp, color = ink, fontWeight = FontWeight.Medium)
    val layouts = lines.mapIndexed { i, line ->
        measurer.measure(line, if (i == 0 && lines.size > 1) style.copy(color = ink.copy(.72f))
            else style.copy(fontWeight = FontWeight.SemiBold, fontSize = 12.sp),
            constraints = Constraints(maxWidth = (size.width - 5 * pad).toInt().coerceAtLeast(1)))
    }
    fun panel(w: Float, h: Float, y: Float, radius: Float): Float {
        val x = (cursor - w / 2).coerceIn(1f, (size.width - w - 1f).coerceAtLeast(1f))
        val at = Offset(x,y)
        val rect = Size(w,h)
        val r = CornerRadius(radius)
        drawRoundRect(Color.Black.copy(.09f), at + Offset(0f, 1.5.dp.toPx()), rect, r)
        drawRoundRect(bg, at, rect, r)
        drawRoundRect(border, at, rect, r, style = Stroke(.8.dp.toPx()))
        return x
    }
    val width = maxOf(112.dp.toPx(), layouts.maxOf { it.size.width } + 4 * pad).coerceAtMost(size.width - 2)
    val height = layouts.sumOf { it.size.height } + 1.5f * pad
    drawLine(ink.copy(.34f), Offset(cursor, height), Offset(cursor, bottom), 1.dp.toPx())
    if (anchor.x in 0f..size.width) {
        drawCircle(accent.copy(.22f), 8.dp.toPx(), anchor)
        drawCircle(bg, 4.5.dp.toPx(), anchor)
        drawCircle(accent, 3.3.dp.toPx(), anchor)
    }
    val x = panel(width, height, 1f, pad * 1.4f)
    var y = 1f + pad * .75f
    layouts.forEachIndexed { i, layout ->
        val value = i > 0 || layouts.size == 1
        if (value) drawCircle(if (i > 1) secondary else accent, 3.dp.toPx(), Offset(x + 1.4f * pad, y + layout.size.height / 2))
        drawText(layout, topLeft = Offset(x + pad * (if (value) 2.45f else 1.1f), y))
        y += layout.size.height
    }
    drawChartDate(measurer, z.dateRoll, cursor, bottom, ink, surface, dateAt)
}

/** Число для подписи: целые — с пробелами между тысячами, дробные — с одним знаком. */
fun chartNumber(v: Float): String {
    if (abs(v - Math.round(v)) < 0.05f || abs(v) >= 100f) {
        val n = Math.round(v).toLong()
        val digits = abs(n).toString().reversed().chunked(3).joinToString(" ").reversed()
        return if (n < 0) "-$digits" else digits
    }
    return "%.1f".format(java.util.Locale.US, v).replace('.', ',')
}
