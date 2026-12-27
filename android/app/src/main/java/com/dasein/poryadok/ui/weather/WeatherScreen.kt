package com.dasein.poryadok.ui.weather

import androidx.compose.ui.graphics.Color

import com.dasein.poryadok.ui.common.MotionMessage
import android.Manifest
import com.dasein.poryadok.ui.common.btnLabel
import com.dasein.poryadok.ui.common.HowTo
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.repeatOnLifecycle
import com.dasein.poryadok.logic.WeatherHour
import kotlinx.coroutines.delay
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.dasein.poryadok.ui.common.AlertDialog
import com.dasein.poryadok.ui.common.Button
import androidx.compose.material3.MaterialTheme
import com.dasein.poryadok.ui.common.OutlinedButton
import com.dasein.poryadok.ui.common.Text
import com.dasein.poryadok.ui.common.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.dasein.poryadok.logic.WeatherData
import com.dasein.poryadok.logic.WeatherLogic
import com.dasein.poryadok.system.EclipseWeather
import com.dasein.poryadok.system.Weather
import com.dasein.poryadok.system.WeatherIcons
import com.dasein.poryadok.ui.Routes
import com.dasein.poryadok.ui.common.Gap
import com.dasein.poryadok.ui.common.HGap
import com.dasein.poryadok.ui.common.Screen
import com.dasein.poryadok.ui.common.SectionTitle
import com.dasein.poryadok.ui.common.TextInput
import com.dasein.poryadok.ui.common.Tile
import com.dasein.poryadok.ui.theme.LocalExtra
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun WeatherIcon(code: Int, isDay: Boolean, size: Dp, darkBackground: Boolean = LocalExtra.current.dark) {
    val bmp = if (com.dasein.poryadok.ui.common.isEclipse) {
        remember(code, isDay, darkBackground) {
            EclipseWeather.render(code, isDay, 192, darkBackground).asImageBitmap()
        }
    } else {
        val tone = com.dasein.poryadok.ui.common.iconTone(onPlate = false)
        remember(code, isDay, tone) {
            com.dasein.poryadok.ui.common.IconTint.apply(WeatherIcons.render(code, isDay, 160), tone).asImageBitmap()
        }
    }
    Image(bmp, WeatherLogic.describe(code), Modifier.size(size))
}

/** Прогноз из кэша и его обновление, если он устарел. */
@Composable
private fun rememberWeather(): Pair<WeatherData?, String?> {
    val ctx = LocalContext.current
    val live by Weather.data.collectAsState()
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        val c = Weather.cached(ctx)
        if (Weather.isStale(c)) error = Weather.refresh(ctx)
    }
    return (live ?: Weather.cached(ctx)) to error
}

/** Плашка погоды на «Главном»: температура, небо, ветер и давление. Нажатие — подробный прогноз. */
@Composable
fun WeatherTile(nav: NavHostController) {
    val extra = LocalExtra.current
    val (w, error) = rememberWeather()
    Gap(8.dp)
    Tile(onClick = { nav.navigate(Routes.WEATHER) }, padding = 12.dp) {
        if (w == null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                WeatherIcon(2, true, 36.dp)
                HGap(10.dp)
                Column(Modifier.weight(1f)) {
                    Text(btnLabel("Погода"), fontWeight = FontWeight.SemiBold)
                    Text(error ?: "Загружаем прогноз…", fontSize = 12.sp, color = extra.dim)
                }
                Text(btnLabel("›"), fontSize = 22.sp, color = extra.dim)
            }
            return@Tile
        }
        val n = w.now
        val today = w.days.firstOrNull()
        Row(verticalAlignment = Alignment.CenterVertically) {
            WeatherIcon(n.code, n.isDay, 44.dp)
            HGap(10.dp)
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(WeatherLogic.temp(n.temp), fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    HGap(8.dp)
                    Text(WeatherLogic.describe(n.code), fontSize = 14.sp, modifier = Modifier.padding(bottom = 4.dp))
                }
                Text(
                    listOfNotNull(
                        w.place.takeIf { it.isNotBlank() },
                        today?.let { "${WeatherLogic.temp(it.tMin)}…${WeatherLogic.temp(it.tMax)}" },
                        "ощущается ${WeatherLogic.temp(n.feels)}",
                    ).joinToString(" · "),
                    fontSize = 12.sp, color = extra.dim, maxLines = 1,
                )
                Text(
                    "Ветер ${n.windMs.roundToInt()} м/с ${WeatherLogic.windName(n.windDir)} · ${WeatherLogic.mmHg(n.pressureHpa)} мм рт. ст. · влажность ${n.humidity}%",
                    fontSize = 12.sp, color = extra.dim, maxLines = 1,
                )
                val rain = WeatherLogic.precipToday(w.hours, today?.date ?: LocalDate.now().toString())
                if (rain.isNotBlank()) Text(
                    rain, fontSize = 12.sp, fontWeight = FontWeight.Medium,
                    color = if (rain.startsWith("Без")) extra.dim else MaterialTheme.colorScheme.primary, maxLines = 2,
                )
            }
            Text(btnLabel("›"), fontSize = 22.sp, color = extra.dim)
        }
    }
}

private fun hm(iso: String) = iso.substringAfter('T').take(5)

private fun dayName(iso: String): String {
    val d = runCatching { LocalDate.parse(iso) }.getOrNull() ?: return iso
    val today = LocalDate.now()
    return when (d) {
        today -> "Сегодня"
        today.plusDays(1) -> "Завтра"
        else -> d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale("ru")).replaceFirstChar { it.uppercase() } + ", " + d.dayOfMonth
    }
}

/** Экран погоды: сейчас, по часам, на неделю, где вы находитесь или в выбранном городе. */
@Composable
fun WeatherScreen(nav: NavHostController) {
    val ctx = LocalContext.current
    val extra = LocalExtra.current
    val scope = rememberCoroutineScope()
    val live by Weather.data.collectAsState()
    var request by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val busy = request != null
    var error by remember { mutableStateOf<String?>(null) }
    var pickCity by remember { mutableStateOf(false) }
    var manual by remember { mutableStateOf(Weather.manualPlace(ctx)) }
    val scroll = rememberScrollState()
    val threshold = with(LocalDensity.current) { 215.dp.roundToPx() }
    val compact by remember(scroll, threshold) { derivedStateOf { scroll.value > threshold } }
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    fun reload() {
        request?.cancel()
        error = null
        val next = scope.launch(start = kotlinx.coroutines.CoroutineStart.LAZY) {
            try { error = Weather.refresh(ctx) }
            finally { if (request === coroutineContext[kotlinx.coroutines.Job]) request = null }
        }
        request = next
        next.start()
    }
    val askLocation = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (Weather.hasLocationPermission(ctx)) {
            Weather.setManualPlace(ctx, null)
            manual = null
            reload()
        } else error = "Нет доступа к местоположению. Можно выбрать город вручную."
    }
    fun locate() {
        if (Weather.hasLocationPermission(ctx)) {
            Weather.setManualPlace(ctx, null)
            manual = null
            reload()
        } else askLocation.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION))
    }
    LaunchedEffect(Unit) { if (manual == null && !Weather.hasLocationPermission(ctx)) locate() }
    LaunchedEffect(owner, manual) {
        owner.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
            while (true) {
                if (request == null && !pickCity && (manual != null || Weather.hasLocationPermission(ctx)) &&
                    Weather.isStale(Weather.cached(ctx), 10)) reload()
                delay(60_000)
            }
        }
    }
    val w = live ?: Weather.cached(ctx)
    var selected by remember(w) { mutableStateOf<WeatherHour?>(null) }
    Screen(
        if (compact && w != null) "${WeatherLogic.temp(w.now.temp)} · ${WeatherLogic.describe(w.now.code)}" else "Погода",
        onBack = { nav.popBackStack(); Unit },
        actions = { TextButton(onClick = { reload() }) { Text("Обновить") } },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(scroll).padding(horizontal = 16.dp)) {
            if (w != null) {
                WeatherCover(w, scroll)
                val stamp = remember(w.fetchedAt) {
                    java.text.SimpleDateFormat("dd.MM в HH:mm", Locale("ru")).format(java.util.Date(w.fetchedAt))
                }
                Text((if (manual != null) "Выбранный город" else "По геолокации") + if (busy) " · обновляем…" else " · обновлено $stamp",
                    fontSize = 12.sp, color = extra.dim, modifier = Modifier.padding(top = 8.dp))
            } else {
                Tile { Text(if (busy) "Загружаем прогноз…" else "Для прогноза укажите город или разрешите геолокацию.", color = extra.dim) }
            }
            MotionMessage(error) { Text(it, color = extra.warn, fontSize = 13.sp, modifier = Modifier.padding(vertical = 6.dp)) }
            WeatherActions(::locate) { pickCity = true }
            if (w == null) return@Column
            val n = w.now
            val today = w.days.firstOrNull()
            val rain = WeatherLogic.precipToday(w.hours, today?.date ?: LocalDate.now().toString())
            val advice = WeatherLogic.advice(n, today)
            if (rain.isNotBlank() || advice.isNotBlank()) Tile {
                if (rain.isNotBlank()) Text(rain, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                if (advice.isNotBlank()) Text(advice, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 4.dp))
            }
            if (w.hours.isNotEmpty()) {
                SectionTitle("По часам")
                val hourScroll = androidx.compose.runtime.key(w.lat, w.lon) { rememberScrollState() }
                Row(Modifier.horizontalScroll(hourScroll), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    w.hours.forEach { h ->
                        Tile(Modifier.width(74.dp), onClick = { selected = h }, padding = 8.dp, caps = false) {
                            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(hm(h.time), fontSize = 12.sp, color = extra.dim)
                                WeatherIcon(h.code, h.isDay, 34.dp)
                                Text(WeatherLogic.temp(h.temp), fontWeight = FontWeight.SemiBold)
                                Text("${h.pop}%", fontSize = 12.sp, color = if (h.pop >= 40) MaterialTheme.colorScheme.primary else extra.dim)
                            }
                        }
                    }
                }
                if (w.hours.size > 1) {
                    Gap(8.dp)
                    HourChart(w.hours)
                }
            }
            if (w.days.isNotEmpty()) {
                SectionTitle("По дням")
                DayRanges(w)
            }
            SectionTitle("Условия")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Metric(Modifier.weight(1f), "Ветер · ${WeatherLogic.windName(n.windDir)}", "${n.windMs.roundToInt()} м/с", "Порывы до ${n.gustMs.roundToInt()} м/с")
                Metric(Modifier.weight(1f), "Давление", "${WeatherLogic.mmHg(n.pressureHpa)} мм рт. ст.", "${n.pressureHpa.roundToInt()} гПа")
            }
            Gap(8.dp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Metric(Modifier.weight(1f), "Влажность", "${n.humidity}%")
                Metric(Modifier.weight(1f), "Облачность", "${n.cloud}%")
            }
            today?.let { d ->
                Gap(8.dp)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Metric(Modifier.weight(1f), "Осадки за день", "${d.pop}%", "${"%.1f".format(d.precipMm)} мм")
                    Metric(Modifier.weight(1f), "УФ-индекс", "%.1f".format(d.uv), when {
                        d.uv >= 8 -> "Очень высокий"
                        d.uv >= 6 -> "Высокий"
                        d.uv >= 3 -> "Умеренный"
                        else -> "Низкий"
                    })
                }
                Gap(8.dp)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Metric(Modifier.weight(1f), "Восход", hm(d.sunrise).takeIf { ':' in it } ?: "—")
                    Metric(Modifier.weight(1f), "Закат", hm(d.sunset).takeIf { ':' in it } ?: "—")
                }
            }
            if (w.history.isNotEmpty()) WeatherHistory(w)
            Text("Прогноз Open-Meteo · Время указано для места прогноза. Фоновое обновление раз в час.",
                fontSize = 11.sp, color = extra.dim, modifier = Modifier.padding(vertical = 16.dp))
            HowTo("weather")
        }
    }
    selected?.let { h ->
        AlertDialog(
            onDismissRequest = { selected = null },
            title = { Text("${dayName(h.time.substringBefore('T'))} · ${hm(h.time)}") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        WeatherIcon(h.code, h.isDay, 48.dp)
                        HGap(10.dp)
                        Text("${WeatherLogic.temp(h.temp)} · ${WeatherLogic.describe(h.code)}", fontWeight = FontWeight.Medium)
                    }
                    h.feels?.let { Param("Ощущается как", WeatherLogic.temp(it), null) }
                    Param("Осадки", "${h.pop}%", h.precipMm?.let { "%.1f мм".format(it) })
                    h.windMs?.let { Param("Ветер", "${it.roundToInt()} м/с", h.gustMs?.let { gust -> "Порывы до ${gust.roundToInt()} м/с" }) }
                    h.humidity?.let { Param("Влажность", "$it%", null) }
                    h.cloud?.let { Param("Облачность", "$it%", null) }
                }
            },
            confirmButton = { TextButton(onClick = { selected = null }) { Text(btnLabel("Закрыть")) } },
        )
    }
    if (pickCity) CityDialog(onDismiss = { pickCity = false }) { p ->
        Weather.setManualPlace(ctx, p)
        manual = p
        pickCity = false
        reload()
    }
}

@Composable
private fun Metric(modifier: Modifier, title: String, value: String, detail: String? = null) {
    Tile(modifier, padding = 12.dp) {
        Text(title, fontSize = 13.sp, color = LocalExtra.current.dim)
        Text(value, fontSize = 19.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(vertical = 3.dp))
        if (detail != null) Text(detail, fontSize = 12.sp, color = LocalExtra.current.dim)
    }
}

@Composable
private fun HourChart(hours: List<WeatherHour>) {
    val accent = MaterialTheme.colorScheme.primary
    val water = MaterialTheme.colorScheme.tertiary
    val dim = LocalExtra.current.dim
    val low = hours.minOf { it.temp }
    val high = hours.maxOf { it.temp }
    val ticks = (0..4).map { (hours.lastIndex * it / 4f).roundToInt() }.distinct()
    Tile(padding = 12.dp) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Температура", fontSize = 13.sp, color = dim)
            Text("${WeatherLogic.temp(low)} … ${WeatherLogic.temp(high)}", fontSize = 13.sp, color = accent)
        }
        Gap(8.dp)
        Canvas(Modifier.fillMaxWidth().padding(horizontal = 15.dp).height(104.dp)) {
            val bottom = size.height * .64f
            val step = size.width / hours.lastIndex
            val points = hours.mapIndexed { i, h ->
                val t = if (high == low) .5f else ((h.temp - low) / (high - low)).toFloat()
                Offset(step * i, bottom * (.9f - .8f * t))
            }
            ticks.forEach { i ->
                drawLine(dim.copy(alpha = .14f), Offset(i * step, 0f), Offset(i * step, size.height), 1.dp.toPx())
            }
            val curve = Path().apply {
                moveTo(0f, points.first().y)
                points.zipWithNext { a, b ->
                    val mid = (a.x + b.x) / 2f
                    cubicTo(mid, a.y, mid, b.y, b.x, b.y)
                }
            }
            drawPath(curve, accent, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
            curve.lineTo(size.width, bottom)
            curve.lineTo(0f, bottom)
            curve.close()
            drawPath(curve, Brush.verticalGradient(listOf(accent.copy(alpha = .22f), accent.copy(alpha = 0f)), endY = bottom))
            ticks.forEach { drawCircle(accent, 3.dp.toPx(), points[it]) }
            val width = minOf(step * .55f, 6.dp.toPx())
            hours.forEachIndexed { i, h ->
                val base = Offset(i * step, size.height - width / 2f)
                val height = size.height * .28f
                drawLine(water.copy(alpha = .10f), base, base - Offset(0f, height), width, StrokeCap.Round)
                if (h.pop > 0) drawLine(water, base, base - Offset(0f, height * h.pop.coerceAtMost(100) / 100f), width, StrokeCap.Round)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 5.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            ticks.forEach { Text(hm(hours[it].time), fontSize = 11.sp, color = dim) }
        }
        Text("Вероятность осадков до ${hours.maxOf { it.pop }}%", fontSize = 13.sp, color = water,
            modifier = Modifier.padding(top = 5.dp))
    }
}

@Composable
private fun DayRanges(data: WeatherData) {
    val accent = MaterialTheme.colorScheme.primary
    val dim = LocalExtra.current.dim
    val min = data.days.minOf { it.tMin }
    val span = (data.days.maxOf { it.tMax } - min).coerceAtLeast(.1)
    Tile(padding = 12.dp) {
        data.days.forEach { d ->
            Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.width(80.dp)) {
                    Text(dayName(d.date), fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    Text("${d.windMs.roundToInt()} м/с", fontSize = 11.sp, color = dim)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    WeatherIcon(d.code, true, 26.dp)
                    Text("${d.pop}%", fontSize = 11.sp, color = if (d.pop >= 40) accent else dim)
                }
                Text(WeatherLogic.temp(d.tMin), Modifier.padding(start = 10.dp), fontSize = 14.sp, color = dim)
                Canvas(Modifier.weight(1f).padding(horizontal = 10.dp).height(6.dp)) {
                    val y = size.height / 2
                    val left = size.width * ((d.tMin - min) / span).toFloat()
                    val right = size.width * ((d.tMax - min) / span).toFloat()
                    drawLine(dim.copy(alpha = .16f), Offset(0f, y), Offset(size.width, y), size.height, StrokeCap.Round)
                    drawLine(accent, Offset(left, y), Offset(right, y), size.height, StrokeCap.Round)
                }
                Text(WeatherLogic.temp(d.tMax), fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun Param(title: String, value: String, sub: String?) {
    val extra = LocalExtra.current
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), color = extra.dim)
        Column(horizontalAlignment = Alignment.End) {
            Text(value, fontWeight = FontWeight.SemiBold)
            if (sub != null) Text(sub, fontSize = 11.sp, color = extra.dim)
        }
    }
}

@Composable
private fun CityDialog(onDismiss: () -> Unit, onPick: (WeatherLogic.Place) -> Unit) {
    val extra = LocalExtra.current
    val scope = rememberCoroutineScope()
    var q by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<WeatherLogic.Place>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(btnLabel("Город")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                TextInput(q, { q = it }, "Название города")
                Gap(6.dp)
                Button(onClick = { searching = true; scope.launch { results = Weather.searchPlaces(q); searching = false } }, enabled = q.isNotBlank()) {
                    Text(if (searching) "Ищем…" else "Найти")
                }
                results.forEach { p ->
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { onPick(p) }.padding(vertical = 8.dp, horizontal = 4.dp)) {
                        Text(p.name, fontWeight = FontWeight.Medium)
                        Text(listOf(p.region, p.country).filter { it.isNotBlank() }.joinToString(", "), fontSize = 12.sp, color = extra.dim)
                    }
                }
                if (!searching && results.isEmpty() && q.isNotBlank()) Text(btnLabel("Введите название и нажмите «Найти»"), fontSize = 12.sp, color = extra.dim)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(btnLabel("Закрыть")) } },
    )
}

@Composable
internal fun WeatherActions(locate: () -> Unit, choose: () -> Unit) {
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        val stacked = maxWidth.value < 334f * LocalDensity.current.fontScale
        val buttons: @Composable (Modifier) -> Unit = { width ->
            OutlinedButton(onClick = locate, modifier = width) { Text(btnLabel("Где я сейчас")) }
            OutlinedButton(onClick = choose, modifier = width) { Text(btnLabel("Выбрать город")) }
        }
        if (stacked) Column { buttons(Modifier.fillMaxWidth()) }
        else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            buttons(Modifier.weight(1f))
        }
    }
}

@Composable
internal fun WeatherHistory(data: WeatherData) {
    val past = data.history
    var metric by remember { mutableStateOf(0) }
    val end = java.time.LocalDate.parse(data.days.firstOrNull()?.date ?: past.last().date).toEpochDay() -
        if (data.days.isEmpty()) 0 else 1
    val days = (end - 29..end).toList()
    val records = past.associateBy { java.time.LocalDate.parse(it.date).toEpochDay() }
    SectionTitle("Погода за 30 дней")
    val colors = MaterialTheme.colorScheme
    val pill = RoundedCornerShape(24.dp)
    Row(Modifier.fillMaxWidth().background(colors.surfaceVariant, pill).padding(3.dp)) {
        listOf("°C", "Осадки", "Ветер").forEachIndexed { index, name ->
            val selected = index == metric
            Box(Modifier.weight(1f).clip(pill)
                .background(if (selected) colors.primary else Color.Transparent)
                .selectable(selected, role = Role.Tab) { metric = index }
                .heightIn(min = 44.dp), contentAlignment = Alignment.Center) {
                Text(name, fontSize = 13.sp, color = if (selected) colors.onPrimary else colors.onSurfaceVariant)
            }
        }
    }
    Gap(10.dp)
    val values = days.map { day -> records[day]?.let {
        when (metric) { 0 -> it.tMax; 1 -> it.precipMm; else -> it.windMs }
    } }
    val label = listOf("Максимум температуры", "Сумма осадков", "Максимум ветра")[metric]
    val unit = listOf("°", " мм", " м/с")[metric]
    fun format(n: Double) = "%.1f".format(n) + unit
    val valid = values.filterNotNull()
    if (valid.isEmpty()) return
    com.dasein.poryadok.ui.common.ActivityMap(days, values, listOf(
        "Среднее" to format(valid.average()),
        "Пик" to format(valid.max()),
        "Всего осадков" to "%.1f мм".format(past.sumOf { it.precipMm }),
        "С осадками" to "${past.count { it.precipMm > 0 }} из ${past.size}",
    ), "$label · ярче дни с большим значением. Данные модели Open-Meteo за ${past.size} из 30 полных дней.",
        listOf(Color(0xFFE59345), Color(0xFF509DE2), Color(0xFF48AD99))[metric]) { i ->
        val d = records.getValue(days[i])
        "${WeatherLogic.temp(d.tMin)}…${WeatherLogic.temp(d.tMax)} · ${"%.1f".format(d.precipMm)} мм · ${"%.1f".format(d.windMs)} м/с"
    }
}
