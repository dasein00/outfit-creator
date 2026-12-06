package com.dasein.poryadok.ui.more

import com.dasein.poryadok.ui.common.Hint
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import com.dasein.poryadok.ui.common.btnLabel
import com.dasein.poryadok.ui.common.HowTo
import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import kotlinx.coroutines.flow.map
import com.dasein.poryadok.ui.common.Pill
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.dasein.poryadok.ui.common.Button
import androidx.compose.material3.MaterialTheme
import com.dasein.poryadok.ui.common.OutlinedButton
import androidx.compose.material3.Switch
import com.dasein.poryadok.ui.common.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavHostController
import com.dasein.poryadok.Graph
import androidx.compose.foundation.background
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Schedule
import com.dasein.poryadok.ui.common.HourlyBarChart
import com.dasein.poryadok.data.Settings as AppSettings
import com.dasein.poryadok.logic.Dates
import com.dasein.poryadok.system.Sber
import com.dasein.poryadok.system.Steps
import com.dasein.poryadok.ui.common.AppIcon
import com.dasein.poryadok.ui.common.BarChart
import com.dasein.poryadok.ui.common.chartNumber
import com.dasein.poryadok.ui.common.Gap
import com.dasein.poryadok.ui.common.HGap
import com.dasein.poryadok.ui.common.Ic
import com.dasein.poryadok.ui.common.ProgressRing
import com.dasein.poryadok.ui.common.Screen
import com.dasein.poryadok.ui.common.SectionTitle
import com.dasein.poryadok.ui.common.Tile
import com.dasein.poryadok.ui.common.io
import com.dasein.poryadok.ui.common.observe
import com.dasein.poryadok.ui.theme.LocalExtra
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun thousands(n: Int) = String.format(Locale.US, "%,d", n).replace(',', ' ')

private fun ago(ms: Long): String = if (ms <= 0) "ещё не было" else SimpleDateFormat("d MMM, HH:mm", Locale("ru")).format(Date(ms))

/** Перепроверять разрешения, когда пользователь возвращается из системных настроек. */
@Composable
private fun OnResume(block: suspend () -> Unit) {
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner) { owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { block() } }
}

@Composable
fun StepsScreen(nav: NavHostController, settings: AppSettings) {
    val ctx = LocalContext.current
    val extra = LocalExtra.current
    val scope = rememberCoroutineScope()
    val dayLogs by observe(emptyList()) { Graph.dao.dayLogs() }
    val profile by observe(null) { Graph.dao.profile() }
    val goal = profile?.stepsGoal ?: 8000
    val today = Dates.today()
    val todaySteps = dayLogs.firstOrNull { it.day == today }?.steps ?: 0
    var hcStatus by remember { mutableStateOf(Steps.HcStatus.UNAVAILABLE) }
    var hcGranted by remember { mutableStateOf(false) }
    var sensorOk by remember { mutableStateOf(false) }
    var syncing by remember { mutableStateOf(false) }

    OnResume {
        hcStatus = Steps.hcStatus(ctx)
        hcGranted = Steps.hcGranted(ctx)
        sensorOk = Steps.sensorAllowed(ctx)
    }
    fun sync() {
        syncing = true
        scope.launch {
            val v = Steps.sync(ctx)
            syncing = false
            Toast.makeText(ctx, if (v != null) "Шагов сегодня: $v" else "Нет данных — проверьте источники ниже", Toast.LENGTH_SHORT).show()
        }
    }
    val hcLauncher = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { granted ->
        hcGranted = Steps.READ_STEPS in granted
        if (hcGranted) scope.launch { Graph.prefs.update { it.copy(stepsHc = true) }; Steps.ensureScheduled(ctx); sync() }
        else Toast.makeText(ctx, "Разрешение не выдано", Toast.LENGTH_SHORT).show()
    }
    val activityLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        sensorOk = ok
        if (ok) scope.launch { Graph.prefs.update { it.copy(stepsSensor = true) }; Steps.ensureScheduled(ctx); sync() }
    }

    Screen("Шаги", onBack = { nav.popBackStack() }) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Tile {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ProgressRing(todaySteps / goal.coerceAtLeast(1).toFloat(), extra.ok, size = 96.dp, stroke = 9.dp) {
                        AppIcon(Ic.heart, 30.dp, badge = false)
                    }
                    Column(Modifier.padding(start = 16.dp).weight(1f)) {
                        Text(thousands(todaySteps), style = MaterialTheme.typography.headlineMedium)
                        Text("из ${thousands(goal)} шагов сегодня", color = extra.dim, fontSize = 13.sp)
                        Text("Синхронизация: ${ago(settings.stepsSyncedAt)}" + if (settings.stepsSource.isNotBlank()) " · ${settings.stepsSource}" else "", color = extra.dim, fontSize = 12.sp)
                    }
                }
                Gap(8.dp)
                Button(onClick = { sync() }, enabled = !syncing && (settings.stepsHc || settings.stepsSensor), modifier = Modifier.fillMaxWidth()) {
                    Text(if (syncing) "Синхронизирую…" else "Синхронизировать сейчас")
                }
            }
            Gap(10.dp)
            val ring by produceState<android.graphics.Bitmap?>(null, todaySteps) { value = runCatching { com.dasein.poryadok.system.Widgets.ringPreview(ctx) }.getOrNull() }
            Tile(color = androidx.compose.ui.graphics.Color(0xFF211D18)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ring?.let { androidx.compose.foundation.Image(it.asImageBitmap(), "Виджет", Modifier.size(132.dp)) }
                    Column(Modifier.padding(start = 14.dp).weight(1f)) {
                        Text(btnLabel("Виджет «Сегодня»"), color = androidx.compose.ui.graphics.Color(0xFFF0ECE3), fontWeight = FontWeight.SemiBold)
                        Text(
                            "Кольцо заполняется по мере выполнения плана шагов и зеленеет, когда цель достигнута. Добавьте виджет: долгое нажатие на рабочий стол → «Виджеты» → DASEIN.",
                            color = androidx.compose.ui.graphics.Color(0xFFA79E90), fontSize = 12.sp,
                        )
                    }
                }
            }
            val lastKg by observe<Double?>(null) { Graph.dao.weights().map { it.lastOrNull()?.kg } }
            StepsByHour(today, dayLogs.firstOrNull { it.day == today }?.steps ?: 0, profile?.heightCm, lastKg ?: profile?.startWeight ?: 70.0, settings.stepsSyncedAt, settings)

            SectionTitle("Шаги по дням")
            val period = com.dasein.poryadok.ui.common.rememberPeriod("steps", 14)
            com.dasein.poryadok.ui.common.PeriodChooser(period)
            Gap(8.dp)
            val days = period.days
            BarChart(
                days.map { d -> (dayLogs.firstOrNull { it.day == d }?.steps ?: 0).toFloat() },
                days.map { Dates.day(it).dayOfMonth.toString() },
                extra.danger, highlight = days.lastIndex, target = goal.toFloat(), thin = true,
                format = { v -> chartNumber(v) + " " + com.dasein.poryadok.logic.plural(v.toInt(), "шаг", "шага", "шагов") },
                bubble = { i -> Dates.full(days[i]) + "\n" + chartNumber((dayLogs.firstOrNull { it.day == days[i] }?.steps ?: 0).toFloat()) + " " + com.dasein.poryadok.logic.plural(dayLogs.firstOrNull { it.day == days[i] }?.steps ?: 0, "шаг", "шага", "шагов") },
            )
            Text("Нажмите на столбик — появится плашка с датой и шагами. Два пальца — масштаб, двойное касание — весь период. Пунктир — цель.", fontSize = 11.sp, color = extra.dim, modifier = Modifier.padding(top = 4.dp))

            SectionTitle("Health Connect — любые фитнес-приложения")
            Tile {
                Hint("steps_hc_about", "Через Health Connect шаги приходят из Mi Fitness (Xiaomi Wear), Zepp Life, Google Fit, Samsung Health, Huawei Health и других. " +
                        "На Poco F7 шаги, которые показывает виджет, считает приложение Xiaomi — включите в нём синхронизацию с Health Connect.", title = "Откуда берутся шаги")
                Gap(8.dp)
                val statusText = when (hcStatus) {
                    Steps.HcStatus.AVAILABLE -> if (hcGranted) "Подключено" else "Доступно, нужно разрешение"
                    Steps.HcStatus.NEEDS_UPDATE -> "Нужно обновить Health Connect"
                    Steps.HcStatus.UNAVAILABLE -> "Health Connect не найден"
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(statusText, Modifier.weight(1f), fontWeight = FontWeight.SemiBold, color = if (hcGranted) extra.ok else MaterialTheme.colorScheme.onSurface)
                    if (hcGranted) Switch(settings.stepsHc, { on -> io { Graph.prefs.update { it.copy(stepsHc = on) }; Steps.ensureScheduled(ctx) } })
                }
                Gap(6.dp)
                when {
                    hcStatus == Steps.HcStatus.AVAILABLE && !hcGranted ->
                        Button(onClick = { hcLauncher.launch(Steps.HC_PERMISSIONS) }, Modifier.fillMaxWidth()) { Text(btnLabel("Разрешить чтение шагов")) }
                    hcStatus != Steps.HcStatus.AVAILABLE ->
                        OutlinedButton(onClick = { openStore(ctx, "com.google.android.apps.healthdata") }, Modifier.fillMaxWidth()) { Text(btnLabel("Установить Health Connect")) }
                }
                Hint("steps_hc_howto", "Как включить в Mi Fitness: Профиль → значок настроек → «Health Connect» (или «Сторонние сервисы») → разрешить запись шагов. " +
                        "В Google Fit: Профиль → Настройки → Health Connect.", Modifier.padding(top = 8.dp), title = "Как включить в Mi Fitness и Google Fit")
            }

            SectionTitle("Датчик шагов телефона")
            Tile {
                val hasSensor = remember { Steps.hasSensor(ctx) }
                Text(
                    if (hasSensor) "Телефон сам считает шаги. DASEIN снимает показания раз в 15 минут — отдельное приложение не нужно. Считается с момента включения."
                    else "В этом телефоне нет аппаратного счётчика шагов — используйте Health Connect.",
                    fontSize = 13.sp,
                )
                if (hasSensor) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                    Text(btnLabel("Считать шаги датчиком"), Modifier.weight(1f))
                    Switch(settings.stepsSensor && sensorOk, { on ->
                        if (on && !sensorOk && Build.VERSION.SDK_INT >= 29) activityLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION)
                        else io { Graph.prefs.update { it.copy(stepsSensor = on) }; Steps.ensureScheduled(ctx); if (on) Steps.sync(ctx) }
                    })
                }
            }
            Hint("steps_both", "Если включены оба источника, за день берётся большее значение. Шаги также можно ввести вручную в «Питание» раздела «Здоровье».", Modifier.padding(vertical = 12.dp), title = "Если источников два")
            HowTo("steps")
            Gap(40.dp)
        }
    }
}

private fun openStore(ctx: android.content.Context, pkg: String) {
    try {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$pkg")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

@Composable
fun SberScreen(nav: NavHostController, settings: AppSettings) {
    val ctx = LocalContext.current
    val extra = LocalExtra.current
    val scope = rememberCoroutineScope()
    var listener by remember { mutableStateOf(false) }
    var sms by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    val txns by observe(emptyList()) { Graph.dao.txns() }
    val accounts by observe(emptyList()) { Graph.dao.accounts() }
    val sberAcc = accounts.firstOrNull { it.name == Sber.ACCOUNT }
    val sberTxns = txns.filter { it.accountId == sberAcc?.id }.take(10)
    OnResume {
        listener = Sber.listenerEnabled(ctx)
        sms = Sber.smsAllowed(ctx)
    }
    val smsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        sms = ok
        if (!ok) Toast.makeText(ctx, "Без разрешения импорт SMS недоступен", Toast.LENGTH_SHORT).show()
    }

    Screen("Сбербанк", onBack = { nav.popBackStack() }) { pad ->
        Column(Modifier.padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIcon(Ic.bank, 34.dp)
                HGap(12.dp)
                Hint("sber_about", "У Сбера нет открытого API для личных финансов, поэтому DASEIN читает уведомления «СберБанк Онлайн» и SMS с номера 900 и сам записывает покупки, переводы и зачисления на счёт «Сбер».", title = "Как это работает")
            }
            SectionTitle("1. Уведомления — новые операции")
            Tile {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(if (listener) "Доступ к уведомлениям есть" else "Нужен доступ к уведомлениям", fontWeight = FontWeight.SemiBold, color = if (listener) extra.ok else MaterialTheme.colorScheme.onSurface)
                        Text("Читаются только уведомления Сбера и SMS от 900. Ничего не отправляется в интернет.", fontSize = 12.sp, color = extra.dim)
                    }
                }
                Gap(6.dp)
                if (!listener) Button(onClick = {
                    try { ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) } catch (_: ActivityNotFoundException) {
                        ctx.startActivity(Intent(Settings.ACTION_SETTINGS))
                    }
                }, Modifier.fillMaxWidth()) { Text(btnLabel("Открыть настройки доступа")) }
                if (!listener) {
                    Gap(6.dp)
                    com.dasein.poryadok.ui.common.RestrictedSettingsHelp("Доступ к уведомлениям") {
                        try { ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) } catch (_: ActivityNotFoundException) {}
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(btnLabel("Записывать операции автоматически"), Modifier.weight(1f))
                    Switch(settings.sberOn, { on -> io { Graph.prefs.update { it.copy(sberOn = on) } } }, enabled = listener)
                }
                Hint("sber_xiaomi", "На Xiaomi/Poco: разрешите DASEIN автозапуск и отключите для него экономию батареи — иначе система может выгружать службу.", title = "Если операции перестали приходить")
            }
            SectionTitle("2. История из SMS 900")
            Tile {
                Text("Загрузить операции из уже полученных SMS от 900. Повторный запуск дублей не создаёт, а неверно распознанные раньше суммы и зарплаты исправит.", fontSize = 13.sp)
                Gap(6.dp)
                if (!sms) OutlinedButton(onClick = { smsLauncher.launch(Manifest.permission.READ_SMS) }, Modifier.fillMaxWidth()) { Text(btnLabel("Разрешить чтение SMS")) }
                else {
                    fun run(days: Int) {
                        importing = true
                        scope.launch {
                            val (seen, added) = Sber.importSms(ctx, days)
                            importing = false
                            Toast.makeText(ctx, "SMS от Сбера: $seen, новых операций: $added, исправлено: ${Sber.fixed}", Toast.LENGTH_LONG).show()
                        }
                    }
                    Button(onClick = { run(90) }, enabled = !importing, modifier = Modifier.fillMaxWidth()) { Text(if (importing) "Загружаю…" else "Загрузить за 90 дней") }
                    OutlinedButton(onClick = { run(0) }, enabled = !importing, modifier = Modifier.fillMaxWidth()) { Text(btnLabel("Перечитать все SMS 900 (за всё время)")) }
                }
            }
            SectionTitle("3. ИИ для непонятных сообщений")
            Tile {
                var auto by remember { mutableStateOf(com.dasein.poryadok.system.SmsAi.autoOn(ctx)) }
                val aiOk = com.dasein.poryadok.system.Ai.enabled(ctx)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(btnLabel("Непонятные SMS и пуши — разбирать ИИ сам"), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            if (aiOk) "Если встроенный разбор не понял сообщение с суммой, оно уходит бесплатной модели (OpenRouter), и операция записывается сама. Выключено — такие сообщения ждут в списке «Не распознано» ниже."
                            else "Нужен бесплатный ключ OpenRouter: «Настройки» → «ИИ-помощник».",
                            fontSize = 12.sp, color = extra.dim, lineHeight = 16.sp,
                        )
                    }
                    androidx.compose.material3.Switch(auto, { auto = it; com.dasein.poryadok.system.SmsAi.setAuto(ctx, it) }, enabled = aiOk)
                }
            }
            UnparsedSms(settings)
            SectionTitle("Последние операции «Сбер»")
            Text("Всего записано: ${settings.sberImported}. Последняя: ${ago(settings.sberLastAt)}", fontSize = 12.sp, color = extra.dim)
            Gap(6.dp)
            if (sberTxns.isEmpty()) Text(btnLabel("Пока нет операций."), color = extra.dim)
            sberTxns.forEach { t ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${Dates.short(t.day)}  ${t.note.removePrefix("Сбер: ")}", Modifier.weight(1f), fontSize = 13.sp, maxLines = 1)
                    Text((if (t.type == 1) "+" else "−") + com.dasein.poryadok.logic.Money.format(t.amount, settings.currency), fontSize = 13.sp, color = if (t.type == 1) extra.ok else MaterialTheme.colorScheme.onSurface)
                }
            }
            Hint("sber_category", "Категория подбирается по названию магазина; её можно поменять в операции. Если какое-то уведомление не распозналось — добавьте операцию вручную.", Modifier.padding(vertical = 12.dp), title = "Категории")
            HowTo("sber")
            Gap(40.dp)
        }
    }
}


/**
 * Шаги по часам за выбранный день: столбики с 0 до 23 часов, нажатие показывает «17:00–18:00 · 1 542 шага»,
 * ниже — итоги: время в движении, расстояние, калории и самый активный час.
 */
@Composable
private fun StepsByHour(today: Long, todayTotal: Int, heightCm: Double?, weightKg: Double, syncedAt: Long, settings: AppSettings) {
    val ctx = LocalContext.current
    val extra = LocalExtra.current
    var day by remember { mutableStateOf(today) }
    val hours by produceState<IntArray?>(null, day, syncedAt) { value = runCatching { Steps.hours(ctx, day) }.getOrNull() ?: IntArray(24) }
    // Поминутные шаги из Health Connect — для расчёта калорий по реальной скорости каждой минуты.
    val minutes by produceState<IntArray?>(null, day, syncedAt) { value = runCatching { Steps.readHcMinutes(ctx, day) }.getOrNull() }
    SectionTitle("По часам")
    Tile {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { day -= 1 }, enabled = day > today - com.dasein.poryadok.logic.StepHours.KEEP + 1) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Предыдущий день")
            }
            Text(
                if (day == today) "Сегодня" else if (day == today - 1) "Вчера" else Dates.full(day),
                Modifier.weight(1f), fontWeight = FontWeight.SemiBold, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            IconButton(onClick = { day += 1 }, enabled = day < today) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Следующий день") }
        }
        val h = hours
        if (h == null) Text(btnLabel("Загружаю…"), color = extra.dim, fontSize = 13.sp)
        else if (h.sum() == 0) Text(
            "За этот день нет разбивки по часам. Она приходит из Health Connect, а с датчика телефона копится с этой версии приложения.",
            color = extra.dim, fontSize = 13.sp, modifier = Modifier.padding(vertical = 12.dp),
        ) else {
            HourlyBarChart(
                h.map { it.toFloat() }, extra.danger, height = 150.dp,
                title = { i -> "%02d:00-%02d:00".format(i, (i + 1) % 24) },
                subtitle = { i -> h[i].toString() + " " + com.dasein.poryadok.logic.plural(h[i], "шаг", "шага", "шагов") },
            )
            val sum = com.dasein.poryadok.logic.StepHours.summary(h, heightCm)
            val total = maxOf(sum.total, if (day == today) todayTotal else 0)
            Row(Modifier.fillMaxWidth().padding(top = 12.dp)) {
                IconStat(Icons.Filled.Schedule, extra.ok, "${sum.activeMinutes / 60} ч ${sum.activeMinutes % 60} мин", "Длительность", Modifier.weight(1f))
                IconStat(Icons.Filled.Place, extra.warn, "%.1f км".format(total * (sum.km / sum.total.coerceAtLeast(1))).replace('.', ','), "Расстояние", Modifier.weight(1f))
                val walk = minutes?.takeIf { it.sum() > 0 }?.let { com.dasein.poryadok.logic.WalkEnergy.byMinutes(it, weightKg, heightCm) }
                // Шаги, которых нет в поминутных данных (датчик телефона), считаются по обычному темпу.
                val rest = (total - (minutes?.sum() ?: 0)).coerceAtLeast(0)
                val kcal = (walk?.kcal ?: 0) + com.dasein.poryadok.logic.Energy.stepsKcal(if (walk != null) rest else total, weightKg, heightCm, settings.walkPace)
                IconStat(Icons.Filled.LocalFireDepartment, extra.danger, "$kcal ккал", "Калории", Modifier.weight(1f))
            }
            if (sum.peakHour >= 0) Text(
                "Самый активный час — %02d:00–%02d:00. Активных часов (от 250 шагов): %d.".format(sum.peakHour, (sum.peakHour + 1) % 24, sum.activeHours),
                fontSize = 12.sp, color = extra.dim, modifier = Modifier.padding(top = 8.dp),
            )
            Text("Нажмите на столбик — появится плашка со временем и числом шагов за час.", fontSize = 11.sp, color = extra.dim, modifier = Modifier.padding(top = 4.dp))
        }
        // Темп и способ расчёта калорий видны всегда — даже если за день нет разбивки по часам.
        WalkPaceBlock(minutes, weightKg, heightCm, settings)
    }
}

/** Темп и скорость ходьбы: откуда берётся расход калорий, разбор минут и выбор обычного темпа. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WalkPaceBlock(minutes: IntArray?, weightKg: Double, heightCm: Double?, settings: AppSettings) {
    val extra = LocalExtra.current
    val w = com.dasein.poryadok.logic.WalkEnergy
    val day = minutes?.takeIf { it.sum() > 0 }?.let { w.byMinutes(it, weightKg, heightCm) }
    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        if (day != null && day.walkMinutes > 0) {
            Text(
                "Средняя скорость ходьбы %.1f км/ч · %d мин ходьбы".format(day.avgKmh, day.walkMinutes).replace('.', ','),
                fontWeight = FontWeight.SemiBold, fontSize = 14.sp,
            )
            Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                HourStat("${day.slow} мин", "медленно\n< 4 км/ч", Modifier.weight(1f))
                HourStat("${day.moderate} мин", "умеренно\n4–5,6 км/ч", Modifier.weight(1f))
                HourStat("${day.brisk} мин", "бодро\n> 5,6 км/ч", Modifier.weight(1f))
            }
        }
        Text(btnLabel("Обычный темп ходьбы"), fontSize = 13.sp, color = extra.dim, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Pill("Авто", settings.walkPaceAuto) { io { Graph.prefs.update { it.copy(walkPaceAuto = true) } } }
            w.PACES.forEach { (kmh, name) ->
                Pill("$name ${"%.1f".format(kmh).replace('.', ',')}", !settings.walkPaceAuto && kotlin.math.abs(settings.walkPace - kmh) < 0.05) {
                    io { Graph.prefs.update { it.copy(walkPace = kmh, walkPaceAuto = false) } }
                }
            }
        }
        Text(
            (if (settings.walkPaceAuto) "Сейчас: %.1f км/ч — определяется сам по минутам ходьбы из Health Connect. ".format(settings.walkPace).replace('.', ',') else "") +
                "Калории считаются по скорости: расход в MET из «Компендиума физической активности» (Ainsworth и соавт.) " +
                "для этой скорости, минус расход покоя, × вес × время. Скорость = шаги в минуту × длина шага (0,415 роста). " +
                "Если есть данные Health Connect по минутам — каждая минута считается по своей скорости, иначе — по обычному темпу.",
            fontSize = 11.sp, color = extra.dim, lineHeight = 15.sp, modifier = Modifier.padding(top = 6.dp),
        )
    }
}

/** Показатель дня с круглой цветной иконкой над значением. */
@Composable
private fun IconStat(icon: androidx.compose.ui.graphics.vector.ImageVector, tint: androidx.compose.ui.graphics.Color, value: String, label: String, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        androidx.compose.foundation.layout.Box(
            Modifier.size(40.dp).clip(androidx.compose.foundation.shape.CircleShape).background(tint.copy(alpha = .15f)),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp)) }
        Text(value, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, modifier = Modifier.padding(top = 6.dp))
        Text(label, fontSize = 12.sp, color = LocalExtra.current.dim)
    }
}

@Composable
private fun HourStat(value: String, label: String, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
        Text(label, fontSize = 12.sp, color = LocalExtra.current.dim, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}


/**
 * «Не распознано»: сообщения банка с суммой, которые встроенный разбор не понял. Отмечаете нужные —
 * и только они уходят в бесплатный ИИ. Результат показывается для проверки, записывается после «Добавить».
 */
@Composable
private fun UnparsedSms(settings: AppSettings) {
    val ctx = LocalContext.current
    val extra = LocalExtra.current
    val scope = rememberCoroutineScope()
    val ver = com.dasein.poryadok.system.SmsAi.version.intValue
    val items = remember(ver) { com.dasein.poryadok.system.SmsAi.list(ctx).sortedByDescending { it.at } }
    if (items.isEmpty()) return
    var picked by remember(ver) { mutableStateOf(items.take(10).map { it.key }.toSet()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var guesses by remember { mutableStateOf<List<com.dasein.poryadok.system.SmsAi.Guess>?>(null) }
    var keep by remember { mutableStateOf<Set<String>>(emptySet()) }
    val aiOn = remember { com.dasein.poryadok.system.Ai.enabled(ctx) }
    SectionTitle("Не распознано · ${items.size}")
    Text(
        "Сообщения с суммой, которые встроенный разбор не понял. Отметьте нужные и нажмите «Разобрать с ИИ» — в интернет уйдут только отмеченные тексты.",
        fontSize = 12.sp, color = extra.dim,
    )
    Gap(6.dp)
    val g = guesses
    if (g == null) {
        items.take(30).forEach { it0 ->
            val on = it0.key in picked
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { picked = if (on) picked - it0.key else picked + it0.key }.padding(vertical = 6.dp),
                verticalAlignment = Alignment.Top,
            ) {
                androidx.compose.material3.Checkbox(on, { picked = if (on) picked - it0.key else picked + it0.key })
                Column(Modifier.weight(1f)) {
                    Text(ago(it0.at), fontSize = 11.sp, color = extra.dim)
                    Text(it0.text, fontSize = 13.sp, maxLines = 4)
                }
            }
        }
        error?.let { Text(it, color = extra.danger, fontSize = 12.sp) }
        if (!aiOn) Text("Нужен бесплатный ключ ИИ: «Настройки» → «ИИ-помощник».", fontSize = 12.sp, color = extra.dim)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
            Button(enabled = aiOn && picked.isNotEmpty() && !busy, onClick = {
                busy = true; error = null
                scope.launch {
                    runCatching { com.dasein.poryadok.system.SmsAi.ask(ctx, items.filter { it.key in picked }.take(25)) }
                        .onSuccess { r -> guesses = r; keep = r.filter { it.kind != "skip" && it.amount > 0 }.map { it.item.key }.toSet() }
                        .onFailure { error = it.message }
                    busy = false
                }
            }) { com.dasein.poryadok.ui.common.AiLabel("Разобрать с ИИ (${picked.size})", busy) }
            OutlinedButton(enabled = picked.isNotEmpty(), onClick = { com.dasein.poryadok.system.SmsAi.dismiss(ctx, picked) }) { Text(btnLabel("Скрыть")) }
        }
    } else {
        Text("Проверьте, что получилось, и снимите галочки с лишнего:", fontSize = 13.sp)
        g.forEach { x ->
            val op = x.kind == "expense" || x.kind == "income"
            val on = x.item.key in keep
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
                androidx.compose.material3.Checkbox(on && op, { if (op) keep = if (on) keep - x.item.key else keep + x.item.key }, enabled = op)
                Column(Modifier.weight(1f)) {
                    Text(
                        if (!op) "Не операция — будет скрыто"
                        else (if (x.kind == "income") "+" else "−") + com.dasein.poryadok.logic.Money.format(x.amount, settings.currency) +
                            "  ${x.merchant}" + (x.category?.let { " · $it" } ?: ""),
                        fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = if (!op) extra.dim else if (x.kind == "income") extra.ok else MaterialTheme.colorScheme.onSurface,
                    )
                    Text(x.item.text, fontSize = 12.sp, color = extra.dim, maxLines = 3)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
            Button(onClick = {
                scope.launch {
                    val n = com.dasein.poryadok.system.SmsAi.apply(ctx, g.filter { it.item.key in keep || (it.kind != "expense" && it.kind != "income") }
                        .map { if (it.item.key in keep) it else it.copy(kind = "skip") })
                    guesses = null
                    Toast.makeText(ctx, "Добавлено операций: $n", Toast.LENGTH_LONG).show()
                }
            }) { Text(btnLabel("Добавить отмеченные")) }
            OutlinedButton(onClick = { guesses = null }) { Text(btnLabel("Назад")) }
        }
    }
}
