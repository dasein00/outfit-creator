package com.dasein.poryadok.ui.common

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.dasein.poryadok.ui.theme.*

internal fun cinemaGlass() = Brush.linearGradient(
    0f to Color(0xFF446EB0), .13f to Color(0xFF244376), .32f to Color(0xFF533744),
    .55f to Color(0xFF172B4C), .85f to Color(0xFF29518B), 1f to Color(0xFF494356),
)

internal val isEclipse: Boolean
    @Composable get() = LocalLook.current.eclipse != EclipseMode.Off

/** Pearl, graphite and glass finishes from the same material palette as the day/night control. */
@Composable
internal fun Modifier.eclipseFinish(
    shape: Shape = CircleShape, solid: Boolean = false, enabled: Boolean = true,
    base: Color = Color.Unspecified, subtle: Boolean = false,
): Modifier {
    if (!isEclipse || !enabled) return this
    val dark = LocalExtra.current.dark
    val primary = MaterialTheme.colorScheme.primary
    val mode = LocalLook.current.eclipse
    if (mode.colored) {
        val cs = MaterialTheme.colorScheme
        val custom = base.isSpecified && base.alpha > 0f && base != primary
        val fill = when {
            custom -> base
            solid -> primary
            else -> cs.surfaceVariant
        }
        val brush = if (solid && !custom && mode == EclipseMode.Cinema) cinemaGlass()
            else Brush.verticalGradient(listOf(
                Look.mix(fill, cs.onSurface, if (solid) .045f else .09f),
                fill, Look.mix(fill, cs.background, .14f)))
        val edge = Brush.linearGradient(listOf(cs.onSurface.copy(.45f), cs.outlineVariant, cs.onSurface.copy(.26f)))
        val finish = background(brush, shape, if (subtle) .62f else 1f)
        val glass = if (mode == EclipseMode.Cinema && solid && !custom) {
            val density = androidx.compose.ui.platform.LocalDensity.current.density
            finish.background(Brush.radialGradient(listOf(Color(0xFFFFB554), Color.Transparent),
                center = Offset(9f * density, 51f * density), radius = 37f * density), shape)
                .background(Brush.verticalGradient(listOf(Color(0x50FFFFFF), Color.Transparent, Color(0x16FFFFFF))), shape)
        } else finish
        return glass.border(1.dp, edge, shape)
    }
    val colors = remember(dark, solid, primary, base) {
        when {
            base.isSpecified && base.alpha > 0f && (!solid || base != primary) ->
                listOf(Look.mix(base, Color.White, .12f), base, Look.mix(base, Color.Black, .06f))
            solid && dark -> listOf(Color(0xFFFFFEFA), Color(0xFFF5EEE4), Color(0xFFDED2C4), Color(0xFFFFF9EE))
            solid -> listOf(Color(0xFF524A43), Color(0xFF181616), Color(0xFF3E3832))
            dark -> listOf(Color(0xFF4D4946), Color(0xFF272525), Color(0xFF39332F))
            else -> listOf(Color(0xFFFFFEFA), Color(0xFFDFD8CF), Color(0xFFF7F1E8))
        }
    }
    val rim = if (dark) listOf(Color(0xCCFFF8EB), Color(0x31E8DDD2), Color(0x22D1C6BE), Color(0x87FFF5DC))
        else listOf(Color.White, Color(0x66A49785), Color(0x5EAE9A86), Color.White)
    return this.then(if (subtle) Modifier else Modifier.shadow(3.dp, shape, clip = false))
        .background(Brush.linearGradient(colors, Offset(0f, 0f), Offset(18f, 46f * androidx.compose.ui.platform.LocalDensity.current.density)),
            shape, alpha = if (subtle) .42f else 1f)
        .border(1.dp, Brush.linearGradient(rim), shape)
}

@Composable
fun Switch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true) {
    if (!isEclipse || LocalLook.current.eclipse.colored) {
        androidx.compose.material3.Switch(checked, onCheckedChange, modifier, enabled = enabled)
        return
    }
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val motion = LocalMotion.current
    val phase by animateFloatAsState(if (checked) 1f else 0f,
        if (motion) tween(380, easing = CubicBezierEasing(.24f, .86f, .27f, 1.14f)) else snap(), label = "metal switch")
    val squeeze by animateFloatAsState(if (motion && pressed) 1f else 0f, tween(125), label = "switch press")
    // Material owns touch, focus, semantics and the minimum target. Only the paint is replaced.
    androidx.compose.material3.Switch(checked, onCheckedChange, modifier.drawWithContent {
        val width = minOf(size.width, 52.dp.toPx())
        val h = minOf(size.height, width * .568f)
        val track = Size(width, h)
        val at = center - track.center
        val t = phase.coerceIn(0f, 1f)
        val round = CornerRadius(h * .5f)
        val opacity = if (enabled) 1f else .46f
        val fill = Brush.linearGradient(listOf(
            lerp(Color(0xFF171617), Color(0xFFB8946F), t),
            lerp(Color(0xFF2C292B), Color(0xFFF4DDBC), t),
            lerp(Color(0xFF393637), Color(0xFFC9AA8D), t)), at, at + Offset(.4f * h, h))
        drawRoundRect(fill, at, track, round, alpha = opacity)
        drawRoundRect(Brush.verticalGradient(0f to Color(0x770D0906), .23f to Color.Transparent,
            1f to Color(0x12FFFFFF), startY = at.y, endY = at.y + h), at, track, round, alpha = opacity)
        drawRoundRect(Brush.linearGradient(listOf(Color(0x8EFFF8EE), Color(0x20FFFFFF), Color(0x997D6958))),
            at, track, round, alpha = opacity, style = Stroke(1.dp.toPx()))
        val direction = if (layoutDirection == LayoutDirection.Rtl) 1 - phase else phase
        val point = at + Offset(h / 2 + (width - h) * direction, h * .5f)
        scale(1 + .08f * squeeze, 1 - .06f * squeeze, point) {
            metalKnob(point, h * .4f, t, opacity)
        }
    }, enabled = enabled, interactionSource = source)
}

private fun DrawScope.metalKnob(point: Offset, r: Float, t: Float, opacity: Float) {
    drawCircle(Color.Black, r * 1.11f, point + Offset(0f, r * .1f), alpha = .26f * opacity)
    val shine = Brush.linearGradient(listOf(
        lerp(Color(0xFFA69E96), Color.White, t),
        lerp(Color(0xFF423F3D), Color(0xFFF8F2E9), t),
        lerp(Color(0xFF83776C), Color(0xFFC6B8A5), t)),
        point - Offset(.42f, 1f) * r, point + Offset(.42f, 1f) * r)
    drawCircle(shine, r, point, alpha = opacity)
    drawCircle(Brush.verticalGradient(listOf(Color.White, Color(0x11FFFFFF), Color(0x66FFFFFF)),
        point.y - r, point.y + r), r, point, alpha = opacity, style = Stroke(.9.dp.toPx()))
}

@Composable
fun Slider(
    value: Float, onValueChange: (Float) -> Unit, modifier: Modifier = Modifier,
    enabled: Boolean = true, valueRange: ClosedFloatingPointRange<Float> = 0f..1f, steps: Int = 0,
    onValueChangeFinished: (() -> Unit)? = null, colors: SliderColors = SliderDefaults.colors(),
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
) {
    val extra = LocalExtra.current
    val track = if (!isEclipse) modifier else modifier.drawWithContent {
        val opacity = if (enabled) 1f else .45f
        val thumb = 10.dp.toPx().coerceAtMost(center.x)
        val range = (valueRange.endInclusive - valueRange.start).coerceAtLeast(.0001f)
        val t = boundedProgress((value - valueRange.start) / range)
        val start = Offset(thumb, center.y)
        val end = Offset(size.width - thumb, center.y)
        val rtl = layoutDirection == LayoutDirection.Rtl
        val pos = start + (end - start) * (if (rtl) 1f - t else t)
        drawLine(extra.line, start, end, 6.dp.toPx(), StrokeCap.Round, alpha = opacity)
        drawLine(extra.warn, if (rtl) end else start, pos, 6.dp.toPx(), StrokeCap.Round, alpha = opacity)
        metalKnob(pos, thumb, if (extra.dark) 1f else .6f, opacity)
    }
    androidx.compose.material3.Slider(value, onValueChange, track, enabled, valueRange, steps,
        onValueChangeFinished, colors, interactionSource)
}

@Composable
fun IconButton(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    colors: IconButtonColors = IconButtonDefaults.iconButtonColors(),
    interactionSource: MutableInteractionSource? = null, content: @Composable () -> Unit,
) {
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val (holder, action) = rememberHolderModifier(modifier, enabled, drawLight = !isEclipse)
    CompositionLocalProvider(LocalLabelHolder provides holder) {
        androidx.compose.material3.IconButton(onClick, action, enabled, colors, source) {
            if (isEclipse) {
                Box(Modifier.size(34.dp).pressFeedback(source, .95f)
                    .then(if (enabled) Modifier.buttonLight(holder, androidx.compose.foundation.shape.CircleShape) else Modifier)
                    .eclipseFinish(enabled = enabled, subtle = true), contentAlignment = androidx.compose.ui.Alignment.Center) {
                    content()
                }
            } else content()
        }
    }
}

@Composable
fun FloatingActionButton(
    onClick: () -> Unit, modifier: Modifier = Modifier,
    shape: Shape = FloatingActionButtonDefaults.shape,
    containerColor: Color = FloatingActionButtonDefaults.containerColor,
    contentColor: Color = contentColorFor(containerColor),
    elevation: FloatingActionButtonElevation = FloatingActionButtonDefaults.elevation(),
    interactionSource: MutableInteractionSource? = null, content: @Composable () -> Unit,
) {
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val minimal = isEclipse
    val style = if (minimal) modifier.pressFeedback(source).eclipseFinish(shape, solid = true) else modifier
    val (holder, action) = rememberHolderModifier(style.size(48.dp), true, shape)
    CompositionLocalProvider(LocalLabelHolder provides holder) {
        androidx.compose.material3.FloatingActionButton(onClick, action, shape,
            if (minimal) Color.Transparent else containerColor,
            if (LocalLook.current.eclipse == EclipseMode.Cinema) Color.White else if (minimal) MaterialTheme.colorScheme.onPrimary else contentColor, elevation, source, content)
    }
}

@Composable
fun Checkbox(
    checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true,
) {
    val extra = LocalExtra.current
    val palette = if (!isEclipse) CheckboxDefaults.colors() else CheckboxDefaults.colors(
        checkedColor = extra.warn, uncheckedColor = extra.dim, checkmarkColor = MaterialTheme.colorScheme.background)
    androidx.compose.material3.Checkbox(checked, onCheckedChange, modifier, enabled, palette)
}

@Composable
fun RadioButton(
    selected: Boolean, onClick: (() -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true,
) {
    val extra = LocalExtra.current
    val palette = if (!isEclipse) RadioButtonDefaults.colors() else RadioButtonDefaults.colors(
        selectedColor = extra.warn, unselectedColor = extra.dim)
    androidx.compose.material3.RadioButton(selected, onClick, modifier, enabled, palette)
}
