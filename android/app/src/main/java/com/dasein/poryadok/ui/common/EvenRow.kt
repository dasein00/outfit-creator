package com.dasein.poryadok.ui.common

import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier

/**
 * Ровные ряды плашек: [evenRow] — на Row, [evenCell] — на каждую плашку в нём. Все получают высоту самой высокой,
 * поэтому разное количество текста не сдвигает их друг относительно друга.
 * Не подходит для рядов, внутри которых LazyRow или BoxWithConstraints.
 */
fun Modifier.evenRow(): Modifier = height(IntrinsicSize.Max)

fun Modifier.evenCell(): Modifier = fillMaxHeight()
