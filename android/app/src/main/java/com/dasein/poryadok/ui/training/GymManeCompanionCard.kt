package com.dasein.poryadok.ui.training

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dasein.poryadok.data.GymManeHistory
import com.dasein.poryadok.data.GymManeImport
import com.dasein.poryadok.ui.common.AlertDialog
import com.dasein.poryadok.ui.common.OutlinedButton
import com.dasein.poryadok.ui.common.Text
import com.dasein.poryadok.ui.common.TextButton
import com.dasein.poryadok.ui.common.Tile
import com.dasein.poryadok.ui.common.btnLabel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val GYMMANE_PACKAGE = "com.gymmane.app"
private val GYMMANE_RELEASES = Uri.parse("https://github.com/InlitX/GymMane/releases")

@Composable
internal fun rememberGymManeCompanion(): @Composable () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var install by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<List<GymManeHistory.Session>?>(null) }
    var notice by rememberSaveable { mutableStateOf<String?>(null) }
    val backupPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null && !busy) scope.launch {
            busy = true
            notice = null
            try {
                val sessions = withContext(Dispatchers.IO) {
                    requireNotNull(context.contentResolver.openInputStream(uri)).use {
                        GymManeHistory.read(it, context.cacheDir)
                    }
                }
                if (sessions.isEmpty()) notice = "В этой копии GymMane нет подходящих тренировок."
                else preview = sessions
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                notice = "Не удалось прочитать архив. Выберите полную резервную копию ZIP из GymMane."
            } finally {
                busy = false
            }
        }
    }

    if (install) AlertDialog(
        onDismissRequest = { install = false },
        title = { Text("Установить GymMane") },
        text = { Text("GymMane не найден на устройстве. Открыть страницу загрузки автора на GitHub?") },
        confirmButton = {
            TextButton(onClick = {
                install = false
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, GYMMANE_RELEASES))
                } catch (_: ActivityNotFoundException) {
                    notice = "Не удалось открыть браузер. Страница загрузки: github.com/InlitX/GymMane/releases"
                }
            }) { Text(btnLabel("К загрузке")) }
        },
        dismissButton = { TextButton(onClick = { install = false }) { Text(btnLabel("Отмена")) } },
    )

    preview?.let { sessions ->
        AlertDialog(
            onDismissRequest = { preview = null },
            title = { Text("Импорт истории GymMane") },
            text = {
                Text(
                    "Тренировок в архиве: ${sessions.size}. Даты, упражнения и рабочие подходы " +
                        "появятся в «Истории». Существующие записи не изменятся. Программы, разминка, " +
                        "дистанция и фото не переносятся.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    preview = null
                    busy = true
                    scope.launch {
                        try {
                            val result = withContext(Dispatchers.IO) { GymManeImport.insert(sessions) }
                            notice = "Добавлено тренировок: ${result.added}. Уже были импортированы: ${result.alreadyImported}."
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            notice = "Не удалось импортировать историю. Существующие записи не изменены."
                        } finally {
                            busy = false
                        }
                    }
                }) { Text(btnLabel("Импортировать")) }
            },
            dismissButton = { TextButton(onClick = { preview = null }) { Text(btnLabel("Отмена")) } },
        )
    }
    return {
        Tile {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("GymMane", fontWeight = FontWeight.SemiBold)
                Text(
                    "Офлайн-дневник тренировок. Открывается отдельно. Историю можно перенести сюда из резервной копии.",
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedButton(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        val intent = context.packageManager.getLaunchIntentForPackage(GYMMANE_PACKAGE)
                        if (intent == null) install = true
                        else try {
                            context.startActivity(intent)
                        } catch (_: ActivityNotFoundException) {
                            install = true
                        } catch (_: SecurityException) {
                            notice = "Android не разрешил открыть GymMane. Попробуйте открыть его с главного экрана."
                        }
                    },
                ) { Text(btnLabel("Открыть GymMane")) }
                TextButton(
                    enabled = !busy,
                    onClick = { backupPicker.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) },
                ) { Text(btnLabel(if (busy) "Обработка резервной копии…" else "Импорт истории из ZIP")) }
                notice?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
}
