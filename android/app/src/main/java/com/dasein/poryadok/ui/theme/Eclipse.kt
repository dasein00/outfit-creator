package com.dasein.poryadok.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

enum class EclipseMode(val title: String, val dark: Boolean = false) {
    Off("Выберите стиль"), Day("Дневной"), Night("Ночной", true),
    Cinema("Кино", true), Iris("Ирис", true), Lagoon("Лагуна", true), Sage("Шалфей");

    val colored get() = this != Off && this != Day && this != Night

    companion object {
        fun parse(value: String?) = entries.firstOrNull { it.name == value } ?: Off
    }
}

// Проекция для отрисовки. В настройках и пресетах остаётся полное пользовательское оформление.
internal fun LookSettings.forDisplay() = if (eclipse == EclipseMode.Off) this else LookSettings(
    scale = scale, contrast = contrast, icons = 1, cardRound = 20, eclipse = eclipse, thumbBar = thumbBar || eclipse == EclipseMode.Cinema,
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

private fun palette(mode: EclipseMode, bg: Long, surface: Long, raised: Long, ink: Long,
                    muted: Long, accent: Long, secondary: Long): ColorScheme {
    val base = eclipseScheme(mode.dark)
    val panel = Color(surface)
    val text = Color(ink)
    return base.copy(
        background = Color(bg), surface = Color(bg), surfaceContainerLowest = Color(bg), surfaceDim = Color(bg),
        onBackground = text, onSurface = text, onSurfaceVariant = Color(muted),
        surfaceContainer = panel, surfaceVariant = panel, surfaceContainerLow = panel,
        surfaceContainerHigh = Color(raised), surfaceContainerHighest = Color(raised), surfaceBright = Color(raised),
        primary = Color(accent), onPrimary = Color(bg), secondary = Color(secondary), onSecondary = Color(bg),
        primaryContainer = Color(raised), onPrimaryContainer = text, secondaryContainer = Color(raised),
        onSecondaryContainer = text, outline = text.copy(alpha = .37f), outlineVariant = text.copy(alpha = .17f),
        inverseSurface = text, inverseOnSurface = Color(bg),
    )
}

private val styles by lazy {
    mapOf(
        EclipseMode.Cinema to palette(EclipseMode.Cinema, 0xFF07090F, 0xFF15171F, 0xFF30384E,
            0xFFFCFCFF, 0xFFB6BAC8, 0xFFA8C9FF, 0xFFFFB766),
        EclipseMode.Iris to palette(EclipseMode.Iris, 0xFF100E19, 0xFF1E1A2C, 0xFF39304D,
            0xFFF6F3FF, 0xFFC5BCD8, 0xFFC3ABFF, 0xFFF6B5CC),
        EclipseMode.Lagoon to palette(EclipseMode.Lagoon, 0xFF061718, 0xFF102829, 0xFF203F42,
            0xFFE7FFFA, 0xFFA8C9C4, 0xFF78E0C9, 0xFFF5CE89),
        EclipseMode.Sage to palette(EclipseMode.Sage, 0xFFF2F6EE, 0xFFFBFDF8, 0xFFDCE8D8,
            0xFF182A22, 0xFF4F6357, 0xFF245B48, 0xFF854829),
    )
}

internal fun eclipseScheme(mode: EclipseMode) = styles[mode] ?: eclipseScheme(mode.dark)
internal fun eclipseExtra(mode: EclipseMode): Extra {
    val scheme = eclipseScheme(mode)
    return if (!mode.colored) eclipseExtra(mode.dark) else eclipseExtra(mode.dark).copy(
        dim = scheme.onSurfaceVariant, warn = scheme.secondary, card = scheme.surfaceContainer,
        cardHigh = scheme.surfaceContainerHigh, line = scheme.outlineVariant,
    )
}
