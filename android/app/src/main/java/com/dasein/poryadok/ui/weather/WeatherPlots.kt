package com.dasein.poryadok.ui.weather

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dasein.poryadok.logic.*
import com.dasein.poryadok.ui.common.*
import com.dasein.poryadok.ui.theme.LocalExtra
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.Color

private val dateFormat = DateTimeFormatter.ofPattern("EEE, d MMM", Locale("ru"))
private fun dateLabel(iso: String) = LocalDate.parse(iso.take(10)).format(dateFormat)
private fun decimal(value: Double) = "%.1f".format(Locale("ru"), value)
private fun duration(day: WeatherDay): String? = runCatching {
    val minutes = java.time.Duration.between(LocalDateTime.parse(day.sunrise), LocalDateTime.parse(day.sunset)).toMinutes()
    if (minutes > 0) "${minutes / 60} ч ${minutes % 60} мин" else null
}.getOrNull()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WeatherSheet(onClose: () -> Unit, content: @Composable (() -> Unit) -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    AppSheet(onDismissRequest = onClose, sheetState = state) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            content { scope.launch { state.hide(); if (!state.isVisible) onClose() } }
            Gap(20.dp)
        }
    }
}

@Composable
private fun Facts(items: List<Pair<String, String>>) {
    items.chunked(2).forEach { pair ->
        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            pair.forEach { (name, value) ->
                Column(Modifier.weight(1f)) {
                    Text(name, fontSize = 12.sp, color = LocalExtra.current.dim)
                    Text(value, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
internal fun ForecastSheet(data: WeatherData, index: Int, hourly: Boolean, close: () -> Unit) {
    val count = if (hourly) data.hours.size else data.days.size
    if (count == 0) return
    WeatherSheet(close) { hide ->
        val pager = rememberPagerState(initialPage = index.coerceIn(0, count - 1)) { count }
        SheetHeader(if (hourly) "По часам" else "По дням", hide)
        HorizontalPager(pager, Modifier.fillMaxWidth().animateContentSize(), verticalAlignment = Alignment.Top) { i ->
            val h = data.hours.getOrNull(i).takeIf { hourly }
            val d = data.days.getOrNull(i).takeUnless { hourly }
            val code = h?.code ?: d!!.code
            val title = if (h != null) dateLabel(h.time) + " · " + h.time.substringAfter('T').take(5)
                else dateLabel(d!!.date)
            val temp = if (h != null) WeatherLogic.temp(h.temp)
                else "${WeatherLogic.temp(d!!.tMin)} … ${WeatherLogic.temp(d.tMax)}"
            Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    WeatherIcon(code, h?.isDay ?: true, 44.dp)
                    HGap(10.dp)
                    Column {
                        Text(title, fontWeight = FontWeight.Bold)
                        Text("$temp · ${WeatherLogic.describe(code)}", fontSize = 15.sp)
                    }
                }
                Gap(8.dp)
                Facts(buildList {
                    h?.feels?.let { add("Ощущается как" to WeatherLogic.temp(it)) }
                    add("Шанс осадков" to "${h?.pop ?: d!!.pop}%")
                    (h?.precipMm ?: d?.precipMm)?.let { add("Осадки" to "${decimal(it)} мм") }
                    h?.humidity?.let { add("Влажность" to "$it%") }
                    (h?.windMs ?: d?.windMs)?.let { add((if (hourly) "Ветер" else "Макс. ветер") to "${decimal(it)} м/с") }
                    h?.gustMs?.let { add("Порывы" to "${decimal(it)} м/с") }
                    h?.cloud?.let { add("Облачность" to "$it%") }
                    h?.pressureHpa?.let { add("Давление" to "${WeatherLogic.mmHg(it)} мм рт. ст.") }
                    h?.visibilityM?.let { add("Видимость" to "${decimal(it / 1000)} км") }
                    (h?.uv ?: d?.uv)?.let { add("УФ-индекс" to decimal(it)) }
                    if (d != null) {
                        duration(d)?.let { add("Световой день" to it) }
                        if ('T' in d.sunrise) add("Восход" to d.sunrise.substringAfter('T').take(5))
                        if ('T' in d.sunset) add("Закат" to d.sunset.substringAfter('T').take(5))
                    }
                })
            }
        }
        val scope = rememberCoroutineScope()
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(enabled = pager.currentPage > 0, onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } }) { Text("‹ Назад") }
            Text("${pager.currentPage + 1} / $count", color = LocalExtra.current.dim)
            TextButton(enabled = pager.currentPage < count - 1, onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } }) { Text("Вперёд ›") }
        }
    }
}

private data class Sample(val label: String, val date: String, val main: Double?, val second: Double?, val rain: Double?, val detail: String)

private fun WeatherHour.value(metric: String): Double? = when (metric) {
    "Ветер" -> windMs
    "Осадки" -> precipMm
    "Влажность" -> humidity?.toDouble()
    "Облачность" -> cloud?.toDouble()
    "Давление" -> pressureHpa?.let { WeatherLogic.mmHg(it).toDouble() }
    "УФ" -> uv
    "Видимость" -> visibilityM?.div(1000)
    else -> temp
}

private fun WeatherDay.value(metric: String) = when (metric) {
    "Ветер" -> windMs
    "Осадки" -> precipMm
    else -> tMax
}

@Composable
internal fun WeatherPlots(
    data: WeatherData, history: Boolean, expanded: Boolean = false,
    initial: String = "Температура", initialDays: Int = 30, close: () -> Unit = {},
) {
    var period by remember { mutableIntStateOf(initialDays) }
    var metric by remember { mutableStateOf(initial) }
    var show by remember { mutableStateOf(false) }
    val title = if (history) "История погоды" else "Ближайшие 24 часа"
    if (expanded) SheetHeader(title, close) else SectionTitle(title)
    if (history) Segments(listOf(7 to "Неделя", 30 to "30 дней", 90 to "90 дней"), period, { period = it })
    val options = listOf("Температура", "Осадки", "Ветер") +
        if (history) emptyList() else listOf("Влажность", "Давление", "Облачность", "УФ", "Видимость")
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { name -> Pill(name, metric == name) { metric = name } }
    }
    val unit = when (metric) {
        "Ветер" -> " м/с"
        "Осадки" -> " мм"
        "Давление" -> " мм рт. ст."
        "Температура" -> "°"
        "Влажность", "Облачность" -> "%"
        "Видимость" -> " км"
        else -> ""
    }
    fun display(v: Double) = if (metric in listOf("Давление", "Влажность", "Облачность")) "${v.roundToInt()}$unit" else decimal(v) + unit
    val temp = metric == "Температура"
    val days = remember(data, period, history) {
        if (!history || data.history.isEmpty()) emptyList() else {
            val end = data.days.firstOrNull()?.let { LocalDate.parse(it.date).minusDays(1) } ?: LocalDate.parse(data.history.last().date)
            (period - 1 downTo 0).map { end.minusDays(it.toLong()) }
        }
    }
    val past = remember(days, data.history) {
        val byDate = data.history.associateBy { it.date }
        days.map { byDate[it.toString()] }
    }
    val points = remember(data, metric, days) {
        if (history) days.mapIndexed { i, day ->
            val d = past[i]
            Sample("%02d.%02d".format(day.dayOfMonth, day.monthValue), day.format(dateFormat), d?.value(metric),
                d?.tMin.takeIf { temp }, d?.precipMm.takeIf { temp },
                if (d == null) "Нет данных" else "${WeatherLogic.temp(d.tMin)} … ${WeatherLogic.temp(d.tMax)} · ${decimal(d.precipMm)} мм · ${decimal(d.windMs)} м/с")
        } else data.hours.map { h ->
            val time = h.time.substringAfter('T').take(5)
            Sample(time, dateLabel(h.time) + " · " + time, h.value(metric),
                if (temp) h.feels else if (metric == "Ветер") h.gustMs else null,
                h.pop.toDouble().takeIf { temp || metric == "Осадки" },
                "${WeatherLogic.describe(h.code)} · осадки ${h.pop}%" + (h.precipMm?.let { " · ${decimal(it)} мм" } ?: ""))
        }
    }
    val valid = points.mapNotNull { it.main }
    if (valid.isEmpty()) {
        Tile { Text("Нет данных за этот период. Обновите прогноз.", color = LocalExtra.current.dim) }
        return
    }
    val colors = plotColors()
    val main = when (metric) { "Осадки" -> colors[0]; "Ветер" -> colors[2]; else -> colors[1] }
    val values = past.filterNotNull()
    val average = valid.average()
    Tile(padding = 12.dp) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (history) "${points.first().label} – ${points.last().label} · ${values.size} из $period дн." else metric,
                    fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Text((if (history && temp) "Средний максимум " else "Среднее ") + display(average),
                    fontSize = 12.sp, color = LocalExtra.current.dim)
            }
            if (!expanded) TextButton(onClick = { show = true }) { Text("Развернуть") }
        }
        if (expanded && points.size > 9) Text("Свайп для прокрутки · удерживайте для выбора точки", fontSize = 12.sp, color = LocalExtra.current.dim)
        val secondName = when {
            temp && history -> "Мин."
            temp -> "Ощущается"
            else -> "Порывы"
        }
        val zoom = remember(points, expanded, metric) {
            ChartZoom().apply {
                startAtEnd = history
                visibleFraction = if (expanded) 9f / points.size else 1f
            }
        }
        val index = zoom.selected.takeIf { it in points.indices } ?: if (history) points.indexOfLast { it.main != null } else 0
        val point = points[index]
        val secondary = if (metric == "Ветер") colors[1] else colors[0]
        val bar = colors[2]
        WeatherGraph(points, zoom, index, average, main, secondary, bar, expanded, history)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("━ " + (if (history && temp) "Макс." else metric), color = main, fontSize = 12.sp)
            if (points.any { it.second != null }) Text("━ $secondName", color = secondary, fontSize = 12.sp)
            if (points.any { it.rain != null }) Text(if (history) "▮ Осадки, мм" else "▮ Шанс, %", color = bar, fontSize = 12.sp)
        }
        Gap(8.dp)
        Text(point.date + (point.main?.let { "  ·  " + display(it) } ?: ""), fontWeight = FontWeight.Bold)
        Text(point.detail, fontSize = 13.sp)
        point.second?.let { Text("$secondName " + display(it), fontSize = 13.sp, color = secondary) }
        point.main?.let {
            val diff = it - average
            Text("От среднего за период " + (if (diff > .05) "+" else "") + decimal(diff) + unit,
                fontSize = 12.sp, color = LocalExtra.current.dim)
        }
        if (history) {
            Gap(8.dp)
            val hot = values.maxBy { it.tMax }
            val cold = values.minBy { it.tMin }
            Facts(listOf(
                "Теплее всего" to "${WeatherLogic.temp(hot.tMax)} · ${dateLabel(hot.date)}",
                "Холоднее всего" to "${WeatherLogic.temp(cold.tMin)} · ${dateLabel(cold.date)}",
                "Всего осадков" to "${decimal(values.sumOf { it.precipMm })} мм",
                "Дней с осадками" to "${values.count { it.precipMm > 0 }} из ${values.size}",
                "Макс. ветер" to "${decimal(values.maxOf { it.windMs })} м/с",
                "Средний минимум" to "${decimal(values.map { it.tMin }.average())}°",
            ))
        }
    }
    if (history && !expanded) {
        Gap(8.dp)
        ActivityMap(days.map { it.toEpochDay() }, points.map { it.main }, emptyList(),
            "$metric · яркость по величине показателя", main) { i -> points[i].detail }
    }
    if (show) WeatherSheet({ show = false }) { hide -> WeatherPlots(data, history, true, metric, period, hide) }
}

@Composable
private fun WeatherGraph(
    points: List<Sample>, zoom: ChartZoom, selected: Int, mean: Double,
    main: Color, second: Color,
    bar: Color, expanded: Boolean, history: Boolean,
) {
    val dim = LocalExtra.current.dim
    val meter = rememberTextMeasurer()
    val axis = TextStyle(fontSize = 10.sp, color = dim)
    val left = with(LocalDensity.current) { 40.dp.toPx() }
    val right = with(LocalDensity.current) { 16.dp.toPx() }
    val values = points.flatMap { listOfNotNull(it.main, it.second) }
    val low = values.min()
    val high = values.max()
    val mid = (low + high) / 2
    val span = (high - low).coerceAtLeast(1.0)
    val maxRain = if (history) points.mapNotNull { it.rain }.maxOrNull()?.coerceAtLeast(.1) ?: 1.0 else 100.0
    val rain = points.any { it.rain != null }
    Canvas(Modifier.fillMaxWidth().height(if (expanded) 268.dp else 184.dp)
        .chartGestures(zoom, points, left, (points.size / 3f).coerceAtLeast(1f), right) { pos ->
            ((pos.x - left + zoom.shift) / (zoom.width * zoom.scale) * points.size).toInt().coerceIn(points.indices)
        }) {
        val top = 14.dp.toPx()
        val base = size.height - 25.dp.toPx()
        val bottom = if (rain) base - 42.dp.toPx() else base
        val slot = zoom.width * zoom.scale / points.size
        fun x(i: Int) = zoom.x(left, (i + .5f) / points.size)
        fun y(value: Double) = top + (bottom - top) * (.5f - ((value - mid) / span).toFloat())
        for (v in listOf(high, mid, low).distinct()) {
            val yy = y(v)
            drawLine(dim.copy(alpha = .16f), Offset(left, yy), Offset(size.width - right, yy))
            val label = meter.measure(if (span < 3) decimal(v) else v.roundToInt().toString(), axis)
            drawText(label, topLeft = Offset(left - label.size.width - 4.dp.toPx(), yy - label.size.height / 2f))
        }
        drawLine(dim, Offset(left, y(mean)), Offset(size.width - right, y(mean)), 1.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f)))
        if (rain) {
            val label = meter.measure(if (history && points.none { (it.rain ?: 0.0) > 0 }) "0" else if (history) decimal(maxRain) else "100%", axis)
            drawText(label, topLeft = Offset(left - label.size.width - 4.dp.toPx(), base - 36.dp.toPx()))
        }
        val step = ceil((meter.measure("00.00", axis).size.width + 12.dp.toPx()) / slot).toInt().coerceAtLeast(1)
        clipRect(left - 2.dp.toPx(), 0f, size.width - right + 2.dp.toPx(), base + 2.dp.toPx()) {
            points.forEachIndexed { i, p ->
                val px = x(i)
                if (px < left - slot || px > left + zoom.width + slot) return@forEachIndexed
                val previous = points.getOrNull(i - 1)
                p.rain?.let {
                    val h = 32.dp.toPx() * (it / maxRain).toFloat()
                    drawRect(bar.copy(alpha = .65f), Offset(px - slot * .28f, base - h), Size(slot * .56f, h))
                }
                fun segment(v: Double?, prev: Double?, color: Color) {
                    if (v == null) return
                    val at = Offset(px, y(v))
                    if (prev != null) drawLine(color, Offset(x(i - 1), y(prev)), at, 1.7.dp.toPx())
                    if (i == selected || slot > 14.dp.toPx() || prev == null) drawCircle(color,
                        if (i == selected) 4.dp.toPx() else 2.dp.toPx(), at)
                }
                segment(p.second, previous?.second, second)
                segment(p.main, previous?.main, main)
                if (i == selected) drawLine(dim.copy(alpha = .6f), Offset(px, 0f), Offset(px, base), 1.dp.toPx())
            }
        }
        var last = -1000f
        points.forEachIndexed { i, p ->
            val px = x(i)
            if (i % step == 0 && px in left..(left + zoom.width)) {
                val label = meter.measure(p.label, axis)
                val start = (px - label.size.width / 2).coerceAtMost(size.width - label.size.width)
                if (start > last) {
                    drawText(label, topLeft = Offset(start, base + 5.dp.toPx()))
                    last = start + label.size.width + 3.dp.toPx()
                }
            }
        }
    }
}
