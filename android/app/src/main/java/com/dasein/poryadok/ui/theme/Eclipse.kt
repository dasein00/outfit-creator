package com.dasein.poryadok.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

enum class EclipseMode {
    Off, Day, Night;

    companion object {
        fun parse(value: String?) = entries.firstOrNull { it.name == value } ?: Off
    }
}

// Проекция для отрисовки. В настройках и пресетах остаётся полное пользовательское оформление.
internal fun LookSettings.forDisplay() = if (eclipse == EclipseMode.Off) this else LookSettings(
    scale = scale, contrast = contrast, icons = 1, cardRound = 20, eclipse = eclipse, thumbBar = thumbBar,
)

private val pearl = Extra(
    ok = Color(0xFF275E41), warn = Color(0xFF80531E), danger = Color(0xFF9C3931),
    dim = Color(0xFF554F49), card = Color(0xFFFAF8F5), cardHigh = Color(0xFFE6E1D9),
    line = Color(0x2945301D), dark = false,
)
private val graphite = Extra(
    ok = Color(0xFFAFD6B9), warn = Color(0xFFECC99C), danger = Color(0xFFFFABA2),
    dim = Color(0xFFB6B2AE), card = Color(0xFF1B1A1B), cardHigh = Color(0xFF2B2929),
    line = Color(0x21FFFFFF), dark = true,
)

internal fun eclipseExtra(dark: Boolean) = if (dark) graphite else pearl

private fun makeScheme(dark: Boolean): ColorScheme {
    val e = eclipseExtra(dark)
    val bg = if (dark) Color(0xFF0E0E0F) else Color(0xFFF4F1EC)
    val ink = if (dark) Color(0xFFF7F5F2) else Color(0xFF26211E)
    val pop = if (dark) Color(0xFF242323) else Color(0xFFFCFAF6)
    return (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = ink, onPrimary = bg, primaryContainer = e.cardHigh, onPrimaryContainer = ink,
        secondary = e.warn, onSecondary = bg, secondaryContainer = e.cardHigh, onSecondaryContainer = ink,
        tertiary = e.ok, onTertiary = bg, tertiaryContainer = Look.mix(bg, e.ok, .12f), onTertiaryContainer = ink,
        error = e.danger, onError = bg, errorContainer = Look.mix(bg, e.danger, .12f), onErrorContainer = ink,
        background = bg, onBackground = ink, surface = bg, onSurface = ink, surfaceTint = Color.Transparent,
        surfaceVariant = e.card, onSurfaceVariant = e.dim, surfaceContainer = e.card,
        surfaceContainerLowest = bg, surfaceContainerLow = e.card, surfaceContainerHigh = pop,
        surfaceContainerHighest = e.cardHigh, surfaceBright = if (dark) e.cardHigh else pop,
        surfaceDim = if (dark) bg else e.cardHigh,
        inverseSurface = ink, inverseOnSurface = bg, inversePrimary = bg,
        outline = if (dark) Color(0x42FFFFFF) else Color(0x61392511), outlineVariant = e.line,
    )
}

private val dayScheme by lazy { makeScheme(false) }
private val nightScheme by lazy { makeScheme(true) }

internal fun eclipseScheme(dark: Boolean) = if (dark) nightScheme else dayScheme
