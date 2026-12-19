package com.dasein.poryadok.ui.common

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.IntSize
import com.dasein.poryadok.ui.theme.LocalExtra
import kotlin.math.*

@Composable
internal fun plotColors(): List<Color> = if (LocalExtra.current.dark)
    listOf(Color(0xFF72ACFF), Color(0xFFFFA464), Color(0xFF46CBB7))
else listOf(Color(0xFF3478DB), Color(0xFFD66A20), Color(0xFF078D81))

internal fun hourIndex(dx: Float, dy: Float): Int =
    ((atan2(dx.toDouble(), -dy.toDouble()) * 12 / PI).roundToInt() + 24) % 24

/** Касание фиксирует выбор. По горизонтали ведём курсор, вертикальную прокрутку отдаём экрану. */
@Composable
internal fun Modifier.traceChart(
    count: Int, selected: Int, summary: String, onSelect: (Int) -> Unit,
    wheel: Boolean = false, enabled: Boolean = true,
    locate: (Offset, IntSize) -> Int,
): Modifier {
    val update = rememberUpdatedState(onSelect)
    val hit = rememberUpdatedState(locate)
    val picked = rememberUpdatedState(selected)
    return semantics {
        contentDescription = summary
        customActions = listOf(
            CustomAccessibilityAction("Предыдущее значение") {
                onSelect(if (selected <= 0) count - 1 else selected - 1)
                true
            },
            CustomAccessibilityAction("Следующее значение") { onSelect((selected + 1) % count); true },
            CustomAccessibilityAction("Сбросить выбор") { onSelect(-1); true },
        )
    }.pointerInput(count, wheel, enabled) {
        if (!enabled) return@pointerInput
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val start = hit.value(down.position, size)
            var moving = false
            while (true) {
                val c = awaitPointerEvent().changes.singleOrNull() ?: break
                if (c.id != down.id || c.isConsumed) break
                if (!c.pressed) {
                    if (!moving) {
                        update.value(if (start == picked.value) -1 else start)
                        c.consume()
                    }
                    break
                }
                val d = c.position - down.position
                if (!moving) {
                    if (d.getDistance() < viewConfiguration.touchSlop) continue
                    if (start < 0) break
                    if (wheel) {
                        val x = down.position.x - size.width / 2f
                        val y = down.position.y - size.height / 2f
                        if (abs(d.y) > abs(d.x) && abs(x * d.y - y * d.x) < abs(x * d.x + y * d.y)) break
                    } else if (abs(d.y) > abs(d.x)) break
                    moving = true
                }
                c.consume()
                val i = hit.value(c.position, size)
                if (i >= 0) update.value(i)
            }
        }
    }
}
