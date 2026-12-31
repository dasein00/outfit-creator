package com.dasein.poryadok.ui.common

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.sin

@Composable
internal fun Modifier.edgeLight(strength: () -> Float): Modifier {
    if (!LocalMotion.current) return this
    val accent = MaterialTheme.colorScheme.primary
    return drawWithContent {
        drawContent()
        for (i in 1..8) {
            drawRect(accent.copy(alpha = strength().coerceIn(0f,1f) * .09f),
                style = Stroke((i*i*.6f).dp.toPx()))
        }
    }
}

@Composable
private fun ResultCount(count: Int) {
    val digits = count.toString()
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    if (!LocalMotion.current) { Text(digits, color = color); return }
    Row(Modifier.clearAndSetSemantics { contentDescription = "Найдено $digits" }) {
        digits.forEachIndexed { index, digit ->
            val column = digits.lastIndex - index
            key(column) {
                AnimatedContent(digit, transitionSpec = {
                    val delay = column.coerceAtMost(3) * 18
                    (slideInVertically(tween(Motion.Quick, delay)) { it } + fadeIn(tween(Motion.Tap, delay)))
                        .togetherWith(slideOutVertically(tween(Motion.Quick, delay)) { -it } + fadeOut(tween(Motion.Tap, delay)))
                        .using(null)
                }, modifier = Modifier.clipToBounds(), label = "count") {
                    val moving = transition.currentState != transition.targetState
                    Text(it.toString(), modifier = if (moving) Modifier.blur(.65.dp) else Modifier, color = color, fontSize = 14.sp)
                }
            }
        }
    }
}

@Composable
internal fun LaunchGlow() {
    val animated = LocalMotion.current
    var started by rememberSaveable { mutableStateOf(false) }
    val glow = remember { Animatable(0f) }
    LaunchedEffect(animated) {
        if (animated && !started) {
            started = true
            glow.animateTo(.82f, Motion.ease(Motion.Tap))
            glow.animateTo(0f, Motion.ease(Motion.Page))
        }
    }
    if (animated && glow.value > 0f) Spacer(Modifier.fillMaxSize().edgeLight { glow.value })
}

// Taper the departing field towards the magnifier without resizing the row or its hit targets.
private fun Modifier.funnel(fraction: Float) = drawWithContent {
    if (fraction <= 0f || fraction >= 1f) drawContent()
    else {
        val width = size.width / 12
        val bend = sin(Math.PI * fraction).toFloat()
        repeat(12) { i ->
            withTransform({
                scale(1f, 1f - .54f * bend * (1f - i / 12f), center)
            }) {
                clipRect(i * width, 0f, (i + 1) * width + .5f, size.height) {
                    this@drawWithContent.drawContent()
                }
            }
        }
    }
}

@Composable
internal fun OrbitSearch(value: String, onChange: (String) -> Unit, label: String, count: Int, models: Boolean = false) {
    var open by rememberSaveable { mutableStateOf(value.isNotEmpty()) }
    val motion = LocalMotion.current
    val focus = remember { FocusRequester() }
    val manager = LocalFocusManager.current
    val reveal by animateFloatAsState(if (open) 1f else 0f,
        if (motion) Motion.ease(if (open) Motion.Control else Motion.Quick) else snap(), label = "search")
    fun close() { manager.clearFocus(); open = false; onChange("") }
    BackHandler(open) { close() }
    var focusOnOpen by remember { mutableStateOf(false) }
    fun expand() { focusOnOpen = true; open = true }
    LaunchedEffect(open) { if (open && focusOnOpen) { focus.requestFocus(); focusOnOpen = false } }
    LaunchedEffect(value) { if (value.isNotEmpty()) open = true }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(48.dp).clip(CircleShape).clickable { if (open) close() else expand() },
            contentAlignment = Alignment.Center) {
            val blur = if (motion) 3f * sin(Math.PI * reveal).toFloat().coerceAtLeast(0f) else 0f
            Box(Modifier.graphicsLayer { rotationZ = 90f * reveal }.blur(blur.dp)) {
                Icon(if (reveal < .5f) Icons.Default.Search else Icons.Default.Close,
                    if (open) "Закрыть поиск" else label)
            }
        }
        Box(Modifier.weight(1f).heightIn(min = 54.dp), contentAlignment = Alignment.CenterStart) {
            if (open || reveal > 0f) {
                OutlinedTextField(value, onChange, Modifier.fillMaxWidth().focusRequester(focus).graphicsLayer {
                    transformOrigin = TransformOrigin(0f,.5f)
                    scaleX = .04f + .96f * reveal
                    scaleY = .2f + .8f * reveal * reveal
                    translationY = -9.dp.toPx() * sin(Math.PI * reveal).toFloat()
                    translationX = -24.dp.toPx() * (1f - reveal)
                    alpha = (reveal * 2f).coerceAtMost(1f)
                }.funnel(if (open) 1f else reveal).graphicsLayer(), enabled = open, singleLine = true, placeholder = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    shape = RoundedCornerShape(18.dp))
            }
            if (!open && reveal < .2f) {
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { expand() }
                    .graphicsLayer { alpha = 1f - reveal }, verticalAlignment = Alignment.CenterVertically) {
                    val shift by animateFloatAsState(if (models) 1f else 0f, if (motion) Motion.ease(Motion.Control) else snap(), label = "prefix")
                    Box(Modifier.fillMaxWidth()) {
                        if (shift > 0f) Text("3D", Modifier.graphicsLayer { alpha = shift }, color = MaterialTheme.colorScheme.primary)
                        Text(label, Modifier.padding(end = 34.dp).graphicsLayer {
                            translationX = 29.dp.toPx() * shift
                        }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        Box(Modifier.padding(horizontal = 8.dp)) { ResultCount(count) }
    }
}
