package com.dasein.poryadok.ui.common

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Концентрические скругления вложенных элементов (правило concentric-radius).
 * Расстояние между внешним краем родителя и вложенным элементом: [border] + [padding].
 *  - расстояние ≤ половины внешнего радиуса: радиус = внешний − расстояние (общий центр дуг);
 *  - до 1,25 внешнего радиуса: радиус держится на половине внешнего;
 *  - до 2 внешних радиусов: плавный возврат к собственному радиусу элемента;
 *  - дальше: собственный радиус.
 */
fun innerRadius(outer: Dp, padding: Dp, border: Dp = 0.dp, own: Dp = outer): Dp {
    val distance = padding.value + border.value
    val o = outer.value
    val half = o / 2f
    val r = when {
        distance <= half -> o - distance
        distance <= o * 1.25f -> half
        distance < o * 2f -> {
            val t = (distance - o * 1.25f) / (o * 2f - o * 1.25f)
            half + t * (own.value - half)
        }
        else -> own.value
    }
    return r.coerceAtLeast(0f).dp
}

/** Родитель с закруглёнными углами: внешний радиус и расстояние от его края до содержимого (рамка + отступ). */
class Nest(val outer: Dp, val inset: Dp)

val LocalNest = compositionLocalOf<Nest?> { null }

/** Содержимое внутри скруглённого родителя: вложенные карточки, поля и кнопки считают радиус от него. */
@Composable
fun NestProvider(outer: Dp, inset: Dp, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalNest provides Nest(outer, inset), content = content)
}

/** Радиус элемента с собственным предпочтительным радиусом [own], лежащего внутри текущего родителя. */
@Composable
fun nestedRadius(own: Dp): Dp {
    val n = LocalNest.current ?: return own
    return innerRadius(n.outer, n.inset, 0.dp, own).let { if (it > own) own else it }
}

@Composable
fun nestedShape(own: Dp): RoundedCornerShape = RoundedCornerShape(nestedRadius(own))
