@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.dasein.poryadok.ui.common

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.LocalIndication
import androidx.compose.runtime.remember
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import com.dasein.poryadok.ui.common.Icon
import com.dasein.poryadok.ui.common.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import com.dasein.poryadok.ui.common.Text
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dasein.poryadok.logic.Dates
import com.dasein.poryadok.ui.theme.LocalExtra
import com.dasein.poryadok.data.UiTexts
import com.dasein.poryadok.ui.theme.Palette

@Composable
fun Screen(
    title: String,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    fab: @Composable () -> Unit = {},
    modifier: Modifier = Modifier,
    content: @Composable (PaddingValues) -> Unit,
) {
    // В новогоднем режиме под всем экраном — полупрозрачный падающий снег: фон рисуется отдельным слоем,
    // а сам экран становится прозрачным, чтобы снег был виден между карточками.
    val backdrop = com.dasein.poryadok.ui.common.hasBackdrop()
    val scroll = rememberTitleMotion(title)
    Box(modifier.fillMaxSize().nestedScroll(scroll).let { if (backdrop) it.background(MaterialTheme.colorScheme.background) else it }) {
    HolidayBackdrop()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title, modifier = Modifier.titleMotion(scroll), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    if (onBack != null) IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад")
                    } else com.dasein.poryadok.ui.SidebarButton()
                },
                actions = actions,
                // Цвет шапки не меняется при прокрутке: экран остаётся одним спокойным полотном.
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
        floatingActionButton = { Editable { fab() } },
        containerColor = if (backdrop) Color.Transparent else MaterialTheme.colorScheme.background,
        // Снизу отступ и от кнопок Android, и от экранной клавиатуры: поле, в которое печатаете, остаётся видно
        // (прокручиваемый экран сам подтягивает его над клавиатурой).
        contentWindowInsets = WindowInsets.systemBars.union(WindowInsets.ime),
    ) { pad ->
        // Отступ уже учтён — вложенные imePadding()/navigationBarsPadding() не добавят его второй раз.
        Box(Modifier.consumeWindowInsets(pad), propagateMinConstraints = true) { content(pad) }
    }
    }
}

@Composable
fun Tile(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    color: Color = LocalExtra.current.card,
    padding: Dp = Space.card,
    onLongClick: (() -> Unit)? = null,
    /** Праздничные шапки (снег, холмик с норами) — у маленьких плашек можно выключить. */
    caps: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    // Карточка-кнопка без своего удержания: удержание открывает правку её надписи и иконки.
    val holder = if (onClick != null && onLongClick == null) androidx.compose.runtime.remember { LabelHolder() } else null
    // Карточка внутри карточки получает концентрический радиус.
    val round = nestedRadius(com.dasein.poryadok.ui.theme.LocalLook.current.cardRound.dp)
    // У каждой карточки свои сосульки; номер сохраняется — при прокрутке туда-обратно шапка не меняется.
    val snowSeed = androidx.compose.runtime.saveable.rememberSaveable { kotlin.random.Random.nextInt() }
    // Стиль плашек из «Оформления» (стекло, градиент, контур…) — только у обычной карточки, цветные плашки как есть.
    // В Хэллоуин над плашкой — холмик с травой и грибами: сверху добавляется место, чтобы он не налезал на соседей.
    val spooky = com.dasein.poryadok.ui.theme.Halloween.active
    val interaction = if (onClick != null || onLongClick != null) remember { MutableInteractionSource() } else null
    val plain = color == LocalExtra.current.card
    val decor = if (plain) currentCardDecor(color) else null
    Surface(
        // В новогоднем режиме — снежная шапка по верхнему краю (только рисунок, размеры не меняются).
        modifier = modifier.fillMaxWidth().let { if (interaction != null) it.pressFeedback(interaction, .984f) else it }.let { if (caps && spooky) it.padding(top = 10.dp).halloweenCap(snowSeed) else it }.clip(RoundedCornerShape(round)).let { if (caps) it.snowCap(snowSeed) else it }.let {
            when {
                onLongClick != null -> it.combinedClickable(interactionSource = interaction!!, indication = LocalIndication.current, onClick = onClick ?: {}, onLongClick = onLongClick)
                onClick != null -> (if (holder != null && LocalIconEditable.current) it.labelLongPress(holder) else it).clickable(interactionSource = interaction!!, indication = LocalIndication.current, onClick = onClick)
                else -> it
            }
        }.let { if (decor?.brush != null) it.background(decor.brush, RoundedCornerShape(round)) else it },
        color = when { decor == null -> color; decor.brush != null -> Color.Transparent; else -> decor.fill },
        shape = RoundedCornerShape(round),
        // Рамка — только у обычной карточки: цветные плашки и так отделены от фона.
        border = decor?.border ?: if (plain) cardBorder() else null,
    ) {
        // Текст в карточке различим на её цвете (своя заливка карточки, цветные плашки).
        com.dasein.poryadok.ui.theme.OnBackground(decor?.fill ?: color) {
            val borderW = (decor?.border ?: if (plain) cardBorder() else null)?.width ?: 0.dp
            val inset = padding + borderW
            NestProvider(round, inset) {
                if (holder != null) androidx.compose.runtime.CompositionLocalProvider(LocalLabelHolder provides holder) { Column(Modifier.padding(padding), content = content) }
                else Column(Modifier.padding(padding), content = content)
            }
        }
    }
}

@Composable
fun SectionTitle(
    text: String, modifier: Modifier = Modifier, action: String? = null, onAction: () -> Unit = {},
    /** Рубрика сворачивается нажатием на заголовок: [open] — развёрнута, справа стрелка. */
    open: Boolean? = null, onToggle: (() -> Unit)? = null,
) {
    Row(
        modifier.fillMaxWidth().padding(top = Space.xl, bottom = Space.s).heightIn(min = 32.dp)
            .let { m -> if (onToggle != null) m.clip(RoundedCornerShape(8.dp)).clickable(onClick = onToggle) else m },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Заголовок пишется капителью, но правится и переводится по исходному тексту (раньше «Тексты
        // интерфейса» не находили его из-за заглавных). Старые правки, сделанные по заглавному варианту, сохраняются.
        UiTexts.version.intValue
        val upper = text.uppercase()
        val legacy = UiTexts.tr(upper)
        androidx.compose.material3.Text(
            if (legacy != upper) legacy else UiTexts.tr(text).uppercase(),
            style = MaterialTheme.typography.labelMedium, letterSpacing = 1.sp,
            color = LocalExtra.current.dim, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = (if (UiTexts.editorMode.value) Modifier.textEditPress(if (legacy != upper) upper else text) else Modifier).weight(1f),
        )
        if (action != null && open != false) Editable {
            Text(
                btnLabel(action), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(start = Space.s).clip(RoundedCornerShape(10.dp)).clickable(onClick = onAction)
                    .heightIn(min = 36.dp).padding(horizontal = Space.s, vertical = Space.s),
            )
        }
        if (open != null) com.dasein.poryadok.ui.common.Icon(
            androidx.compose.material.icons.Icons.Default.ExpandMore,
            if (open) "Свернуть" else "Развернуть", tint = LocalExtra.current.dim, modifier = Modifier.padding(start = 4.dp).chevron(open),
        )
    }
}

/**
 * Рубрика, которая сворачивается простым нажатием на заголовок («Ингредиенты», «Приготовление»…).
 * Свёрнутая остаётся свёрнутой и после перезапуска (своё состояние для каждого [key]).
 */
@Composable
fun FoldSection(
    key: String, title: String, modifier: Modifier = Modifier, action: String? = null, onAction: () -> Unit = {},
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit,
) {
    var open by rememberUiFlag("sec_$key", true)
    SectionTitle(title, modifier, action, onAction, open = open) { open = !open }
    Reveal(open) {
        androidx.compose.foundation.layout.Column(Modifier.fillMaxWidth(), content = content)
    }
}

@Composable
fun Empty(emoji: String, title: String, text: String, modifier: Modifier = Modifier) {
    Column(
        modifier.fadeUp().fillMaxWidth().padding(vertical = 56.dp, horizontal = Space.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Glyph(emoji, 48.dp, badge = true)
        Spacer(Modifier.height(Space.l))
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(Space.s))
        Text(text, color = LocalExtra.current.dim, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.widthIn(max = 320.dp))
    }
}

@Composable
fun CheckDot(checked: Boolean, color: Color, onClick: () -> Unit, size: Dp = 26.dp) {
    Box(
        Modifier.size(size).clip(CircleShape)
            .background(motionColor(if (checked) color else color.copy(alpha = 0f)))
            .border(2.dp, color, CircleShape).semantics { toggleableState = androidx.compose.ui.state.ToggleableState(checked) }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) Icon(Icons.Default.Check, null, tint = Color(0xFF1B1812), modifier = Modifier.size(size * .66f).fadeUp())
    }
}

@Composable
fun priorityColor(p: Int): Color = when (p) {
    3 -> LocalExtra.current.danger
    2 -> MaterialTheme.colorScheme.primary
    1 -> Color(0xFF6FA3C7)
    else -> LocalExtra.current.dim
}

val PRIORITY_NAMES = listOf("Без приоритета", "Низкий", "Средний", "Высокий")

@Composable
fun ColorPicker(selected: Int, onSelect: (Int) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Palette.items.forEachIndexed { i, c ->
            Box(
                Modifier.size(32.dp).clip(CircleShape).background(c)
                    .then(if (i == selected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
                    .clickable { onSelect(i) }
            )
        }
    }
}

/** Иконки для привычек, целей, списков и категорий — фирменный набор вместо эмодзи. */
val GLYPH_CHOICES = listOf(
    "ui:check", "sport/21", "habit/11", "sport/12", "sport/01", "sport/04", "ui:drop", "ui:salad", "sleep/00", "sleep/15",
    "sport/18", "sport/14", "ui:home", "ui:leaves", "ui:notebook", "habit/14", "fest/15", "sleep/19", "habit/12", "ui:sun",
    "sport/06", "sport/08", "sport/09", "food/11", "fest/29", "ui:wallet", "cal/33", "ui:heart", "ui:image", "ui:folder",
    "cal/29", "food/24", "cal/35", "fest/01", "habit/01", "habit/20", "habit/22", "ui:flame", "ui:trophy", "fest/23",
    "sport/15", "sport/03", "train/10", "sleep/08", "cal/31", "fest/12", "habit/03", "habit/27",
)

/** Выбор иконки: частые варианты сразу, весь набор — по кнопке «Все иконки». */
@Composable
fun EmojiPicker(selected: String, onSelect: (String) -> Unit) {
    var all by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    Column {
        GlyphRow(GLYPH_CHOICES, selected, onSelect)
        TextButton(onClick = { all = true }) { Text(btnLabel("Все иконки…")) }
    }
    if (all) GlyphPickerDialog(selected, { all = false }, onPick = onSelect)
}

@Composable
fun <T> Segments(
    options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier,
    pager: androidx.compose.foundation.pager.PagerState? = null,
) {
    val track = MaterialTheme.colorScheme.secondaryContainer
    val eclipse = isEclipse
    val base = if (eclipse) modifier.fillMaxWidth().clip(CircleShape)
        .background(LocalExtra.current.card).padding(horizontal = 4.dp)
    else modifier.fillMaxWidth()
    val colors = if (eclipse) SegmentedButtonDefaults.colors(
        activeContainerColor = Color.Transparent, inactiveContainerColor = Color.Transparent,
        activeBorderColor = Color.Transparent, inactiveBorderColor = Color.Transparent,
        inactiveContentColor = LocalExtra.current.dim,
    ) else SegmentedButtonDefaults.colors(
        activeContainerColor = Color.Transparent, inactiveContainerColor = Color.Transparent,
    )
    SingleChoiceSegmentedButtonRow(base.tabTrack(
        options.indexOfFirst { it.first == selected }, options.size, track, segment = true, pager = pager,
    )) {
        options.forEachIndexed { i, (value, label) ->
            val holder = androidx.compose.runtime.remember { LabelHolder() }
            SegmentedButton(
                selected = value == selected,
                onClick = { onSelect(value) },
                shape = if (eclipse) CircleShape else SegmentedButtonDefaults.itemShape(i, options.size),
                colors = colors,
                modifier = if (LocalIconEditable.current) Modifier.labelLongPress(holder) else Modifier,
                label = {
                    androidx.compose.runtime.CompositionLocalProvider(LocalLabelHolder provides holder) {
                        if (eclipse) FitText(btnLabel(label), Modifier.padding(horizontal = 4.dp), fontSize = 13.sp)
                        else Text(btnLabel(label), maxLines = 1, fontSize = 13.sp)
                    }
                },
            )
        }
    }
}

@Composable
fun ChipRow(options: List<Pair<String, String>>, selected: String, onSelect: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (value, label) -> Pill(label, value == selected) { onSelect(value) } }
    }
}

@Composable
fun Pill(text: String, selected: Boolean, glyph: String? = null, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    // Удержание — правка иконки и названия (подписи с числами меняются сами и не переименовываются).
    val holder = androidx.compose.runtime.remember { LabelHolder() }
    holder.label = text.takeIf { t -> t.none { it.isDigit() } }
    val source = remember { MutableInteractionSource() }
    val shownText = text
    @OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalMinimumInteractiveComponentSize provides 38.dp) {
        Surface(
            onClick = onClick, interactionSource = source,
            modifier = (if (LocalIconEditable.current) Modifier.labelLongPress(holder) else Modifier).pressFeedback(source).heightIn(min = 36.dp).eclipseFinish(solid = selected),
            shape = RoundedCornerShape(50),
            color = if (isEclipse) Color.Transparent else motionColor(if (selected) scheme.onSurface else scheme.onSurface.copy(alpha = 0f)),
            border = if (isEclipse || selected) null else BorderStroke(1.dp, scheme.outline),
        ) {
            Row(
                Modifier.padding(start = if (glyph != null) 8.dp else 11.dp, end = 11.dp, top = 5.dp, bottom = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                androidx.compose.runtime.CompositionLocalProvider(LocalLabelHolder provides holder) {
                    if (glyph != null) { Glyph(glyph, 18.dp); Spacer(Modifier.width(6.dp)) }
                }
                // Подпись в одну строку: слово не должно переноситься по слогам («Последн-яя»).
                Text(
                    shownText, fontSize = 13.sp, maxLines = 1, softWrap = false,
                    color = motionColor(if (selected) scheme.surface else scheme.onSurface.copy(alpha = .8f)),
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
fun NumberField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    suffix: String = "",
    decimal: Boolean = true,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { v -> onChange(v.filter { it.isDigit() || (decimal && (it == ',' || it == '.')) || it == '-' }) },
        label = { Text(label) },
        suffix = if (suffix.isNotEmpty()) ({ Text(suffix) }) else null,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
        modifier = modifier.fillMaxWidth(),
        shape = nestedShape(Space.fieldRound),
    )
}

@Composable
fun TextInput(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    minLines: Int = 1,
) {
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) }, singleLine = singleLine, minLines = minLines,
        modifier = modifier.fillMaxWidth(), shape = nestedShape(Space.fieldRound),
    )
}

fun String.num(): Double? = replace(" ", "").replace(',', '.').toDoubleOrNull()
fun Double.plain(): String = if (this == Math.floor(this) && kotlin.math.abs(this) < 1e12) toLong().toString() else "%.2f".format(this).trimEnd('0').trimEnd(',', '.')

/** Выбор даты: в календаре или набором вручную (дд.мм.гггг). */
@Composable
fun DatePickDialog(initial: Long?, onDismiss: () -> Unit, onPick: (Long?) -> Unit, allowClear: Boolean = true) {
    val start = initial ?: Dates.today()
    val state = rememberDatePickerState(initialSelectedDateMillis = start * 86_400_000L)
    var manual by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    var typed by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf("") }
    val chosen = if (manual) com.dasein.poryadok.logic.ManualDate.parse(typed) else state.selectedDateMillis?.let { it / 86_400_000L }
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(enabled = chosen != null, onClick = { onPick(chosen); onDismiss() }) { Text(btnLabel("Готово")) }
        },
        dismissButton = {
            com.dasein.poryadok.ui.common.ButtonsRow {
                if (allowClear) TextButton(onClick = { onPick(null); onDismiss() }) { Text(btnLabel("Без даты")) }
                TextButton(onClick = onDismiss) { Text(btnLabel("Отмена")) }
            }
        },
    ) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("В календаре", !manual) {
                    // Набранная дата сразу показывается в календаре.
                    com.dasein.poryadok.logic.ManualDate.parse(typed)?.let {
                        state.selectedDateMillis = it * 86_400_000L
                        state.displayedMonthMillis = it * 86_400_000L
                    }
                    manual = false
                }
                Pill("Ввести вручную", manual) {
                    typed = com.dasein.poryadok.logic.ManualDate.format(state.selectedDateMillis?.let { it / 86_400_000L } ?: start)
                    manual = true
                }
            }
            if (manual) {
                Column(Modifier.padding(16.dp)) {
                    com.dasein.poryadok.ui.common.OutlinedTextField(
                        value = typed,
                        onValueChange = { v -> typed = v.filter { it.isDigit() || it in ".,/- " }.take(10) },
                        label = { Text(btnLabel("Дата: дд.мм.гггг")) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth(),
                        shape = nestedShape(Space.fieldRound),
                    )
                    Text(
                        chosen?.let { "${Dates.weekdayFull(it)}, ${Dates.full(it)}" } ?: "Например, 05.11.1990 или 05111990",
                        fontSize = 13.sp, color = LocalExtra.current.dim, modifier = Modifier.padding(top = 6.dp),
                    )
                }
            } else DatePicker(state = state, showModeToggle = false)
        }
    }
}

@Composable
fun TimePickDialog(initial: Int?, onDismiss: () -> Unit, onPick: (Int?) -> Unit, allowClear: Boolean = true) {
    val m = initial ?: (9 * 60)
    val state = rememberTimePickerState(initialHour = m / 60, initialMinute = m % 60, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = { onPick(state.hour * 60 + state.minute); onDismiss() }) { Text(btnLabel("Готово")) } },
        dismissButton = {
            com.dasein.poryadok.ui.common.ButtonsRow {
                if (allowClear) TextButton(onClick = { onPick(null); onDismiss() }) { Text(btnLabel("Без времени")) }
                TextButton(onClick = onDismiss) { Text(btnLabel("Отмена")) }
            }
        },
        text = { TimePicker(state = state) },
    )
}

@Composable
fun ConfirmDialog(title: String, text: String, confirm: String = "Удалить", onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = { onConfirm(); onDismiss() }) { Text(btnLabel(confirm), color = LocalExtra.current.danger) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(btnLabel("Отмена")) } },
    )
}

@Composable
fun FieldButton(label: String, value: String, modifier: Modifier = Modifier, glyph: String? = null, onClick: () -> Unit) {
    val holder = androidx.compose.runtime.remember { LabelHolder() }
    androidx.compose.runtime.CompositionLocalProvider(LocalLabelHolder provides holder) { FieldButtonBody(label, value, (if (LocalIconEditable.current) modifier.labelLongPress(holder) else modifier), glyph, onClick) }
}

@Composable
private fun FieldButtonBody(label: String, value: String, modifier: Modifier, glyph: String?, onClick: () -> Unit) {
    // Используем общее поле, нажатие ловит прозрачный слой сверху.
    Box(modifier) {
        OutlinedTextField(
            value = value.ifEmpty { " " }, onValueChange = {}, readOnly = true, singleLine = true,
            label = { Text(btnLabel(label), maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingIcon = if (glyph != null) ({ Glyph(glyph, 20.dp) }) else null,
            modifier = Modifier.fillMaxWidth(), shape = nestedShape(Space.fieldRound),
        )
        Box(Modifier.matchParentSize().clip(nestedShape(Space.fieldRound)).clickable(onClick = onClick))
    }
}

@Composable
fun Stat(value: String, label: String, modifier: Modifier = Modifier, color: Color = Color.Unspecified) {
    Tile(modifier, padding = Space.m) {
        AnimatedNumber(value) { FitText(it, Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleLarge, color = color, textAlign = TextAlign.Center) }
        Text(label, fontSize = 12.sp, color = LocalExtra.current.dim, modifier = Modifier.fillMaxWidth().padding(top = Space.xxs), textAlign = TextAlign.Center)
    }
}

@Composable
fun Bar(progress: Float, color: Color, modifier: Modifier = Modifier, height: Dp = 8.dp) {
    val fraction = motionProgress(progress)
    Spacer(modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(height)).background(LocalExtra.current.line).drawBehind {
        val width = size.width * fraction.value
        val start = if (layoutDirection == LayoutDirection.Ltr) 0f else size.width - width
        drawRoundRect(color, Offset(start, 0f), Size(width, size.height), CornerRadius(size.height / 2))
    })
}

@Composable
fun Dot(color: Color, size: Dp = 10.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(color))
}

@Composable
fun Gap(h: Dp = 12.dp) = Spacer(Modifier.height(h))

@Composable
fun HGap(w: Dp = 12.dp) = Spacer(Modifier.width(w))

@Composable
fun FullCenter(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
}
