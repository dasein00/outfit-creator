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

    /** Строки текста сверху вниз, слева направо. */
    suspend fun lines(ctx: Context, uri: Uri, scaleReport: Boolean = false): List<String> = suspendCancellableCoroutine { c ->
        val image = runCatching {
            if (scaleReport && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, uri)) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val (w, h) = info.size.width to info.size.height
                    val scale = minOf(3.0, 1080.0 / w, 6000.0 / h)
                    decoder.setTargetSize((w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1))
                }
                InputImage.fromBitmap(bitmap, 0)
            } else InputImage.fromFilePath(ctx, uri)
        }.getOrElse { if (c.isActive) c.resume(emptyList()); return@suspendCancellableCoroutine }
        val rec = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        rec.process(image)
            .addOnSuccessListener { t ->
                val lines = t.textBlocks.flatMap { it.lines }.filter { it.boundingBox != null }
                    .sortedBy { it.boundingBox!!.centerY() }
                val rows = mutableListOf<MutableList<com.google.mlkit.vision.text.Text.Line>>()
                for (line in lines) {
                    val row = rows.lastOrNull()
                    val first = row?.first()?.boundingBox
                    val box = line.boundingBox!!
                    if (row != null && first != null && box.centerY() - first.centerY() <= minOf(box.height(), first.height()) * 0.55) {
                        row.add(line)
                    } else rows.add(mutableListOf(line))
                }
                if (c.isActive) c.resume(rows.map { row -> row.sortedBy { it.boundingBox!!.left }.joinToString(" ") { it.text } })
                rec.close()
            }
            .addOnFailureListener { if (c.isActive) c.resume(emptyList()); rec.close() }
    }
}
