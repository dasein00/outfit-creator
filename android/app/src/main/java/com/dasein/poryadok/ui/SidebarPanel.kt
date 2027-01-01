package com.dasein.poryadok.ui

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuOpen
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dasein.poryadok.Graph
import com.dasein.poryadok.data.UiTexts
import com.dasein.poryadok.logic.Dates
import com.dasein.poryadok.ui.common.*
import com.dasein.poryadok.ui.more.APPEARANCE_ROUTE
import com.dasein.poryadok.ui.more.SidebarDayNightSwitch
import com.dasein.poryadok.ui.theme.*
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

private val pad = 8.dp
private val row = 48.dp
private val glyph = 22.dp
private val gap = 12.dp
private val inset = (row - glyph) / 2
private val rounding @Composable get() = RoundedCornerShape((LocalLook.current.cardRound / 1.5f).coerceIn(8f, 20f).dp)

private fun switchTheme(context: Context, night: Boolean) {
    val now = Look.state.value
    if (now.eclipse != EclipseMode.Off) {
        Look.save(context, sidebarLook(now, night, null))
        return
    }
    val prefs = context.getSharedPreferences("ui_state", Context.MODE_PRIVATE)
    val previous = LookSettings(bgRgb = prefs.getInt("sidebar_bg", 0),
        bgStyle = prefs.getInt("sidebar_style", -1), bgFx = prefs.getInt("sidebar_fx", -1))
    val next = sidebarLook(now, night, previous)
    if (now != next) {
        prefs.edit().putInt("sidebar_bg", now.bgRgb).putInt("sidebar_style", now.bgStyle)
            .putInt("sidebar_fx", now.bgFx).apply()
        Look.save(context, next)
    }
    Graph.scope.launch { Graph.prefs.update { it.copy(theme = if (night) "dark" else "light") } }
}

@Composable
internal fun SidebarPanel(current: String?, close: () -> Unit, navigate: (String) -> Unit) {
    val ctx = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    val extra = LocalExtra.current
    val bg = extra.card.compositeOver(scheme.background)
    var links by remember { mutableStateOf(SidebarLinks.read(ctx)) }
    var editing by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf(links) }
    val editor by UiTexts.editorMode
    BackHandler(enabled = editing) { editing = false }
    Surface(Modifier.fillMaxSize(), color = bg, contentColor = scheme.onSurface,
        shape = RoundedCornerShape(LocalLook.current.cardRound.coerceIn(14, 28).dp),
        border = BorderStroke(1.dp, extra.line), shadowElevation = 6.dp) {
        CompositionLocalProvider(LocalIconEditable provides false) {
            OnBackground(bg) {
                Column(Modifier.padding(pad)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Action(Icons.AutoMirrored.Outlined.MenuOpen, "Закрыть панель", close)
                        Text("DASEIN", Modifier.weight(1f),
                            fontSize = 17.sp, fontWeight = FontWeight.SemiBold, letterSpacing = .7.sp,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Box(Modifier.padding(end = inset)) {
                            SidebarDayNightSwitch { switchTheme(ctx, it) }
                        }
                    }
                    if (editing) {
                        Caption("Выберите разделы")
                        val options = remember(links) { (links + SidebarLinks.choices).distinctBy(Tab::route) }
                        LazyColumn(Modifier.weight(1f)) {
                            items(options, key = Tab::route) { tab ->
                                val selected = tab in draft
                                LinkRow(tab, selected, editing = true) {
                                    draft = if (selected) draft - tab else draft + tab
                                }
                            }
                        }
                        Row(Modifier.fillMaxWidth().padding(top = pad), horizontalArrangement = Arrangement.spacedBy(pad)) {
                            TextButton(onClick = { editing = false }, modifier = Modifier.weight(1f)) { Text(btnLabel("Отмена")) }
                            Button(onClick = {
                                links = draft
                                SidebarLinks.save(ctx, links)
                                editing = false
                            }, enabled = draft.isNotEmpty(), modifier = Modifier.weight(1f)) { Text(btnLabel("Готово")) }
                        }
                    } else {
                        BoxWithConstraints(Modifier.weight(1f)) {
                            val compact = maxHeight < row * 6
                            val tools = @Composable {
                                Column(Modifier.fillMaxWidth().clip(rounding)
                                    .background(scheme.onSurface.copy(alpha = .045f))) {
                                    Tool("Режим редактора", null, editor) {
                                        UiTexts.setEditorMode(!editor)
                                        close()
                                    }
                                    Tool("Оформление", Icons.Outlined.Palette) { navigate(APPEARANCE_ROUTE) }
                                    Tool("Настройки", Icons.Outlined.Settings) { navigate(Routes.SETTINGS) }
                                }
                            }
                            Column {
                                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                                    MiniMonth(navigate)
                                    Row(Modifier.fillMaxWidth().padding(top = pad).heightIn(min = row)
                                        .clip(rounding).background(scheme.onSurface.copy(alpha = .065f))
                                        .clickable(role = Role.Button) { navigate(Routes.SEARCH) }
                                        .padding(horizontal = inset), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Outlined.Search, null, Modifier.size(glyph), tint = extra.dim)
                                        RowLabel("Поиск")
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Caption("Быстрый доступ", Modifier.weight(1f))
                                        Action(Icons.Outlined.Tune, "Изменить быстрый доступ") {
                                            draft = links
                                            editing = true
                                        }
                                    }
                                    links.forEach { tab -> key(tab.route) {
                                        LinkRow(tab, current == tab.route) { navigate(tab.route) }
                                    } }
                                    Spacer(Modifier.height(pad))
                                    if (compact) tools()
                                }
                                if (!compact) tools()
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Action(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(Modifier.size(row).clip(rounding).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center) {
        Icon(icon, label, Modifier.size(glyph), tint = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun Caption(label: String, modifier: Modifier = Modifier) {
    Text(label, modifier.padding(horizontal = inset, vertical = gap).semantics { heading() },
        color = LocalExtra.current.dim, fontSize = 13.sp, fontWeight = FontWeight.Medium,
        maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun Tool(label: String, icon: ImageVector?, active: Boolean? = null, action: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().heightIn(min = row).clip(rounding).semantics {
        if (active != null) toggleableState = androidx.compose.ui.state.ToggleableState(active)
    }.clickable(role = if (active == null) Role.Button else Role.Switch, onClick = action)
        .padding(horizontal = inset), verticalAlignment = Alignment.CenterVertically) {
        if (icon == null) com.dasein.poryadok.ui.common.EclipseSymbol("ui:creative", Modifier.size(glyph), scheme.onSurface)
        else Icon(icon, null, Modifier.size(glyph), tint = scheme.onSurface)
        RowLabel(label)
        if (active != null) {
            Icon(if (active) Icons.Outlined.ToggleOn else Icons.Outlined.ToggleOff,
                null, Modifier.size(glyph), tint = if (active) scheme.primary else LocalExtra.current.dim)
        }
    }
}

@Composable
private fun RowScope.RowLabel(label: String, bold: Boolean = false) {
    Text(label, Modifier.weight(1f).padding(horizontal = gap), fontSize = 15.sp,
        fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
        maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun LinkRow(tab: Tab, active: Boolean, editing: Boolean = false, action: () -> Unit) {
    val look = rememberSection(tab.route, tab.label, tab.icon)
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().heightIn(min = row).clip(rounding)
        .background(if (active && !editing) scheme.primary.copy(alpha = .12f) else Color.Transparent)
        .semantics {
            if (editing) toggleableState = androidx.compose.ui.state.ToggleableState(active) else selected = active
        }.clickable(role = if (editing) Role.Checkbox else Role.Button, onClick = action)
        .padding(horizontal = inset), verticalAlignment = Alignment.CenterVertically) {
        Glyph(look.icon, glyph, badge = false)
        RowLabel(look.name, active && !editing)
        if (editing) Icon(if (active) Icons.Outlined.CheckBox else Icons.Outlined.CheckBoxOutlineBlank, null,
            Modifier.size(glyph), tint = if (active) scheme.primary else LocalExtra.current.dim)
    }
}

@Composable
private fun MiniMonth(navigate: (String) -> Unit) {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("ui_state", Context.MODE_PRIVATE) }
    val today by produceState(LocalDate.now()) {
        while (true) {
            value = LocalDate.now()
            kotlinx.coroutines.delay(60_000)
        }
    }
    var shift by remember(today) { mutableIntStateOf(0) }
    val monday = today.minusDays(today.dayOfWeek.value - 1L).plusWeeks(shift.toLong())
    var month by remember { mutableStateOf(YearMonth.from(today)) }
    var expanded by remember { mutableStateOf(prefs.getBoolean("sidebar_month", true)) }
    val scheme = MaterialTheme.colorScheme
    val dim = LocalExtra.current.dim
    val duration = if (LocalMotion.current) 200 else 0
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).heightIn(min = row).clip(rounding).clickable {
            if (expanded) shift = 0 else month = YearMonth.from(monday.plusDays(today.dayOfWeek.value - 1L))
            expanded = !expanded
            prefs.edit().putBoolean("sidebar_month", expanded).apply()
        }.padding(start = inset), verticalAlignment = Alignment.CenterVertically) {
            val title = when {
                expanded -> Dates.monthTitle(month)
                monday.month != monday.plusDays(6).month -> Dates.short(monday.toEpochDay()) + " – " + Dates.short(monday.plusDays(6).toEpochDay())
                else -> Dates.monthTitle(YearMonth.from(monday))
            }
            Text(title, Modifier.weight(1f, fill = false), fontWeight = FontWeight.SemiBold,
                fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Icon(if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                if (expanded) "Свернуть календарь" else "Развернуть календарь", Modifier.size(glyph), tint = dim)
        }
        if (expanded) {
            Action(Icons.Outlined.ChevronLeft, "Предыдущий месяц") { month = month.minusMonths(1) }
            Action(Icons.Outlined.ChevronRight, "Следующий месяц") { month = month.plusMonths(1) }
        } else {
            Action(Icons.Outlined.ChevronLeft, "Предыдущая неделя") { shift-- }
            Action(Icons.Outlined.ChevronRight, "Следующая неделя") { shift++ }
        }
    }
    Column(Modifier.fillMaxWidth().animateContentSize(tween(duration))) {
        if (!expanded) {
            Row(Modifier.fillMaxWidth().clip(rounding).background(scheme.onSurface.copy(alpha = .06f)).padding(4.dp)) {
                listOf("Пн","Вт","Ср","Чт","Пт","Сб","Вс").forEachIndexed { index, label ->
                    val date = monday.plusDays(index.toLong())
                    val now = date == today
                    val ink = if (now) scheme.onPrimary else scheme.onSurface
                    Column(Modifier.weight(1f).clip(rounding)
                        .background(if (now) scheme.primary else Color.Transparent)
                        .semantics { contentDescription = Dates.full(date.toEpochDay()); selected = now }
                        .clickable(role = Role.Button) { navigate(Routes.month(date.toEpochDay())) }
                        .padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(label, color = if (now) ink else dim, fontSize = 10.sp, lineHeight = 14.sp)
                        Text(date.dayOfMonth.toString(), color = ink, fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 20.sp)
                        Spacer(Modifier.size(4.dp).background(if (now) ink else Color.Transparent, CircleShape))
                    }
                }
            }
        } else Column(Modifier.fillMaxWidth()) {
            Row {
                for (d in listOf("Пн","Вт","Ср","Чт","Пт","Сб","Вс")) {
                    Box(Modifier.weight(1f).height(row / 2), contentAlignment = Alignment.Center) {
                        Text(d, fontSize = 11.sp, color = dim)
                    }
                }
            }
            val offset = month.atDay(1).dayOfWeek.value - 1
            repeat((offset + month.lengthOfMonth() + 6) / 7) { week ->
                Row {
                    repeat(7) { day ->
                        val n = 1 + week * 7 + day - offset
                        if (n !in 1..month.lengthOfMonth()) {
                            Spacer(Modifier.weight(1f))
                        } else {
                            val date = month.atDay(n)
                            val now = today == date
                            Box(Modifier.weight(1f).height(row - gap).clip(rounding)
                                .semantics { contentDescription = Dates.full(date.toEpochDay()); selected = now }
                                .clickable(role = Role.Button) { navigate(Routes.month(date.toEpochDay())) },
                                contentAlignment = Alignment.Center) {
                                if (now) Box(Modifier.size(row - pad * 2).background(scheme.primary, CircleShape))
                                Text(n.toString(), fontSize = 13.sp, fontWeight = if (now) FontWeight.Bold else FontWeight.Normal,
                                    color = if (now) scheme.onPrimary else if (day > 4) dim else scheme.onSurface)
                            }
                        }
                    }
                }
            }
        }
    }
}
