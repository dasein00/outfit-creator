package com.dasein.poryadok.ui.common

import androidx.compose.runtime.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Dp
import kotlin.math.roundToInt
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

internal class TitleScroll(private val range: Float) : NestedScrollConnection {
    var fraction by mutableFloatStateOf(0f)
        private set

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (range > 0f && (consumed.y != 0f || available.y > 0f)) {
            fraction = if (available.y > 0f) 0f else (fraction - consumed.y / range).coerceIn(0f, 1f)
        }
        return Offset.Zero
    }
}

@Composable
internal fun rememberTitleMotion(title: String): TitleScroll {
    val range = if (LocalMotion.current) with(LocalDensity.current) { 64.dp.toPx() } else 0f
    return remember(title, range) { TitleScroll(range) }
}

@Composable
internal fun Modifier.titleMotion(scroll: TitleScroll): Modifier {
    val layoutDirection = androidx.compose.ui.platform.LocalLayoutDirection.current
    return graphicsLayer {
        transformOrigin = TransformOrigin(if (layoutDirection == LayoutDirection.Ltr) 0f else 1f, .5f)
        scaleX = 1f - .04f * scroll.fraction
        scaleY = scaleX
        translationY = -1.5.dp.toPx() * scroll.fraction
    }
}

/** Наблюдает за списком, не отбирая прокрутку у него или у горизонтального пейджера. */
internal class BottomBarScroll(private val threshold: Float = 24f) : NestedScrollConnection {
    var hidden by mutableStateOf(false)
        private set
    private var distance = 0f

    // Обратный жест должен вернуть панель даже там, где прокрутку перехватил вложенный экран.
    private var reverse = 0f
    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (source == NestedScrollSource.UserInput && hidden) {
            reverse = if (available.y > kotlin.math.abs(available.x)) reverse + available.y else 0f
            if (reverse >= threshold) {
                hidden = false
                distance = 0f
            }
        } else reverse = 0f
        return Offset.Zero
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        val dy = consumed.y
        if (available.y > 0f && dy >= 0f) {
            hidden = false
            distance = 0f
        } else if (dy != 0f) {
            distance = if (distance * dy < 0f) dy else distance + dy
            if (distance < -threshold) hidden = true
            if (distance > threshold) hidden = false
        }
        return Offset.Zero
    }
}

// Для лент резервируем место только после последней записи. Сама лента проходит под капсулой.
internal val LocalCapsule = compositionLocalOf<State<Float>?> { null }
internal val capsuleHeight = 82.dp

@Composable
internal fun listBottom(normal: Dp) = if (LocalCapsule.current != null) maxOf(normal, capsuleHeight + 8.dp) else normal

@Composable
internal fun Modifier.aboveCapsule(): Modifier {
    val progress = LocalCapsule.current ?: return this
    return offset { IntOffset(0, -(capsuleHeight.toPx() * (1f - progress.value)).roundToInt()) }
}

@Composable
internal fun barShift(scroll: BottomBarScroll): State<Float> =
    animateFloatAsState(if (scroll.hidden) 1f else 0f,
        if (LocalMotion.current) Motion.release() else androidx.compose.animation.core.snap(), label = "bar")

/** Ряд сохраняет свою высоту и уезжает за нижний край. Системный отступ остаётся снаружи. */
@Composable
internal fun Modifier.slidingBottomBar(scroll: BottomBarScroll): Modifier {
    val shift by barShift(scroll)
    return clipToBounds().layout { measurable, constraints ->
        val row = measurable.measure(constraints)
        val height = (row.height * (1f - shift.coerceIn(0f, 1f))).roundToInt()
        layout(row.width, height) { row.placeWithLayer(0, 0) }
    }
}
