package com.dasein.poryadok.ui.more

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import kotlin.math.*

// Eclipse UI uses a reversible clock from new moon to sunrise, with a pause at totality.
internal const val END = 4.45f
internal fun eclipseRamp(a: Float, b: Float, time: Float): Float {
    val x = ((time - a) / (b - a)).coerceIn(0f, 1f)
    return x * x * (3 - 2 * x)
}

internal fun lensPosition(t: Float) = if (t <= 2.32f) 1 - eclipseRamp(.1f, 2.08f, t)
    else -eclipseRamp(2.51f, 4.39f, t)

internal fun timeForDrag(x: Float): Float {
    val u = .5f - sin(asin(1 - 2 * abs(x.coerceIn(-1f, 1f))) / 3)
    return when {
        x > 0 -> 2.08f - u * 1.98f
        x < 0 -> 2.51f + u * 1.88f
        else -> 2.32f
    }
}

internal fun DrawScope.drawEclipseSwitch(t: Float) {
    fun ramp(a: Float, b: Float) = eclipseRamp(a, b, t)
    val h = size.height
    val w = size.width
    val x = lensPosition(t)
    val day = ramp(2.87f, 3.9f)
    val dusk = ramp(.22f, 2.37f) * (1 - day)
    val light = ramp(2.78f, 3.72f)
    val swell = ramp(.06f, .52f) * ramp(4.44f, 4.02f)
    val bloom = ramp(2.65f, 3.17f) * ramp(3.76f, 3.17f)
    val white = Color.White
    val black = Color.Black
    val clear = Color.Transparent
    val trackRadius = CornerRadius(h / 2)
    val edge = Brush.linearGradient(listOf(
        lerp(Color(0xFFFFF2DF), Color(0x8655483F), day), white.copy(.26f),
        black.copy(.22f), white.copy(.84f), white.copy(.28f),
    ))
    // Use one continuous material for the entire track, including its pressed state.
    drawRoundRect(Brush.linearGradient(listOf(
        lerp(Color(0xF1141215), Color(0xB3C9C1BA), day),
        lerp(Color(0xEB09080B), Color(0xAEF2EBE3), day),
        lerp(Color(0xCC2D292A), Color(0xAAD8D1C9), day),
        lerp(Color(0xB974695E), Color(0xB2FFF9F2), day)),
        Offset(.4f * w, 0f), Offset(.31f * w, h)), cornerRadius = trackRadius)
    drawRoundRect(Brush.radialGradient(listOf(Color(0xFFB39776).copy(.2f * dusk), clear),
        Offset(w * .5f, h * .12f), h * 1.1f), cornerRadius = trackRadius)
    drawRoundRect(Brush.verticalGradient(0f to black.copy(.20f), .075f to clear, .9f to clear,
        1f to white.copy(.18f)), cornerRadius = trackRadius)
    drawRoundRect(edge, cornerRadius = trackRadius, style = Stroke(h * .027f))

    val sunOption = ramp(1.35f, .37f)
    val moonOption = ramp(3.47f, 4.39f)
    if (sunOption > 0f) {
        val c = Offset(w * .261f, h / 2)
        val r = h * .102f * (.72f + .28f * sunOption)
        val ink = white.copy(.78f * sunOption)
        drawCircle(ink, r * .46f, c, style = Stroke(h * .012f))
        rays(c, r * .78f, r, h * .012f, ink)
    }
    if (moonOption > 0f) {
        val c = Offset(w * .739f, h / 2)
        val r = h * .103f * (.72f + .28f * moonOption)
        drawPath(crescent(c, r, c + Offset(.48f, -.4f) * r, .88f * r),
            Color(0xFF302A27).copy(.76f * moonOption), style = Stroke(h * .012f))
    }

    val mid = Offset(w * (.5f + .239f * x), h / 2)
    val lens = Size(w * .467f * (1 + .029f * swell), h * .868f * (1 + .024f * swell))
    val at = mid - lens.center
    val round = CornerRadius(lens.height / 2)
    for (i in 1..12) {
        val spread = i * h * .009f
        drawRoundRect(black.copy(.032f), at - Offset(spread, spread - .037f * h),
            Size(lens.width + 2 * spread, lens.height + 2 * spread), trackRadius)
    }
    val glass = listOf(
        lerp(Color(0xFF7C7675), Color(0xFF998D85), light),
        lerp(Color(0xEF353235), Color(0xF4CEC6BD), light),
        lerp(Color(0xEF171619), Color(0xEDBFB7AF), light),
        lerp(Color(0xF4443E3A), Color(0xF9DCD1C6), light),
        lerp(Color(0xFFE9DAC5), Color(0xFFFFF6EE), light))
    drawRoundRect(Brush.linearGradient(glass, at, at + Offset(.44f * h, h)), at, lens, round)
    val shine = ramp(1.85f, .27f)
    drawRoundRect(Brush.radialGradient(listOf(white.copy(.31f * shine), white.copy(.045f * shine), clear),
        at + Offset(lens.width, lens.height) * (.93f + (1f - shine) * .32f), h * .47f), at, lens, round)
    drawRoundRect(Brush.linearGradient(listOf(white.copy(.88f), white.copy(.05f), black.copy(.24f),
        Color(0xFFF9E6D0)), at, at + Offset(lens.width, lens.height)),
        at, lens, round, style = Stroke(h * .015f))
    if (bloom > 0f) drawRoundRect(Brush.radialGradient(listOf(Color(0xFFFCE6BC).copy(.57f * bloom), clear),
        mid, h * .63f), at, lens, round)
    drawOrbit(mid, h / 484f, t)
}

private fun crescent(center: Offset, r: Float, shade: Offset, s: Float): Path =
    Path.combine(PathOperation.Difference, Path().apply { addOval(Rect(center, r)) },
        Path().apply { addOval(Rect(shade, s)) })

private fun DrawScope.rays(c: Offset, inner: Float, outer: Float, weight: Float, ink: Color) {
    for (i in 0..7) {
        val angle = (PI * i / 4).toFloat()
        val v = Offset(cos(angle), sin(angle))
        drawLine(ink, c + v * inner, c + v * outer, weight, StrokeCap.Round)
    }
}

private fun DrawScope.drawOrbit(mid: Offset, unit: Float, t: Float) {
    fun ramp(a: Float, b: Float) = eclipseRamp(a, b, t)
    val covered = ramp(1.3f, 2.04f)
    val radius = (68.5f + 4.1f * ramp(1.62f, 2.12f) - 10 * ramp(2.78f, 3.17f)) * unit
    val c = mid + Offset(4.5f, -4.5f) * ((1 - covered) * unit)
    val rise = ramp(2.74f, 3.10f)
    val settle = ramp(3.08f, 3.87f)
    val sun = ramp(2.91f, 3.53f)
    val glow = ramp(1.3f, 2.38f) * ramp(3.37f, 2.71f)
    val ink = Color(0xFF302A27)
    val gold = Color(0xFFFFD798)
    if (glow > 0f) drawCircle(Brush.radialGradient(listOf(Color.Transparent, gold.copy(.34f * glow),
        Color.Transparent), c, radius * 2.05f), radius * 2.05f, c)
    val disc = radius - 25.1f * unit * ramp(3.13f, 3.96f)
    drawCircle(lerp(Color(0xFF090809), ink, sun).copy(max(ramp(1.38f, 1.91f), sun)), disc, c)
    val ring = ramp(3.14f, 2.86f)
    if (ring > 0f) {
        val occluder = c + Offset(37f, -38f) * ((1 - covered) * unit)
        val path = crescent(c, radius, occluder, 57 * unit + (radius - 61 * unit) * covered)
        val corona = Brush.sweepGradient(listOf(gold, Color(0xFFC7914A), Color(0xFFFFF7E5),
            Color(0xFFAB7735), Color.White, gold), c)
        drawPath(path, corona, alpha = ring)
        drawPath(path, Color.White, alpha = (1 - covered) * ring)
    }
    val flash = ramp(1.77f, 2.57f) * ramp(2.96f, 2.57f)
    if (flash > 0f) {
        val a = -.91f + .6f * ramp(1.69f, 2.93f)
        val point = c + Offset(cos(a), sin(a)) * (70 * unit)
        val size = (36 + 45 * flash) * unit
        drawCircle(Brush.radialGradient(0f to Color.White, .10f to Color(0xFFFFF1CA),
            .33f to gold.copy(.43f), 1f to Color.Transparent, center = point, radius = size),
            size, point, alpha = flash)
    }
    if (rise > 0f) {
        val edge = 67 + rise * 15 - settle * 10
        rays(c, (61 - 5.5f * settle) * unit, edge * unit, (6.5f + 4 * sun) * unit,
            lerp(gold, ink, ramp(3.01f, 3.22f)).copy(ramp(2.74f, 2.94f)))
    }
}
