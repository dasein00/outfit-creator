package com.dasein.poryadok.ui.common

import android.animation.ValueAnimator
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
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridItemScope
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TabPosition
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
    val placement = spring<androidx.compose.ui.unit.IntOffset>(dampingRatio = .96f, stiffness = 320f)
    val settle = CubicBezierEasing(.2f, 0f, .12f, 1f)
    fun <T> ease(ms: Int) = tween<T>(ms, easing = settle)
    fun <T> release() = spring<T>(dampingRatio = .88f, stiffness = 380f)
}

internal val LocalMotion = compositionLocalOf { false }

@Composable
internal fun MotionProvider(content: @Composable () -> Unit) {
    val context = LocalContext.current
    // Заряд и энергосбережение ограничивают фоновые эффекты через TabAnim.saving.
    // Для прямых действий пользователя учитываем настройку приложения и анимации Android.
    fun available() = ValueAnimator.areAnimatorsEnabled() &&
        android.provider.Settings.Global.getFloat(context.contentResolver,
            android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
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
    return graphicsLayer { scaleX = 1f + (scale.value - 1f) * .68f; scaleY = 1f + (scale.value - 1f) * 1.38f }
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

/** Одно короткое подтверждение выбора. Уже отмеченные при прокрутке не вспыхивают. */
@Composable
internal fun Modifier.favoritePulse(active: Boolean): Modifier {
    if (!LocalMotion.current) return this
    val tint = MaterialTheme.colorScheme.primary
    val pulse = remember { Animatable(1f) }
    var previous by remember { mutableStateOf(active) }
    LaunchedEffect(active) {
        if (previous != active) {
            previous = active
            pulse.snapTo(0f)
            pulse.animateTo(1f, tween(if (active) Motion.Shared else Motion.Control, easing = LinearEasing))
        }
    }
    return drawBehind {
        val t = pulse.value
        if (active && t < 1f) {
            val radius = size.minDimension * .4f + 10.dp.toPx() * Motion.settle.transform(t)
            repeat(8) { i ->
                val angle = i * Math.PI / 4
                val point = center + Offset(kotlin.math.cos(angle).toFloat(), kotlin.math.sin(angle).toFloat()) * radius
                drawCircle(tint, 1.6.dp.toPx() * (1f - t), point, alpha = 1f - t)
            }
        }
    }.graphicsLayer {
        val t = pulse.value
        val amount = if (t < .3f) Motion.settle.transform(t / .3f)
            else 1f - Motion.settle.transform((t - .3f) / .7f)
        scaleX = 1f + amount * if (active) .22f else -.12f
        scaleY = scaleX
    }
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
        enter = if (enabled) expandVertically(Motion.release(), expandFrom = Alignment.Top) + fadeIn(Motion.ease(Motion.Control)) else EnterTransition.None,
        exit = if (enabled) shrinkVertically(Motion.ease(Motion.Card), shrinkTowards = Alignment.Top) + fadeOut(tween(Motion.Quick)) else ExitTransition.None,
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

// Две пружины сохраняют скорость при смене цели. Передний край летит быстрее,
// задний плавно догоняет его без отскока.
@Composable
private fun Modifier.movingMark(
    target: Float, color: Color, count: Int = 0, underline: Boolean = false,
    segment: Boolean = false,
): Modifier {
    val animated = LocalMotion.current
    @Composable fun edge(stiffness: Float): State<Float> = if (animated)
        animateFloatAsState(target, spring(dampingRatio = 1f, stiffness = stiffness, visibilityThreshold = .001f), label = "tab edge")
    else rememberUpdatedState(target)

    val lead = edge(640f)
    val tail = edge(245f)
    return drawBehind {
        val unit = size.width / count
        val width = when {
            segment -> unit
            underline -> minOf(unit, 36.dp.toPx())
            else -> minOf(unit, 52.dp.toPx())
        }.coerceIn(0f, size.width)
        val height = when {
            segment -> (size.height - 8.dp.toPx()).coerceAtLeast(0f)
            underline -> 3.dp.toPx()
            else -> 28.dp.toPx()
        }
        val y = when {
            segment -> (size.height - height) / 2
            underline -> size.height - height
            else -> 2.dp.toPx()
        }
        val span = markSpan(lead.value * unit, tail.value * unit, width, size.width)
        val left = if (layoutDirection == LayoutDirection.Ltr) span.x else size.width - span.y
        drawRoundRect(color, Offset(left, y), Size(span.y - span.x, height), CornerRadius(height / 2))
    }
}

internal fun markSpan(lead: Float, tail: Float, width: Float, available: Float): Offset {
    val half = width / 2
    // Ограничиваем растяжение при дальнем переходе и при изменении ширины ряда.
    val trailing = tail.coerceIn(lead - width, lead + width)
    val start = (minOf(lead, trailing) - half).coerceIn(0f, available - width)
    val end = (maxOf(lead, trailing) + half).coerceIn(width, available)
    return Offset(start, end)
}

// Читаем дробную позицию в drawBehind. Для индикатора и страницы это один кадр,
// в том числе при развороте жеста и при переходе через несколько вкладок.
internal fun indicatorSpan(left: Float, right: Float, nextLeft: Float, nextRight: Float, fraction: Float): Offset {
    val t = fraction.coerceIn(0f, 1f)
    return Offset(left + (nextLeft - left) * t, right + (nextRight - right) * t)
}

private fun Modifier.pagerTrack(
    pager: PagerState, count: Int, color: Color, segment: Boolean = false,
    positions: List<TabPosition>? = null,
): Modifier = drawBehind {
    if (count == 0) return@drawBehind
    val position = (pager.currentPage + pager.currentPageOffsetFraction).coerceIn(0f, count - 1f)
    val from = position.toInt()
    val to = minOf(from + 1, count - 1)
    val span = if (positions != null) {
        val a = positions[from]
        val b = positions[to]
        indicatorSpan(a.left.toPx(), a.right.toPx(), b.left.toPx(), b.right.toPx(), position - from)
    } else {
        val unit = size.width / count
        val center = (position + .5f) * unit
        val half = if (segment) unit / 2 else minOf(unit / 2, 18.dp.toPx())
        Offset(center - half, center + half)
    }
    val h = if (segment) (size.height - 8.dp.toPx()).coerceAtLeast(0f) else 3.dp.toPx()
    val y = if (segment) (size.height - h) / 2 else size.height - h
    val x = if (layoutDirection == LayoutDirection.Ltr) span.x else size.width - span.y
    drawRoundRect(color, Offset(x, y), Size(span.y - span.x, h), CornerRadius(h / 2))
}

@Composable
internal fun Modifier.tabTrack(
    selected: Int, count: Int, color: Color, underline: Boolean = false, segment: Boolean = false,
    pager: PagerState? = null,
): Modifier = when {
    pager != null -> pagerTrack(pager, count, color, segment)
    selected !in 0 until count -> this
    else -> movingMark(selected + .5f, color, count, underline, segment)
}

@Composable
internal fun TabMark(positions: List<TabPosition>, pager: PagerState) {
    Spacer(Modifier.fillMaxSize().pagerTrack(
        pager, positions.size, MaterialTheme.colorScheme.primary, positions = positions,
    ))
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
    if (!LocalMotion.current) Modifier else Modifier.animateItem(Motion.ease(Motion.Card), Motion.placement, Motion.ease(Motion.Control))

@Composable
internal fun LazyGridItemScope.gridMotion(): Modifier =
    if (!LocalMotion.current) Modifier else Modifier.animateItem(Motion.ease(Motion.Card), Motion.placement, Motion.ease(Motion.Control))

@Composable
internal fun LazyStaggeredGridItemScope.gridMotion(): Modifier =
    if (!LocalMotion.current) Modifier else Modifier.animateItem(Motion.ease(Motion.Card), Motion.placement, Motion.ease(Motion.Control))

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
    Column(modifier.edgeLight { opacity.value }.padding(16.dp).semantics { progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate }
        .graphicsLayer { alpha = opacity.value }, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        repeat(3) {
            Spacer(Modifier.fillMaxWidth().height(78.dp).drawBehind {
                drawRoundRect(tint, cornerRadius = CornerRadius(14.dp.toPx()))
            })
        }
    }
}
