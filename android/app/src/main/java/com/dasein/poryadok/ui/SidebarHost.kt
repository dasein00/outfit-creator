package com.dasein.poryadok.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.dasein.poryadok.ui.common.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs

private val LocalSidebar = staticCompositionLocalOf<(() -> Unit)?> { null }

@Composable
internal fun SidebarButton() {
    val open = LocalSidebar.current ?: return
    IconButton(onClick = open) { Icon(Icons.Outlined.Menu, "Открыть боковую панель") }
}

private class Slide(private val scope: CoroutineScope) {
    var progress by mutableFloatStateOf(0f)
    var moving by mutableStateOf(false)
    private var job: Job? = null

    fun drag(fraction: Float) {
        job?.cancel()
        moving = true
        progress = fraction.coerceIn(0f, 1f)
    }

    fun settle(open: Boolean, motion: Boolean) {
        job?.cancel()
        moving = false
        val end = if (open) 1f else 0f
        if (!motion || end == progress) {
            progress = end
            return
        }
        job = scope.launch {
            animate(progress, end, animationSpec = tween(if (open) 245 else 195,
                easing = CubicBezierEasing(.23f, 1f, .32f, 1f))) { value, _ -> progress = value }
        }
    }
}

/** До уверенного горизонтального жеста события остаются у списка, кнопок и пейджера. */
private fun Modifier.openFromEdge(slide: Slide, width: Float, motion: Boolean) =
    pointerInput(slide, width, motion) {
        val edge = 32.dp.toPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (down.position.x > edge || slide.progress > 0f) return@awaitEachGesture
            val tracker = VelocityTracker()
            tracker.addPosition(down.uptimeMillis, down.position)
            var accepted = false
            try {
                while (true) {
                    val change = awaitPointerEvent(PointerEventPass.Initial).changes.singleOrNull() ?: break
                    if (change.id != down.id) break
                    val delta = change.position - down.position
                    if (!accepted) {
                        if (!change.pressed) break
                        if (delta.getDistance() < viewConfiguration.touchSlop) continue
                        if (delta.x <= abs(delta.y) * 1.25f) break
                        accepted = true
                    }
                    change.consume()
                    tracker.addPosition(change.uptimeMillis, change.position)
                    slide.drag(delta.x / width)
                    if (!change.pressed) {
                        val speed = tracker.calculateVelocity().x / density
                        slide.settle(sidebarTarget(slide.progress, speed, opening = true), motion)
                        break
                    }
                }
            } finally {
                if (accepted && slide.moving) slide.settle(false, motion)
            }
        }
    }

@Composable
internal fun SidebarHost(current: String?, navigate: (String) -> Unit, content: @Composable () -> Unit) {
    val scope = rememberCoroutineScope()
    val slide = remember(scope) { Slide(scope) }
    val motion = LocalMotion.current
    val density = LocalDensity.current
    val focus = LocalFocusManager.current
    val visible by remember { derivedStateOf { slide.progress > 0f || slide.moving } }
    val open = remember(motion) { { slide.settle(true, motion) } }
    val close = { slide.settle(false, motion) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = minOf(maxWidth * .84f, 360.dp)
        val px = with(density) { (width + 8.dp).toPx() }
        Box(Modifier.fillMaxSize().openFromEdge(slide, px, motion)
            .then(if (visible) Modifier.clearAndSetSemantics { } else Modifier)) {
            CompositionLocalProvider(LocalSidebar provides open) { content() }
        }
        // Android разрешает исключить до 200 dp вдоль края. Выше и ниже остаётся системный «Назад».
        if (!visible) {
            Spacer(Modifier.align(Alignment.CenterStart).width(24.dp).height(192.dp).systemGestureExclusion())
        } else {
            LaunchedEffect(Unit) { focus.clearFocus() }
            val swipe = rememberDraggableState { delta -> slide.drag(slide.progress + delta / px) }
            Box(Modifier.fillMaxSize().draggable(swipe, Orientation.Horizontal,
                onDragStopped = { speed ->
                    slide.settle(sidebarTarget(slide.progress, speed / density.density, opening = false), motion)
                })) {
                Box(Modifier.fillMaxSize().graphicsLayer { alpha = slide.progress * .48f }
                    .background(Color.Black).clickable(
                        interactionSource = remember { MutableInteractionSource() }, indication = null,
                        onClickLabel = "Закрыть боковую панель", onClick = close))
                Box(Modifier.safeBars(extraBottom = 0.dp).padding(8.dp).width(width).fillMaxHeight()
                    .graphicsLayer { translationX = (slide.progress - 1f) * px }
                    .semantics { paneTitle = "Боковая панель"; dismiss { close(); true } }) {
                    BackHandler { close() }
                    SidebarPanel(current, close) { route ->
                        close()
                        navigate(route)
                    }
                }
            }
        }
    }
}
