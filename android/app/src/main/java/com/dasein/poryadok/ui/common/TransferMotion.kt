package com.dasein.poryadok.ui.common

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
private fun cycle(duration: Int): Float {
    val clock = rememberInfiniteTransition(label = "activity")
    val phase by clock.animateFloat(0f, 1f, infiniteRepeatable(tween(duration, easing = LinearEasing)), label = "phase")
    return phase
}

@Composable
internal fun WritingBars() {
    val ink = LocalContentColor.current
    val phase = if (LocalMotion.current) cycle(1210) else .8f
    Canvas(Modifier.size(24.dp)) {
        for (i in 0..3) {
            val y = size.height * (.17f + i * .22f)
            val a = Offset(size.width * .08f, y)
            val width = size.width * .84f
            val progress = (phase * 6f - i).coerceIn(0f, 1f)
            drawLine(ink.copy(alpha = .22f), a, a.copy(x = a.x + width), size.height * .09f, StrokeCap.Round)
            if (progress > 0) drawLine(if (i == 3) Color(0xFFFF734B) else ink, a,
                a.copy(x = a.x + width * progress), size.height * .09f, StrokeCap.Round,
                alpha = ((1f - phase) * 9f).coerceIn(0f,1f))
        }
    }
}

@Composable
internal fun VideoTransfer(label: String, percent: Int?, modifier: Modifier = Modifier) {
    val motion = LocalMotion.current
    var started by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { started = true }
    val progress by animateFloatAsState(if (started || !motion) (percent ?: 0) / 100f else 0f,
        if (motion) tween(150, easing = LinearEasing) else snap(), label = "copied")
    val done = percent == 100 && progress >= .999f
    val phase = if (percent == null && motion) cycle(1350) else .5f
    Box(modifier.heightIn(min = 46.dp).clip(CircleShape).background(Color(0xFF201F22))
        .semantics(mergeDescendants = true) {
            progressBarRangeInfo = if (percent == null) ProgressBarRangeInfo.Indeterminate
                else ProgressBarRangeInfo(percent / 100f, 0f..1f)
        }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val start = if (percent == null) (phase * 1.4f - .4f) * size.width else 0f
            drawRect(Color(0xFFC44119), Offset(start, 0f), size.copy(width = size.width *
                if (percent == null) .4f else progress))
        }
        Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Canvas(Modifier.size(20.dp)) {
                val u = size.width / 20
                fun line(x: Float, y: Float, xx: Float, yy: Float) = drawLine(Color.White,
                    Offset(x*u,y*u),Offset(xx*u,yy*u),1.8f*u,StrokeCap.Round)
                if (done) {
                    line(3f,10f,8f,15f)
                    line(8f,15f,17f,5f)
                } else {
                    val y = 10f + 2f * if (percent == null) phase else progress
                    line(10f,2f,10f,y)
                    line(6f,y-4,10f,y)
                    line(14f,y-4,10f,y)
                    line(2f,13f,2f,17f)
                    line(2f,17f,18f,17f)
                    line(18f,17f,18f,13f)
                }
            }
            Spacer(Modifier.width(8.dp))
            Text(when {
                done -> "Готово"
                percent != null -> "${(progress * 100).toInt()}%"
                else -> label
            }, color = Color.White, fontSize = 14.sp)
        }
    }
}
