package com.dasein.poryadok.ui.health

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.dasein.poryadok.system.ScaleBle
import com.dasein.poryadok.ui.common.Button
import com.dasein.poryadok.ui.common.Gap
import com.dasein.poryadok.ui.common.Tile
import com.dasein.poryadok.ui.common.TextButton
import com.dasein.poryadok.system.ScaleProtocol.Kind
import com.dasein.poryadok.system.ScaleProtocol.Mode
import com.dasein.poryadok.ui.common.OutlinedButton
import com.dasein.poryadok.ui.common.Screen
import com.dasein.poryadok.ui.common.Text
import com.dasein.poryadok.ui.common.btnLabel
import com.dasein.poryadok.ui.theme.LocalExtra

/** Выбор весов и проверка устройств с неизвестным профилем. */
@Composable
fun ScaleBleScreen(nav: NavHostController) {
    val ctx = LocalContext.current
    val extra = LocalExtra.current
    var granted by remember { mutableStateOf(ScaleBle.hasPermissions(ctx)) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        granted = ScaleBle.hasPermissions(ctx)
        if (granted) ScaleBle.scan(ctx) else ScaleBle.say("Для поиска разрешите доступ к устройствам поблизости.")
    }
    val saved = ScaleBle.savedAddress(ctx)
    val connected = ScaleBle.connected.value
    val scanning = ScaleBle.scanning.value
    val listening = ScaleBle.listening.value
    val checking = ScaleBle.checking.value
    var others by remember { mutableStateOf(false) }
    var journal by remember { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(granted) { if (granted) ScaleBle.autoConnect(ctx) }
    DisposableEffect(Unit) { onDispose { if (ScaleBle.scanning.value) ScaleBle.stopScan(ctx) } }

    Screen("Весы по Bluetooth", onBack = { nav.popBackStack() }) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
            if (saved != null) {
                Tile(Modifier.fillMaxWidth()) {
                    Text("Мои весы", color = extra.dim, fontSize = 13.sp)
                    Text(ScaleBle.savedName(ctx).orEmpty().ifBlank { "Весы" }, fontWeight = FontWeight.SemiBold)
                    Text(saved, fontSize = 12.sp, color = extra.dim)
                    Text(when {
                        connected -> "Подключены"
                        listening == saved -> "Ожидают взвешивания"
                        checking == saved -> "Проверка соединения…"
                        ScaleBle.savedMode(ctx) == null -> "Нужна проверка совместимости"
                        else -> "Сохранены · нет соединения"
                    }, color = if (connected) extra.ok else extra.dim, fontSize = 14.sp)
                    Gap(8.dp)
                    if (listening != null || connected) {
                        OutlinedButton(onClick = { ScaleBle.stopScan(ctx); ScaleBle.disconnect(); ScaleBle.say("Приём остановлен") },
                            modifier = Modifier.fillMaxWidth()) { Text(btnLabel("Отключить")) }
                    } else if (checking == null && !scanning && granted) {
                        Button(onClick = { ScaleBle.autoConnect(ctx) }, modifier = Modifier.fillMaxWidth()) { Text(btnLabel("Подключить")) }
                    }
                    TextButton(onClick = { ScaleBle.forget(ctx) }) { Text(btnLabel("Забыть весы")) }
                }
                Gap(12.dp)
            }
            Text("Нажмите на платформу, чтобы разбудить весы. Если они подключены к другому приложению, закройте его.",
                fontSize = 14.sp, color = extra.dim)
            Gap(10.dp)
            Button(onClick = {
                when {
                    !ScaleBle.hasPermissions(ctx) -> ask.launch(ScaleBle.permissions())
                    checking != null -> { ScaleBle.disconnect(); ScaleBle.say("Проверка отменена") }
                    scanning -> { ScaleBle.stopScan(ctx); ScaleBle.say("Поиск остановлен") }
                    else -> { others = false; ScaleBle.scan(ctx) }
                }
            }, modifier = Modifier.fillMaxWidth()) {
                Text(btnLabel(when {
                    checking != null -> "Отменить проверку"
                    scanning -> "Остановить поиск"
                    saved != null -> "Найти другие весы"
                    else -> "Найти весы"
                }))
            }
            Text(ScaleBle.status.value, fontSize = 13.sp, color = extra.dim, modifier = Modifier.padding(vertical = 8.dp))
            val available = ScaleBle.found.filterNot { it.address == saved && (connected || listening == saved) }
            val (scales, other) = available.partition { it.kind != Kind.OTHER && it.kind != Kind.UNKNOWN }
            if (scales.isNotEmpty()) {
                Text("Весы поблизости", fontWeight = FontWeight.SemiBold)
                scales.sortedBy { it.kind.ordinal }.forEach { d ->
                    DeviceCard(d, checking) { ScaleBle.select(ctx, d) }
                }
            } else if (available.isNotEmpty()) {
                Text("Весы пока не распознаны. Если у них нет имени, проверьте список других устройств.", fontSize = 14.sp)
            }
            if (other.isNotEmpty()) {
                Gap(10.dp)
                OutlinedButton(onClick = { others = !others }, modifier = Modifier.fillMaxWidth()) {
                    Text(if (others) "Скрыть другие устройства" else "Другие устройства · ${other.size}")
                }
                if (others) other.forEach { d -> DeviceCard(d, checking) { ScaleBle.select(ctx, d) } }
            }
            Gap(12.dp)
            TextButton(onClick = { journal = !journal }) { Text(if (journal) "Скрыть журнал" else "Журнал подключения") }
            if (journal) {
                OutlinedButton(onClick = {
                    (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("scale log", ScaleBle.logText()))
                    Toast.makeText(ctx, "Журнал скопирован", Toast.LENGTH_SHORT).show()
                }) { Text(btnLabel("Скопировать журнал")) }
                Text(ScaleBle.log.takeLast(120).joinToString("\n").ifBlank { "Пока пусто." },
                    fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = extra.dim, modifier = Modifier.padding(top = 6.dp))
            }
            Gap(24.dp)
        }
    }
}

@Composable
internal fun DeviceCard(d: ScaleBle.Dev, checking: String?, select: () -> Unit) {
    val extra = LocalExtra.current
    val passive = d.mode?.broadcast == true
    val supported = d.kind == Kind.SUPPORTED && (d.connectable || passive)
    Gap(8.dp)
    Tile(Modifier.fillMaxWidth()) {
        Text(d.name.ifBlank { d.mode?.label ?: "Без имени" }, fontWeight = FontWeight.SemiBold)
        Text("${d.address} · ${d.rssi} дБм", fontSize = 12.sp, color = extra.dim)
        Gap(4.dp)
        Text(when {
            checking == d.address -> "Проверяю совместимость…"
            d.kind == Kind.OTHER -> "Другое устройство · не весы"
            d.kind == Kind.UNSUPPORTED -> "Синхронизация не поддерживается"
            supported -> "Весы · ${d.mode?.label} · можно синхронизировать"
            !d.connectable -> "Нет доступного подключения или данных о весе"
            d.mode != null -> "Весы · ${d.mode.label} · нужен пробный замер"
            d.kind == Kind.SCALE -> "Весы · проверьте совместимость"
            d.kind == Kind.POSSIBLE -> "Возможно, весы · требуется проверка"
            else -> "Тип устройства неизвестен"
        }, fontSize = 14.sp, color = if (supported) extra.ok else extra.dim)
        if (d.mode == Mode.FIT) Text("Для расчёта состава тела весам передаются рост, возраст и пол.",
            fontSize = 13.sp, color = extra.dim)
        if (d.kind != Kind.OTHER && d.kind != Kind.UNSUPPORTED && (d.connectable || passive)) {
            Gap(8.dp)
            if (supported) Button(onClick = select, enabled = checking == null, modifier = Modifier.fillMaxWidth()) {
                Text(btnLabel("Синхронизировать"))
            } else OutlinedButton(onClick = select, enabled = checking == null, modifier = Modifier.fillMaxWidth()) {
                Text(btnLabel(if (d.mode == null) "Проверить" else "Пробное взвешивание"))
            }
        }
    }
}
