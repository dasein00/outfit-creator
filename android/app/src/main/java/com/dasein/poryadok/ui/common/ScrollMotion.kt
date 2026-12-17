package com.dasein.poryadok.ui.common

import androidx.compose.runtime.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout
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
internal class BottomBarScroll : NestedScrollConnection {
    var hidden by mutableStateOf(false)
        private set
    private var distance = 0f

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        val dy = consumed.y
        if (available.y > 0f && dy >= 0f) {
            hidden = false
            distance = 0f
        } else if (dy != 0f) {
            distance = if (distance * dy < 0f) dy else distance + dy
            if (distance < -24f) hidden = true
            if (distance > 24f) hidden = false
        }
        return Offset.Zero
    }
}

/** Ряд сохраняет свою высоту и уезжает за нижний край. Системный отступ остаётся снаружи. */
@Composable
internal fun Modifier.slidingBottomBar(scroll: BottomBarScroll): Modifier {
    val shift by animateFloatAsState(if (scroll.hidden) 1f else 0f,
        Motion.ease(if (LocalMotion.current) Motion.Control else 0), label = "bar")
    return clipToBounds().layout { measurable, constraints ->
        val row = measurable.measure(constraints)
        val height = (row.height * (1f - shift)).roundToInt()
        layout(row.width, height) { row.placeWithLayer(0, 0) }
    }
}
