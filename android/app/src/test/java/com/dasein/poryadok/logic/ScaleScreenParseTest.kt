package com.dasein.poryadok.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ScaleScreenParseTest {
    /** Нынешний отчёт Fitdays (цифры вымышленные): показатели в порядке сверху вниз и слева направо. */
    private val current = listOf(
        "82.0kg", "26.8", "24.0%", "19.7kg", "72.0%", "59.0kg", "40.0%", "2.9kg", "18.5%", "15.2kg", "53.5%", "43.9kg",
        "17.0%", "11.0", "36", "1720kcal", "62.3kg", "66.0kg", "Bblcokuu", "U36bITOYHbIu", "88bpm", "3.5L/min/m²",
    )

    private fun report(measures: List<String>, columns: Int) = listOf("05/11/2026 09:41", "82.0kg", "42.0kg 40.0kg", "51.2% 48.8%") +
        measures.chunked(columns).flatMap { listOf("AeTanu", it.joinToString(" "), "CTaHAapT") } +
        listOf("PekomeHAyeMbIu 72.0kg", "-10.0kg -9.5kg --")

    private fun checkCurrent(r: ScaleScreenParse.Result) {
        assertEquals(82.0, r.weight!!, 0.01)
        assertEquals(26.8, r.bmi!!, 0.01)
        assertEquals(24.0, r.fatPct!!, 0.01)
        assertEquals(72.0, r.details.getValue("muscleRate"), 0.01)
        assertEquals(59.0, r.muscleKg!!, 0.01)
        assertEquals(40.0, r.musclePct!!, 0.01)
        assertEquals(2.9, r.boneKg!!, 0.01)
        assertEquals(18.5, r.proteinPct!!, 0.01)
        assertEquals(15.2, r.details.getValue("proteinKg"), 0.01)
        assertEquals(53.5, r.waterPct!!, 0.01)
        assertEquals(43.9, r.details.getValue("waterKg"), 0.01)
        assertEquals(17.0, r.subcutaneousPct!!, 0.01)
        assertEquals(11.0, r.visceral!!, 0.01)
        assertEquals(36.0, r.metabolicAge!!, 0.01)
        assertEquals(1720.0, r.bmr!!, 0.01)
        assertEquals(62.3, r.leanKg!!, 0.01)
        assertEquals(66.0, r.idealWeight!!, 0.01)
        assertEquals(88.0, r.heartRate!!, 0.01)
        assertEquals(3.5, r.cardiacIndex!!, 0.01)
        assertEquals(42.0, r.details.getValue("leftKg"), 0.01)
        assertEquals(48.8, r.details.getValue("rightPct"), 0.01)
        assertEquals(72.0, r.details.getValue("targetKg"), 0.01)
        assertEquals(-10.0, r.details.getValue("weightControl"), 0.01)
        assertEquals(-9.5, r.details.getValue("fatControl"), 0.01)
    }

    @Test fun currentFitdaysListAndGrid() {
        for (columns in listOf(1, 3)) {
            val r = ScaleScreenParse.parse(report(current, columns))
            checkCurrent(r)
            org.junit.Assert.assertNotNull(r.at)
        }
    }

    /** Значки отчёта распознаются как лишние цифры, а между единицей и числом бывает пробел — это не сбивает порядок. */
    @Test fun currentFitdaysWithNoise() {
        val noisy = current.flatMapIndexed { i, v -> if (i % 3 == 1) listOf("0", v.replace("kg", " kg")) else listOf(v) }
        for (columns in listOf(1, 3)) checkCurrent(ScaleScreenParse.parse(report(noisy, columns)))
    }

    /** Одно число не распозналось — остальные остаются на своих местах. */
    @Test fun currentFitdaysWithMissingValue() {
        for (missing in listOf("24.0%", "72.0%", "2.9kg", "11.0", "1720kcal")) {
            val r = ScaleScreenParse.parse(report(current - missing, 3))
            assertEquals(82.0, r.weight!!, 0.01)
            assertEquals(59.0, r.muscleKg!!, 0.01)
            assertEquals(53.5, r.waterPct!!, 0.01)
            assertEquals(62.3, r.leanKg!!, 0.01)
            assertEquals(88.0, r.heartRate!!, 0.01)
        }
    }

    /** Ровно то, что ML Kit прочитал на эмуляторе с такого отчёта: кириллица латиницей, «kg» у цели — как «ka». */
    @Test fun currentFitdaysRealRecognition() {
        val lines = listOf(
        "V3MepeHHbIe AaHHbIe",
        "TecT 05/11/2026 09:41",
        "82.0kg",
        "AaHHble paBHOBecuA",
        "42.0kg 40.0kg",
        "51.2% 48.8%",
        "AeTanM M3MepeHMA",
        "Macca MMT KupoBble O...",
        "82.0 kg 26.8 24.0%",
        "• BblCOKMÝ BbICOKMM •BbICoKMŇ",
        "KupOBas M... CKopocTb M... MbIWeYHaA",
        "19.7 kg 72.0 % 59.0 kg",
        "BbICOKMĂ OTIMYHbIM OTIMYHbIM",
        "CKeneTHbIe ... KocTHaA Ma... Eenok",
        "40.0 % 2.9 kg 18.5%",
        "CTaHAapT... Hu3Kuý OTIMYHbIM",
        "5enkOBaA M... Boga iA Te... Bec BOAbi",
        "15.2 kg 53.5 % 43.9 kg",
        "• CTaHgat... CTaHAapt...",
        "logkoxHBIM... BucyepanbH... Bo3pacT Tena",
        "17.0 % 11.0 36",
        "• CTaHgaT... BbICOKMỶ BblCOKMM",
        "EMP Macca Tena VgeanbHbIM ...",
        "1720 kcal 62.3 kg 66.0 kg",
        "YpoBeHb OX... Tun Ky30Ba 4acTOTa cep...",
        "BblCOKMú M36bITOYHbIM",
        "88 bpm",
        "• BbICOKMÝ",
        "CepgeYHbIM",
        "3.5L/min/m²",
        "• CTaHgapt...",
        "PeKoMeHAyeMbIM yeneBoM BeC 72.0ka",
        "KOHTpoNb KOHTpoNb MbILJeyHbIM",
        "Beca KVpa KOHTPoNb",
        "-10.0kg -9.5kg",
        "OTKa3 OT OTBeTCTBeHHOCTM: 3TOT NpogykT He ABIAeTCA",
        "MeqnMHCKIM ycTpońcTBOM.",
        "Fitdays",
        )
        checkCurrent(ScaleScreenParse.parse(lines))
    }

    @Test fun englishFitdays() {
        val r = ScaleScreenParse.parse(
            listOf(
                "12:41", "Weight 78.4kg", "BMI 24.2", "Body Fat 22.5%", "Fat-free body weight 60.8kg", "Subcutaneous fat 19.8%",
                "Visceral fat 9", "Body water 54.3%", "Skeletal muscle 47.1%", "Muscle mass 57.6kg", "Bone mass 3.2kg",
                "Protein 17.9%", "BMR 1650kcal", "Metabolic age 34", "07/10/2026",
            ),
        )
        assertEquals(78.4, r.weight!!, 0.01)
        assertEquals(24.2, r.bmi!!, 0.01)
        assertEquals(22.5, r.fatPct!!, 0.01)
        assertEquals(19.8, r.subcutaneousPct!!, 0.01)
        assertEquals(9.0, r.visceral!!, 0.01)
        assertEquals(54.3, r.waterPct!!, 0.01)
        assertEquals(47.1, r.musclePct!!, 0.01)
        assertEquals(57.6, r.muscleKg!!, 0.01)
        assertEquals(3.2, r.boneKg!!, 0.01)
        assertEquals(17.9, r.proteinPct!!, 0.01)
        assertEquals(1650.0, r.bmr!!, 0.01)
        assertEquals(34.0, r.metabolicAge!!, 0.01)
        assertEquals(60.8, r.leanKg!!, 0.01)
    }

    @Test fun russianAndLookalikes() {
        // «Вес» и «Вода», распознанные латиницей: Bec, Boдa.
        val r = ScaleScreenParse.parse(listOf("Bec", "81,2 кг", "Жир 25,1 %", "Вода 52,0%", "Костная масса 3,4 кг", "Базовый обмен 1720 ккал", "Висцеральный жир 11"))
        assertEquals(81.2, r.weight!!, 0.01)
        assertEquals(25.1, r.fatPct!!, 0.01)
        assertEquals(52.0, r.waterPct!!, 0.01)
        assertEquals(3.4, r.boneKg!!, 0.01)
        assertEquals(1720.0, r.bmr!!, 0.01)
        assertEquals(11.0, r.visceral!!, 0.01)
    }

    @Test fun unitsOnlyFallback() {
        val r = ScaleScreenParse.parse(listOf("xxx 79.9kg", "yyy 23.0%", "zzz 2.9kg", "qqq 1600kcal"))
        assertEquals(79.9, r.weight!!, 0.01)
        assertEquals(23.0, r.fatPct!!, 0.01)
        assertEquals(2.9, r.boneKg!!, 0.01)
        assertEquals(1600.0, r.bmr!!, 0.01)
        assertNull(r.visceral)
    }

    /** Отчёт Fitdays со скриншота пользователя: кириллица распознана мусором, числа и единицы — как есть. */
    private val fitdays = listOf(
        "Бeня", "06:31 08/10/2026", "Aaнные 6anahca", "L 43.8 % 56.2 % R", "NHAMKaTOP 3HaYeHMe CTaHAapT",
        "Bec 80.8kg CnNWKOM BbICOKO", "BMI 27.3 BbICOKO", "Tenechbi XNP 26.3% BbICOKO", "Macca XNPa 21.3kg BbICOKO",
        "Macca Tena 6e3 XNPa 59.5kg", "YacToTa cepAeYHbIX 90bpm HopManbHbIN", "CepAeYHbIN NHAeKC 3.3L/min/m² HopManbHbIN",
        "MbIweYHaR Macca 56.6kg OYeHb", "NpoueHT MbIwu 70.1% OYeHb", "CKeneTHbIe MbIwubI 37.4% CTaHAapT",
        "KocTHaR Macca 3.0kg HN3KO", "Macca 6enka 14.1kg OYeHb", "6enok 17.4% OYeHb", "Bec BOAbI 42.5kg CTaHAapT",
        "BoAa 52.6% CTaHAapT", "NOAKOXHbIN XNP 18.8% CnNWKOM", "BNcuepanbHbIN XNP 13.0 CnNWKOM", "6a3OBbIN pacxoA 1705kcal",
        "Bo3pacT Tena 42 CnNWKOM", "NAeanbHbIN Bec Tena 65.1kg", "Fitdays",
    )

    @Test fun fitdaysReport() {
        val r = ScaleScreenParse.parse(fitdays)
        assertEquals(80.8, r.weight!!, 0.01)
        assertEquals(27.3, r.bmi!!, 0.01)
        assertEquals(26.3, r.fatPct!!, 0.01)
        assertEquals(59.5, r.leanKg!!, 0.01)
        assertEquals(90.0, r.heartRate!!, 0.01)
        assertEquals(56.6, r.muscleKg!!, 0.01)
        assertEquals(37.4, r.musclePct!!, 0.01)
        assertEquals(3.0, r.boneKg!!, 0.01)
        assertEquals(17.4, r.proteinPct!!, 0.01)
        assertEquals(52.6, r.waterPct!!, 0.01)
        assertEquals(18.8, r.subcutaneousPct!!, 0.01)
        assertEquals(13.0, r.visceral!!, 0.01)
        assertEquals(1705.0, r.bmr!!, 0.01)
        assertEquals(42.0, r.metabolicAge!!, 0.01)
        assertEquals(65.1, r.idealWeight!!, 0.01)
        val t = java.time.Instant.ofEpochMilli(r.at!!).atZone(java.time.ZoneId.systemDefault()).toLocalDateTime()
        assertEquals(java.time.LocalDateTime.of(2026, 10, 8, 6, 31), t)
    }

    @Test fun fitdaysWithoutUnits() {
        // Мелкие единицы (kg, %) могут не распознаться — порядок и проверка «жир + без жира = вес» всё равно находят вес.
        val noUnits = fitdays.map { it.replace("kg", "").replace("%", "").replace("kcal", "").replace("bpm", "") }
        val r = ScaleScreenParse.parse(noUnits)
        assertEquals(80.8, r.weight!!, 0.01)
        assertEquals(26.3, r.fatPct!!, 0.01)
        assertEquals(1705.0, r.bmr!!, 0.01)
    }
}
