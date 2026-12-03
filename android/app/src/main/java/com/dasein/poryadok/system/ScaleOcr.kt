package com.dasein.poryadok.system

import android.content.Context
import android.graphics.ImageDecoder
import android.os.Build
import android.net.Uri
import android.widget.Toast
import androidx.compose.runtime.mutableStateOf
import com.dasein.poryadok.Graph
import com.dasein.poryadok.data.BodyMetric
import com.dasein.poryadok.logic.Dates
import com.dasein.poryadok.logic.ScaleScreenParse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/** Распознавание текста на скриншоте приложения весов (ML Kit, на телефоне). */
object ScaleOcr {
    /**
     * Распознанное взвешивание, ждущее проверки: окно «Взвешивание» в разделе «Вес» показывается, пока оно не null.
     * Живёт вне экрана — раньше результат терялся, если экран пересоздавался во время распознавания
     * (так было при «Поделиться» из Fitdays: цифры распознавались, а окно не появлялось).
     */
    val draft = mutableStateOf<BodyMetric?>(null)
    val busy = mutableStateOf(false)
    private val handled = HashMap<String, Long>()

    /** Распознать скриншот и открыть окно проверки. Один и тот же присланный файл в течение минуты — один раз. */
    fun process(ctx: Context, uri: Uri) {
        val app = ctx.applicationContext
        val now = System.currentTimeMillis()
        synchronized(handled) {
            if ((handled[uri.toString()] ?: 0L) > now - 60_000) return
            handled[uri.toString()] = now
        }
        busy.value = true
        Graph.scope.launch {
            val report = runCatching { lines(app, uri, scaleReport = true) }.getOrDefault(emptyList())
            report.forEach { android.util.Log.i("ScaleOcrLines", it) }
            val r = runCatching { ScaleScreenParse.parse(report) }.getOrNull()
            val m = r?.takeIf { it.weight != null || it.found > 0 }?.let { runCatching { toMetric(it, report) }.getOrNull() }
            withContext(Dispatchers.Main) {
                busy.value = false
                if (r == null || m == null) {
                    Toast.makeText(app, "Не удалось распознать показатели. Нужен скриншот экрана с результатами взвешивания.", Toast.LENGTH_LONG).show()
                    return@withContext
                }
                val extra = listOfNotNull(r.idealWeight?.let { "идеальный вес ${it.toString().replace('.', ',')} кг" })
                Toast.makeText(app, "Проверьте распознанные показатели перед сохранением." + extra.joinToString(prefix = " ", separator = ", "), Toast.LENGTH_LONG).show()
                draft.value = m
            }
        }
    }

    /**
     * Взвешивание из распознанного. Если это же взвешивание уже пришло через Health Connect (то же время ±10 минут
     * и тот же вес), дополняем его, а не создаём второе.
     */
    private suspend fun toMetric(r: ScaleScreenParse.Result, report: List<String>): BodyMetric {
        val at = r.at ?: System.currentTimeMillis()
        val all = Graph.extra.bodyMetricsNow()
        val same = r.weight?.let { w -> all.filter { kotlin.math.abs(it.at - at) <= 10 * 60_000 && kotlin.math.abs(it.weight - w) < 0.3 }.minByOrNull { kotlin.math.abs(it.at - at) } }
        val base = same ?: BodyMetric(
            at = at, day = Dates.dayOf(at),
            weight = r.weight ?: all.lastOrNull()?.weight ?: Graph.dao.profileNow()?.startWeight ?: 70.0,
            source = "Fitdays",
        )
        return base.copy(
            weight = r.weight ?: base.weight,
            leftKg = r.details["leftKg"] ?: base.leftKg,
            rightKg = r.details["rightKg"] ?: base.rightKg,
            leftPct = r.details["leftPct"] ?: base.leftPct,
            rightPct = r.details["rightPct"] ?: base.rightPct,
            targetKg = r.details["targetKg"] ?: base.targetKg,
            weightControl = r.details["weightControl"] ?: base.weightControl,
            fatControl = r.details["fatControl"] ?: base.fatControl,
            muscleControl = r.details["muscleControl"] ?: base.muscleControl,
            scaleReport = report.joinToString("\n"),
            scaleBmi = r.bmi ?: base.scaleBmi,
            fatKg = r.details["fatKg"] ?: base.fatKg,
            muscleRate = r.details["muscleRate"] ?: base.muscleRate,
            waterKg = r.details["waterKg"] ?: base.waterKg,
            proteinKg = r.details["proteinKg"] ?: base.proteinKg,
            idealWeight = r.idealWeight ?: base.idealWeight,
            fatPct = r.fatPct ?: base.fatPct, musclePct = r.musclePct ?: base.musclePct, muscleKg = r.muscleKg ?: base.muscleKg,
            waterPct = r.waterPct ?: base.waterPct, proteinPct = r.proteinPct ?: base.proteinPct, boneKg = r.boneKg ?: base.boneKg,
            visceral = r.visceral ?: base.visceral, bmr = r.bmr ?: base.bmr, metabolicAge = r.metabolicAge ?: base.metabolicAge,
            subcutaneousPct = r.subcutaneousPct ?: base.subcutaneousPct, leanKg = r.leanKg ?: base.leanKg,
            heartRate = r.heartRate ?: base.heartRate, cardiacIndex = r.cardiacIndex ?: base.cardiacIndex,
        )
    }

    /** Найденная строка текста с местом на картинке (в точках исходного изображения). */
    private class Found(val text: String, val left: Int, val centerY: Int, val height: Int)

    /** Высота куска длинной картинки и перекрытие соседних кусков. */
    private const val TILE = 1800
    private const val OVERLAP = 240

    /**
     * Строки текста сверху вниз, слева направо. Отчёт весов — очень длинная картинка (в 5–7 раз выше ширины):
     * целиком мелкие цифры теряются, поэтому он читается кусками с перекрытием.
     */
    suspend fun lines(ctx: Context, uri: Uri, scaleReport: Boolean = false): List<String> {
        val rec = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try {
            val bitmap = if (scaleReport && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) runCatching {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, uri)) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val (w, h) = info.size.width to info.size.height
                    val scale = minOf(3.0, 1200.0 / w, 9000.0 / h)
                    decoder.setTargetSize((w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1))
                }
            }.getOrNull() else null
            val found = mutableListOf<Found>()
            if (bitmap == null) {
                val image = runCatching { InputImage.fromFilePath(ctx, uri) }.getOrNull() ?: return emptyList()
                found += recognize(rec, image, 0)
            } else {
                var top = 0
                while (true) {
                    val height = minOf(TILE, bitmap.height - top)
                    val end = top + height >= bitmap.height
                    val tile = android.graphics.Bitmap.createBitmap(bitmap, 0, top, bitmap.width, height)
                    // Строку из зоны перекрытия берём только из того куска, где она дальше от края и цела.
                    val from = if (top == 0) 0 else top + OVERLAP / 2
                    val to = if (end) bitmap.height else top + height - OVERLAP / 2
                    found += recognize(rec, InputImage.fromBitmap(tile, 0), top).filter { it.centerY >= from && it.centerY < to }
                    if (end) break
                    top += TILE - OVERLAP
                }
            }
            val rows = mutableListOf<MutableList<Found>>()
            for (line in found.sortedBy { it.centerY }) {
                val row = rows.lastOrNull()
                val first = row?.first()
                if (first != null && line.centerY - first.centerY <= minOf(line.height, first.height) * 0.55) row.add(line)
                else rows.add(mutableListOf(line))
            }
            return rows.map { row -> row.sortedBy { it.left }.joinToString(" ") { it.text } }
        } finally {
            rec.close()
        }
    }

    private suspend fun recognize(rec: com.google.mlkit.vision.text.TextRecognizer, image: InputImage, dy: Int): List<Found> =
        suspendCancellableCoroutine { c ->
            rec.process(image)
                .addOnSuccessListener { t ->
                    val out = t.textBlocks.flatMap { it.lines }.mapNotNull { line ->
                        line.boundingBox?.let { Found(line.text, it.left, it.centerY() + dy, it.height()) }
                    }
                    if (c.isActive) c.resume(out)
                }
                .addOnFailureListener { if (c.isActive) c.resume(emptyList()) }
        }
}
