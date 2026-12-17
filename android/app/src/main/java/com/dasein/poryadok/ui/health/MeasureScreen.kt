package com.dasein.poryadok.ui.health

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.dasein.poryadok.ui.common.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.dasein.poryadok.Graph
import com.dasein.poryadok.data.BodyProfile
import com.dasein.poryadok.data.Measurement
import com.dasein.poryadok.logic.Dates
import com.dasein.poryadok.logic.NutritionPlan
import com.dasein.poryadok.ui.common.Button
import com.dasein.poryadok.ui.common.DatePickDialog
import com.dasein.poryadok.ui.common.Empty
import com.dasein.poryadok.ui.common.FieldButton
import com.dasein.poryadok.ui.common.FitText
import com.dasein.poryadok.ui.common.FoldTile
import com.dasein.poryadok.ui.common.Gap
import com.dasein.poryadok.ui.common.Hint
import com.dasein.poryadok.ui.common.Ic
import com.dasein.poryadok.ui.common.LineChart
import com.dasein.poryadok.ui.common.NumberField
import com.dasein.poryadok.ui.common.Pill
import com.dasein.poryadok.ui.common.SectionTitle
import com.dasein.poryadok.ui.common.Segments
import com.dasein.poryadok.ui.common.Series
import com.dasein.poryadok.ui.common.Text
import com.dasein.poryadok.ui.common.TextButton
import com.dasein.poryadok.ui.common.Tile
import com.dasein.poryadok.ui.common.btnLabel
import com.dasein.poryadok.ui.common.chartNumber
import com.dasein.poryadok.ui.common.io
import com.dasein.poryadok.ui.common.isEclipse
import com.dasein.poryadok.ui.common.num
import com.dasein.poryadok.ui.common.observe
import com.dasein.poryadok.ui.common.plain
import com.dasein.poryadok.ui.theme.LocalExtra

/** Обхват: поле замера, подпись, чтение и запись. */
internal class Girth(val key: String, val label: String, val get: (Measurement) -> Double?, val set: (Measurement, Double?) -> Measurement)

/** Первые двенадцать — пары «слева / справа» вокруг фигуры, остальные — дополнительные. */
internal val GIRTHS = listOf(
    Girth("head", "Голова", { it.head }, { m, v -> m.copy(head = v) }),
    Girth("neck", "Шея", { it.neck }, { m, v -> m.copy(neck = v) }),
    Girth("shoulder", "Плечи", { it.shoulder }, { m, v -> m.copy(shoulder = v) }),
    Girth("chest", "Грудь", { it.chest }, { m, v -> m.copy(chest = v) }),
    Girth("waist", "Талия", { it.waist }, { m, v -> m.copy(waist = v) }),
    Girth("hips", "Бёдра", { it.hips }, { m, v -> m.copy(hips = v) }),
    Girth("leftArm", "Л. рука", { it.leftArm }, { m, v -> m.copy(leftArm = v) }),
    Girth("rightArm", "Пр. рука", { it.rightArm }, { m, v -> m.copy(rightArm = v) }),
    Girth("leftThigh", "Л. бедро", { it.leftThigh }, { m, v -> m.copy(leftThigh = v) }),
    Girth("rightThigh", "Пр. бедро", { it.rightThigh }, { m, v -> m.copy(rightThigh = v) }),
    Girth("leftCalf", "Л. голень", { it.leftCalf }, { m, v -> m.copy(leftCalf = v) }),
    Girth("rightCalf", "Пр. голень", { it.rightCalf }, { m, v -> m.copy(rightCalf = v) }),
    Girth("belly", "Низ живота", { it.belly }, { m, v -> m.copy(belly = v) }),
    Girth("arm", "Бицепс", { it.arm }, { m, v -> m.copy(arm = v) }),
)
private const val AROUND = 12

private fun cm(v: Double) = v.plain().replace('.', ',')
private fun girthOk(text: String) = text.isBlank() || text.num()?.let { it in 10.0..300.0 } == true

private fun Measurement.isEmpty() = GIRTHS.all { it.get(this) == null }

@Composable
internal fun MeasureTab(nav: NavHostController, profile: BodyProfile?, current: Double, plan: NutritionPlan) {
    val extra = LocalExtra.current
    val msOrNull by observe<List<Measurement>?>(null) { Graph.dao.measurements() }
    Gap(8.dp)
    if (profile == null || msOrNull == null) {
        Text(btnLabel("Загрузка…"), color = extra.dim)
        return
    }
    val ms = msOrNull.orEmpty().sortedBy { it.day }
    var history by rememberSaveable { mutableStateOf(false) }
    var trend by rememberSaveable { mutableStateOf(false) }
    var single by remember { mutableStateOf<Girth?>(null) }
    var highlightedGirth by rememberSaveable { mutableStateOf<String?>(null) }
    var full by remember { mutableStateOf<Measurement?>(null) }
    val today = Dates.today()

    /** Последнее известное значение каждого обхвата — замерять всё в один день не обязательно. */
    fun latest(g: Girth): Double? = ms.lastOrNull { g.get(it) != null }?.let(g.get)
    fun latest(key: String) = latest(GIRTHS.first { it.key == key })
    fun todayEntry() = ms.firstOrNull { it.day == today } ?: Measurement(day = today)

    Segments(listOf(false to "Обхваты тела", true to "История"), history, { history = it })
    Gap(8.dp)

    if (!history) {
        Tile(padding = 10.dp) {
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (side in 0..1) {
                    if (side == 1) OrbitFigure(profile.male, highlightedGirth, Modifier.weight(1.15f).fillMaxHeight())
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        GIRTHS.take(AROUND).chunked(2).forEach { pair ->
                            val g = pair[side]
                            GirthCard(g.label, latest(g)) {
                                highlightedGirth = g.key
                                single = g
                            }
                        }
                    }
                }
            }
            Gap(10.dp)
            val w = latest("waist")
            val h = latest("hips")
            Text(
                "Соотношение талии и бёдер: " + if (w != null && h != null && h > 0) "%.2f".format(w / h).replace('.', ',') else "--",
                Modifier.fillMaxWidth(), textAlign = TextAlign.Center, fontSize = 14.sp,
            )
            Text(
                ms.lastOrNull()?.let { "Последний замер: ${Dates.label(it.day)}" } ?: "Нажмите на карточку, чтобы записать обхват",
                Modifier.fillMaxWidth(), textAlign = TextAlign.Center, fontSize = 12.sp, color = extra.dim,
            )
            TextButton(onClick = { full = ms.lastOrNull() ?: todayEntry() }, modifier = Modifier.fillMaxWidth()) { Text(btnLabel("Редактировать детали")) }
        }
        Gap(8.dp)
        Button(onClick = { full = todayEntry() }, modifier = Modifier.fillMaxWidth()) { Text(btnLabel("Ручная запись")) }
        Gap(8.dp)
        Tile(onClick = { trend = !trend }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(btnLabel("Тренд"), Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                Text(if (trend) "▴" else "›", color = extra.dim, fontSize = 18.sp)
            }
        }
        if (trend) {
            Gap(8.dp)
            GirthTrend(ms)
        }
        Gap(8.dp)
        FoldTile("measure_params", "Мои параметры и расчёты", summary = "${profile.age} лет · ${cm(profile.heightCm)} см") {
            key(profile) { BodyParamsForm(nav, profile, current, plan, latest("waist"), latest("hips"), latest("neck")) }
        }
        Hint("measure_how", "Измеряйте обхваты сантиметровой лентой в одинаковых условиях. Левую и правую стороны записывайте отдельно.", Modifier.padding(vertical = 8.dp), title = "Как измерять")
    } else {
        SectionTitle("Записи")
        if (ms.isEmpty()) Empty(Ic.stats, "Замеров пока нет", "Сантиметры часто показывают прогресс раньше весов.")
        ms.reversed().forEach { m ->
            Tile(Modifier.padding(bottom = 8.dp), onClick = { full = m }) {
                Text(Dates.full(m.day), fontWeight = FontWeight.Medium)
                Text(GIRTHS.mapNotNull { g -> g.get(m)?.let { "${g.label} ${cm(it)}" } }.joinToString(" · "), fontSize = 12.sp, color = extra.dim)
            }
        }
    }

    single?.let { g ->
        var text by remember(g) { mutableStateOf(latest(g)?.let(::cm) ?: "") }
        AlertDialog(
            onDismissRequest = { single = null },
            title = { Text("${g.label}, см") },
            text = {
                Column {
                    NumberField(text, { text = it }, g.label, suffix = "см")
                    Text(
                        if (girthOk(text)) "Запишется в замер за сегодня." else "Обхват должен быть от 10 до 300 см.",
                        fontSize = 12.sp, color = if (girthOk(text)) extra.dim else extra.danger, modifier = Modifier.padding(top = 6.dp),
                    )
                }
            },
            confirmButton = {
                TextButton(enabled = text.isNotBlank() && girthOk(text), onClick = {
                    val m = g.set(todayEntry(), text.num())
                    io { Graph.dao.upsertMeasurement(m) }
                    single = null
                }) { Text(btnLabel("Сохранить")) }
            },
            dismissButton = { TextButton(onClick = { single = null }) { Text(btnLabel("Отмена")) } },
        )
    }

    full?.let { m0 -> GirthsDialog(m0, ms) { full = null } }
}

/** Все обхваты одной записи: новый замер или правка прежнего. */
@Composable
private fun GirthsDialog(m0: Measurement, all: List<Measurement>, onDismiss: () -> Unit) {
    val extra = LocalExtra.current
    val saved = all.any { it.day == m0.day }
    val values = remember(m0) { GIRTHS.associate { g -> g.key to mutableStateOf(g.get(m0)?.let(::cm) ?: "") } }
    var day by remember(m0) { mutableStateOf(m0.day) }
    var pick by remember { mutableStateOf(false) }
    val ok = values.values.all { girthOk(it.value) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(btnLabel("Замеры, см")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                FieldButton("Дата", Dates.label(day), Modifier.fillMaxWidth()) { pick = true }
                GIRTHS.chunked(2).forEach { pair ->
                    Gap(6.dp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { g ->
                            NumberField(values.getValue(g.key).value, { values.getValue(g.key).value = it }, g.label, Modifier.weight(1f))
                        }
                    }
                }
                if (!ok) Text("Обхват должен быть от 10 до 300 см.", fontSize = 12.sp, color = extra.danger, modifier = Modifier.padding(top = 6.dp))
            }
        },
        confirmButton = {
            TextButton(enabled = ok, onClick = {
                // Пустые поля чужой даты не затирают то, что в тот день уже записано.
                val other = if (day != m0.day) all.firstOrNull { it.day == day } else null
                val m = GIRTHS.fold(other ?: Measurement(day = day)) { acc, g ->
                    val v = values.getValue(g.key).value.num()
                    if (v == null && other != null) acc else g.set(acc, v)
                }
                io {
                    if (saved && day != m0.day) Graph.dao.deleteMeasurement(m0)
                    if (!m.isEmpty()) Graph.dao.upsertMeasurement(m) else if (saved) Graph.dao.deleteMeasurement(m0)
                }
                onDismiss()
            }) { Text(btnLabel("Сохранить")) }
        },
        dismissButton = {
            com.dasein.poryadok.ui.common.ButtonsRow {
                if (saved) TextButton(onClick = { io { Graph.dao.deleteMeasurement(m0) }; onDismiss() }) { Text(btnLabel("Удалить"), color = extra.danger) }
                TextButton(onClick = onDismiss) { Text(btnLabel("Отмена")) }
            }
        },
    )
    if (pick) DatePickDialog(day, onDismiss = { pick = false }, onPick = { it?.let { d -> day = d } }, allowClear = false)
}

/** Карточка замера открывает редактор при нажатии на любую часть, включая подпись. */
@Composable
internal fun GirthCard(label: String, value: Double?, onClick: () -> Unit) {
    if (!isEclipse) {
        FieldButton(label, value?.let(::cm) ?: "--", Modifier.fillMaxWidth(), onClick = onClick)
        return
    }
    val dim = LocalExtra.current.dim
    val scheme = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    // Одинаковая высота обоих столбцов, даже если длинная подпись уменьшилась.
    val contentHeight = with(LocalDensity.current) { maxOf(36.dp, 36.sp.toDp()) }
    Tile(onClick = onClick, color = scheme.background, padding = 6.dp, caps = false) {
        Column(Modifier.fillMaxWidth().heightIn(min = contentHeight), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center) {
            FitText(btnLabel(label), style = typography.labelMedium.copy(lineHeight = 15.sp, letterSpacing = .2.sp),
                fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = dim)
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                FitText(value?.let(::cm) ?: "—", Modifier.weight(1f, fill = false).alignByBaseline(),
                    style = typography.titleMedium.copy(lineHeight = 21.sp, fontFeatureSettings = "tnum"),
                    fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = if (value == null) dim else scheme.onSurface)
                if (value != null) Text("см", Modifier.alignByBaseline(), color = dim, fontSize = 11.sp, lineHeight = 14.sp)
            }
        }
    }
}

/** Координаты ленты в долях фотографии. Левая сторона человека на снимке справа. */
private data class Tape(val x: Float, val y: Float, val width: Float)

private fun measurementTape(key: String, male: Boolean): Tape {
    val left = key.startsWith("left")
    return when (key) {
        "head" -> if (male) Tape(.48f, .067f, .32f) else Tape(.50f, .068f, .26f)
        "neck" -> if (male) Tape(.49f, .157f, .22f) else Tape(.50f, .167f, .20f)
        "shoulder" -> if (male) Tape(.49f, .215f, .81f) else Tape(.50f, .225f, .69f)
        "chest" -> if (male) Tape(.49f, .282f, .57f) else Tape(.50f, .307f, .48f)
        "hips" -> if (male) Tape(.50f, .512f, .67f) else Tape(.50f, .496f, .61f)
        "leftArm", "rightArm" -> if (male) Tape(if (left) .867f else .121f, .308f, .143f)
            else Tape(if (left) .823f else .177f, .316f, .13f)
        "leftThigh", "rightThigh" -> if (male) Tape(if (left) .691f else .315f, .615f, .245f)
            else Tape(if (left) .668f else .337f, .605f, .279f)
        "leftCalf", "rightCalf" -> if (male) Tape(if (left) .747f else .275f, .785f, .214f)
            else Tape(if (left) .729f else .311f, .790f, .203f)
        else -> if (male) Tape(.49f, .391f, .51f) else Tape(.50f, .386f, .399f) // Талия
    }
}

@Composable
internal fun MeasurementFigure(male: Boolean, selected: String?, modifier: Modifier) {
    val tape = measurementTape(selected ?: "waist", male)
    val color = MaterialTheme.colorScheme.primary
    val scaleMark = MaterialTheme.colorScheme.onPrimary
    val ratio = if (male) 470f / 1509f else 528f / 1300f
    Box(modifier.padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
        ModelFigure(fill = 0f, modifier = Modifier.matchParentSize(), male = male)
        Canvas(Modifier.matchParentSize()) {
            val width = minOf(size.width, size.height * ratio)
            val height = width / ratio
            val center = Offset(
                (size.width - width) / 2 + width * tape.x,
                (size.height - height) / 2 + height * tape.y,
            )
            val span = width * tape.width
            val thickness = 3.dp.toPx()
            val start = center.x - span / 2
            val end = center.x + span / 2
            drawLine(Color.Black.copy(alpha = .65f), Offset(start, center.y), Offset(end, center.y),
                thickness + 1.5.dp.toPx(), cap = StrokeCap.Round)
            drawLine(color, Offset(start, center.y), Offset(end, center.y), thickness, cap = StrokeCap.Round)
            val ticks = (span / 4.dp.toPx()).toInt().coerceAtLeast(1)
            for (i in 1 until ticks) {
                val x = start + span * i / ticks
                drawLine(scaleMark, Offset(x, center.y - thickness / 2), Offset(x, center.y), .7.dp.toPx())
            }
        }
    }
}

/** График одного выбранного обхвата по всем записям. */
@Composable
private fun GirthTrend(ms: List<Measurement>) {
    val extra = LocalExtra.current
    var key by rememberSaveable { mutableStateOf("waist") }
    val g = GIRTHS.first { it.key == key }
    val points = ms.mapNotNull { m -> g.get(m)?.let { m.day to it } }
    @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        GIRTHS.forEach { x -> Pill(x.label, x.key == key) { key = x.key } }
    }
    Gap(6.dp)
    Tile {
        if (points.size < 2) Text("Для графика нужно хотя бы два замера: ${g.label.lowercase()}.", color = extra.dim, fontSize = 13.sp)
        else {
            LineChart(
                listOf(Series(points.map { it.second.toFloat() }, MaterialTheme.colorScheme.primary, name = g.label.lowercase())),
                pointLabels = points.map { Dates.short(it.first) }, format = { chartNumber(it) + " см" },
            )
            val change = points.last().second - points.first().second
            Text("${g.label}: ${signed(change)} см с ${Dates.short(points.first().first)}", fontSize = 12.sp, color = extra.dim, modifier = Modifier.padding(top = 6.dp))
        }
    }
}
