package com.dasein.poryadok.ui.health

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import com.dasein.poryadok.ui.common.HGap
import com.dasein.poryadok.ui.common.OutlinedButton
import com.dasein.poryadok.ui.common.Screen
import com.dasein.poryadok.ui.common.Text
import com.dasein.poryadok.ui.common.btnLabel
import com.dasein.poryadok.ui.theme.LocalExtra

/** Подключение весов по Bluetooth: поиск, подключение и журнал обмена (по нему подгоняется формат конкретных весов). */
@Composable
fun ScaleBleScreen(nav: NavHostController) {
    val ctx = LocalContext.current
    val extra = LocalExtra.current
    var granted by remember { mutableStateOf(ScaleBle.hasPermissions(ctx)) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted = ScaleBle.hasPermissions(ctx); if (granted) ScaleBle.scan(ctx) }
    val saved = ScaleBle.savedAddress(ctx)
    var savedNow by remember { mutableStateOf(saved) }
    // Открыли экран с уже выбранными весами — ждём их и подключаемся сами.
    androidx.compose.runtime.LaunchedEffect(granted) { if (granted && !ScaleBle.connected.value) ScaleBle.autoConnect(ctx) }
    DisposableEffect(Unit) { onDispose { ScaleBle.stopScan(ctx) } }

    Screen("Подключение весов по Bluetooth", onBack = { nav.popBackStack() }) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text(
                "Включите Bluetooth, нажмите «Найти весы» и встаньте на весы — они проснутся и появятся в списке. У своих весов нажмите " +
                    "«Синхронизировать»: приложение запомнит их и дальше будет подключаться само, пока открыто. После взвешивания появится карточка " +
                    "с показателями — их можно поправить, сохранить или удалить.",
                fontSize = 13.sp, color = extra.dim,
            )
            Gap(10.dp)
            Row {
                Button(
                    onClick = { if (!granted) ask.launch(ScaleBle.permissions()) else if (ScaleBle.scanning.value) ScaleBle.stopScan(ctx) else ScaleBle.scan(ctx) },
                    modifier = Modifier.weight(1f),
                ) { Text(btnLabel(if (ScaleBle.scanning.value) "Остановить поиск" else "Найти весы")) }
                if (savedNow != null) {
                    HGap(8.dp)
                    OutlinedButton(onClick = { ScaleBle.forget(ctx); savedNow = null }, modifier = Modifier.weight(1f)) { Text(btnLabel("Забыть весы")) }
                }
            }
            if (savedNow != null) Text(
                "Выбраны: ${ScaleBle.savedName(ctx).orEmpty().ifBlank { "весы" }} ($savedNow)" + if (ScaleBle.connected.value) " — подключены" else "",
                fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp),
            )
            Text(ScaleBle.status.value, fontSize = 13.sp, color = extra.dim, modifier = Modifier.padding(top = 4.dp))

            if (ScaleBle.found.isNotEmpty()) {
                Gap(8.dp)
                Text("Найденные устройства", fontWeight = FontWeight.SemiBold)
                ScaleBle.found.sortedByDescending { it.rssi }.forEach { d ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(d.name.ifBlank { "Без имени" }, fontWeight = FontWeight.Medium)
                            Text("${d.address} · сигнал ${d.rssi}", fontSize = 12.sp, color = extra.dim)
                        }
                        HGap(8.dp)
                        if (d.address == savedNow) Text("Синхронизированы", fontSize = 12.sp, color = extra.dim)
                        else Button(onClick = { ScaleBle.connect(ctx, d.address); savedNow = d.address }) { Text(btnLabel("Синхронизировать")) }
                    }
                }
            }

            Gap(12.dp)
            Row {
                Text("Журнал", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                OutlinedButton(onClick = {
                    (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("scale log", ScaleBle.logText()))
                    Toast.makeText(ctx, "Журнал скопирован", Toast.LENGTH_SHORT).show()
                }) { Text(btnLabel("Скопировать журнал")) }
            }
            Text(
                ScaleBle.log.takeLast(120).joinToString("\n").ifBlank { "Пока пусто." },
                fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = extra.dim, modifier = Modifier.padding(top = 6.dp),
            )
            Gap(24.dp)
        }
    }
}
