package com.dasein.poryadok.ui.recipes

import androidx.compose.foundation.clickable
import com.dasein.poryadok.ui.common.btnLabel
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import com.dasein.poryadok.ui.common.Icon
import androidx.compose.material3.MaterialTheme
import com.dasein.poryadok.ui.common.OutlinedTextField
import com.dasein.poryadok.ui.common.Switch
import com.dasein.poryadok.ui.common.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dasein.poryadok.logic.Fridge
import com.dasein.poryadok.Graph
import androidx.compose.foundation.layout.size
import com.dasein.poryadok.logic.IngredientIcons
import com.dasein.poryadok.data.Kitchen
import com.dasein.poryadok.logic.Dates
import com.dasein.poryadok.ui.common.observe
import com.dasein.poryadok.ui.common.FilterSheet
import com.dasein.poryadok.ui.common.Gap
import com.dasein.poryadok.ui.common.Pill
import com.dasein.poryadok.ui.theme.LocalExtra

private val MODES = listOf("★ Основной", "✓ Есть", "✕ Нет")

/**
 * Лист «Из холодильника»: выбираете режим (основной / есть / нет) и отмечаете продукты из списка.
 * Кнопка внизу сразу показывает, сколько блюд получится.
 */
@Composable
fun FridgeSheet(
    products: List<Pair<String, Int>>,
    spec: Fridge.Spec,
    countFor: (Fridge.Spec) -> Int,
    onDismiss: () -> Unit,
    onApply: (Fridge.Spec) -> Unit,
) {
    var main by remember { mutableStateOf(spec.main) }
    var have by remember { mutableStateOf(spec.have) }
    var missing by remember { mutableStateOf(spec.missing) }
    var onlyHave by remember { mutableStateOf(spec.onlyHave) }
    var mode by remember { mutableIntStateOf(if (spec.main.isEmpty()) 0 else 1) }
    var q by remember { mutableStateOf("") }
    val cur = spec.copy(main = main, have = have, missing = missing, onlyHave = onlyHave)
    val count = remember(cur) { countFor(cur) }
    val extra = LocalExtra.current
    val scheme = MaterialTheme.colorScheme

    fun toggle(name: String) {
        val inMode = when (mode) { 0 -> name in main; 1 -> name in have; else -> name in missing }
        main -= name; have -= name; missing -= name
        if (!inMode) when (mode) {
            0 -> main += name
            1 -> have += name
            else -> missing += name
        }
    }

    FilterSheet(
        "Из холодильника", onDismiss,
        onReset = if (cur.isEmpty && !onlyHave) null else ({ main = emptySet(); have = emptySet(); missing = emptySet(); onlyHave = false }),
        applyLabel = if (cur.isEmpty) "Показать все блюда" else "Показать блюда: $count",
        swipeToClose = false,
        onApply = { onApply(cur) },
    ) {
        val stock by observe(emptyList()) { Graph.extra.stock() }
        val today = Dates.today()
        val stocked = remember(stock, today) { stock.filterNot { it.expired(today) }.map { it.name }.toSet() }
        if (stocked.isNotEmpty()) {
            Pill("Взять с полок · ${stocked.size}", stocked.all { it in have || it in main }) {
                have = (have + stocked) - main
                missing = missing.filterNot { n -> stocked.any { Kitchen.matches(n, it) } }.toSet()
                mode = 1
            }
            Gap(6.dp)
        }
        var help by remember { mutableStateOf(false) }
        Text(
            if (help) "Основной — блюдо обязательно с ним. Есть — что лежит дома: покажутся все блюда, где есть хотя бы один из этих продуктов, " +
                "сначала те, для которых всё есть. Нет — блюда, где есть хотя бы один такой продукт, не покажутся. Закрыть — крестиком."
            else "Выберите режим и нажимайте на продукты.  ⓘ Подробнее",
            fontSize = 13.sp, color = extra.dim, lineHeight = 18.sp, modifier = Modifier.clickable { help = !help },
        )
        Gap(8.dp)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MODES.forEachIndexed { i, m -> Pill(m, mode == i) { mode = i } }
        }
        if (!cur.isEmpty) {
            Gap(8.dp)
            // Выбранное — одной строкой с прокруткой вбок, чтобы список продуктов не уезжал вниз.
            Text(
                listOfNotNull(
                    main.size.takeIf { it > 0 }?.let { "★ $it" }, have.size.takeIf { it > 0 }?.let { "✓ $it" }, missing.size.takeIf { it > 0 }?.let { "✕ $it" },
                ).joinToString("   ") + "  — нажмите, чтобы убрать",
                fontSize = 12.sp, color = extra.dim,
            )
            androidx.compose.foundation.lazy.LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            ) {
                items(main.sorted()) { n -> Pill("★ $n  ✕", true) { main -= n } }
                items(have.sorted()) { n -> Pill("✓ $n  ✕", false) { have -= n } }
                items(missing.sorted()) { n -> Pill("✕ $n", false) { missing -= n } }
            }
        }
        Gap(8.dp)
        OutlinedTextField(
            q, { q = it }, Modifier.fillMaxWidth(), singleLine = true,
            placeholder = { Text(btnLabel("Найти продукт")) }, leadingIcon = { Icon(Icons.Default.Search, null) },
            shape = RoundedCornerShape(14.dp),
        )
        val nq = Fridge.norm(q)
        val shown = remember(products, nq) { IngredientIcons.preferred(products, nq) { it.first } }
        LazyColumn(Modifier.height(340.dp).padding(top = 4.dp)) {
            items(shown, key = { it.first }) { (name, n) ->
                val mark = when (name) { in main -> "★"; in have -> "✓"; in missing -> "✕"; else -> "" }
                Row(
                    Modifier.fillMaxWidth().clickable { toggle(name) }.padding(vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        mark, Modifier.width(26.dp), fontSize = 16.sp, fontWeight = FontWeight.Bold,
                        color = when (mark) { "✕" -> extra.warn; "" -> extra.dim; else -> scheme.primary },
                    )
                    GroceryArt(name, Modifier.size(36.dp))
                    Text(name, fontSize = 15.sp, modifier = Modifier.weight(1f).padding(horizontal = 8.dp))
                    Text("$n блюд", fontSize = 12.sp, color = extra.dim)
                }
            }
            if (shown.isEmpty()) item { Text(btnLabel("Такого продукта нет в рецептах"), color = extra.dim, modifier = Modifier.padding(vertical = 12.dp)) }
        }
        Gap(4.dp)
        Row(Modifier.fillMaxWidth().clickable { onlyHave = !onlyHave }, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(btnLabel("Только если всё есть"), fontSize = 15.sp)
                Text("Соль, вода, сахар, масло и специи считаются имеющимися", fontSize = 12.sp, color = extra.dim)
            }
            Switch(onlyHave, { onlyHave = it })
        }
    }
}
