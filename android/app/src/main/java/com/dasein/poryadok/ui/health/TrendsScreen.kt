@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.dasein.poryadok.ui.health

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.dasein.poryadok.ui.common.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import com.dasein.poryadok.ui.common.FitText
import com.dasein.poryadok.ui.common.LocalMotion
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.dasein.poryadok.data.BodyMetric
import com.dasein.poryadok.data.BodyProfile
import com.dasein.poryadok.logic.BodyComp
import com.dasein.poryadok.logic.Dates
import com.dasein.poryadok.logic.Person
import com.dasein.poryadok.logic.Scale
import com.dasein.poryadok.logic.Trends
import com.dasein.poryadok.ui.Routes
import com.dasein.poryadok.ui.common.ChartZoom
import com.dasein.poryadok.ui.common.DatePickDialog
import com.dasein.poryadok.ui.common.FieldButton
import com.dasein.poryadok.ui.common.Gap
import com.dasein.poryadok.ui.common.Glyph
import com.dasein.poryadok.ui.common.HGap
import com.dasein.poryadok.ui.common.HowTo
import com.dasein.poryadok.ui.common.OutlinedButton
import com.dasein.poryadok.ui.common.Button
import com.dasein.poryadok.ui.common.Pill
import com.dasein.poryadok.ui.common.Screen
import com.dasein.poryadok.ui.common.Segments
import com.dasein.poryadok.ui.common.Text
import com.dasein.poryadok.ui.common.TextButton
import com.dasein.poryadok.ui.common.Tile
import com.dasein.poryadok.ui.common.btnLabel
import com.dasein.poryadok.ui.common.chartBubble
import com.dasein.poryadok.ui.common.trendArea
import com.dasein.poryadok.ui.common.plotColors
import com.dasein.poryadok.ui.common.chartGestures
import com.dasein.poryadok.ui.common.rememberChartZoom
import com.dasein.poryadok.ui.theme.LocalExtra
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Date
import kotlin.math.abs
import kotlin.math.ceil

internal fun BodyMetric.trendInput() = Trends.Input(
    day, at, Calendar.getInstance().apply { timeInMillis = at }.get(Calendar.HOUR_OF_DAY), reading(),
    fatKg, muscleRate, proteinKg, waterKg, heartRate, cardiacIndex,
)

/** Крупная картинка показателя — из тех же фирменных значков, что и список показателей. */
private fun trendIcon(key: String) = when (key) {
    "weight" -> "bodym/00"
    "bmi" -> "train/28"
    "fat" -> "bodym/02"
    "fatKg" -> "bodym/03"
    "muscleRate" -> "sport/12"
    "muscleKg" -> "train/05"
    "skeletal", "skeletalKg" -> "bodym/07"
    "bone" -> "train/16"
    "protein", "proteinKg" -> "train/25"
    "water", "waterKg" -> "train/26"
    "subcut", "obesity" -> "bodym/06"
    "visceral" -> "sport/32"
    "metaAge" -> "bodym/08"
    "bmr" -> "train/15"
    "lean" -> "sport/25"
    "heartRate" -> "train/34"
    else -> "train/11"
}

/** Дата цифрами: диапазон периода должен помещаться между стрелками. */
private fun numeric(day: Long) = Dates.day(day).let { "%02d.%02d.%02d".format(it.dayOfMonth, it.monthValue, it.year % 100) }

private fun withUnit(v: Double, m: Trends.Metric) = fmt(v, m.decimals) + if (m.unit.isBlank()) "" else " " + m.unit

/** «↓ 0,3» — изменение; меньше половины последнего знака считаем нулём. */
private fun arrow(d: Double, decimals: Int): String {
    val tiny = abs(d) < if (decimals == 0) .5 else if (decimals == 1) .05 else .005
    return if (tiny) "0" else fmt(abs(d), decimals) + if (d < 0) " ↓" else " ↑"
}

@Composable
private fun changeColor(d: Double?, goodDown: Boolean?): Color {
    val extra = LocalExtra.current
    if (d == null || goodDown == null || abs(d) < .05) return MaterialTheme.colorScheme.onSurface
    return if ((d < 0) == goodDown) extra.ok else extra.warn
}

/** Целевой вес — тот же, что в карточке «Цель похудения». */
@Composable
private fun targetWeight(profile: BodyProfile, current: Double?): Double {
    val ctx = LocalContext.current
    val v = WeightGoal.version.intValue
    return remember(profile, current, v) { WeightGoal.get(ctx, profile, current).target }
}

/** «Измерительные дни» и «Предыдущее изменение» — шапка графика. */
@Composable
private fun TrendSummary(days: Int, last: Trends.Input?, prev: Trends.Input?, m: Trends.Metric, p: Person, onInfo: (() -> Unit)? = null) {
    val extra = LocalExtra.current
    val delta = if (last != null && prev != null) {
        val a = Trends.value(m.key, prev, p); val b = Trends.value(m.key, last, p)
        if (a != null && b != null) b - a else null
    } else null
    Row(Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f)) {
            Text("Измерительные дни", fontSize = 12.sp, color = extra.dim, maxLines = 1)
            Text(days.toString(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        }
        Column(Modifier.weight(1.2f), horizontalAlignment = Alignment.End) {
            Text(
                btnLabel("Предыдущее изменение") + if (onInfo != null) "  ⓘ" else "", fontSize = 12.sp, color = extra.dim, maxLines = 1,
                modifier = if (onInfo != null) Modifier.clickable(onClick = onInfo) else Modifier,
            )
            Text(delta?.let { arrow(it, m.decimals) } ?: "—", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, color = changeColor(delta, m.goodDown))
            if (delta != null && prev != null) Text("к " + TIME.format(Date(prev.at)), fontSize = 10.sp, color = extra.dim, maxLines = 1)
        }
    }
}

/**
 * Линия по датам: ось значений справа, пунктир на каждую дату, кружки-точки, пунктир цели.
 * С [zoom] — масштаб двумя пальцами, листание одним, касание показывает значение, двойное касание — весь период.
 */
@Composable
internal fun TrendLineChart(
    points: List<Pair<Long, Double>>,
    window: LongRange,
    m: Trends.Metric,
    modifier: Modifier,
    target: Double? = null,
    zoom: ChartZoom? = null,
) {
    val color = plotColors().first()
    val extra = LocalExtra.current
    val onSurface = MaterialTheme.colorScheme.onSurface
    val surface = MaterialTheme.colorScheme.surface
    val card = extra.card
    val measurer = rememberTextMeasurer()
    val labelStyle = TextStyle(fontSize = 10.sp, color = extra.dim)
    val valueStyle = TextStyle(fontSize = 10.sp, color = onSurface)

    val z = zoom ?: remember { ChartZoom() }
    val span = (window.last - window.first).coerceAtLeast(1L).toInt()
    val density = LocalDensity.current
    val leftPx = with(density) { 14.dp.toPx() }
    val gestures = if (zoom == null) Modifier else Modifier.chartGestures(z, points to window, leftPx, (span / 3f).coerceAtLeast(3f), with(density) { 52.dp.toPx() }) { o ->
        if (points.isEmpty()) -1
        else points.indices.minBy { i -> abs(z.x(leftPx, (points[i].first - window.first) / span.toFloat()) - o.x) }
    }
    Canvas(modifier.then(gestures)) {
        val top = (if (zoom == null) 16.dp else 42.dp).toPx(); val bottom = 31.dp.toPx(); val axisW = 40.dp.toPx(); val inset = 12.dp.toPx()
        val w = size.width - leftPx - axisW - inset
        val h = size.height - top - bottom
        val plotRight = size.width - axisW
        if (zoom == null) z.width = w.coerceAtLeast(1f)
        fun x(day: Long) = z.x(leftPx, (day - window.first) / span.toFloat())
        val visible = points.indices.filter { x(points[it].first) in 0f..plotRight }.ifEmpty { points.indices.toList() }
        // Шкала значений — по видимым точкам; цель включается, только если она недалеко и не сплющит график.
        var lo = visible.minOfOrNull { points[it].second } ?: target ?: 0.0
        var hi = visible.maxOfOrNull { points[it].second } ?: target ?: 1.0
        val reach = maxOf(hi - lo, if (m.decimals == 0) 5.0 else 2.0) * 2.5
        val showTarget = target != null && target >= lo - reach && target <= hi + reach
        if (showTarget) { lo = minOf(lo, target!!); hi = maxOf(hi, target) }
        val minSpan = if (m.decimals == 2) .2 else if (m.decimals == 0) 4.0 else 1.0
        if (hi - lo < minSpan) { val mid = (hi + lo) / 2; lo = mid - minSpan / 2; hi = mid + minSpan / 2 }
        val pad = (hi - lo) * .12
        lo -= pad; hi += pad
        fun y(v: Double) = top + h - ((v - lo) / (hi - lo) * h).toFloat()
        val axisDecimals = if (m.decimals == 2) 2 else if (hi - lo >= 8) 0 else 1
        for (k in 0..4) {
            val v = lo + (hi - lo) * k / 4
            drawLine(extra.line, Offset(0f, y(v)), Offset(plotRight, y(v)), 1f)
            val t = measurer.measure(fmt(v, axisDecimals), labelStyle)
            drawText(t, topLeft = Offset(size.width - t.size.width, y(v) - t.size.height / 2))
        }
        // Пунктир и подпись на даты: на каждую, если помещаются, иначе через равные промежутки от конца периода.
        val sample = measurer.measure("28 сент.", labelStyle).size.width
        val perDay = w * z.scale / span
        val step = ceil((sample + 8.dp.toPx()) / perDay).toLong().coerceAtLeast(1L)
        var d = window.last
        // Подписи идут справа налево; та, что наехала бы на соседнюю, пропускается.
        var taken = Float.MAX_VALUE
        while (d >= window.first) {
            val px = x(d)
            if (px >= -sample && px <= plotRight) {
                if (px >= 0f && z.selected < 0) drawLine(extra.line, Offset(px, top), Offset(px, top + h), 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 7f)))
                val s = Dates.short(d)
                val t = measurer.measure(s, labelStyle)
                val left = (px - t.size.width / 2).coerceIn(0f, plotRight - t.size.width)
                if (left + t.size.width + 4.dp.toPx() <= taken &&
                    (z.selected < 0 || abs(px - z.cursorX) > 61.dp.toPx())) {
                    drawText(t, topLeft = Offset(left, top + h + 4.dp.toPx()))
                    taken = left
                }
            }
            d -= step
        }
        if (target != null) {
            val text = "цель " + fmt(target, 1)
            val t = measurer.measure(text, labelStyle.copy(color = extra.ok))
            if (showTarget) {
                drawLine(extra.ok, Offset(0f, y(target)), Offset(plotRight, y(target)), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f)))
                drawText(t, topLeft = Offset(2f, (y(target) - t.size.height - 2f).coerceAtLeast(0f)))
            } else drawText(t, topLeft = Offset(2f, if (target < lo) top + h - t.size.height else 0f))
        }
        if (points.isEmpty()) {
            val t = measurer.measure("Нет замеров за этот период", labelStyle.copy(fontSize = 13.sp))
            drawText(t, topLeft = Offset((plotRight - t.size.width) / 2, top + h / 2 - t.size.height / 2))
            return@Canvas
        }
        val roomy = visible.size < 2 || (x(points[visible.last()].first) - x(points[visible.first()].first)) / (visible.size - 1) > 26.dp.toPx()
        clipRect(0f, 0f, plotRight, size.height) {
            trendArea(points.map { Offset(x(it.first), y(it.second)) }, top + h, color)
            visible.forEach { i ->
                if (i == z.selected || !roomy && i != points.lastIndex) return@forEach
                val c = Offset(x(points[i].first), y(points[i].second))
                val r = 3.dp.toPx()
                drawCircle(card, r, c)
                drawCircle(color, r, c, style = Stroke(2.dp.toPx()))
            }
        }
        if (zoom != null && visible.size <= 8) visible.forEach { i ->
            if (i == z.selected) return@forEach
            val t = measurer.measure(fmt(points[i].second, m.decimals), valueStyle)
            drawText(t, topLeft = Offset((x(points[i].first) - t.size.width / 2).coerceIn(0f, plotRight - t.size.width), (y(points[i].second) - t.size.height - 6f).coerceAtLeast(0f)))
        }
        val sel = z.selected
        if (sel in points.indices) {
            val c = Offset(x(points[sel].first), y(points[sel].second))
            chartBubble(measurer, "${Dates.short(points[sel].first)} · ${withUnit(points[sel].second, m)}", c, onSurface, surface, z, top + h, color) { i ->
                points.getOrNull(i)?.let { Dates.short(it.first) }.orEmpty()
            }
        }
    }
}

/** Плашка «Тенденции» во вкладке «Вес»: последняя неделя замеров. Нажатие открывает подробный раздел. */
@Composable
fun TrendsCard(readings: List<BodyMetric>, profile: BodyProfile, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val extra = LocalExtra.current
    val p = Person(profile.male, profile.heightCm, profile.age)
    val inputs = remember(readings) { readings.map { it.trendInput() } }
    val m = Trends.metric("weight")
    val window = Trends.window(Trends.Period.WEEK, inputs.lastOrNull()?.day ?: Dates.today(), 0)
    val points = Trends.daily(m.key, inputs, p).filter { it.first in window }
    val (last, prev) = Trends.lastTwo(m.key, inputs, p, window)
    val target = targetWeight(profile, readings.lastOrNull()?.weight)
    Tile(modifier, onClick = onClick, padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Glyph("ui:stats", 22.dp)
            HGap(10.dp)
            Text("Тенденции", fontWeight = FontWeight.SemiBold, fontSize = 16.sp, modifier = Modifier.weight(1f))
            Text("Вес · неделя  ›", fontSize = 12.sp, color = extra.dim)
        }
        if (inputs.isEmpty()) Text("Добавьте взвешивание — здесь появится график.", fontSize = 12.sp, color = extra.dim, modifier = Modifier.padding(top = 8.dp))
        else {
            Gap(8.dp)
            TrendSummary(points.size, last, prev, m, p)
            Gap(6.dp)
            TrendLineChart(points, window, m, Modifier.fillMaxWidth().height(150.dp), target = target)
        }
    }
}

private val PERIODS = listOf(Trends.Period.WEEK to "Неделя", Trends.Period.MONTH to "Месяц", Trends.Period.YEAR to "Год", Trends.Period.CUSTOM to "Свои")

/** Раздел «Тенденции»: период, график с масштабом, карусель показателей, шкала нормы и пояснение. */
@Composable
fun TrendsScreen(nav: NavHostController) {
    val data = rememberBodyData()
    val extra = LocalExtra.current
    val p = data.person
    val inputs = remember(data.readings) { data.readings.map { it.trendInput() } }
    val anchor = inputs.lastOrNull()?.day ?: Dates.today()
    // Период, время суток, свои даты и показатель запоминаются: при следующем входе всё как было.
    val ctx = androidx.compose.ui.platform.LocalContext.current
    fun saved(k: String, d: String) = com.dasein.poryadok.ui.common.UiState.str(ctx, "trend_$k", d)
    var period by rememberSaveable { mutableStateOf(runCatching { Trends.Period.valueOf(saved("period", "WEEK")) }.getOrDefault(Trends.Period.WEEK)) }
    var shift by rememberSaveable { mutableIntStateOf(0) }
    var part by rememberSaveable { mutableStateOf(runCatching { Trends.DayPart.valueOf(saved("part", "ALL")) }.getOrDefault(Trends.DayPart.ALL)) }
    var key by rememberSaveable { mutableStateOf(saved("key", "weight")) }
    var from by rememberSaveable { mutableStateOf(saved("from", "").toLongOrNull() ?: (Dates.today() - 29)) }
    var to by rememberSaveable { mutableStateOf(saved("to", "").toLongOrNull() ?: Dates.today()) }
    androidx.compose.runtime.LaunchedEffect(period, part, key, from, to) {
        val u = com.dasein.poryadok.ui.common.UiState
        u.setStr(ctx, "trend_period", period.name); u.setStr(ctx, "trend_part", part.name); u.setStr(ctx, "trend_key", key)
        u.setStr(ctx, "trend_from", from.toString()); u.setStr(ctx, "trend_to", to.toString())
    }
    var pick by remember { mutableIntStateOf(0) }
    var all by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf(false) }
    var history by rememberSaveable { mutableStateOf(false) }

    val metrics = remember(inputs, p) { Trends.available(inputs, p) }
    val m = metrics.firstOrNull { it.key == key } ?: metrics.first()
    if (history) {
        TrendHistory(nav, inputs, p, m) { history = false }
        return
    }
    val window = Trends.window(period, anchor, shift, from, to)
    val points = Trends.daily(m.key, inputs, p, part).filter { it.first in window }
    val (last, prev) = Trends.lastTwo(m.key, inputs, p, window, part)
    val target = if (m.key == "weight") targetWeight(data.profile, data.readings.lastOrNull()?.weight) else null
    val zoom = rememberChartZoom(listOf(m.key, window.first, window.last, part))
    val maxZoom = ((window.last - window.first) / 3f).coerceAtLeast(3f)
    fun zoomBy(f: Float) {
        zoom.select(-1)
        // Увеличиваем от правого края видимой части — там последние замеры.
        val right = (zoom.shift + zoom.width) / zoom.scale
        zoom.scale = (zoom.scale * f).coerceIn(1f, maxZoom)
        zoom.shift = right * zoom.scale - zoom.width
        zoom.clamp()
    }
    // Стрелка «назад» гаснет, когда раньше замеров нет.
    val older = inputs.isNotEmpty() && inputs.first().day < window.first

    Screen("Тенденции", onBack = { nav.popBackStack() }, actions = {
        TextButton(onClick = { all = true }) { Text(btnLabel("Показатели")) }
    }) { pad ->
        if (inputs.isEmpty()) {
            Box(Modifier.padding(pad).fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                Text("Взвешиваний пока нет — добавьте вес или импортируйте замер.", color = extra.dim, textAlign = TextAlign.Center)
            }
            return@Screen
        }
        Column(Modifier.padding(pad).fillMaxSize()) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    Segments(PERIODS, period, { period = it; shift = 0 })
                    if (period == Trends.Period.CUSTOM) Row(Modifier.padding(top = 8.dp)) {
                        FieldButton("С", Dates.full(from), Modifier.weight(1f)) { pick = 1 }
                        HGap(8.dp)
                        FieldButton("По", Dates.full(to), Modifier.weight(1f)) { pick = 2 }
                    }
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { shift++ }, enabled = older) { Text("‹", fontSize = 22.sp) }
                        Text(
                            "${numeric(window.first)} – ${numeric(window.last)}", Modifier.weight(1f),
                            fontSize = 13.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 1,
                        )
                        TextButton(onClick = { shift-- }, enabled = shift > 0) { Text("›", fontSize = 22.sp) }
                        Pill(part.label, part != Trends.DayPart.ALL) { part = Trends.DayPart.entries[(part.ordinal + 1) % Trends.DayPart.entries.size] }
                    }
                    Tile(padding = 12.dp) {
                        TrendSummary(points.size, last, prev, m, p) { info = true }
                        Gap(8.dp)
                        TrendLineChart(points, window, m, Modifier.fillMaxWidth().height(250.dp), target = target, zoom = zoom)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Ведите пальцем по графику. Два пальца — масштаб и сдвиг", Modifier.weight(1f), fontSize = 11.sp, color = extra.dim)
                            TextButton(modifier = Modifier.size(42.dp), onClick = { zoomBy(1 / 1.6f) }) { Text("−", fontSize = 17.sp) }
                            TextButton(modifier = Modifier.size(42.dp), onClick = { zoomBy(1.6f) }) { Text("+", fontSize = 17.sp) }
                        }
                    }
                }
                Gap(10.dp)
                MetricCarousel(metrics, m.key, { key = it }) { metric ->
                    remember(metric, inputs, p, window, part) {
                        val (recent, earlier) = Trends.lastTwo(metric.key, inputs, p, window, part)
                        val v = recent?.let { Trends.value(metric.key, it, p) }
                        val old = earlier?.let { Trends.value(metric.key, it, p) }
                        MetricSummary(v, if (v != null && old != null) v - old else null,
                            Trends.daily(metric.key, inputs, p, part).filter { it.first in window }.map { it.second })
                    }
                }
                Column(Modifier.padding(horizontal = 16.dp)) {
                    Gap(10.dp)
                    val value = last?.let { Trends.value(m.key, it, p) }
                    val scale = last?.let { Trends.scale(m.key, it, p) }
                    Tile(padding = 12.dp) {
                        when {
                            value == null -> Text("За этот период значения нет.", fontSize = 13.sp, color = extra.dim)
                            scale == null -> Text("Для этого показателя нет общей нормы — следите за динамикой.", fontSize = 13.sp, color = extra.dim)
                            else -> RangeBar(scale, value, m.decimals)
                        }
                    }
                    Gap(10.dp)
                    AnalysisCard(m, last ?: inputs.last(), value, scale, p)
                    val t = BodyComp.trend(points, window.first, window.last)
                    if (t != null) {
                        Gap(10.dp)
                        PeriodStats(t, m)
                    }
                    HowTo("weight_trend")
                    Gap(12.dp)
                }
            }
            Button(onClick = { history = true }, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) { Text(btnLabel("Исторические записи")) }
        }
    }
    if (all) AlertDialog(
        onDismissRequest = { all = false },
        title = { Text("Показатели") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    metrics.forEach { x -> Pill(x.title, x.key == m.key) { key = x.key; all = false } }
                }
            }
        },
        confirmButton = { TextButton(onClick = { all = false }) { Text(btnLabel("Закрыть")) } },
    )
    if (info) AlertDialog(
        onDismissRequest = { info = false },
        title = { Text("Предыдущее изменение") },
        text = { Text("Разница между последним замером выбранного периода и замером перед ним. «Измерительные дни» — сколько дней периода есть значения; на графике берётся последний замер каждого дня.") },
        confirmButton = { TextButton(onClick = { info = false }) { Text(btnLabel("Понятно")) } },
    )
    if (pick == 1) DatePickDialog(from, { pick = 0 }, { it?.let { d -> from = d; shift = 0 } }, allowClear = false)
    if (pick == 2) DatePickDialog(to, { pick = 0 }, { it?.let { d -> to = d; shift = 0 } }, allowClear = false)
}

/** Карточки показателей: свайп влево-вправо меняет показатель, соседние выглядывают по краям. */
private data class MetricSummary(val value: Double?, val delta: Double?, val values: List<Double>)

@Composable
internal fun MetricBadge(icon: String, size: androidx.compose.ui.unit.Dp) {
    val ink = MaterialTheme.colorScheme.onSurface
    val accent = MaterialTheme.colorScheme.primary
    val bg = lerp(ink, accent, .52f)
    Box(Modifier.size(size).clip(RoundedCornerShape(size * .34f)).background(bg.copy(alpha = .11f)),
        contentAlignment = Alignment.Center) {
        Glyph(icon, size * .68f, badge = false)
    }
}

@Composable
internal fun MetricTile(metric: Trends.Metric, value: Double?, delta: Double?, values: List<Double>,
    active: Boolean, onClick: () -> Unit) {
    val extra = LocalExtra.current
    val scheme = MaterialTheme.colorScheme
    val tint = lerp(scheme.onSurface, scheme.primary, .70f)
    Tile(padding = 0.dp, caps = false, onClick = onClick) {
        Column(Modifier.fillMaxWidth().background(androidx.compose.ui.graphics.Brush.linearGradient(
            listOf(tint.copy(if (active) .095f else .025f), Color.Transparent, tint.copy(.035f))))
            .padding(horizontal = 14.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MetricBadge(trendIcon(metric.key), 32.dp)
                Spacer(Modifier.size(9.dp))
                Text(metric.title, Modifier.weight(1f), fontSize = 14.sp, lineHeight = 16.sp,
                    fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (active) Box(Modifier.size(6.dp).clip(RoundedCornerShape(3.dp)).background(tint))
            }
            Gap(8.dp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    FitText(value?.let { withUnit(it, metric) } ?: "—", Modifier.fillMaxWidth(),
                        fontWeight = FontWeight.SemiBold, fontSize = 29.sp, color = scheme.onSurface)
                    Text(delta?.let { arrow(it, metric.decimals) } ?: "Нет сравнения",
                        color = extra.dim, fontSize = 11.sp, maxLines = 1)
                }
                if (values.size > 1) Canvas(Modifier.fillMaxWidth(.34f).height(40.dp)) {
                    val low = values.min()
                    val range = values.max() - low
                    val pts = values.mapIndexed { i, v ->
                        val level = if (range == 0.0) .5f else ((v - low) / range).toFloat()
                        Offset((size.width - 4.dp.toPx()) * i / values.lastIndex,
                            size.height * (.80f - level * .66f))
                    }
                    trendArea(pts, size.height, tint)
                    drawCircle(tint, 3.dp.toPx(), pts.last())
                }
            }
        }
    }
}

@Composable
private fun MetricCarousel(metrics: List<Trends.Metric>, selected: String, onSelect: (String) -> Unit, summary: @Composable (Trends.Metric) -> MetricSummary) {
    val motion = LocalMotion.current
    val scope = rememberCoroutineScope()
    val keys = metrics.map { it.key }
    val pager = rememberPagerState(initialPage = keys.indexOf(selected).coerceAtLeast(0)) { metrics.size }
    // Показатель выбрали списком (или список дополнился после загрузки) — прокручиваем к нему.
    LaunchedEffect(selected, keys) {
        val i = keys.indexOf(selected)
        if (i >= 0 && i != pager.currentPage) pager.scrollToPage(i)
    }
    // Свайп закончился — выбираем показатель, на котором остановились.
    LaunchedEffect(pager, keys) {
        snapshotFlow { pager.settledPage }.drop(1).collect { i -> keys.getOrNull(i)?.let(onSelect) }
    }
    HorizontalPager(pager, Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 44.dp), pageSpacing = 10.dp) { i ->
        val metric = metrics[i]
        val data = summary(metric)
        Box(Modifier.graphicsLayer {
            val distance = abs(pager.currentPage - i + pager.currentPageOffsetFraction).coerceIn(0f, 1f)
            if (motion) {
                scaleY = 1f - .09f * distance
                alpha = 1f - .25f * distance
            }
        }) {
            MetricTile(metric, data.value, data.delta, data.values, i == pager.currentPage) {
                scope.launch { if (motion) pager.animateScrollToPage(i) else pager.scrollToPage(i) }
            }
        }
    }
}

/** Цветная шкала нормы: границы сверху, названия зон снизу, треугольник — где вы сейчас. */
@Composable
private fun RangeBar(scale: Scale, value: Double, decimals: Int) {
    val extra = LocalExtra.current
    val marker = MaterialTheme.colorScheme.onSurface
    val b = scale.bounds
    val width = (if (b.size > 1) (b.last() - b.first()) / (b.size - 1) else abs(b.first()) * .2).coerceAtLeast(.1)
    val edges = listOf(b.first() - width) + b + listOf(b.last() + width)
    val n = scale.labels.size
    val zone = scale.zone(value)
    // Границы с поправкой на округление (например, 100,5) подписываем без неё.
    val boundDecimals = if (decimals == 0) 0 else decimals
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth()) {
            Box(Modifier.weight(.5f))
            b.forEach { Text(fmt(it, boundDecimals), Modifier.weight(1f), fontSize = 11.sp, color = extra.dim, textAlign = TextAlign.Center, maxLines = 1) }
            Box(Modifier.weight(.5f))
        }
        Canvas(Modifier.fillMaxWidth().padding(top = 2.dp).height(24.dp)) {
            val segW = size.width / n
            val h = 10.dp.toPx()
            for (i in 0 until n) {
                drawRect(toneColor(scale.tones[i]), Offset(i * segW + 1f, 0f), androidx.compose.ui.geometry.Size(segW - 2f, h))
            }
            val frac = ((value - edges[zone]) / (edges[zone + 1] - edges[zone])).coerceIn(0.03, 0.97)
            val x = ((zone + frac) * segW).toFloat()
            val tri = Path().apply { moveTo(x, h + 1f); lineTo(x - 7.dp.toPx(), size.height); lineTo(x + 7.dp.toPx(), size.height); close() }
            drawPath(tri, marker)
        }
        Row(Modifier.fillMaxWidth()) {
            scale.labels.forEachIndexed { i, l ->
                Text(
                    l, Modifier.weight(1f), fontSize = 11.sp, textAlign = TextAlign.Center, maxLines = 2, lineHeight = 13.sp,
                    color = if (i == zone) toneColor(scale.tones[i]) else extra.dim, fontWeight = if (i == zone) FontWeight.Bold else FontWeight.Normal,
                )
            }
        }
    }
}

@Composable
private fun AnalysisCard(m: Trends.Metric, input: Trends.Input, value: Double?, scale: Scale?, p: Person) {
    val extra = LocalExtra.current
    Tile(padding = 14.dp) {
        Text("Индикаторный анализ", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
        Box(
            Modifier.fillMaxWidth().padding(vertical = 10.dp).height(150.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.primary.copy(.075f)),
            contentAlignment = Alignment.Center,
        ) { Glyph(trendIcon(m.key), 118.dp, badge = false) }
        if (value != null && scale != null) {
            val zone = scale.zone(value)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 8.dp)) {
                Text(withUnit(value, m), fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                StatusChip(scale.labels[zone], scale.tones[zone])
            }
        }
        Text(Trends.about(m.key, input, p), fontSize = 13.sp, color = extra.dim)
    }
}

@Composable
private fun PeriodStats(t: BodyComp.Trend, m: Trends.Metric) {
    val extra = LocalExtra.current
    @Composable
    fun Cell(value: String, label: String, modifier: Modifier, end: Boolean = false, color: Color = MaterialTheme.colorScheme.onSurface) {
        Column(modifier, horizontalAlignment = if (end) Alignment.End else Alignment.Start) {
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, color = color, maxLines = 1)
            Text(label, fontSize = 12.sp, color = extra.dim, maxLines = 1)
        }
    }
    Tile(padding = 14.dp) {
        Row(Modifier.fillMaxWidth()) {
            Cell(fmt(t.avg, m.decimals), "Среднее", Modifier.weight(1f))
            Cell(arrow(t.change, m.decimals), "Изменение", Modifier.weight(1f), end = true, color = changeColor(t.change, m.goodDown))
        }
        Row(Modifier.fillMaxWidth().padding(top = 10.dp)) {
            Cell(fmt(t.max.second, m.decimals), "Максимум · ${Dates.short(t.max.first)}", Modifier.weight(1f))
            Cell(fmt(t.min.second, m.decimals), "Минимум · ${Dates.short(t.min.first)}", Modifier.weight(1f), end = true)
        }
    }
}

/** Все записи выбранного показателя, новые сверху. Нажатие открывает подробности взвешивания. */
@Composable
private fun TrendHistory(nav: NavHostController, inputs: List<Trends.Input>, p: Person, m: Trends.Metric, onBack: () -> Unit) {
    val extra = LocalExtra.current
    BackHandler(onBack = onBack)
    val rows = inputs.mapNotNull { i -> Trends.value(m.key, i, p)?.let { i to it } }
    Screen("Исторические записи", onBack = onBack) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp)) {
            item { Text(m.title + if (m.unit.isBlank()) "" else ", " + m.unit, fontSize = 13.sp, color = extra.dim, modifier = Modifier.padding(bottom = 8.dp)) }
            items(rows.indices.reversed().toList()) { n ->
                val (i, v) = rows[n]
                val delta = rows.getOrNull(n - 1)?.let { v - it.second }
                val scale = Trends.scale(m.key, i, p)
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { nav.navigate(Routes.bodyDetail(i.at)) }.padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(TIME.format(Date(i.at)), fontSize = 14.sp)
                        scale?.let { Text(it.labels[it.zone(v)], fontSize = 12.sp, color = toneColor(it.tones[it.zone(v)])) }
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(withUnit(v, m), fontWeight = FontWeight.SemiBold)
                        delta?.let { Text(arrow(it, m.decimals), fontSize = 12.sp, color = changeColor(it, m.goodDown)) }
                    }
                }
            }
        }
    }
}
