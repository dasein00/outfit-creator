package com.dasein.poryadok.ui.recipes

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.dasein.poryadok.data.*
import com.dasein.poryadok.ui.common.io
import com.dasein.poryadok.ui.theme.LocalExtra
import kotlin.math.roundToInt

internal data class ShelfPlace(val shelf: Int, val index: Int)

internal class ShelfDrag {
    private class Cell(val position: LayoutCoordinates, val item: StockItem?)
    private val cells = mutableMapOf<ShelfPlace, Cell>()
    var viewport: LayoutCoordinates? = null
    var lifted by mutableStateOf<StockItem?>(null)
    var moving by mutableStateOf(false)
    var point by mutableStateOf(Offset.Zero)
    var target by mutableStateOf<ShelfPlace?>(null)

    fun register(place: ShelfPlace, coords: LayoutCoordinates, item: StockItem?) {
        cells[place] = Cell(coords, item)
    }
    fun forget(place: ShelfPlace) { cells.remove(place) }

    fun hit(p: Offset): ShelfPlace? {
        val root = viewport?.takeIf { it.isAttached } ?: return null
        if (p.y !in 0f..root.size.height.toFloat() || p.x !in 0f..root.size.width.toFloat()) return null
        return cells.entries.firstOrNull { (_, cell) ->
            val loc = cell.position
            if (!loc.isAttached) return@firstOrNull false
            val rect = root.localBoundingBoxOf(loc)
            !rect.isEmpty && rect.inflate(2f).contains(p)
        }?.key
    }

    fun productAt(p: Offset) = cells[hit(p)]?.item
    fun reset() { lifted = null; moving = false; target = null }
}

@Composable
internal fun ShelfViewport(scroll: LazyListState, products: List<FoodProduct>, modifier: Modifier,
    edit: (StockItem) -> Unit, content: @Composable (ShelfDrag) -> Unit) {
    val drag = remember { ShelfDrag() }
    val feedback = LocalHapticFeedback.current
    val currentEdit by rememberUpdatedState(edit)
    val density = LocalDensity.current
    LaunchedEffect(drag.moving) {
        if (!drag.moving) return@LaunchedEffect
        val edge = with(density) { 76.dp.toPx() }
        var previous = withFrameNanos { it }
        while (drag.moving) {
            val now = withFrameNanos { it }
            val dt = (now - previous).coerceAtMost(40000000L) / 1e9f
            previous = now
            val h = drag.viewport?.size?.height ?: continue
            val y = drag.point.y
            val speed = when {
                y < edge -> (y - edge) / edge
                y > h - edge -> (y - h + edge) / edge
                else -> 0f
            }.coerceIn(-1f, 1f)
            if (speed != 0f) scroll.scrollBy(speed * edge * 10f * dt)
            drag.target = drag.hit(drag.point)
        }
    }
    Box(modifier.fillMaxSize().onGloballyPositioned { drag.viewport = it }.pointerInput(drag) {
        awaitEachGesture {
            val down = awaitFirstDown(false, PointerEventPass.Initial)
            val item = drag.productAt(down.position) ?: return@awaitEachGesture
            val slop = viewConfiguration.touchSlop
            // A scroll that starts immediately stays with the list.
            val early = withTimeoutOrNull(260L) {
                var stop = false
                while (!stop) {
                    val c = awaitPointerEvent(PointerEventPass.Initial).changes.singleOrNull()
                    stop = c == null || !c.pressed || (c.position - down.position).getDistance() > slop
                }
                true
            }
            if (early == true) return@awaitEachGesture
            try {
                drag.lifted = item
                drag.point = down.position
                feedback.performHapticFeedback(HapticFeedbackType.LongPress)
                val pulled = withTimeoutOrNull(590L) {
                    while (true) {
                        val c = awaitPointerEvent(PointerEventPass.Initial).changes.singleOrNull()
                            ?: return@withTimeoutOrNull false
                        if (!c.pressed) {
                            c.consume()
                            return@withTimeoutOrNull false
                        }
                        c.consume()
                        if ((c.position - down.position).getDistance() > slop) {
                            drag.point = c.position
                            break
                        }
                    }
                    true
                }
                if (pulled == null) {
                    drag.reset()
                    currentEdit(item)
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        event.changes.forEach { it.consume() }
                        if (event.changes.none { it.pressed }) break
                    }
                } else if (pulled) {
                    drag.moving = true
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val c = event.changes.singleOrNull() ?: break
                        if (c.id != down.id || c.isConsumed) break
                        c.consume()
                        drag.point = c.position
                        if (!c.pressed) {
                            val dest = drag.hit(c.position)
                            if (dest != null && event.type == PointerEventType.Release)
                                io { Kitchen.move(item.id, dest.shelf, dest.index) }
                            break
                        }
                    }
                }
            } finally { drag.reset() }
        }
    }) {
        content(drag)
        drag.lifted?.let { item ->
            Box(Modifier.offset {
                IntOffset(drag.point.x.roundToInt() - 31.dp.roundToPx(),
                    drag.point.y.roundToInt() - 74.dp.roundToPx())
            }.size(62.dp).shadow(9.dp, CircleShape).background(LocalExtra.current.card, CircleShape),
                contentAlignment = Alignment.Center) {
                GroceryArt(item.name, Modifier.size(50.dp), products.iconFor(item.name))
            }
        }
    }
}
