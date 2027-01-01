package com.dasein.poryadok.ui.recipes

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.unit.dp

// The entire product row owns the click and accessibility action.
@Composable
internal fun CartDot(bought: Boolean, mint: Color, progress: Animatable<Float, AnimationVector1D>?) {
    val ink = MaterialTheme.colorScheme.surface
    Canvas(Modifier.size(30.dp)) {
        val t = progress?.value ?: if (bought) 1f else 0f
        fun phase(start: Float, end: Float) = ((t-start)/(end-start)).coerceIn(0f,1f)
        val tick = phase(.72f,.87f)
        val radius = 12f + 2f * (phase(0f,.18f) - phase(.72f,.9f))
        scale(size.width / 30f, pivot = Offset.Zero) {
            val c = Offset(15f,15f)
            drawCircle(mint,radius,c,style=Stroke(2f))
            fun line(x: Float,y: Float,u: Float,v: Float,color: Color = mint) =
                drawLine(color,Offset(x,y),Offset(u,v),1.85f,StrokeCap.Round)
            if (t < .14f) {
                val r = 5f * (1f-phase(0f,.14f))
                translate(top = r - 5f) {
                    line(15f-r,15f,15f+r,15f)
                    line(15f,15f-r,15f,15f+r)
                }
            }
            if (t in .08f.. .76f) {
                val enter = 1f-phase(.08f,.32f)
                val exit = phase(.52f,.76f)
                val drop = phase(.28f,.45f)
                val bounce = phase(.44f,.49f)-phase(.49f,.56f)
                clipPath(Path().apply { addOval(Rect(c, radius-1f)) }) {
                    translate(25f*(exit*exit-enter*enter),1.25f*bounce) {
                        drawRoundRect(Color(0xFFFF854A),Offset(12.5f,-7f+17f*drop*drop),
                            Size(7f,6f),CornerRadius(1.4f))
                        line(5f,8f,8f,8f)
                        line(8f,8f,11.5f,19f)
                        line(9.5f,12f,23f,12f)
                        line(23f,12f,21f,19f)
                        line(11.5f,19f,21f,19f)
                        for (x in listOf(13f,20f)) drawCircle(mint,1.55f,Offset(x,22.5f))
                    }
                }
            }
            if (tick > 0f) {
                drawCircle(mint,radius*tick,c)
                scale(tick,pivot=c) {
                    line(9.5f,15f,13.5f,19f,ink)
                    line(13.5f,19f,21f,11f,ink)
                }
            }
        }
    }
}
