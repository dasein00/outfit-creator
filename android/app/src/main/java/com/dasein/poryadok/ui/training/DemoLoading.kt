package com.dasein.poryadok.ui.training

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.dasein.poryadok.ui.common.*
import kotlinx.coroutines.delay

@Composable
internal fun DemoLoading(ready: Boolean) {
    val motion = LocalMotion.current
    val progress = remember { Animatable(0f) }
    val complete = remember { Animatable(0f) }
    LaunchedEffect(ready, motion) {
        if (motion && !ready) progress.animateTo(1f, infiniteRepeatable(tween(1000, easing = LinearEasing)))
        if (ready && motion) {
            complete.animateTo(1f, Motion.ease(Motion.Card))
            delay(100)
            complete.animateTo(2f, Motion.ease(Motion.Quick))
        }
    }
    if (ready && (!motion || complete.value == 2f)) return
    val accent = Color(0xffffc478)
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = 2f - complete.value.coerceAtLeast(1f) }
        .background(Color(0xff121316)).edgeLight { .65f + .3f * kotlin.math.sin(progress.value * 6.283f) },
        contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Canvas(Modifier.size(32.dp)) {
                val k = complete.value.coerceAtMost(1f)
                val w = 2.5.dp.toPx()
                drawArc(accent, progress.value * 360f, 245f + 115f * (k * 2f).coerceAtMost(1f), false,
                    style = Stroke(w, cap = StrokeCap.Round))
                val a = Offset(size.width * .27f, size.height * .51f)
                val b = Offset(size.width * .45f, size.height * .67f)
                val c = Offset(size.width * .75f, size.height * .34f)
                if (k > .5f) drawLine(accent, a, a + (b-a) * ((k-.5f)*5).coerceAtMost(1f), w, StrokeCap.Round)
                if (k > .7f) drawLine(accent, b, b + (c-b) * ((k-.7f)/.3f), w, StrokeCap.Round)
            }
            Gap(10.dp)
            Text(if (ready) "3D готово" else "Загрузка 3D…", color = Color.White)
        }
    }
}
