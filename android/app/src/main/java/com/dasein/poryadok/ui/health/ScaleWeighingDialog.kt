package com.dasein.poryadok.ui.health

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dasein.poryadok.data.BodyMetric
import com.dasein.poryadok.system.ScaleBle
import com.dasein.poryadok.ui.common.AlertDialog
import com.dasein.poryadok.ui.common.Gap
import com.dasein.poryadok.ui.common.HGap
import com.dasein.poryadok.ui.common.NumberField
import com.dasein.poryadok.ui.common.Text
import com.dasein.poryadok.ui.common.TextButton
import com.dasein.poryadok.ui.common.btnLabel

private class F(val key: String, val label: String, val suffix: String, val get: (BodyMetric) -> Double?, val set: (BodyMetric, Double?) -> BodyMetric)

private val FIELDS = listOf(
    F("w", "Вес", "кг", { it.weight }, { m, v -> if (v != null) m.copy(weight = v) else m }),
    F("fat", "Жировые отложения", "%", { it.fatPct }, { m, v -> m.copy(fatPct = v) }),
    F("fatKg", "Жировая масса", "кг", { it.fatKg }, { m, v -> m.copy(fatKg = v) }),
    F("mus", "Мышечная масса", "%", { it.musclePct }, { m, v -> m.copy(musclePct = v) }),
    F("musKg", "Мышечная масса", "кг", { it.muscleKg }, { m, v -> m.copy(muscleKg = v) }),
    F("water", "Вода в теле", "%", { it.waterPct }, { m, v -> m.copy(waterPct = v) }),
    F("waterKg", "Вес воды", "кг", { it.waterKg }, { m, v -> m.copy(waterKg = v) }),
    F("prot", "Белок", "%", { it.proteinPct }, { m, v -> m.copy(proteinPct = v) }),
    F("protKg", "Белковая масса", "кг", { it.proteinKg }, { m, v -> m.copy(proteinKg = v) }),
    F("bone", "Костная масса", "кг", { it.boneKg }, { m, v -> m.copy(boneKg = v) }),
    F("lean", "Масса без жира", "кг", { it.leanKg }, { m, v -> m.copy(leanKg = v) }),
    F("bmi", "ИМТ", "", { it.scaleBmi }, { m, v -> m.copy(scaleBmi = v) }),
    F("visc", "Висцеральный жир", "", { it.visceral }, { m, v -> m.copy(visceral = v) }),
    F("subc", "Подкожный жир", "%", { it.subcutaneousPct }, { m, v -> m.copy(subcutaneousPct = v) }),
    F("bmr", "Базовый обмен", "ккал", { it.bmr }, { m, v -> m.copy(bmr = v) }),
    F("age", "Возраст тела", "", { it.metabolicAge }, { m, v -> m.copy(metabolicAge = v) }),
    F("ideal", "Идеальный вес", "кг", { it.idealWeight }, { m, v -> m.copy(idealWeight = v) }),
    F("hr", "Пульс", "уд/мин", { it.heartRate }, { m, v -> m.copy(heartRate = v) }),
)

private fun show(v: Double?) = v?.let { if (it % 1.0 == 0.0) it.toLong().toString() else "%.1f".format(it).replace(',', '.') }.orEmpty()

/** Карточка взвешивания: всплывает, когда весы прислали результат; показатели можно поправить, замер — сохранить или удалить. */
@Composable
fun ScaleWeighingDialog() {
    val m = ScaleBle.pending.value ?: return
    val text = remember(m.at) { mutableStateMapOf<String, String>().also { st -> FIELDS.forEach { st[it.key] = show(it.get(m)) } } }
    // Пульс приходит через пару секунд после остальных данных — подставляем, если поле ещё пустое.
    LaunchedEffect(m.heartRate) { if (m.heartRate != null && text["hr"].isNullOrBlank()) text["hr"] = show(m.heartRate) }

    LaunchedEffect(m.fatPct) {
        if (m.fatPct != null && text["fat"].isNullOrBlank()) {
            text["fat"] = show(m.fatPct)
            if (text["fatKg"].isNullOrBlank()) text["fatKg"] = show(m.fatKg)
        }
    }

    AlertDialog(
        onDismissRequest = {},
        title = { Text("Взвешивание") },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                Text(
                    java.text.SimpleDateFormat("d MMMM, HH:mm", java.util.Locale("ru")).format(java.util.Date(m.at)) + " · весы по Bluetooth. Показатели можно поправить.",
                    fontSize = 12.sp,
                )
                Gap(8.dp)
                FIELDS.chunked(2).forEach { row ->
                    Row(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
                        row.forEachIndexed { i, f ->
                            if (i > 0) HGap(8.dp)
                            NumberField(text[f.key].orEmpty(), { text[f.key] = it }, f.label, Modifier.weight(1f), suffix = f.suffix)
                        }
                        if (row.size == 1) { HGap(8.dp); Column(Modifier.weight(1f)) {} }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                var r = m
                FIELDS.forEach { f ->
                    val v = text[f.key].orEmpty().replace(',', '.').toDoubleOrNull()
                    r = f.set(r, v)
                }
                ScaleBle.savePending(r)
            }) { Text(btnLabel("Сохранить")) }
        },
        dismissButton = { TextButton(onClick = { ScaleBle.discardPending() }) { Text(btnLabel("Удалить")) } },
    )
}
