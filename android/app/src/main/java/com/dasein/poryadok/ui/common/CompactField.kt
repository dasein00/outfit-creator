@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.dasein.poryadok.ui.common

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.takeOrElse

/** Высота поля ввода во всём приложении: уже стандартных 56 dp, подпись по-прежнему сидит на рамке сверху. */
val FIELD_MIN_HEIGHT: Dp = 36.dp

/**
 * Замена `OutlinedTextField` из Material 3 с теми же параметрами, но более узкая (по высоте):
 * рамка с подписью на верхней линии, внутри — значение. Все поля приложения берут её, поэтому выглядят одинаково.
 */
@Composable
fun OutlinedTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    textStyle: TextStyle = LocalTextStyle.current,
    label: @Composable (() -> Unit)? = null,
    placeholder: @Composable (() -> Unit)? = null,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    prefix: @Composable (() -> Unit)? = null,
    suffix: @Composable (() -> Unit)? = null,
    supportingText: @Composable (() -> Unit)? = null,
    isError: Boolean = false,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    singleLine: Boolean = false,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    minLines: Int = 1,
    interactionSource: MutableInteractionSource? = null,
    shape: Shape = OutlinedTextFieldDefaults.shape,
    colors: TextFieldColors = OutlinedTextFieldDefaults.colors(),
) {
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val field = if (com.dasein.poryadok.ui.theme.LocalExtra.current.dark) androidx.compose.ui.graphics.Color(0xFF101011) else androidx.compose.ui.graphics.Color(0xFFF2EFEB)
    val paint = if (!isEclipse) colors else colors.copy(
        focusedContainerColor = field, unfocusedContainerColor = field, focusedIndicatorColor = MaterialTheme.colorScheme.secondary,
        unfocusedIndicatorColor = MaterialTheme.colorScheme.outlineVariant,
    )
    val corners = if (isEclipse) androidx.compose.foundation.shape.RoundedCornerShape(12.dp) else shape
    val base = MaterialTheme.colorScheme.onSurface
    val textColor = textStyle.color.takeOrElse { if (enabled) base else base.copy(alpha = .38f) }
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.then(if (label != null) Modifier.padding(top = 8.dp) else Modifier).heightIn(min = FIELD_MIN_HEIGHT).focusWash(source, isError),
        enabled = enabled,
        readOnly = readOnly,
        textStyle = textStyle.merge(TextStyle(color = textColor)),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        visualTransformation = visualTransformation,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        interactionSource = source,
        singleLine = singleLine,
        maxLines = maxLines,
        minLines = minLines,
        decorationBox = { inner ->
            OutlinedTextFieldDefaults.DecorationBox(
                // Подпись всегда лежит на верхней линии рамки (даже у пустого поля): для разметки считаем значение непустым.
                value = if (label != null) value.ifEmpty { " " } else value,
                innerTextField = inner,
                enabled = enabled,
                singleLine = singleLine,
                visualTransformation = visualTransformation,
                interactionSource = source,
                isError = isError,
                label = label,
                placeholder = placeholder,
                leadingIcon = leadingIcon,
                trailingIcon = trailingIcon,
                prefix = prefix,
                suffix = suffix,
                supportingText = if (supportingText == null) null else ({ androidx.compose.foundation.layout.Box(Modifier.fadeUp()) { supportingText() } }),
                colors = paint,
                contentPadding = OutlinedTextFieldDefaults.contentPadding(top = 4.dp, bottom = 4.dp),
                container = { OutlinedTextFieldDefaults.Container(enabled = enabled, isError = isError, interactionSource = source, colors = paint, shape = corners) },
            )
        },
    )
}
