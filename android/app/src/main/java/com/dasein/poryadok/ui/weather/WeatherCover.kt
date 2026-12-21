package com.dasein.poryadok.ui.weather

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dasein.poryadok.logic.Sky
import com.dasein.poryadok.logic.WeatherData
import com.dasein.poryadok.logic.WeatherLogic
import com.dasein.poryadok.ui.common.LocalMotion
import com.dasein.poryadok.ui.common.Text
import com.dasein.poryadok.ui.theme.LocalBg
import com.dasein.poryadok.ui.theme.LocalExtra
import com.dasein.poryadok.ui.theme.LocalLook
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

private val ridges = listOf(
    listOf(.54f, .43f, .54f, .49f, .59f, .45f, .56f, .51f, .58f, .48f, .55f, .41f, .53f),
    listOf(.59f, .54f, .63f, .56f, .61f, .67f, .58f, .60f, .52f, .59f, .55f),
    listOf(.60f, .68f, .65f, .72f, .66f, .68f, .61f, .64f, .58f),
)

/** Небо определяется текущим кодом ВМО и временем суток в точке прогноза. */
@Composable
internal fun WeatherCover(data: WeatherData, scroll: ScrollState, visible: Boolean) {
    val now = data.now
    val sky = WeatherLogic.sky(now.code)
    val night = !now.isDay
    val dark = night || LocalExtra.current.dark || sky == Sky.STORM
    val accent = MaterialTheme.colorScheme.primary
    val ink = if (dark) Color(0xFFFAFAFD) else Color(0xFF152335)
    val hue = when (sky) {
        Sky.CLEAR -> Color(0xFF499BE1)
        Sky.PARTLY -> Color(0xFF72A6D4)
        Sky.CLOUDY -> Color(0xFF8995A9)
        Sky.FOG -> Color(0xFF9CA9AD)
        Sky.DRIZZLE -> Color(0xFF8A879E)
        Sky.RAIN -> Color(0xFF536F8A)
        Sky.SNOW -> Color(0xFF92B6DA)
        Sky.STORM -> Color(0xFF65598A)
    }
    val zenith = if (night) lerp(Color(0xFF091128), hue, .15f)
        else if (dark) lerp(Color(0xFF151B2C), hue, .43f) else lerp(hue, Color.White, .47f)
    val horizon = lerp(zenith, if (dark) accent else Color(0xFFFFF2DB), if (dark) .22f else .72f)
    val foot = lerp(if (dark) Color(0xFF11141D) else Color(0xFFF9FAFD), accent, .07f)
    val backdrop = Brush.verticalGradient(0f to zenith, .62f to horizon, 1f to foot)
    val weatherMotion = LocalMotion.current && visible
    BoxWithConstraints(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(LocalLook.current.cardRound.dp)).background(backdrop),
        contentAlignment = Alignment.Center,
    ) {
        val temp = "${now.temp.roundToInt()}°"
        val font = (maxWidth.value * if (temp.length > 3) .38f else .47f)
            .coerceAtMost(164f) / LocalDensity.current.fontScale
        Box(Modifier.matchParentSize().drawWithCache {
            val paths = ridges.map { points ->
                Path().apply {
                    moveTo(0f, size.height)
                    points.forEachIndexed { i, y -> lineTo(size.width * i / points.lastIndex, size.height * y) }
                    lineTo(size.width, size.height)
                    close()
                }
            }
            val base = if (dark) Color(0xFF0C1120) else lerp(hue, Color.Black, .35f)
            val slopes = paths.indices.map { layer ->
                Brush.verticalGradient(
                    listOf(base.copy(alpha = (.22f + .18f * layer) * if (sky == Sky.FOG) .42f else 1f), foot),
                    startY = size.height * (.40f + .09f * layer), endY = size.height * .87f,
                )
            }
            val orb = Offset(size.width * .83f, size.height * .22f)
            val light = if (night) Color(0xFFE4ECFF) else Color(0xFFFFE7A8)
            val halo = Brush.radialGradient(listOf(light.copy(alpha = .46f), Color.Transparent), orb, size.width * .29f)
            val stars = Random(87)
            val dots = List(48) { Offset(stars.nextFloat() * size.width, stars.nextFloat() * size.height * .46f) }
            onDrawBehind {
                if (sky == Sky.CLEAR || sky == Sky.PARTLY) {
                    if (night) dots.forEach { drawCircle(Color.White.copy(alpha = .55f), .7.dp.toPx(), it) }
                    drawRect(halo)
                    drawCircle(light, size.minDimension * .055f, orb)
                    if (night) drawCircle(zenith, size.minDimension * .05f, orb + Offset(7.dp.toPx(), -4.dp.toPx()))
                }
                paths.forEachIndexed { i, path -> drawPath(path, slopes[i]) }
            }
        })
        if (sky != Sky.CLEAR) Atmosphere(sky, now.windMs, weatherMotion, Modifier.matchParentSize())
        CompositionLocalProvider(LocalBg provides foot) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(data.place.ifBlank { "Моё местоположение" }, fontWeight = FontWeight.Medium,
                    color = ink, textAlign = TextAlign.Center, fontSize = 17.sp, maxLines = 2)
                Text(temp, color = ink, fontWeight = FontWeight.Thin, fontFamily = FontFamily.SansSerif,
                    fontSize = font.sp, lineHeight = (font * 1.16f).sp, letterSpacing = (-font * .045f).sp,
                    maxLines = 1, modifier = Modifier.graphicsLayer {
                        val k = 1f - .32f * (scroll.value / size.height.coerceAtLeast(1f)).coerceIn(0f, 1f)
                        scaleX = k
                        scaleY = k
                    })
                Row(verticalAlignment = Alignment.CenterVertically) {
                    WeatherIcon(now.code, now.isDay, 32.dp, dark)
                    Text(WeatherLogic.describe(now.code), Modifier.padding(start = 6.dp), color = ink,
                        fontSize = 18.sp, fontWeight = FontWeight.Medium)
                }
                val range = data.days.firstOrNull()?.let { "↑ ${WeatherLogic.temp(it.tMax)}   ↓ ${WeatherLogic.temp(it.tMin)}   ·   " }.orEmpty()
                Text(range + "Ощущается как ${WeatherLogic.temp(now.feels)}", color = ink.copy(alpha = .89f),
                    fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 5.dp))
            }
        }
    }
}

private data class Particle(val x: Float, val y: Float, val depth: Float)

@Composable
private fun Atmosphere(sky: Sky, wind: Double, animate: Boolean, modifier: Modifier) {
    val snow = sky == Sky.SNOW
    val rain = sky == Sky.RAIN || sky == Sky.DRIZZLE || sky == Sky.STORM
    val particles = remember {
        val random = Random(193)
        List(84) { Particle(random.nextFloat(), random.nextFloat(), random.nextFloat()) }
    }
    val clock = if (animate) rememberInfiniteTransition(label = "weather").animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(24000, easing = LinearEasing)), label = "sky",
    ) else null
    Canvas(modifier) {
        val time = clock?.value ?: 0f
        val breeze = wind.toFloat().coerceIn(0f, 18f) / 18f
        val clouds = when (sky) {
            Sky.PARTLY -> 3
            Sky.FOG -> 10
            else -> 7
        }
        repeat(clouds) { i ->
            val p = particles[i]
            val x = ((p.x + time) % 1f * 1.8f - .4f) * size.width
            val y = size.height * (if (sky == Sky.FOG) .2f + .55f * p.y else .03f + .27f * p.y)
            val color = if (sky == Sky.STORM) Color(0xFF11162C) else Color.White
            val radius = size.width * (.20f + .18f * p.depth)
            val center = Offset(x, y)
            val mist = Brush.radialGradient(listOf(color.copy(alpha = .21f), Color.Transparent), center, radius)
            scale(1f, if (sky == Sky.FOG) .18f else .38f, center) {
                drawCircle(mist, radius, center)
            }
        }
        if (!snow && !rain) return@Canvas
        val count = when (sky) {
            Sky.DRIZZLE -> 28
            Sky.STORM -> 84
            else -> 62
        }
        repeat(count) { i ->
            val p = particles[i]
            val speed = if (snow) 3 + i % 4 else 13 + i % 12
            val phase = (p.y + time * speed) % 1f
            val drift = if (snow) .034f * sin((phase + p.x) * 2f * PI.toFloat()) else 0f
            val x = ((p.x + 1f + drift + phase * breeze * .29f) % 1f) * size.width
            val y = (phase * 1.12f - .06f) * size.height
            val color = Color.White.copy(alpha = .20f + p.depth * .54f)
            if (snow) {
                drawCircle(color, (.65f + p.depth * 1.65f).dp.toPx(), Offset(x, y))
            } else {
                val length = (3f + p.depth * if (sky == Sky.DRIZZLE) 5f else 14f).dp.toPx()
                val end = Offset(x, y)
                drawLine(color.copy(alpha = color.alpha * .58f), end - Offset(length * breeze * .29f, length),
                    end, (.5f + p.depth * .65f).dp.toPx(), cap = StrokeCap.Round)
                if (p.depth > .65f) drawCircle(color, 1.dp.toPx(), end)
            }
        }
    }
}
