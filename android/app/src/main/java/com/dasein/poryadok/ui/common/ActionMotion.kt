package com.dasein.poryadok.ui.common

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.*

internal enum class ActionMotion { Write, Delete }

internal fun LabelHolder.actionMotion(): ActionMotion? = when (label?.substringBefore(' ')) {
    "Удалить" -> ActionMotion.Delete
    "Изменить", "Редактировать" -> ActionMotion.Write
    else -> null
}

@Composable
internal fun labelClick(holder: LabelHolder, click: () -> Unit): () -> Unit {
    if (!LocalMotion.current) return click
    val scope = rememberCoroutineScope()
    return {
        val kind = holder.actionMotion()
        if (kind == null) click()
        else if (holder.progress == null) {
            val value = Animatable(0f)
            holder.progress = value
            scope.launch {
                try {
                    value.animateTo(1f, tween(if (kind == ActionMotion.Delete) 480 else 400, easing = LinearEasing))
                    click()
                } finally { holder.progress = null }
            }
        }
    }
}

@Composable
internal fun animatedClick(kind: ActionMotion?, progress: Animatable<Float, AnimationVector1D>?, click: () -> Unit): () -> Unit {
    if (kind == null || progress == null || !LocalMotion.current) return click
    val scope = rememberCoroutineScope()
    var running by remember { mutableStateOf(false) }
    return {
        if (!running) {
            running = true
            scope.launch {
                try {
                    progress.animateTo(1f, tween(if (kind == ActionMotion.Delete) 480 else 400, easing = LinearEasing))
                    progress.snapTo(0f)
                    click()
                } finally { running = false }
            }
        }
    }
}

@Composable
internal fun MovingAction(kind: ActionMotion, description: String, click: () -> Unit) {
    val progress = remember { Animatable(0f) }
    IconButton(onClick = animatedClick(kind, progress, click)) {
        ActionDrawing(kind, progress, Modifier.size(24.dp).semantics { contentDescription = description })
    }
}

@Composable
internal fun ActionDrawing(kind: ActionMotion, progress: Animatable<Float, AnimationVector1D>, modifier: Modifier) {
    val ink = LocalContentColor.current
    val pencil = EclipseSymbols.path("ui:pencil")
    Canvas(modifier) {
        val t = progress.value
        val unit = size.minDimension / 24f
        val width = EclipseSymbols.stroke.dp.toPx() / unit
        val style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val orange = Color(0xFFFF7043)
        scale(unit, unit, Offset.Zero) {
            if (kind == ActionMotion.Write) {
                val p = sin(PI.toFloat() * t).coerceAtLeast(0f)
                val x = 11f * p
                fun y(v: Float) = 21f + 1.65f * sin(v * 1.55f)
                if (p > 0f) drawPath(Path().apply {
                    moveTo(3f,21f)
                    for (i in 1..48) lineTo(3f + x*i/48, y(x*i/48))
                }, orange, style = style)
                translate(x, y(x)-21f) {
                    scale(1f-.30f*p, 1f-.30f*p, Offset(3f,21f)) {
                    rotate(-7f*p, Offset(3f,21f)) { pencil?.let { drawPath(it, ink, style = style) } }
                    }
                }
            } else {
                val open = min(t / .25f, (1f-t) / .28f).coerceIn(0f,1f)
                rotate(-48f*open, Offset(4f,6f)) {
                    drawLine(ink, Offset(3f,6f),Offset(21f,6f),width, StrokeCap.Round)
                    drawPath(Path().apply { moveTo(9f,6f); lineTo(9f,3f); lineTo(15f,3f); lineTo(15f,6f) }, ink, style=style)
                }
                for (i in 0..3) {
                    val p = (t-.15f-i*.065f)/.45f
                    if (p in 0f..1f) drawCircle(orange,1.6f*(1-p),Offset(12f+10*(1-p),4f+10*p*p))
                }
                drawPath(Path().apply {
                    moveTo(5f,6f); lineTo(6.6f,21f); lineTo(17.4f,21f); lineTo(19f,6f)
                    moveTo(10f,10f); lineTo(10.5f,17f); moveTo(14f,10f); lineTo(13.5f,17f)
                },ink,style=style)
            }
        }
    }
}

@Composable
internal fun MotionLabel(holder: LabelHolder, content: @Composable () -> Unit) {
    val kind = holder.actionMotion()
    val progress = holder.progress
    if (kind == null || progress == null || progress.value == 0f) {
        content()
        return
    }
    Box(contentAlignment = Alignment.Center) {
        Box(Modifier.graphicsLayer {
            val p = ((progress.value-.08f)/.58f).coerceIn(0f,1f)
            if (kind == ActionMotion.Delete) {
                scaleX = 1f-p
                scaleY = scaleX
                translationX = -p * 18.dp.toPx()
                translationY = -sin(p*PI.toFloat()) * 8.dp.toPx()
                rotationZ = p*30
                alpha = 1f-p
            } else alpha = 0f
        }) { content() }
        ActionDrawing(kind, progress, Modifier.offset(x = if (kind == ActionMotion.Delete) (-18).dp else (-8).dp).size(20.dp))
    }
}
