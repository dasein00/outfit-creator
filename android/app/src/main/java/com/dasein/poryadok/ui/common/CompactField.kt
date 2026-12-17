@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.dasein.poryadok.ui.common

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.dasein.poryadok.ui.theme.LocalExtra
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

val FIELD_MIN_HEIGHT: Dp = 36.dp

internal val LocalFieldCaption = staticCompositionLocalOf { false }

/** Подпись занимает одну строку внутри поля, без выреза в контуре и внешнего отступа. */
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
    val extra = LocalExtra.current
    val field = if (extra.dark) androidx.compose.ui.graphics.Color(0xFF101011) else androidx.compose.ui.graphics.Color(0xFFF2EFEB)
    val paint = if (!isEclipse) colors else colors.copy(
        focusedContainerColor = field, unfocusedContainerColor = field, focusedIndicatorColor = MaterialTheme.colorScheme.secondary,
        unfocusedIndicatorColor = MaterialTheme.colorScheme.outlineVariant,
        unfocusedLabelColor = extra.dim, focusedLabelColor = MaterialTheme.colorScheme.secondary,
    )
    val corners = if (isEclipse) androidx.compose.foundation.shape.RoundedCornerShape(12.dp) else shape
    val base = MaterialTheme.colorScheme.onSurface
    val textColor = textStyle.color.takeOrElse { if (enabled) base else base.copy(alpha = .38f) }
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.heightIn(min = if (label == null) FIELD_MIN_HEIGHT else 44.dp).focusWash(source, isError),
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
            TextFieldDefaults.DecorationBox(
                // Оставляем подпись компактной и у пустого поля. Реальное значение не меняется.
                value = if (label != null) value.ifEmpty { " " } else value,
                innerTextField = inner,
                enabled = enabled,
                singleLine = singleLine,
                visualTransformation = visualTransformation,
                interactionSource = source,
                isError = isError,
                label = if (label == null) null else ({
                    CompositionLocalProvider(LocalFieldCaption provides true) {
                        ProvideTextStyle(MaterialTheme.typography.labelMedium.copy(
                            fontSize = 11.5.sp, lineHeight = 14.sp, letterSpacing = .2.sp,
                            fontWeight = FontWeight.Medium,
                        )) { label() }
                    }
                }),
                placeholder = placeholder,
                leadingIcon = leadingIcon,
                trailingIcon = trailingIcon,
                prefix = prefix,
                suffix = suffix,
                supportingText = if (supportingText == null) null else ({ androidx.compose.foundation.layout.Box(Modifier.fadeUp()) { supportingText() } }),
                colors = paint,
                contentPadding = if (label == null) OutlinedTextFieldDefaults.contentPadding(top = 4.dp, bottom = 4.dp)
                    else PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                container = { OutlinedTextFieldDefaults.Container(enabled = enabled, isError = isError, interactionSource = source, colors = paint, shape = corners) },
            )
        },
    )
}
