package com.dasein.poryadok.ui.common

import android.app.ActivityManager
import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.grid.LazyGridItemScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect

internal object Motion {
    const val Tap = 110
    const val Quick = 160
    const val Control = 210
    const val Card = 270
    const val Page = 340
    const val Shared = 380
    const val Step = 38
    val settle = CubicBezierEasing(.2f, 0f, .12f, 1f)
    fun <T> ease(ms: Int) = tween<T>(ms, easing = settle)
    fun <T> release() = spring<T>(dampingRatio = .88f, stiffness = 380f)
}

internal val LocalMotion = compositionLocalOf { false }

@Composable
internal fun MotionProvider(content: @Composable () -> Unit) {
    val context = LocalContext.current
    fun available() = !TabAnim.saving(context) &&
        (context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)?.isLowRamDevice != true
    var allowed by remember(context) { mutableStateOf(available()) }
    LifecycleResumeEffect(context) {
        allowed = available()
        onPauseOrDispose { }
    }
    CompositionLocalProvider(LocalMotion provides (allowed && TabAnim.enabled.value), content = content)
}

@Composable
internal fun Modifier.pressFeedback(source: MutableInteractionSource, amount: Float = .97f): Modifier {
    if (!LocalMotion.current) return this
    val down by source.collectIsPressedAsState()
    val hover by source.collectIsHoveredAsState()
    val scale = animateFloatAsState(
        if (down) amount else if (hover) 1.008f else 1f,
        if (down) Motion.ease(Motion.Tap) else Motion.release(), label = "press"
    )
    return graphicsLayer { scaleX = scale.value; scaleY = scale.value }
}

@Composable
internal fun Modifier.focusWash(source: MutableInteractionSource, error: Boolean): Modifier {
    if (!LocalMotion.current) return this
    val focus by source.collectIsFocusedAsState()
    val tint = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    val wash = animateFloatAsState(if (focus) .045f else 0f, Motion.ease(Motion.Quick), label = "focus")
    return drawBehind {
        if (wash.value > 0f) drawRoundRect(tint, cornerRadius = CornerRadius(8.dp.toPx()), alpha = wash.value)
    }
}

@Composable
internal fun motionColor(target: Color): Color =
    if (!LocalMotion.current) target else animateColorAsState(target, Motion.ease(Motion.Quick), label = "tint").value

@Composable
internal fun Modifier.selection(on: Boolean): Modifier {
    if (!LocalMotion.current) return this
    val scale = animateFloatAsState(if (on) 1f else .94f, Motion.release(), label = "selection")
    return graphicsLayer { scaleX = scale.value; scaleY = scale.value }
}

@Composable
internal fun Modifier.chevron(open: Boolean): Modifier {
    val angle = animateFloatAsState(if (open) 180f else 0f, Motion.ease(if (LocalMotion.current) Motion.Control else 0), label = "chevron")
    return graphicsLayer { rotationZ = angle.value }
}

@Composable
internal fun Reveal(open: Boolean, content: @Composable () -> Unit) {
    val enabled = LocalMotion.current
    AnimatedVisibility(
        visible = open,
        enter = if (enabled) expandVertically(Motion.ease(Motion.Card), expandFrom = Alignment.Top) + fadeIn(Motion.ease(Motion.Control)) else EnterTransition.None,
        exit = if (enabled) shrinkVertically(Motion.ease(Motion.Control), shrinkTowards = Alignment.Top) + fadeOut(tween(Motion.Quick)) else ExitTransition.None,
    ) { content() }
}

@Composable
internal fun Modifier.fadeUp(order: Int = 0): Modifier {
    if (!LocalMotion.current) return this
    var seen by rememberSaveable { mutableStateOf(false) }
    val progress = remember { Animatable(if (seen) 1f else 0f) }
    var done by remember { mutableStateOf(seen) }
    LaunchedEffect(Unit) {
        if (!seen) {
            seen = true
            progress.animateTo(1f, tween(Motion.Card, order.coerceIn(0, 4) * Motion.Step, Motion.settle))
            done = true
        }
    }
    if (done) return this
    return graphicsLayer {
        alpha = progress.value
        translationY = 8.dp.toPx() * (1f - progress.value)
    }
}

@Composable
internal fun Modifier.tabTrack(selected: Int, count: Int, color: Color, underline: Boolean = false): Modifier {
    if (count < 1 || selected !in 0 until count) return this
    val position = animateFloatAsState(selected.toFloat(), Motion.ease(if (LocalMotion.current) Motion.Card else 0), label = "tab")
    return drawBehind {
        val cell = size.width / count
        val x = cell * (.5f + position.value.coerceIn(0f, (count - 1).toFloat()))
        val width = minOf(cell, if (underline) 36.dp.toPx() else 52.dp.toPx())
        val height = if (underline) 3.dp.toPx() else 28.dp.toPx()
        val y = if (underline) size.height - height else 2.dp.toPx()
        drawRoundRect(color, Offset((if (layoutDirection == LayoutDirection.Ltr) x else size.width - x) - width / 2, y),
            Size(width, height), CornerRadius(height / 2))
    }
}

internal fun boundedProgress(progress: Float) = if (progress.isFinite()) progress.coerceIn(0f, 1f) else 0f

@Composable
internal fun motionProgress(progress: Float): State<Float> {
    val target = boundedProgress(progress)
    return if (LocalMotion.current) animateFloatAsState(target, Motion.ease(Motion.Page), label = "progress")
    else rememberUpdatedState(target)
}

@Composable
internal fun AnimatedNumber(value: String, content: @Composable (String) -> Unit) {
    if (!LocalMotion.current) { content(value); return }
    Box(Modifier.clearAndSetSemantics { contentDescription = value }) {
        AnimatedContent(value, transitionSpec = {
            (fadeIn(Motion.ease(Motion.Control)) + slideInVertically(Motion.ease(Motion.Control)) { it / 6 })
                .togetherWith(fadeOut(tween(Motion.Tap)) + slideOutVertically(tween(Motion.Quick)) { -it / 6 })
                .using(null)
        }, label = "stat") { content(it) }
    }
}

@Composable
internal fun LazyItemScope.listMotion(): Modifier =
    if (!LocalMotion.current) Modifier else Modifier.animateItem(Motion.ease(Motion.Control), Motion.release(), tween(Motion.Quick))

@Composable
internal fun LazyGridItemScope.gridMotion(): Modifier =
    if (!LocalMotion.current) Modifier else Modifier.animateItem(Motion.ease(Motion.Control), Motion.release(), tween(Motion.Quick))

@Composable
internal fun MotionMessage(message: String?, content: @Composable (String) -> Unit) {
    if (message == null) return
    Box(Modifier.fadeUp().semantics { liveRegion = LiveRegionMode.Polite }) { content(message) }
}

@Composable
internal fun LoadingRows(modifier: Modifier = Modifier) {
    val animated = LocalMotion.current
    val opacity = remember { Animatable(.48f) }
    LaunchedEffect(animated) {
        if (animated) opacity.animateTo(.88f, repeatable(4, tween(760), RepeatMode.Reverse))
    }
    val tint = MaterialTheme.colorScheme.onSurface.copy(alpha = .1f)
    Column(modifier.padding(16.dp).semantics { progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate }
        .graphicsLayer { alpha = opacity.value }, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        repeat(3) {
            Spacer(Modifier.fillMaxWidth().height(78.dp).drawBehind {
                drawRoundRect(tint, cornerRadius = CornerRadius(14.dp.toPx()))
            })
        }
    }
}
