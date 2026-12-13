package com.dasein.poryadok.ui.common

import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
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
