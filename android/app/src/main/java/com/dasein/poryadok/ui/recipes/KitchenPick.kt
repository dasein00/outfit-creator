package com.dasein.poryadok.ui.recipes

import androidx.compose.foundation.layout.*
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
