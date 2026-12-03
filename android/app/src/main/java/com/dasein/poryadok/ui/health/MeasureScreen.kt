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
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
    var full by remember { mutableStateOf<Measurement?>(null) }
    val today = Dates.today()

    /** Последнее известное значение каждого обхвата — замерять всё в один день не обязательно. */
    fun latest(g: Girth): Double? = ms.lastOrNull { g.get(it) != null }?.let(g.get)
    fun latest(key: String) = latest(GIRTHS.first { it.key == key })
    fun todayEntry() = ms.firstOrNull { it.day == today } ?: Measurement(day = today)

    Segments(listOf(false to "Окружности тела", true to "История"), history, { history = it })
    Gap(8.dp)

    if (!history) {
        Tile(padding = 10.dp) {
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (side in 0..1) {
                    if (side == 1) BodyOutline(single?.key, Modifier.weight(1.15f).fillMaxHeight())
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        GIRTHS.take(AROUND).chunked(2).forEach { pair ->
                            val g = pair[side]
                            GirthCard(g.label, latest(g)) { single = g }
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
        Hint("measure_how", "Измеряйте окружности сантиметровой лентой в одинаковых условиях. Левую и правую стороны записывайте отдельно.", Modifier.padding(vertical = 8.dp), title = "Как измерять")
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

/** Карточка обхвата у фигуры: цветная метка, подпись и значение («--», если не измеряли). */
@Composable
private fun GirthCard(label: String, value: Double?, onClick: () -> Unit) {
    val extra = LocalExtra.current
    val shape = RoundedCornerShape(12.dp)
    Column(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(shape).background(extra.cardHigh).border(1.dp, extra.line, shape)
            .clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(3.dp).height(11.dp).clip(RoundedCornerShape(2.dp)).background(MaterialTheme.colorScheme.primary))
            Text(label, Modifier.padding(start = 5.dp), fontSize = 12.sp, color = extra.dim, maxLines = 1)
        }
        Text(value?.let(::cm) ?: "--", Modifier.padding(start = 8.dp), fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** Кольца на фигуре 200×440: центр, ширина и высота, а также обхваты, при вводе которых кольцо выделяется. */
private class Ring(val x: Float, val y: Float, val w: Float, val h: Float, vararg val keys: String)

private val RINGS = listOf(
    Ring(100f, 34f, 60f, 14f, "head"),
    Ring(100f, 70f, 36f, 9f, "neck"),
    Ring(100f, 98f, 134f, 20f, "shoulder"),
    Ring(100f, 126f, 86f, 15f, "chest"),
    Ring(100f, 180f, 70f, 14f, "waist", "belly"),
    Ring(100f, 214f, 86f, 16f, "hips"),
    Ring(46f, 134f, 28f, 9f, "leftArm", "arm"),
    Ring(154f, 134f, 28f, 9f, "rightArm", "arm"),
    Ring(79f, 262f, 46f, 12f, "leftThigh"),
    Ring(121f, 262f, 46f, 12f, "rightThigh"),
    Ring(76f, 350f, 34f, 10f, "leftCalf"),
    Ring(124f, 350f, 34f, 10f, "rightCalf"),
)

/** Кольца, видные всегда; остальные появляются, когда вводится соответствующий обхват. */
private val SHOWN = setOf("head", "shoulder", "waist", "leftThigh", "rightCalf")

/** Контур фигуры в цветах темы; кольцо выбранного обхвата — ярче и толще. */
@Composable
private fun BodyOutline(selected: String?, modifier: Modifier) {
    val line = MaterialTheme.colorScheme.primary
    val ring = LocalExtra.current.dim
    val body = remember { bodyPath() }
    Canvas(modifier.semantics { contentDescription = "Схема окружностей тела" }) {
        val k = minOf(size.width / 200f, size.height / 440f)
        translate((size.width - 200f * k) / 2, (size.height - 440f * k) / 2) {
            scale(k, k, Offset.Zero) {
                drawPath(body, line.copy(alpha = .10f))
                drawPath(body, line, style = Stroke(2.5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                RINGS.forEach { r ->
                    val on = selected in r.keys
                    if (on || r.keys.first() in SHOWN) drawOval(
                        if (on) line else ring, Offset(r.x - r.w / 2, r.y - r.h / 2), Size(r.w, r.h),
                        style = Stroke(if (on) 4.5f else 2f),
                    )
                }
            }
        }
    }
}

/** Левая половина фигуры кривыми Безье (x, y), правая — зеркально. */
private fun bodyPath(): Path {
    val start = floatArrayOf(100f, 8f)
    val half = listOf(
        floatArrayOf(84f, 8f, 78f, 20f, 79f, 36f),
        floatArrayOf(80f, 50f, 86f, 58f, 90f, 62f),
        floatArrayOf(90f, 68f, 91f, 74f, 88f, 78f),
        floatArrayOf(78f, 84f, 62f, 84f, 54f, 92f),
        floatArrayOf(46f, 100f, 45f, 118f, 42f, 140f),
        floatArrayOf(39f, 162f, 36f, 168f, 33f, 192f),
        floatArrayOf(31f, 205f, 28f, 214f, 28f, 224f),
        floatArrayOf(28f, 234f, 34f, 240f, 39f, 235f),
        floatArrayOf(43f, 231f, 43f, 220f, 45f, 212f),
        floatArrayOf(50f, 190f, 56f, 172f, 58f, 156f),
        floatArrayOf(60f, 142f, 62f, 132f, 64f, 124f),
        floatArrayOf(68f, 144f, 71f, 162f, 69f, 182f),
        floatArrayOf(66f, 202f, 58f, 212f, 59f, 238f),
        floatArrayOf(60f, 266f, 68f, 296f, 70f, 318f),
        floatArrayOf(66f, 336f, 63f, 348f, 66f, 368f),
        floatArrayOf(69f, 390f, 72f, 400f, 72f, 414f),
        floatArrayOf(68f, 422f, 60f, 424f, 62f, 430f),
        floatArrayOf(66f, 434f, 80f, 434f, 84f, 430f),
        floatArrayOf(86f, 420f, 83f, 414f, 84f, 406f),
        floatArrayOf(87f, 384f, 91f, 362f, 89f, 344f),
        floatArrayOf(88f, 332f, 87f, 324f, 88f, 314f),
        floatArrayOf(92f, 288f, 97f, 256f, 100f, 232f),
    )
    val path = Path()
    path.moveTo(start[0], start[1])
    half.forEach { c -> path.cubicTo(c[0], c[1], c[2], c[3], c[4], c[5]) }
    // Обратный путь по правой стороне: те же кривые в обратном порядке, отражённые по x = 100.
    for (i in half.indices.reversed()) {
        val c = half[i]
        val x0 = if (i == 0) start[0] else half[i - 1][4]
        val y0 = if (i == 0) start[1] else half[i - 1][5]
        path.cubicTo(200 - c[2], c[3], 200 - c[0], c[1], 200 - x0, y0)
    }
    path.close()
    return path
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
