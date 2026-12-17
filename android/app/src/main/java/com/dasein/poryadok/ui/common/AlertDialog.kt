package com.dasein.poryadok.ui.common

import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import com.dasein.poryadok.R
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties

/** Диалог Material 3, который сообщает вложенным полям и кнопкам свой радиус (28 dp) и отступ (24 dp) — для концентрических углов. */
@Composable
fun AlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: @Composable (() -> Unit)? = null,
    icon: @Composable (() -> Unit)? = null,
    title: @Composable (() -> Unit)? = null,
    text: @Composable (() -> Unit)? = null,
    shape: Shape = AlertDialogDefaults.shape,
    containerColor: Color = AlertDialogDefaults.containerColor,
    iconContentColor: Color = AlertDialogDefaults.iconContentColor,
    titleContentColor: Color = AlertDialogDefaults.titleContentColor,
    textContentColor: Color = AlertDialogDefaults.textContentColor,
    tonalElevation: androidx.compose.ui.unit.Dp = AlertDialogDefaults.TonalElevation,
    properties: DialogProperties = DialogProperties(),
) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismissRequest,
        confirmButton = {
            val window = (LocalView.current.parent as? DialogWindowProvider)?.window
            val style = if (LocalMotion.current) R.style.DaseinDialogMotion else 0
            SideEffect {
                if (window != null && window.attributes.windowAnimations != style) window.setWindowAnimations(style)
            }
            confirmButton()
        },
        modifier = modifier,
        dismissButton = dismissButton,
        icon = icon,
        title = if (title != null) ({ NestProvider(28.dp, 24.dp) { title() } }) else null,
        text = if (text != null) ({ NestProvider(28.dp, 24.dp) { text() } }) else null,
        shape = shape,
        containerColor = containerColor,
        iconContentColor = iconContentColor,
        titleContentColor = titleContentColor,
        textContentColor = textContentColor,
        tonalElevation = tonalElevation,
        properties = properties,
    )
}

/** Во всех редакторах «Нет» закрывает без сохранения, «Отмена» оставляет редактор открытым. */
@Composable
internal fun SaveChangesDialog(onSave: () -> Unit, onDiscard: () -> Unit, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Сохранить изменения?") },
        confirmButton = {
            ButtonsRow(Modifier.fillMaxWidth()) {
                TextButton(onClick = onCancel) { Text(btnLabel("Отмена")) }
                TextButton(onClick = onDiscard) { Text(btnLabel("Нет")) }
                TextButton(onClick = onSave) { Text(btnLabel("Да")) }
            }
        },
    )
}
