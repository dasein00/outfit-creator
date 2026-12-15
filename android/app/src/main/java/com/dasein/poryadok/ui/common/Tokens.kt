package com.dasein.poryadok.ui.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.dasein.poryadok.ui.theme.LocalExtra
import com.dasein.poryadok.ui.theme.LocalLook
import com.dasein.poryadok.ui.theme.EclipseMode

/**
 * Единая сетка отступов приложения (шаг 4 dp). Общие компоненты берут размеры отсюда,
 * чтобы все экраны дышали одинаково.
 */
object Space {
    val xxs = 2.dp
    val xs = 4.dp
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val xl = 24.dp
    val xxl = 32.dp

    /** Поле экрана слева и справа. */
    val gutter = 16.dp
    /** Внутренний отступ карточки. */
    val card = 16.dp
    /** Минимальная высота нажимаемого элемента (кнопки, поля). */
    val touch = 48.dp
    /** Высота поля ввода и поля-кнопки — одна на всё приложение. */
    val field = 56.dp
    /** Скругление полей ввода, полей-кнопок и подсказок. */
    val fieldRound = 14.dp
}

/** Тонкая рамка отделяет карточку от фона в светлых темах и обоих стилях Eclipse. */
@Composable
fun cardBorder(): BorderStroke? {
    val extra = LocalExtra.current
    return if (extra.dark && LocalLook.current.eclipse == EclipseMode.Off) null else BorderStroke(1.dp, extra.line)
}
