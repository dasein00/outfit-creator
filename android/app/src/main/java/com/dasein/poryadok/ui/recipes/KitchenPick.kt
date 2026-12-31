package com.dasein.poryadok.ui.recipes

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.style.TextOverflow
import com.dasein.poryadok.data.FoodProduct
import com.dasein.poryadok.data.Kitchen
import com.dasein.poryadok.logic.Fridge
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dasein.poryadok.ui.common.*
import com.dasein.poryadok.ui.theme.LocalExtra

@Composable
internal fun KitchenPick(label: String, value: String, choices: List<String>,
    modifier: Modifier = Modifier.fillMaxWidth(), select: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    Box(modifier) {
        FieldButton(label, value.ifBlank { "—" }, Modifier.fillMaxWidth()) {
            focus.clearFocus()
            open = true
        }
        Icon(Icons.Default.ArrowDropDown, null, modifier = Modifier.align(Alignment.CenterEnd).padding(end = 6.dp),
            tint = LocalExtra.current.dim)
        DropdownMenu(open, { open = false }, Modifier.heightIn(max = 320.dp)) {
            choices.forEach { option ->
                DropdownMenuItem(text = {
                    Text(option, fontSize = 14.sp, fontWeight = if (value == option) FontWeight.Bold else FontWeight.Normal)
                }, trailingIcon = { if (option == value) Text("✓", color = LocalExtra.current.ok) },
                    onClick = { open = false; select(option) })
            }
        }
    }
}

@Composable
internal fun KitchenAmount(amount: String, unit: String, changeAmount: (String) -> Unit, changeUnit: (String) -> Unit) {
    var custom by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf("") }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NumberField(amount, changeAmount, "Количество", Modifier.weight(1.45f))
        KitchenPick("Ед.", unit, listOf("г", "кг", "шт", "мл", "л", "уп.", "Без единицы", "Своя…"), Modifier.weight(1f)) {
            when (it) {
                "Своя…" -> { draft = unit; custom = true }
                "Без единицы" -> changeUnit("")
                else -> changeUnit(it)
            }
        }
    }
    if (custom) AlertDialog(onDismissRequest = { custom = false }, title = { Text("Единица измерения") },
        text = { TextInput(draft, { draft = it }, "Например, пучок") },
        confirmButton = { TextButton(onClick = { changeUnit(draft.trim()); custom = false }) { Text(btnLabel("Готово")) } },
        dismissButton = { TextButton(onClick = { custom = false }) { Text(btnLabel("Отмена")) } })
}

@Composable
internal fun IngredientField(value: String, label: String, products: List<FoodProduct>,
    onType: (String) -> Unit, onPick: (FoodProduct) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<FoodProduct?>(null) }
    var width by remember { mutableIntStateOf(0) }
    val focus = LocalFocusManager.current
    val matches = remember(value, products, expanded) { if (expanded) Kitchen.pickerProducts(value, products) else emptyList() }
    var limit by remember(value, expanded) { mutableIntStateOf(12) }
    val exact = remember(products, value) { products.firstOrNull { Fridge.norm(it.name) == Fridge.norm(value) } }
    val density = LocalDensity.current
    Box(Modifier.fillMaxWidth().onSizeChanged { width = it.width }) {
        TextInput(value, {
            onType(it)
            expanded = true
        }, label, Modifier.onFocusChanged { expanded = it.hasFocus })
        androidx.compose.material3.DropdownMenu(
            expanded = expanded && matches.isNotEmpty(),
            onDismissRequest = { expanded = false },
            properties = PopupProperties(focusable = false),
            modifier = Modifier.width(with(density) { width.toDp() }).heightIn(max = 205.dp),
            scrollState = key(value) { androidx.compose.foundation.rememberScrollState() }
        ) {
            matches.take(limit).forEach { product ->
                DropdownMenuItem(
                    leadingIcon = { GroceryArt(product.name, Modifier.size(32.dp), product.icon) },
                    text = { Text(product.name, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                    onClick = {
                        expanded = false
                        onPick(product)
                        focus.clearFocus()
                    })
            }
            if (matches.size > limit) DropdownMenuItem(
                text = { Text("Показать ещё · осталось ${matches.size - limit}") },
                onClick = { limit += 24 })
        }
    }
    if (value.isNotBlank()) {
        Row(Modifier.fillMaxWidth().clickable {
            expanded = false
            focus.clearFocus()
            editing = exact ?: FoodProduct(name = value.trim(), category = Kitchen.category(value), custom = true)
        }.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            GroceryArt(value, Modifier.size(28.dp), exact?.icon)
            HGap(8.dp)
            Text(if (exact == null) "Создать ингредиент" else "Изменить ингредиент",
                fontSize = 13.sp, color = LocalExtra.current.dim)
        }
    }
    editing?.let { current ->
        ProductEditor(current, { editing = null }) { saved ->
            onPick(saved)
            editing = null
        }
    }
}
