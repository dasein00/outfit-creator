@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.dasein.poryadok.ui.more

import android.appwidget.AppWidgetManager
import com.dasein.poryadok.ui.common.btnLabel
import com.dasein.poryadok.ui.common.HowTo
import android.content.ComponentName
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.dasein.poryadok.ui.common.AlertDialog
import com.dasein.poryadok.ui.common.Checkbox
import com.dasein.poryadok.ui.common.Icon
import com.dasein.poryadok.ui.common.IconButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import com.dasein.poryadok.ui.common.OutlinedButton
import com.dasein.poryadok.ui.common.Slider
import com.dasein.poryadok.ui.common.Switch
import com.dasein.poryadok.ui.common.Text
import com.dasein.poryadok.ui.common.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.dasein.poryadok.system.TodayWidgetReceiver
import com.dasein.poryadok.system.WColors
import com.dasein.poryadok.system.WIDGET_BLOCK_TYPES
import com.dasein.poryadok.system.WEATHER_FIELDS
import com.dasein.poryadok.system.WRow
import com.dasein.poryadok.system.WidgetBlock
import com.dasein.poryadok.system.WidgetConfig
import com.dasein.poryadok.system.WidgetModel
import com.dasein.poryadok.system.WidgetModels
import com.dasein.poryadok.system.WidgetPrefs
import com.dasein.poryadok.system.WidgetRing
import com.dasein.poryadok.system.Widgets
import com.dasein.poryadok.ui.common.Gap
import com.dasein.poryadok.ui.common.Glyph
import com.dasein.poryadok.ui.common.HGap
import com.dasein.poryadok.ui.common.Hint
import com.dasein.poryadok.ui.common.Pill
import com.dasein.poryadok.ui.common.Screen
import com.dasein.poryadok.ui.common.SectionTitle
import com.dasein.poryadok.ui.common.Segments
import com.dasein.poryadok.ui.common.TextInput
import com.dasein.poryadok.ui.common.Tile
import com.dasein.poryadok.ui.common.io
import com.dasein.poryadok.ui.theme.LocalExtra
import com.dasein.poryadok.ui.weather.WeatherIcon
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** Настройка виджета на рабочем столе: что показывать, в каком виде, цвета, подписи и размеры. Предпросмотр обновляется сразу. */
@Composable
fun WidgetEditorScreen(nav: NavHostController, exit: androidx.compose.runtime.MutableState<(() -> Unit)?>) {
    val ctx = LocalContext.current
    val extra = LocalExtra.current
    var saved by remember { mutableStateOf(WidgetPrefs.load(ctx)) }
    val draftSaver = remember {
        androidx.compose.runtime.saveable.Saver<WidgetConfig, String>(
            save = { kotlinx.serialization.json.Json.encodeToString(WidgetConfig.serializer(), it) },
            restore = { kotlinx.serialization.json.Json.decodeFromString(WidgetConfig.serializer(), it) },
        )
    }
    var cfg by androidx.compose.runtime.saveable.rememberSaveable(stateSaver = draftSaver) { mutableStateOf(saved) }
    val dirty = cfg != saved
    val compact = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 540
    var sizeIdx by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(0) }
    var section by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(0) }
    var editBlock by remember { mutableStateOf<Int?>(null) }
    var unavailable by remember { mutableStateOf(false) }
    val model by produceState<WidgetModel?>(null, cfg) {
        val next = withContext(Dispatchers.IO) { runCatching { WidgetModels.load(ctx, cfg) }.getOrNull() }
        unavailable = next == null
        value = next
    }

    // История правок: кнопки «назад» и «вперёд» сверху всегда под рукой.
    val past = remember { mutableStateListOf<WidgetConfig>() }
    val future = remember { mutableStateListOf<WidgetConfig>() }

    fun saveDraft() {
        WidgetPrefs.save(ctx, cfg)
        saved = cfg
        io { Widgets.refresh(ctx.applicationContext) }
    }
    fun requestBack() { exit.value = { nav.popBackStack() } }
    androidx.activity.compose.BackHandler(enabled = dirty) { requestBack() }
    exit.value?.let { action ->
        fun leave() {
            exit.value = null
            action()
        }
        if (!dirty) androidx.compose.runtime.LaunchedEffect(action) { leave() }
        else com.dasein.poryadok.ui.common.SaveChangesDialog(
            onSave = { saveDraft(); leave() },
            onDiscard = { cfg = saved; past.clear(); future.clear(); leave() },
            onCancel = { exit.value = null },
        )
    }

    fun update(c: WidgetConfig) {
        if (c == cfg) return
        past.add(cfg); if (past.size > 60) past.removeAt(0)
        future.clear()
        cfg = c
    }

    fun undo() { if (past.isNotEmpty()) { future.add(cfg); cfg = past.removeAt(past.lastIndex) } }
    fun redo() { if (future.isNotEmpty()) { past.add(cfg); cfg = future.removeAt(future.lastIndex) } }
    val scroll = rememberScrollState()
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    fun setBlock(i: Int, f: (WidgetBlock) -> WidgetBlock) {
        update(cfg.copy(blocks = cfg.blocks.toMutableList().also { it[i] = f(it[i]) }))
    }

    Screen(
        "Виджет", onBack = { requestBack() },
        actions = {
            IconButton(onClick = { undo() }, enabled = past.isNotEmpty()) { Icon(Icons.AutoMirrored.Filled.Undo, "Отменить действие") }
            IconButton(onClick = { redo() }, enabled = future.isNotEmpty()) { Icon(Icons.AutoMirrored.Filled.Redo, "Вернуть отменённое") }
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            // Предпросмотр закреплён сверху: изменения видно, не прокручивая экран.
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                Segments(listOf(0 to "4×2", 1 to "4×3", 2 to "2×2"), sizeIdx, { sizeIdx = it })
                Gap(8.dp)
                val (w, h) = when (sizeIdx) { 1 -> 340 to 250; 2 -> 170 to 170; else -> 340 to 170 }
                if (!compact) BoxWithConstraints(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF33435E), Color(0xFF697B8B), Color(0xFF493C50))))
                    .padding(10.dp), contentAlignment = Alignment.Center) {
                    val sc = minOf(maxWidth.value / w, 164f / h, 1f)
                    Box(Modifier.size((w * sc).dp, (h * sc).dp), contentAlignment = Alignment.Center) {
                        Box(Modifier.requiredSize(w.dp, h.dp).graphicsLayer(scaleX = sc, scaleY = sc),
                            contentAlignment = Alignment.Center) {
                            model?.let { WidgetPreview(it.copy(cfg = cfg), w, h) }
                                ?: Text(if (unavailable) "Предпросмотр недоступен" else "Загрузка…", color = Color.White)
                        }
                    }
                }
                TextButton(onClick = { saveDraft() }, enabled = dirty, modifier = Modifier.fillMaxWidth()) {
                    Text(btnLabel(if (dirty) "Сохранить изменения" else "Изменения сохранены"))
                }
                val colors = MaterialTheme.colorScheme
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(extra.cardHigh)
                    .padding(3.dp).selectableGroup()) {
                    listOf("Стиль", "Кольцо", "Блоки").forEachIndexed { index, label ->
                        val active = section == index
                        Box(Modifier.weight(1f).clip(RoundedCornerShape(11.dp))
                            .background(if (active) colors.surface else Color.Transparent)
                            .selectable(active, role = androidx.compose.ui.semantics.Role.Tab) {
                                editBlock = null
                                section = index
                                scope.launch { scroll.scrollTo(0) }
                            }.heightIn(min = 42.dp), contentAlignment = Alignment.Center) {
                            Text(label, color = if (active) colors.onSurface else extra.dim,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium, fontSize = 14.sp)
                        }
                    }
                }
                Gap(6.dp)
            }
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(horizontal = 16.dp)) {
            editBlock?.let { i ->
                val b = cfg.blocks.getOrNull(i) ?: return@let
                val type = WIDGET_BLOCK_TYPES.firstOrNull { it.type == b.type }
                val pal = cfg.colors()
                Tile(Modifier.padding(bottom = 8.dp), padding = 10.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Блок: " + (type?.title ?: ""), Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                        TextButton(onClick = { editBlock = null }) { Text(btnLabel("Готово")) }
                    }
                    TextInput(b.label, { v -> setBlock(i) { it.copy(label = v.take(20)) } }, "Своя подпись (пусто — «${type?.title ?: ""}»)")
                    Gap(8.dp)
                    ElementColors(listOf(
                        ColorItem("Цвет значения", b.valueColor, pal.text) { c -> setBlock(i) { it.copy(valueColor = c) } },
                        ColorItem("Цвет подписи", b.labelColor, pal.dim) { c -> setBlock(i) { it.copy(labelColor = c) } },
                    ))
                    SliderRow("Размер текста", b.scale, 0.6f..1.8f, "${(b.scale * 100).roundToInt()}%") { v -> setBlock(i) { it.copy(scale = v) } }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                        Text(btnLabel("Иконка"), Modifier.weight(1f))
                        Switch(b.icon, { on -> setBlock(i) { it.copy(icon = on) } })
                    }
                    TextButton(onClick = { setBlock(i) { WidgetBlock(it.type, it.style, it.count, it.on) } }) { Text(btnLabel("Сбросить оформление блока")) }
                }
            }
            @Composable
            fun Toggle(title: String, sub: String, on: Boolean, set: (Boolean) -> Unit) {
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { set(!on) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(title, fontWeight = FontWeight.Medium)
                        Text(sub, fontSize = 12.sp, color = extra.dim)
                    }
                    Switch(on, set)
                }
            }

            if (section == 0) {
                SectionTitle("Тема")
                FlowRow(Modifier.fillMaxWidth().selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val colors = MaterialTheme.colorScheme
                    listOf("Тёмная", "Светлая", "Прозрачная").forEachIndexed { index, label ->
                        val selected = index == cfg.theme
                        Text(label, Modifier.clip(CircleShape)
                            .background(if (selected) colors.primary else colors.surfaceVariant)
                            .selectable(selected, role = androidx.compose.ui.semantics.Role.RadioButton) {
                                update(cfg.copy(theme = index))
                            }.padding(horizontal = 12.dp, vertical = 13.dp),
                            fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                            color = if (selected) colors.onPrimary else colors.onSurfaceVariant)
                    }
                }
                SectionTitle("Цвета")
                val pal = cfg.colors()
                ElementColors(listOf(
                    ColorItem("Фон", cfg.bgColor, pal.bg) { update(cfg.copy(bgColor = it)) },
                    ColorItem("Основной текст", cfg.textColor, pal.text) { update(cfg.copy(textColor = it)) },
                    ColorItem("Подписи и второстепенный текст", cfg.dimColor, pal.dim) { update(cfg.copy(dimColor = it)) },
                    ColorItem("Акцент (полосы, отметки)", cfg.accentColor, pal.accent) { update(cfg.copy(accentColor = it)) },
                    ColorItem("«Хорошо» (цель выполнена)", cfg.goodColor, pal.good) { update(cfg.copy(goodColor = it)) },
                    ColorItem("«Плохо» (перебор, просрочено)", cfg.badColor, pal.bad) { update(cfg.copy(badColor = it)) },
                ))
                SliderRow("Непрозрачность фона", cfg.bgAlpha.toFloat(), 0f..100f, "${cfg.bgAlpha}%") { update(cfg.copy(bgAlpha = it.roundToInt())) }
                SliderRow("Скругление углов", cfg.radius.toFloat(), 0f..32f, "${cfg.radius} dp") { update(cfg.copy(radius = it.roundToInt())) }

                SectionTitle("Текст")
                Toggle("Крупный шрифт", "Удобно читать издалека", cfg.large) { update(cfg.copy(large = it)) }
                SliderRow("Размер всего текста", cfg.textScale, 0.7f..1.6f, "${(cfg.textScale * 100).roundToInt()}%") { update(cfg.copy(textScale = it)) }

                SectionTitle("Заголовок")
                Toggle("Показывать заголовок", "Надпись, дата и привычки сверху", cfg.header) { update(cfg.copy(header = it)) }
                if (cfg.header) {
                    TextInput(cfg.title, { update(cfg.copy(title = it.take(24))) }, "Текст заголовка (можно оставить пустым)")
                    Toggle("Дата", "День недели и число рядом с заголовком", cfg.showDate) { update(cfg.copy(showDate = it)) }
                    SliderRow("Размер заголовка", cfg.titleScale, 0.7f..1.6f, "${(cfg.titleScale * 100).roundToInt()}%") { update(cfg.copy(titleScale = it)) }
                }

                Hint(
                    "widget_help",
                    "Предпросмотр обновляется сразу. На рабочем столе изменения появятся после сохранения. Чтобы добавить виджет: удерживайте палец на пустом месте рабочего стола → «Виджеты» → DASEIN. Размер меняется, если подержать виджет и потянуть за рамку.",
                    title = "Как добавить виджет",
                )
                val mgr = remember { AppWidgetManager.getInstance(ctx) }
                if (android.os.Build.VERSION.SDK_INT >= 26 && mgr.isRequestPinAppWidgetSupported) {
                    OutlinedButton(onClick = { mgr.requestPinAppWidget(ComponentName(ctx, TodayWidgetReceiver::class.java), null, null) }, modifier = Modifier.padding(top = 8.dp)) {
                        Text(btnLabel("Добавить виджет на рабочий стол"))
                    }
                }

            } else if (section == 1) {
                SectionTitle("Кольцо шагов и калорий")
                Toggle("Показывать кольцо", "Большое кольцо слева", cfg.ring) { update(cfg.copy(ring = it)) }
                if (cfg.ring) {
                    val rs = cfg.ringStyle()
                    SliderRow("Размер кольца", cfg.ringScale, 0.5f..1.5f, "${(cfg.ringScale * 100).roundToInt()}%") { update(cfg.copy(ringScale = it)) }
                    ElementColors(listOf(
                        ColorItem("Полоса прогресса", cfg.ringColor, rs.progress) { update(cfg.copy(ringColor = it)) },
                        ColorItem("Полоса, когда цель выполнена", cfg.ringDoneColor, rs.done) { update(cfg.copy(ringDoneColor = it)) },
                        ColorItem("Фон кольца", cfg.ringTrackColor, rs.track) { update(cfg.copy(ringTrackColor = it)) },
                        ColorItem("Число шагов", cfg.ringStepsColor, rs.steps) { update(cfg.copy(ringStepsColor = it)) },
                        ColorItem("Число калорий", cfg.ringKcalColor, rs.kcal) { update(cfg.copy(ringKcalColor = it)) },
                    ))
                    Toggle("Цель шагов", "Строка «из 8000» под числом шагов", cfg.ringGoal) { update(cfg.copy(ringGoal = it)) }
                    TextInput(cfg.kcalLabel, { update(cfg.copy(kcalLabel = it.take(12))) }, "Подпись под калориями")
                }

            } else {
                SectionTitle("Блоки справа — сверху вниз")
                Text(
                    "Отметьте, что показывать, выберите вид и порядок. «Настроить» — своя подпись, цвета, размер и иконка блока. " +
                        "Если блоки не помещаются, лишние скрываются — увеличьте виджет.",
                    fontSize = 12.sp, color = extra.dim,
                )
                Gap(6.dp)
                cfg.blocks.forEachIndexed { i, b ->
                    val type = WIDGET_BLOCK_TYPES.firstOrNull { it.type == b.type } ?: return@forEachIndexed
                    Tile(Modifier.padding(bottom = 6.dp), padding = 10.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(b.on, { on -> setBlock(i) { it.copy(on = on) } })
                            Column(Modifier.weight(1f)) {
                                Text(type.title, fontWeight = FontWeight.Medium, color = if (b.on) MaterialTheme.colorScheme.onSurface else extra.dim)
                                if (b.label.isNotBlank()) Text("подпись: «${b.label}»", fontSize = 11.sp, color = extra.dim)
                            }
                            Text(btnLabel("↑"), fontSize = 18.sp, modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(enabled = i > 0) {
                                update(cfg.copy(blocks = cfg.blocks.toMutableList().also { l -> val x = l.removeAt(i); l.add(i - 1, x) }))
                            }.padding(8.dp))
                            Text(btnLabel("↓"), fontSize = 18.sp, modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(enabled = i < cfg.blocks.lastIndex) {
                                update(cfg.copy(blocks = cfg.blocks.toMutableList().also { l -> val x = l.removeAt(i); l.add(i + 1, x) }))
                            }.padding(8.dp))
                        }
                        if (b.on) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(start = 12.dp, bottom = 4.dp)) {
                                if (type.styles.size > 1) type.styles.forEachIndexed { si, sname -> Pill(sname, b.style == si) { setBlock(i) { it.copy(style = si) } } }
                                if (type.counted) (1..5).forEach { n -> Pill("$n", b.count == n) { setBlock(i) { it.copy(count = n) } } }
                                if (b.type == "weather") {
                                    val on = b.weatherFields()
                                    Pill("Будет ли дождь сегодня", b.rain, glyph = "ui:rain") { setBlock(i) { it.copy(rain = !it.rain) } }
                                    Text(btnLabel("Подробности:"), fontSize = 12.sp, color = extra.dim, modifier = Modifier.padding(top = 6.dp))
                                    WEATHER_FIELDS.forEach { (key, name) ->
                                        Pill(name, key in on) {
                                            val next = WEATHER_FIELDS.map { it.first }.filter { k -> if (k == key) k !in on else k in on }
                                            setBlock(i) { it.copy(fields = next.joinToString(",").ifEmpty { "-" }) }
                                        }
                                    }
                                }
                                Pill("Настроить…", false) { editBlock = i; scope.launch { scroll.animateScrollTo(0) } }
                            }
                        }
                    }
                }
            }
            OutlinedButton(onClick = { update(WidgetConfig().normalized()) }, modifier = Modifier.padding(vertical = 12.dp)) { Text(btnLabel("Сбросить весь виджет")) }
            HowTo("widget")
            Gap(24.dp)
            }
        }
    }
}

@Composable
private fun SliderRow(title: String, value: Float, range: ClosedFloatingPointRange<Float>, valueText: String, onChange: (Float) -> Unit) {
    val extra = LocalExtra.current
    var v by remember(value) { mutableStateOf(value) }
    Column(Modifier.padding(vertical = 2.dp)) {
        Row {
            Text(title, Modifier.weight(1f), fontSize = 14.sp)
            Text(valueText, fontSize = 13.sp, color = extra.dim)
        }
        Slider(v, { v = it }, valueRange = range, onValueChangeFinished = { onChange(v) })
    }
}

private class ColorItem(val title: String, val value: Long, val effective: Int, val onChange: (Long) -> Unit)

@Composable
private fun ElementColors(items: List<ColorItem>) {
    var editing by remember { mutableStateOf<Int?>(null) }
    val extra = LocalExtra.current
    val shape = RoundedCornerShape(16.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(extra.card).border(1.dp, extra.line, shape)) {
        items.forEachIndexed { i, item ->
            val color = if (item.value == 0L) item.effective else item.value.toInt()
            if (i > 0) Box(Modifier.padding(horizontal = 14.dp).fillMaxWidth().height(1.dp).background(extra.line))
            Row(Modifier.fillMaxWidth().clickable { editing = i }.heightIn(min = 54.dp)
                .padding(horizontal = 14.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                val swatch = RoundedCornerShape(8.dp)
                Box(Modifier.size(30.dp).background(Color(color), swatch).border(1.dp, extra.line, swatch))
                HGap(11.dp)
                Text(item.title, Modifier.weight(1f), fontSize = 14.sp)
                HGap(8.dp)
                Text(if (item.value == 0L) "Авто" else "#%06X".format(color and 0xFFFFFF),
                    fontSize = 12.sp, color = extra.dim)
                Text("  ›", color = extra.dim, fontSize = 20.sp)
            }
        }
    }
    editing?.let { index ->
        val item = items[index]
        ColorPickerDialog(
            start = (if (item.value == 0L) item.effective else item.value.toInt()) and 0xFFFFFF,
            title = item.title,
            onAuto = if (item.value == 0L) null else ({ item.onChange(0L); editing = null }),
            onDismiss = { editing = null },
            onPick = { rgb -> item.onChange(0xFF000000L or (rgb.toLong() and 0xFFFFFF)); editing = null },
        )
    }
}

/** Предпросмотр: те же строки, цвета и правила размещения, что у настоящего виджета. */
@Composable
private fun WidgetPreview(m: WidgetModel, wDp: Int, hDp: Int) {
    val ctx = LocalContext.current
    val cfg = m.cfg
    val p = cfg.colors()
    val k = cfg.k()
    val compact = hDp < 140
    val header = cfg.header && !compact
    val avail = hDp - 20 - (if (header) 34 * cfg.titleScale else 0f)
    val ringDp = ((if (compact) hDp - 20 else hDp - 56) * cfg.ringScale.coerceIn(0.5f, 1.5f)).coerceAtMost(wDp * .5f).coerceAtLeast(56f)
    val ring = remember(m.steps, m.stepsGoal, m.burned, cfg) { WidgetRing.render(ctx, m.steps, m.stepsGoal, m.burned, cfg.ringStyle()).asImageBitmap() }
    val visible = WidgetModels.visible(m.rows, cfg, avail.toFloat())
    val shape = RoundedCornerShape(cfg.radius.coerceIn(0, 32).dp)
    Column(
        Modifier.size(wDp.dp, hDp.dp).clip(shape)
            .background(Color(0xFF6E8BA3))
            .background(Color(p.bg)).padding(10.dp),
    ) {
        if (header) {
            val t = k * cfg.titleScale
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (cfg.title.isNotBlank()) {
                    Text(cfg.title, color = Color(p.text), fontSize = (19 * t).sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    HGap(8.dp)
                }
                Text(if (cfg.showDate) m.date else "", color = Color(p.dim), fontSize = (14 * t).sp, modifier = Modifier.weight(1f), maxLines = 1)
                if (m.habitsText != null && visible.none { it.icon == "sport/24" }) Text(m.habitsText, color = Color(p.accent), fontSize = (14 * t).sp, fontWeight = FontWeight.Bold)
            }
            Gap(6.dp)
        }
        Row(Modifier.fillMaxWidth().weight(1f), verticalAlignment = Alignment.CenterVertically) {
            if (cfg.ring) {
                Image(ring, null, Modifier.size(ringDp.dp))
                HGap(10.dp)
            }
            Column(Modifier.weight(1f)) {
                if (visible.isEmpty()) Text(btnLabel("Выберите блоки ниже"), color = Color(p.dim), fontSize = (14 * k).sp)
                visible.forEach { r -> PreviewRow(r, p, k) }
            }
        }
    }
}

@Composable
private fun PreviewRow(r: WRow, p: WColors, k0: Float) {
    val b = r.block
    val k = k0 * (b?.scale ?: 1f)
    val valueColor = Color(b?.valueColor?.takeIf { it != 0L }?.toInt() ?: p.text)
    val labelColor = Color(b?.labelColor?.takeIf { it != 0L }?.toInt() ?: p.dim)
    if (r.kind == 3) {
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(btnLabel("○"), color = Color(p.accent), fontSize = (18 * k).sp, fontWeight = FontWeight.Bold)
            HGap(6.dp)
            Text(
                r.title, Modifier.weight(1f), color = if (r.tone == WidgetModels.TONE_TEXT) valueColor else Color(p.tone(r.tone)),
                fontSize = (16 * k).sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (r.value.isNotEmpty()) Text(btnLabel(" ") + r.value, color = labelColor, fontSize = (14 * k).sp)
        }
        return
    }
    if (r.kind == 4) {
        Text(
            r.title, color = labelColor, fontSize = (12.5f * k).sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().padding(start = if (b?.icon != false) (28 * k).dp else 0.dp, bottom = 1.dp),
        )
        return
    }
    val icon = r.icon
    val hasIcon = icon != null && !icon.startsWith("ui:") && (b?.icon ?: true)
    Column(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (hasIcon) {
                if (icon!!.startsWith("wx:")) icon.split(':').let { WeatherIcon(it.getOrNull(1)?.toIntOrNull() ?: 2, it.getOrNull(2) != "0", (22 * k).dp, p.darkBackground) }
                else androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides valueColor) {
                    Glyph(icon, (22 * k).dp, badge = false)
                }
                HGap(6.dp)
            }
            if (r.value.isBlank()) Text(
                r.title, color = if (r.tone == WidgetModels.TONE_TEXT || (b != null && b.valueColor != 0L)) valueColor else Color(p.tone(r.tone)),
                fontSize = (15 * k).sp, fontWeight = FontWeight.Medium, maxLines = 1,
            )
            else {
                if (!hasIcon || b?.label?.isNotBlank() == true) Text(r.title + " ", color = labelColor, fontSize = (14 * k).sp, maxLines = 1)
                Text(r.value, color = valueColor, fontSize = (18 * k).sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            }
            if (r.sub.isNotBlank()) {
                HGap(6.dp)
                // Сокращается подпись, а не само значение (температура, вес) — его видно всегда.
                Text(
                    r.sub, color = if (r.tone == WidgetModels.TONE_TEXT || r.tone == WidgetModels.TONE_DIM) labelColor else Color(p.tone(r.tone)),
                    fontSize = (13 * k).sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
        }
        if (r.kind == 1 && r.progress != null) {
            Spacer(Modifier.height(3.dp))
            LinearProgressIndicator(
                progress = { r.progress.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                color = Color(if (r.progress >= 1f) p.good else p.accent), trackColor = Color(p.track),
            )
        }
        if (r.kind == 2 && r.spark.size >= 2) {
            val spark = remember(r.spark) { WidgetRing.spark(r.spark).asImageBitmap() }
            Image(spark, null, Modifier.fillMaxWidth().height(34.dp))
        }
    }
}
