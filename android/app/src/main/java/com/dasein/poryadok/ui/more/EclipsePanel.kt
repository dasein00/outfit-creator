package com.dasein.poryadok.ui.more

import android.animation.ValueAnimator
import android.app.Activity
import android.content.ContextWrapper
import android.graphics.BitmapFactory
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.dasein.poryadok.ui.common.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dasein.poryadok.R
import com.dasein.poryadok.ui.common.LocalMotion
import com.dasein.poryadok.ui.common.Text
import com.dasein.poryadok.ui.common.btnLabel
import com.dasein.poryadok.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
private fun metalTexture(id: Int): ImageBitmap? {
    val resources = LocalContext.current.resources
    return produceState<ImageBitmap?>(null, resources, id) {
        value = withContext(Dispatchers.IO) {
            BitmapFactory.decodeResource(resources, id, BitmapFactory.Options().apply {
                inSampleSize = 2
                inScaled = false
            })?.asImageBitmap()?.also { it.prepareToDraw() }
        }
    }.value
}

@Composable
internal fun EclipsePanel(mode: EclipseMode, onSelect: (EclipseMode) -> Unit) {
    val enabled = mode != EclipseMode.Off
    val dark = LocalExtra.current.dark
    val scheme = eclipseScheme(dark)
    val motion = LocalMotion.current && ValueAnimator.areAnimatorsEnabled()
    val view = LocalView.current
    val context = LocalContext.current
    val window = remember(context) {
        generateSequence(context) { (it as? ContextWrapper)?.baseContext }.filterIsInstance<Activity>().firstOrNull()?.window
    }
    val reveal = remember(view, window) { EclipseReveal(view, window) }
    DisposableEffect(reveal) { onDispose { reveal.cancel() } }
    val shape = RoundedCornerShape(22.dp)
    // Keep both textures ready so the reveal never waits on the next decode.
    val pearl = metalTexture(R.drawable.eclipse_pearl)
    val graphite = metalTexture(R.drawable.eclipse_graphite)
    val current = if (dark) EclipseMode.Night else EclipseMode.Day
    fun choose(next: EclipseMode) {
        if (next != mode) reveal.change(motion) { onSelect(next) }
    }

    Box(Modifier.padding(top = 6.dp).fillMaxWidth().clip(shape).background(scheme.background)
        .border(1.dp, scheme.outlineVariant, shape)) {
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(220.dp)) {
            (if (dark) graphite else pearl)?.let {
                Image(it, contentDescription = null, modifier = Modifier.matchParentSize(),
                    contentScale = ContentScale.Crop, alignment = Alignment.BottomCenter)
            }
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(
                0f to scheme.background, .18f to scheme.background.copy(alpha = .94f),
                .62f to scheme.background.copy(alpha = 0f),
            )))
        }
        OnBackground(scheme.background) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 26.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Минимализм", color = scheme.onBackground, fontFamily = EclipseInter,
                    fontWeight = FontWeight.SemiBold, fontSize = 25.sp, lineHeight = 31.sp, letterSpacing = (-1).sp)
                Text(when (mode) {
                    EclipseMode.Day -> "Дневной стиль"
                    EclipseMode.Night -> "Ночной стиль"
                    EclipseMode.Off -> "Выберите стиль"
                }, Modifier.padding(top = 5.dp), color = scheme.onSurfaceVariant, fontFamily = EclipseInter, fontSize = 14.sp)
                Spacer(Modifier.height(12.dp))
                Button(onClick = { choose(if (enabled) EclipseMode.Off else current) },
                    modifier = Modifier.heightIn(min = 48.dp).widthIn(min = 144.dp).shadow(5.dp, CircleShape),
                    colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary),
                    shape = CircleShape) {
                    OnBackground(scheme.primary) {
                        Text(btnLabel(if (enabled) "Выключить" else "Включить"),
                            color = scheme.onPrimary, fontFamily = EclipseInter, fontSize = 14.sp)
                    }
                }
                Spacer(Modifier.height(23.dp))
                DayNightSwitch(mode, dark, motion, reveal, ::choose)
            }
        }
    }
}

@Composable
private fun DayNightSwitch(
    mode: EclipseMode, dark: Boolean, motion: Boolean, reveal: EclipseReveal,
    choose: (EclipseMode) -> Unit,
) {
    val target = if (dark) 1f else 0f
    val position = remember { Animatable(target) }
    var drag by remember { mutableStateOf<Float?>(null) }
    var width by remember { mutableFloatStateOf(1f) }
    var settling by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(target, motion, settling) {
        val finish = settling ?: target
        if (motion) position.animateTo(finish, tween(if (settling == null) 690 else 220,
            easing = CubicBezierEasing(.25f, .08f, .22f, 1f)))
        else position.snapTo(finish)
        settling = null
    }
    val gesture = rememberDraggableState { delta ->
        drag = ((drag ?: position.value) + 2f * delta / width).coerceIn(0f, 1f)
    }
    Box(Modifier.widthIn(max = 288.dp).fillMaxWidth(.77f).aspectRatio(2.34f)
        .onGloballyPositioned {
            width = it.size.width.toFloat().coerceAtLeast(1f)
            reveal.center = it.positionInWindow() + Offset(width / 2f, it.size.height / 2f)
        }
        .shadow(8.dp, CircleShape, clip = false).clip(CircleShape)
        .draggable(gesture, Orientation.Horizontal, onDragStopped = { velocity ->
            val end = drag
            if (end != null) {
                val night = end + velocity * .12f / width >= .5f
                position.snapTo(end)
                drag = null
                settling = if (night) 1f else 0f
                choose(if (night) EclipseMode.Night else EclipseMode.Day)
            }
        })) {
        Canvas(Modifier.matchParentSize()) { drawSwitch(dark, drag ?: position.value) }
        Row(Modifier.matchParentSize().selectableGroup()) {
            for (choice in listOf(EclipseMode.Day, EclipseMode.Night)) {
                Box(Modifier.weight(1f).fillMaxHeight()
                    .selectable(selected = mode == choice, role = Role.RadioButton, onClick = { choose(choice) })
                    .semantics { contentDescription = if (choice == EclipseMode.Day) "Дневной стиль" else "Ночной стиль" })
            }
        }
    }
}

// The two glyphs cross-fade into the moving lens. All dimensions follow the height of the track.
private fun DrawScope.drawSwitch(dark: Boolean, t: Float) {
    val h = size.height
    val w = size.width
    val r = CornerRadius(h / 2)
    val white = Color.White
    val black = Color.Black
    val rim = Brush.linearGradient(listOf(
        if (dark) Color(0xFFFFF1D9) else Color(0x80463930), white.copy(.20f),
        Color(0x550A0704), white.copy(.86f), white.copy(.18f),
    ))
    val track = if (dark) listOf(Color(0xBE141317), Color(0xEA0A090D), Color(0xAD473F3A))
        else listOf(Color(0x97C8BEB7), Color(0xAADDD8D1), Color(0x9EF8F2ED))
    drawRoundRect(Brush.verticalGradient(track), cornerRadius = r)
    drawRoundRect(Brush.radialGradient(listOf(black.copy(.23f), Color.Transparent), center, h * 1.07f), cornerRadius = r)
    drawRoundRect(rim, cornerRadius = r, style = Stroke(h * .037f))

    val pad = .063f * h
    val lens = Size((w - 2 * pad) * .5f, h - 2 * pad)
    val at = Offset(pad + lens.width * t, pad)
    val mid = at + lens.center
    val round = CornerRadius(lens.height / 2)
    // Soft contact shadow, a concave edge and two angled highlights.
    for (i in 1..6) {
        val spread = i * h * .016f
        drawRoundRect(black.copy(.046f), at - Offset(spread, spread - .037f * h),
            Size(lens.width + 2 * spread, lens.height + 2 * spread), r)
    }
    val glass = if (dark) listOf(Color(0xFF766F6E), Color(0xDA353235), Color(0xCE161519), Color(0xED584F48), Color(0xFFC9BAA8))
        else listOf(Color(0xFF958A82), Color(0xF5D5CEC6), Color(0xD6BFB6AD), Color(0xEBE8DED3), Color(0xFFFEF2E6))
    drawRoundRect(Brush.linearGradient(glass, at, at + Offset(.44f * h, h)), at, lens, round)
    val sheen = Brush.linearGradient(
        0f to white.copy(.35f), .22f to white.copy(.015f), .73f to white.copy(.02f),
        .78f to white.copy(.14f), 1f to white.copy(.02f),
        start = at, end = at + Offset(lens.width, lens.height),
    )
    drawRoundRect(sheen, at, lens, round)
    drawRoundRect(Brush.linearGradient(listOf(white.copy(.87f), white.copy(.07f),
        black.copy(.27f), Color(0xFFF9E6D0)), at, at + Offset(lens.width, lens.height)),
        at, lens, round, style = Stroke(h * .018f))
    val ink = if (dark) Color(0xFFFDFBF9) else Color(0xFF302A27)
    val outline = Stroke(h * .011f, cap = StrokeCap.Round)
    fun sun(c: Offset, radius: Float, color: Color, filled: Boolean) {
        drawCircle(color, radius * .5f, c, style = if (filled) Fill else outline)
        for (i in 0..7) {
            val a = i * PI / 4.0
            val v = Offset(cos(a).toFloat(), sin(a).toFloat()) * radius
            drawLine(color, c + v * .79f, c + v, h * if (filled) .019f else .011f, StrokeCap.Round)
        }
    }
    fun moon(c: Offset, radius: Float, color: Color, filled: Boolean) {
        val disc = Path().apply { addOval(Rect(c, radius)) }
        val shade = Path().apply { addOval(Rect(c + Offset(.47f, -.4f) * radius, radius * .88f)) }
        drawPath(Path.combine(PathOperation.Difference, disc, shade), color, style = if (filled) Fill else outline)
    }
    sun(Offset(pad + lens.width / 2, h / 2), h * .105f, ink.copy(.78f * t * t), false)
    moon(Offset(w - pad - lens.width / 2, h / 2), h * .103f, ink.copy(.78f * (1f - t) * (1f - t)), false)
    val phase = ((t - .33f) / .34f).coerceIn(0f, 1f)
    if (phase < 1f) sun(mid, h * (.158f - .04f * phase), ink.copy(1f - phase), true)
    if (phase > 0f) moon(mid, h * (.105f + .037f * phase), ink.copy(phase), true)
}
