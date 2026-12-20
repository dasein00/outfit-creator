package com.dasein.poryadok.ui

import android.content.Context
import com.dasein.poryadok.ui.common.btnLabel
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import com.dasein.poryadok.ui.common.AlertDialog
import com.dasein.poryadok.ui.common.Text
import com.dasein.poryadok.ui.common.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavHostController
import com.dasein.poryadok.Graph
import com.dasein.poryadok.ui.common.Glyph
import com.dasein.poryadok.ui.common.SectionEditDialog
import com.dasein.poryadok.ui.common.rememberSection
import com.dasein.poryadok.ui.more.HUB
import com.dasein.poryadok.ui.theme.LocalExtra

/**
 * Нижняя панель разделов: «Главное» и «Ещё» на месте, остальные кнопки можно заменить любым разделом
 * (долгое нажатие). Хранится в ui_state строкой маршрутов через «;».
 */
internal object NavTabs {
    private const val KEY = "nav_tabs"

    val DEFAULT = listOf(
        Tab(Routes.TODAY, "Главное", "d01/00"),
        Tab(Routes.RECIPES, "Рецепты", "d12/00"),
        Tab(Routes.HEALTH_HUB, "Здоровье", "d01/02"),
        Tab(Routes.PLAN, "График", "d01/01"),
        Tab(Routes.TOPS_HUB, "Топы", "d17/03"),
        Tab(Routes.MORE, "Ещё", "d01/04"),
    )

    /** Все разделы, которые можно поставить в нижнюю панель. */
    val CHOICES: List<Tab> = (
        DEFAULT.drop(1).dropLast(1) + listOf(
            Tab(Routes.calendar(0), "Календарь", "d05/00"),
            Tab(Routes.calendar(2), "Праздники", "d05/03"),
            Tab(Routes.calendar(5), "Расписание", "d01/01"),
            Tab(Routes.calendar(3), "История", "d01/10"),
        ) + HUB.map { Tab(it.route, it.title, it.icon) }
        ).distinctBy { it.route }

    /** Кнопки, которые нельзя заменить: без них не попасть на главный экран и ко всем разделам. */
    fun fixed(i: Int) = i == 0 || i == state.value.lastIndex

    private fun sp() = runCatching { Graph.app.getSharedPreferences("ui_state", Context.MODE_PRIVATE) }.getOrNull()

    private fun load(): List<Tab> {
        val saved = sp()?.getString(KEY, null)?.split(';')?.filter { it.isNotBlank() } ?: return DEFAULT
        return resolve(saved)
    }

    fun resolve(saved: List<String>): List<Tab> {
        if (saved.size !in 3..DEFAULT.size || saved.first() != DEFAULT.first().route ||
            saved.last() != DEFAULT.last().route || saved.distinct().size != saved.size) return DEFAULT
        val middle = saved.drop(1).dropLast(1).map { route ->
            CHOICES.firstOrNull { it.route == route } ?: return DEFAULT
        }
        return listOf(DEFAULT.first()) + middle + DEFAULT.last()
    }

    val state = mutableStateOf(load())

    fun save(l: List<Tab>) {
        state.value = l
        sp()?.edit()?.putString(KEY, l.joinToString(";") { it.route })?.apply()
    }

    /** Поставить раздел [t] на место [i]. Если он уже есть в панели — кнопки меняются местами. */
    fun replace(i: Int, t: Tab) {
        if (fixed(i) || i !in state.value.indices || t !in CHOICES) return
        val l = state.value.toMutableList()
        val j = l.indexOfFirst { it.route == t.route }
        if (j >= 0 && !fixed(j)) l[j] = l[i]
        l[i] = t
        save(l)
    }

    fun reset() = save(DEFAULT)
    val isDefault get() = state.value == DEFAULT
}

/** Меню по долгому нажатию на кнопку нижней панели: заменить раздел, переименовать, вернуть как было. */
@Composable
internal fun TabMenu(nav: NavHostController?, index: Int, tab: Tab, beforeChange: () -> Unit = {}, adding: Boolean = false, onDismiss: () -> Unit) {
    val extra = LocalExtra.current
    var mode by remember { mutableStateOf(if (adding) 1 else 0) }
    when (mode) {
        2 -> SectionEditDialog(tab.route, tab.label, tab.icon, onDismiss = onDismiss)
        1 -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(if (adding) "Добавить вкладку" else "Вместо «${tab.label}»") },
            text = {
                LazyColumn(Modifier.heightIn(max = 460.dp)) {
                    val choices = if (adding) NavTabs.CHOICES.filterNot { it in NavTabs.state.value } else NavTabs.CHOICES
                    items(choices, key = { it.route }) { c ->
                        val look = rememberSection(c.route, c.label, c.icon)
                        val inBar = NavTabs.state.value.any { it.route == c.route }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    beforeChange()
                                    if (adding) {
                                        val tabs = NavTabs.state.value
                                        NavTabs.save(tabs.dropLast(1) + c + tabs.last())
                                    } else NavTabs.replace(index, c)
                                    onDismiss()
                                    nav?.openTab(c.route)
                                }
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                        ) {
                            Glyph(look.icon, 28.dp, badge = false)
                            Column(Modifier.padding(start = 12.dp).weight(1f)) {
                                Text(look.name, fontWeight = if (c.route == tab.route) FontWeight.Bold else FontWeight.Normal)
                                if (inBar) Text(if (c.route == tab.route) "сейчас здесь" else "уже в панели — поменяются местами", fontSize = 11.sp, color = extra.dim)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = onDismiss) { Text(btnLabel("Отмена")) } },
        )
        else -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(tab.label) },
            text = {
                Column {
                    if (!NavTabs.fixed(index)) TextButton(onClick = { mode = 1 }, Modifier.fillMaxWidth()) { Text(btnLabel("Заменить на другой раздел")) }
                    TextButton(onClick = { mode = 2 }, Modifier.fillMaxWidth()) { Text(btnLabel("Изменить название и иконку")) }
                    if (nav == null && !NavTabs.fixed(index) && NavTabs.state.value.size > 3) {
                        TextButton(onClick = {
                            beforeChange()
                            NavTabs.save(NavTabs.state.value.filterIndexed { i, _ -> i != index })
                            onDismiss()
                        }, Modifier.fillMaxWidth()) { Text(btnLabel("Убрать с панели")) }
                    }
                    if (!NavTabs.isDefault) TextButton(onClick = { beforeChange(); NavTabs.reset(); onDismiss() }, Modifier.fillMaxWidth()) {
                        Text(btnLabel("Вернуть нижнюю панель как было"))
                    }
                    Text(
                        "«Главное» и «Ещё» всегда на месте, остальные кнопки можно заменить любым разделом.",
                        fontSize = 12.sp, color = extra.dim, modifier = Modifier.padding(top = 6.dp),
                    )
                }
            },
            confirmButton = { TextButton(onClick = onDismiss) { Text(btnLabel("Закрыть")) } },
        )
    }
}
