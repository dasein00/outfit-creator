package com.dasein.poryadok.ui.more

import android.animation.ValueAnimator
import android.app.Activity
import android.content.ContextWrapper
import android.graphics.BitmapFactory
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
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
import kotlin.math.abs
import kotlin.math.roundToInt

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
    val scheme = if (enabled) eclipseScheme(mode) else eclipseScheme(dark)
    val motion = LocalMotion.current && ValueAnimator.areAnimatorsEnabled()
    val reveal = rememberEclipseReveal()
    val shape = RoundedCornerShape(22.dp)
    // Keep both textures ready so the reveal never waits on the next decode.
    val pearl = metalTexture(R.drawable.eclipse_pearl)
    val graphite = metalTexture(R.drawable.eclipse_graphite)
    val current = if (dark) EclipseMode.Night else EclipseMode.Day
    fun choose(next: EclipseMode) {
        if (next != mode) reveal.change(motion, next != EclipseMode.Off && next != current) { onSelect(next) }
    }

    Box(Modifier.padding(top = 6.dp).fillMaxWidth().clip(shape).background(scheme.background)
        .border(1.dp, scheme.outlineVariant, shape)) {
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(173.dp)) {
            if (!mode.colored) (if (dark) graphite else pearl)?.let {
                Image(it, contentDescription = null, modifier = Modifier.matchParentSize(),
                    contentScale = ContentScale.Crop, alignment = Alignment.BottomCenter)
            }
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(
                0f to scheme.background, .18f to scheme.background.copy(alpha = .94f),
                .62f to scheme.background.copy(alpha = 0f),
            )))
        }
        OnBackground(scheme.background) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 17.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Минимализм", color = scheme.onBackground, fontFamily = EclipseInter,
                    fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 27.sp, letterSpacing = (-1).sp)
                Text(mode.title, Modifier.padding(top = 2.dp), color = scheme.onSurfaceVariant, fontFamily = EclipseInter, fontSize = 14.sp)
                Spacer(Modifier.height(6.dp))
                Button(onClick = { choose(if (enabled) EclipseMode.Off else current) },
                    modifier = Modifier.widthIn(min = 116.dp),
                    contentPadding = PaddingValues(horizontal = 17.dp, vertical = 7.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = scheme.primary, contentColor = scheme.onPrimary),
                    shape = CircleShape) {
                    OnBackground(scheme.primary) {
                        Text(btnLabel(if (enabled) "Выключить" else "Включить"),
                            color = if (mode == EclipseMode.Cinema) Color.White else scheme.onPrimary, fontFamily = EclipseInter, fontSize = 14.sp)
                    }
                }
                Spacer(Modifier.height(12.dp))
                DayNightSwitch(dark, motion, reveal, ::choose)
            }
        }
    }
    Column(Modifier.fillMaxWidth().padding(top = 12.dp).selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(9.dp)) {
        EclipseMode.entries.drop(1).chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                pair.forEach { option ->
                    val colors = eclipseScheme(option)
                    val picked = option == mode
                    val frame = RoundedCornerShape(18.dp)
                    val fill = if (option == EclipseMode.Cinema) com.dasein.poryadok.ui.common.cinemaGlass()
                        else Brush.horizontalGradient(listOf(colors.primary, Look.mix(colors.primary, colors.secondary, .36f)))
                    Column(Modifier.weight(1f).clip(frame).background(colors.background)
                        .border(if (picked) 2.dp else 1.dp, if (picked) scheme.primary else colors.outlineVariant, frame)
                        .selectable(picked, role = Role.RadioButton) { choose(option) }.padding(13.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(option.title, Modifier.weight(1f), fontFamily = EclipseInter, fontSize = 15.sp,
                                color = colors.onBackground, fontWeight = FontWeight.SemiBold)
                            if (picked) Text("✓", color = colors.primary, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.height(13.dp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(Modifier.weight(1f).height(24.dp).background(fill, CircleShape)
                                .border(1.dp, colors.outline, CircleShape))
                            Box(Modifier.size(24.dp).background(colors.primaryContainer, CircleShape)
                                .border(1.dp, colors.outlineVariant, CircleShape), contentAlignment = Alignment.Center) {
                                Box(Modifier.size(10.dp).background(colors.secondary, CircleShape))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun rememberEclipseReveal(): EclipseReveal {
    val view = LocalView.current
    val context = LocalContext.current
    val window = remember(context) {
        generateSequence(context) { (it as? ContextWrapper)?.baseContext }.filterIsInstance<Activity>().firstOrNull()?.window
    }
    val reveal = remember(view, window) { EclipseReveal(view, window) }
    DisposableEffect(reveal) { onDispose { reveal.cancel() } }
    return reveal
}

@Composable
internal fun SidebarDayNightSwitch(onChange: (Boolean) -> Unit) {
    val dark = LocalExtra.current.dark
    val motion = LocalMotion.current && ValueAnimator.areAnimatorsEnabled()
    val reveal = rememberEclipseReveal()
    Box(Modifier.width(108.dp).heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
        DayNightSwitch(dark, motion, reveal) { choice ->
            val night = choice == EclipseMode.Night
            if (night != dark) reveal.change(motion, true) { onChange(night) }
        }
    }
}

@Composable
private fun DayNightSwitch(
    dark: Boolean, motion: Boolean, reveal: EclipseReveal,
    choose: (EclipseMode) -> Unit,
) {
    val target = if (dark) 0f else END
    val time = remember { Animatable(target) }
    var drag by remember { mutableStateOf<Float?>(null) }
    var width by remember { mutableFloatStateOf(1f) }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (motion && pressed) .975f else 1f, tween(115), label = "lens press")
    var release by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(target, motion, release) {
        val finish = release ?: target
        val distance = abs(finish - time.value)
        if (!motion || distance < .001f) time.snapTo(finish) else {
            val duration = (distance * (if (release == null) 263 else 165)).roundToInt()
            time.animateTo(finish, tween(duration, easing = LinearEasing))
        }
        release = null
    }
    val gesture = rememberDraggableState { delta ->
        drag = ((drag ?: lensPosition(time.value)) + delta / (width * .239f)).coerceIn(-1f, 1f)
    }
    Canvas(Modifier.widthIn(max = 180.dp).fillMaxWidth().aspectRatio(2.34f)
        .onGloballyPositioned {
            width = it.size.width.toFloat().coerceAtLeast(1f)
            reveal.center = it.positionInWindow() + Offset(width / 2f, it.size.height / 2f)
            reveal.switchSize = Size(width, it.size.height.toFloat())
        }
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .shadow(6.dp, CircleShape, clip = false).clip(CircleShape)
        .semantics {
            contentDescription = "Сменить стиль"
            stateDescription = if (dark) "Ночной стиль" else "Дневной стиль"
        }
        .toggleable(value = dark, role = Role.Switch, interactionSource = interaction, indication = null) {
            choose(if (it) EclipseMode.Night else EclipseMode.Day)
        }
        .draggable(gesture, Orientation.Horizontal, onDragStopped = { velocity ->
            drag?.let { x ->
                val night = x + velocity * .2f / width >= 0f
                time.snapTo(timeForDrag(x))
                drag = null
                release = if (night) 0f else END
                choose(if (night) EclipseMode.Night else EclipseMode.Day)
            }
        })) {
        drawEclipseSwitch(drag?.let(::timeForDrag) ?: time.value)
    }
}
