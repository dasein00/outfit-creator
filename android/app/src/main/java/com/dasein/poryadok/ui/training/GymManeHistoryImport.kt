package com.dasein.poryadok.ui.training

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.dasein.poryadok.data.GymManeHistory
import com.dasein.poryadok.data.GymManeImport
import com.dasein.poryadok.ui.common.AlertDialog
import com.dasein.poryadok.ui.common.Text
import com.dasein.poryadok.ui.common.TextButton
import com.dasein.poryadok.ui.common.Tile
import com.dasein.poryadok.ui.common.btnLabel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun rememberGymManeHistoryImport(): @Composable () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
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
                Text("Перенос старых тренировок", fontWeight = FontWeight.SemiBold)
                Text(
                    "Если у вас есть ZIP-копия из GymMane, можно добавить её историю в DASEIN. Устанавливать GymMane не нужно.",
                    style = MaterialTheme.typography.bodySmall,
                )
                TextButton(
                    enabled = !busy,
                    onClick = { backupPicker.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) },
                ) { Text(btnLabel(if (busy) "Обработка резервной копии…" else "Выбрать ZIP-файл")) }
                notice?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
}
