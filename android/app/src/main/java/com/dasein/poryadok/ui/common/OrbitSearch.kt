package com.dasein.poryadok.ui.common

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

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

@Composable
internal fun OrbitSearch(
    value: String, onChange: (String) -> Unit, label: String, count: Int? = null,
    models: Boolean = false, autoOpen: Boolean = false,
) {
    var open by rememberSaveable { mutableStateOf(value.isNotEmpty()) }
    var start by rememberSaveable { mutableStateOf(autoOpen) }
    val motion = LocalMotion.current
    val scheme = MaterialTheme.colorScheme
    val focus = remember { FocusRequester() }
    val manager = LocalFocusManager.current
    val reveal by animateFloatAsState(if (open) 1f else 0f,
        if (motion) Motion.ease(if (open) 320 else 220) else snap(), label = "search")
    fun close() { manager.clearFocus(); open = false; onChange("") }
    BackHandler(open && !autoOpen) { close() }
    LaunchedEffect(value, start) {
        if (start || value.isNotEmpty()) open = true
        start = false
    }
    LaunchedEffect(open) {
        if (open) {
            withFrameNanos { }
            focus.requestFocus()
        }
    }
    Row(Modifier.fillMaxWidth().heightIn(min = 54.dp), verticalAlignment = Alignment.CenterVertically) {
        if (count != null) Box(Modifier.padding(horizontal = 8.dp)) { ResultCount(count) }
        Row(Modifier.weight(1f).heightIn(min = 48.dp).drawBehind {
            val r = size.height / 2
            val width = size.height + (size.width - size.height) * reveal
            drawRoundRect(scheme.onSurface, topLeft = androidx.compose.ui.geometry.Offset(size.width - width, 0f), size = Size(width, size.height), cornerRadius = CornerRadius(r))
        }, verticalAlignment = Alignment.CenterVertically) {
            if (open || reveal > 0f) {
                Box(Modifier.weight(1f).padding(start = 4.dp, top = 4.dp, bottom = 4.dp)
                    .drawWithContent {
                        if (reveal >= 1f) drawContent()
                        else {
                            val width = ((size.width + 4.dp.toPx()) * reveal - 4.dp.toPx()).coerceAtLeast(0f)
                            val radius = minOf(width, size.height) / 2
                            if (width > 0f) clipPath(Path().apply {
                                addRoundRect(RoundRect(size.width - width, 0f, size.width, size.height, CornerRadius(radius)))
                            }) { this@drawWithContent.drawContent() }
                        }
                    }) {
                    Row(Modifier.fillMaxWidth().clip(CircleShape).background(scheme.surface).heightIn(min = 40.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        BasicTextField(value, onChange, Modifier.weight(1f).clipToBounds().graphicsLayer {
                                // Reveal the beginning of the query first as the pill grows to the left.
                                translationX = (size.width + 44.dp.toPx()) * (1f - reveal)
                                alpha = ((reveal - .4f) / .45f).coerceIn(0f, 1f)
                            }.padding(horizontal = 12.dp).focusRequester(focus), singleLine = true, enabled = open,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(color = scheme.onSurface),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            cursorBrush = SolidColor(scheme.primary),
                            decorationBox = { input ->
                                Box(contentAlignment = Alignment.CenterStart) {
                                    if (value.isEmpty()) Text(label, color = scheme.onSurfaceVariant,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    input()
                                }
                            })
                        Box(Modifier.size(40.dp).clip(CircleShape).clickable {
                            if (value.isNotEmpty()) onChange("") else close()
                        }, contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Close, if (value.isNotEmpty()) "Очистить" else "Закрыть поиск",
                                Modifier.size(18.dp), tint = scheme.onSurface)
                        }
                    }
                }
            } else {
                Box(Modifier.weight(1f).heightIn(min = 48.dp).clickable { open = true }.padding(end = 10.dp),
                    contentAlignment = Alignment.CenterStart) {
                    Text(if (models) "3D · $label" else label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Box(Modifier.size(48.dp).clip(CircleShape).clickable { if (open) close() else open = true },
                contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Search, if (open) "Закрыть поиск" else label, tint = scheme.surface)
            }
        }
    }
}
