package com.dasein.poryadok.ui.weather

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.dasein.poryadok.logic.LakeLight
import com.dasein.poryadok.logic.LakeScene
import com.dasein.poryadok.logic.Sky
import com.dasein.poryadok.logic.WeatherNow
import kotlin.math.*
import kotlin.random.Random

internal class LakeEffects(seed: Int) {
    private val random = Random(seed)
    private val x = FloatArray(200) { random.nextFloat() }
    private val y = FloatArray(200) { random.nextFloat() }
    private val depth = FloatArray(200) { random.nextFloat() }
    private val rainbow = listOf(Color(0xFFFF8077), Color(0xFFFFB45C), Color(0xFFFFED8C),
        Color(0xFF95E5A4), Color(0xFF8DD9FF), Color(0xFFAA95ED))
    private val wing = Path()
    private fun wrap(value: Float) = value - floor(value)

    fun DrawScope.paintLake(
        now: WeatherNow, sky: Sky, scene: LakeScene, clouds: ImageBitmap?,
        time: Float, tap: Offset, age: Float, motion: Boolean,
    ) {
        val light = scene.light
        val night = light == LakeLight.NIGHT
        val dusk = light == LakeLight.DUSK
        val open = (sky == Sky.CLEAR || sky == Sky.PARTLY) && now.cloud < 85
        val storm = sky == Sky.STORM
        val wet = storm || sky == Sky.DRIZZLE || sky == Sky.RAIN
        val wind = (now.windMs.toFloat() / 16f).coerceIn(0f, 1f)
        val drift = -sin(now.windDir * PI / 180).toFloat() * wind
        if (!open) drawRect(Color(0xFF132946).copy(alpha = when {
            storm -> .55f
            wet -> .36f
            else -> .18f
        }))
        if (open && (night || dusk)) {
            val brightness = (scene.dawn?.let { 1f - it } ?: if (night) 1f else .5f) * (1f - now.cloud.coerceIn(0, 100) * .007f)
            repeat(if (night) 95 else 28) { i ->
                val center = Offset(size.width * x[i], size.height * (.01f + y[i] * .24f))
                val pulse = .63f + .32f * sin(time * (1f + depth[i]) + x[i] * 100f)
                val radius = (.28f + depth[i] * .65f).dp.toPx()
                val color = Color.White.copy(alpha = brightness * pulse)
                if (i % 7 == 0) drawCircle(color.copy(alpha = color.alpha * .16f), radius * 2.7f, center)
                drawCircle(color, radius, center)
            }
            if (tap.y < .56f && age in 0f..1.1f) {
                val end = Offset(size.width * (tap.x + .21f - .42f * age), size.height * (.03f + age * .19f))
                val start = end + Offset(size.width * .15f, -size.height * .068f)
                drawLine(Brush.linearGradient(listOf(Color.Transparent, Color.White), start, end), start, end,
                    1.dp.toPx(), alpha = sin(age * PI.toFloat() / 1.1f).coerceIn(0f, 1f))
            }
        }
        if (open && scene.mist < .8f) {
            val clarity = (1f - (scene.dawn ?: 0f)) * (1f - scene.mist) * (1f - now.cloud.coerceIn(0, 100) * .006f)
            if (night || scene.dawn != null) {
                val progress = scene.moonProgress
                val center = Offset(size.width * (.12f + .76f * progress),
                    size.height * (.22f - .062f * sin(progress * PI).toFloat()))
                val r = size.height * .042f
                val ice = Color(0xFFE2F3FF)
                halo(center, r, ice, .32f * clarity)
                drawCircle(ice, r, center, alpha = clarity)
                repeat(6) { i ->
                    drawCircle(Color(0xFFADCDE9), r * (.05f + depth[i] * .13f),
                        center + Offset((x[i] - .5f) * r, (y[i] - .5f) * r * 1.25f), alpha = .5f * clarity)
                }
                shimmer(center.x, time, ice, clarity)
            } else scene.sunProgress?.let { progress ->
                val height = sin(progress * PI).toFloat()
                val center = Offset(size.width * (.12f + progress * .76f), size.height * (.234f - .063f * height))
                val r = size.height * (.046f - height * .008f)
                val gold = lerp(Color(0xFFFFAD54), Color(0xFFFFEFAB), height)
                halo(center, r, gold, .7f * clarity)
                drawCircle(gold, r * 1.08f, center, alpha = .7f * clarity)
                drawCircle(lerp(Color(0xFFFFE6A3), Color.White, height), r, center, alpha = clarity)
                shimmer(center.x, time, gold, clarity)
            }
        }
        if (open && now.recentRain && light != LakeLight.DUSK && scene.sunProgress != null && scene.mist < .45f) {
            val cx = size.width * if (scene.sunProgress < .5f) .73f else .27f
            val band = size.height * .009f
            rainbow.forEachIndexed { index, color ->
                val r = size.height * .21f - band * index
                drawArc(color, 198f, 144f, false, Offset(cx - r, size.height * .34f - r),
                    Size(r * 2, r * 2), alpha = .32f, style = Stroke(band * 1.15f, cap = StrokeCap.Round))
            }
        }
        if (clouds != null) {
            val shade = when {
                night -> Color(0xFF405481)
                storm -> Color(0xFF596179)
                wet -> Color(0xFF8192A6)
                dusk -> Color(0xFFDEABB2)
                light == LakeLight.MORNING -> Color(0xFFFFE6CC)
                open -> Color.White
                else -> Color(0xFFBAC9D8)
            }
            val speed = (if (drift < 0) -1 else 1) * (.003f + .009f * wind)
            val filter = ColorFilter.tint(shade, BlendMode.Modulate)
            val count = if (open) (2 + now.cloud / 22).coerceIn(2, 6) else 10
            // Each atlas contains two columns and three rows of separate silhouettes.
            val cell = IntSize(clouds.width / 2, clouds.height / 3)
            repeat(count) { i ->
                val width = size.width * if (open) .22f + depth[i] * .17f else .53f + depth[i] * .27f
                val height = width * if (open) .50f else .32f
                val lane = wrap(i * .382f + x[12] + time * speed * (.7f + depth[i]))
                val left = lane * (size.width + width) - width
                val top = if (open) (-.03f + y[i] * .09f) * size.height else (.11f * y[i] - .095f) * size.height
                drawImage(clouds, srcOffset = IntOffset(i % 2 * cell.width, i / 2 % 3 * cell.height), srcSize = cell,
                    dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
                    dstSize = IntSize(width.roundToInt(), height.roundToInt()), colorFilter = filter,
                    alpha = if (open) .76f else .93f)
            }
        }
        if (scene.mist > 0f) {
            drawRect(Color(0xFFC0D2DF).copy(alpha = scene.mist * if (night) .12f else .2f))
            repeat(8) { i ->
                val center = Offset((wrap(i * .38f + x[13] + time * (.012f + drift * .03f)) * 2f - .5f) * size.width,
                    (.33f + y[i] * .32f) * size.height)
                scale(1f, .22f, center) {
                    drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = scene.mist * if (night) .15f else .35f),
                        Color.Transparent), center, size.width * .48f), size.width * .48f, center)
                }
            }
        }
        if (storm && motion) {
            val phase = (time + 9f) % 13f
            if (phase < .72f) {
                val glow = sin(PI.toFloat() * phase / .72f)
                val origin = Offset(size.width * (.22f + .57f * (floor((time + 9f) / 13f) % 2f)), size.height * .13f)
                drawCircle(Brush.radialGradient(listOf(Color(0xFFDEDFFF), Color.Transparent), origin, size.width * .32f),
                    size.width * .32f, origin, alpha = .44f * glow)
                val bend = origin + Offset(-.04f * size.width, size.height * .067f)
                val fork = bend + Offset(.026f * size.width, 0f)
                drawLine(Color.White, origin, bend, 1.dp.toPx(), alpha = glow)
                drawLine(Color.White, bend, fork, 1.dp.toPx(), alpha = glow)
                drawLine(Color.White, fork, fork + Offset(-size.width * .05f, size.height * .09f), 1.dp.toPx(), alpha = glow)
            }
        }
        if (open && !night && motion && scene.mist < .8f && wind < .8f) {
            val pass = if (tap.y < .56f && age < 9f && !dusk) age else (time + 1.8f + 4f * x[8]) % 37f
            if (pass < 9f) flock(pass, time, if (abs(drift) < .05f) x[9] < .5f else drift < 0f)
        }
        if (motion && (wet || sky == Sky.SNOW)) precipitation(now, sky, time, drift)
        if (motion && tap.y >= .56f && age < 2f) {
            val center = Offset(size.width * tap.x.coerceIn(.18f, .87f), size.height * tap.y.coerceIn(.67f, .91f))
            repeat(3) { ring ->
                val progress = (age - ring * .19f) / 1.5f
                if (progress in 0f..1f) ripple(center, progress, size.width * .14f)
            }
        }
    }

    private fun DrawScope.halo(center: Offset, radius: Float, color: Color, strength: Float) {
        val brush = Brush.radialGradient(listOf(color, color.copy(alpha = .24f), color.copy(alpha = 0f)),
            center, radius * 4f)
        drawCircle(brush, radius * 4f, center, alpha = strength)
    }

    private fun DrawScope.shimmer(cx: Float, time: Float, color: Color, strength: Float) {
        repeat(21) { i ->
            val t = i / 21f
            val v = size.height * (.665f + t * .16f)
            val u = cx + size.width * (.038f + t * .09f) * (x[i] - .5f)
            val length = size.width * (.004f + .022f * y[i]) * (.72f + .28f * sin(time * 2.3f + i))
            drawLine(color, Offset(u - length, v), Offset(u + length, v),
                (.55f + depth[i]).dp.toPx(), StrokeCap.Round, alpha = strength * .57f * (1f - t))
        }
    }

    private fun DrawScope.flock(pass: Float, time: Float, reverse: Boolean) {
        val lead = -.04f + pass * .145f
        repeat(5 + 2 * (x[10] * 4).toInt()) { i ->
            val rank = (i + 1) / 2
            val side = if (i % 2 == 0) 1 else -1
            val u = lead - rank * .044f + .006f * sin(time + i)
            val v = .139f + y[11] * .035f + .024f * sin(pass * .64f) + side * rank * .016f + .004f * sin(time * 2 + i)
            val cx = size.width * if (reverse) 1f - u else u
            val cy = size.height * v
            val span = size.width * (.011f + depth[i] * .005f)
            val lift = span * (.24f + .47f * sin(time * (12f + depth[i] * 3f) + i * 1.7f))
            wing.reset()
            wing.moveTo(cx - span, cy - lift)
            wing.quadraticBezierTo(cx - span * .44f, cy - span * .45f, cx, cy)
            wing.quadraticBezierTo(cx + span * .44f, cy - span * .45f, cx + span, cy - lift)
            drawPath(wing, Color(0xDF122336), style = Stroke(width = 1.1.dp.toPx(), cap = StrokeCap.Round))
        }
    }

    private fun DrawScope.ripple(center: Offset, progress: Float, radius: Float) {
        val r = radius * sqrt(progress)
        drawOval(Color.White.copy(alpha = .56f * (1f - progress)), center - Offset(r, r * .19f),
            Size(2 * r, .38f * r), style = Stroke(.75.dp.toPx()))
    }

    private fun DrawScope.precipitation(now: WeatherNow, sky: Sky, time: Float, drift: Float) {
        val snow = sky == Sky.SNOW
        val drizzle = sky == Sky.DRIZZLE
        val count = when (now.code) {
            51, 56, 61, 71, 80 -> 46
            65, 67, 75, 82, 86, 95, 96, 99 -> 165
            else -> 90
        }
        repeat(count) { i ->
            val d = depth[i]
            val speed = if (snow) .12f + d * .24f else .85f + d * 1.1f
            val phase = wrap(y[i] + time * speed)
            val sway = if (snow) .019f * sin(phase * 9f + i) else 0f
            val slope = drift * if (snow) .68f else .33f
            val hitsLake = !snow && i % 8 == 0
            val distance = y[i]
            val waterY = .65f + distance * .25f
            val fall = if (hitsLake) waterY + .07f else 1.14f
            val impactX = .17f + x[i] * .73f
            val u = if (hitsLake) impactX + (phase - 1f) * slope else wrap(x[i] + phase * slope + sway)
            val point = Offset(size.width * u, size.height * (fall * phase - .07f))
            val color = Color.White.copy(alpha = .25f + d * .65f)
            if (snow || ((now.code == 96 || now.code == 99) && i % 4 == 1)) {
                drawCircle(color, (.5f + d * 1.55f).dp.toPx(), point)
            } else {
                val length = (2f + d * if (drizzle) 4f else 13f).dp.toPx()
                drawLine(color, point, point - Offset(slope * length * size.width / (fall * size.height), length),
                    (.45f + d * .53f).dp.toPx(), StrokeCap.Round, alpha = .67f)
                if (hitsLake) {
                    val center = Offset(size.width * impactX, size.height * waterY)
                    ripple(center, phase, size.width * (.011f + distance * distance * .057f))
                }
            }
        }
    }
}
