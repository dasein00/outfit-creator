package com.dasein.poryadok.system

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import com.dasein.poryadok.logic.Sky
import com.dasein.poryadok.logic.WeatherLogic

/** Прогноз на экране и в виджете. Палитра зависит от фона, светило — от часа прогноза. */
internal object EclipseWeather {
    fun render(code: Int, isDay: Boolean, size: Int, dark: Boolean): Bitmap {
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.scale(size / 24f, size / 24f)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val slate = if (dark) 0xFFD4DFEC.toInt() else 0xFF65798D.toInt()
        val water = if (dark) 0xFF8DC9F5.toInt() else 0xFF357CA9.toInt()
        val ice = if (dark) 0xFFC9EDFA.toInt() else 0xFF498B9C.toInt()
        val gold = if (dark) 0xFFFFCC78.toInt() else 0xFFB9741B.toInt()
        fun line(color: Int, width: Float) {
            paint.style = Paint.Style.STROKE
            paint.color = color
            paint.strokeWidth = width
        }
        fun gradient(y: Float, height: Float, top: Int, bottom: Int) {
            paint.style = Paint.Style.FILL
            paint.shader = LinearGradient(0f, y, 0f, y + height, top, bottom, Shader.TileMode.CLAMP)
        }
        fun cloud(x: Float, y: Float, w: Float, shaded: Boolean = false) {
            val scale = w / 20f
            canvas.save()
            canvas.translate(x, y)
            canvas.scale(scale, scale)
            val path = Path().apply {
                moveTo(4f, 12f)
                cubicTo(-1.3f, 12f, -1.5f, 4.7f, 3.6f, 4.2f)
                cubicTo(5.1f, -1.7f, 13f, -1.2f, 14.6f, 3.8f)
                cubicTo(21f, 2.8f, 22f, 12f, 15.6f, 12f)
                close()
            }
            if (shaded) gradient(0f, 12f, 0xFFBCCBDB.toInt(), 0xFF8398B0.toInt())
            else gradient(0f, 12f, 0xFFFFFEFA.toInt(), if (dark) 0xFFACBFD6.toInt() else 0xFFCFDCE8.toInt())
            canvas.drawPath(path, paint)
            paint.shader = null
            line(slate, 1.15f / scale)
            canvas.drawPath(path, paint)
            canvas.restore()
        }
        fun skyLight(x: Float, y: Float, r: Float) {
            canvas.save()
            canvas.translate(x, y)
            if (isDay) {
                line(gold, if (r > 4f) 1.5f else 1.12f)
                repeat(8) {
                    canvas.drawLine(0f, -r * 1.45f, 0f, -r * 1.92f, paint)
                    canvas.rotate(45f)
                }
                gradient(-r, r * 2, 0xFFFFE296.toInt(), 0xFFF4A03A.toInt())
                canvas.drawCircle(0f, 0f, r, paint)
                paint.shader = null
                line(gold, .85f)
                canvas.drawCircle(0f, 0f, r, paint)
            } else {
                val m = r * 1.62f
                val moon = Path().apply {
                    moveTo(.15f * m, -m)
                    cubicTo(-.45f * m, -.1f * m, .32f * m, .55f * m, m, .15f * m)
                    cubicTo(.72f * m, 1.4f * m, -m, 1.18f * m, -m, 0f)
                    cubicTo(-m, -.63f * m, -.48f * m, -1.08f * m, .15f * m, -m)
                    close()
                }
                gradient(-m, 2 * m, 0xFFFFFAE9.toInt(), 0xFFBBBBDD.toInt())
                canvas.drawPath(moon, paint)
                paint.shader = null
                line(if (dark) 0xFFEBE8FC.toInt() else 0xFF736E94.toInt(), 1.05f)
                canvas.drawPath(moon, paint)
                canvas.translate(.65f * m, -.61f * m)
                val rStar = maxOf(1.7f, .34f * m)
                paint.style = Paint.Style.FILL
                paint.color = gold
                canvas.drawPath(Path().apply {
                    moveTo(0f, -rStar)
                    quadTo(.22f * rStar, -.22f * rStar, rStar, 0f)
                    quadTo(.22f * rStar, .22f * rStar, 0f, rStar)
                    quadTo(-.22f * rStar, .22f * rStar, -rStar, 0f)
                    quadTo(-.22f * rStar, -.22f * rStar, 0f, -rStar)
                    close()
                }, paint)
            }
            canvas.restore()
        }
        fun snow(x: Float, y: Float, radius: Float) {
            canvas.save()
            canvas.translate(x, y)
            line(ice, 1.1f)
            repeat(3) {
                canvas.drawLine(0f, -radius, 0f, radius, paint)
                canvas.rotate(60f)
            }
            canvas.restore()
        }
        val heavy = code in intArrayOf(55, 57, 65, 67, 75, 82, 86, 99)
        val light = code in intArrayOf(51, 61, 71, 80)
        val freezing = code in intArrayOf(56, 57, 66, 67)
        when (val sky = WeatherLogic.sky(code)) {
            Sky.CLEAR -> if (code == 1) {
                skyLight(10f, 10f, 4.25f)
                cloud(10f, 12.5f, 12f)
            } else skyLight(12f, 12f, 5.1f)
            Sky.PARTLY -> {
                skyLight(15f, 8.5f, 3.65f)
                cloud(2f, 9.5f, 17.5f)
            }
            Sky.CLOUDY -> {
                cloud(7f, 4f, 15f, shaded = true)
                cloud(2f, 9f, 17f)
            }
            Sky.FOG -> {
                cloud(3.5f, 2.25f, 17f)
                line(slate, 1.4f)
                canvas.drawLine(3f, 15.5f, 16f, 15.5f, paint)
                canvas.drawLine(7f, 19.5f, 21f, 19.5f, paint)
                if (code == 48) snow(20f, 15f, 1.7f)
            }
            Sky.DRIZZLE, Sky.RAIN, Sky.SNOW -> {
                if (code in 80..86) {
                    skyLight(16.7f, 6.3f, 2.55f)
                    cloud(2f, 5f, 15.5f)
                } else cloud(3f, 2.8f, 18f, shaded = heavy)
                val count = if (light) 2 else if (heavy) 4 else 3
                for (i in 0 until count) {
                    val x = 12f + (i - (count - 1) / 2f) * 4.6f
                    val y = 17.7f + (i % 2) * 1.6f
                    when {
                        freezing && i == count - 1 -> snow(x, y, 1.85f)
                        sky == Sky.SNOW && code != 77 -> snow(x, y, 1.8f)
                        sky == Sky.DRIZZLE || code == 77 -> {
                            paint.style = Paint.Style.FILL
                            paint.color = if (code == 77) ice else water
                            canvas.drawCircle(x, y, 1.1f, paint)
                        }
                        else -> {
                            line(water, 1.5f)
                            canvas.drawLine(x + .65f, y - 1.4f, x - .65f, y + 1.7f, paint)
                        }
                    }
                }
            }
            Sky.STORM -> {
                cloud(3f, 2.5f, 18f, shaded = true)
                val bolt = Path().apply {
                    moveTo(12.6f, 10.2f)
                    lineTo(9f, 16.9f)
                    lineTo(12f, 16.9f)
                    lineTo(10f, 22f)
                    lineTo(16f, 14.5f)
                    lineTo(13f, 14.5f)
                    lineTo(15.1f, 10.2f)
                    close()
                }
                paint.style = Paint.Style.FILL
                paint.color = 0xFFFFCD63.toInt()
                canvas.drawPath(bolt, paint)
                line(gold, .9f)
                canvas.drawPath(bolt, paint)
                for (x in floatArrayOf(6f, 18f)) {
                    if (code == 95) {
                        line(water, 1.4f)
                        canvas.drawLine(x + .5f, 16.5f, x - .5f, 19f, paint)
                    } else {
                        paint.style = Paint.Style.FILL
                        paint.color = ice
                        canvas.drawCircle(x, 18f, if (heavy) 1.6f else 1.1f, paint)
                    }
                }
            }
        }
        return bitmap
    }
}
