package com.dasein.poryadok.ui.common

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.dasein.poryadok.ui.theme.LocalExtra
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Eclipse's 24-unit stroke masters. DASEIN symbols and adapted Lucide geometry
 * (assets/eclipse/lucide_LICENSE.txt). Only built-ins have bindings here.
 */
internal object EclipseSymbols {
    private var data by mutableStateOf<Map<String, String>>(emptyMap())
    private val cache = android.util.LruCache<String, Path>(256)
    suspend fun load(context: Context) {
        if (data.isNotEmpty()) return
        data = withContext(Dispatchers.IO) {
            fun table(name: String) = context.assets.open("eclipse/" + name + ".tsv").bufferedReader().useLines {
                it.associate { line -> line.substringBefore('\t') to line.substringAfter('\t') }
            }
            val paths = table("symbols")
            table("keys").mapValues { paths.getValue(it.value) }
        }
    }

    // Available in every theme, including the first frame before the symbol tables load.
    private const val trainer = "M1.5 6H4 M1.5 14.5H4 M3 18H7 M8.7 16.4L5.4 12.9Q3.2 10.6 5.6 8L10.3 2.9Q11.7 1.4 12.3 3.5Q13.1 6.4 15.6 6.5Q17.8 6.5 18.6 8.5L20.4 12.2Q20.9 13.3 22 14Q23 15 22.8 17Q22.5 20.8 18.7 20.8H15Q13.3 20.8 11.6 19.3L8.7 16.4Z M5.1 8.8L13.5 16Q14.7 17.1 16.4 17.1H22.6 M18.1 7.9L14 10 M19.3 10.5L15.4 12.5"
    private const val translator = "M2 11L5.8 3L9.6 11 M3.6 8H8 M14 3Q20 3.5 20.6 10L18 8M20.6 10L23 7.7 M9 21Q3 20.6 2.7 14L.9 16.5M2.7 14L5.2 16.2 M16.7 14Q16.4 18.8 13 21 M16.7 16Q18.6 20 21.3 21 M14.1 15.6L13.2 17.5 M20.9 15.4L19.2 17.4"
    private const val pencil = "M3 21L4.2 15.6L16.8 3Q18.4 1.4 20.3 3.3Q22.2 5.2 20.6 6.8L8 19.4Z M14.6 5.2L18.4 9"
    const val stroke = 1.65f
    private val fixedIcons = mapOf(
        "ui:pencil" to pencil, "md:Edit" to pencil, "md:EditNote" to pencil, "md:ModeEdit" to pencil,
        "ui:drafts" to "M3 6Q2.7 5 4 4.5L9 3L12 1.6Q13 1 14 2L17 4L21 4.4Q22 4.6 22 6L23 11L21.5 14L22 18Q22.2 19 21 19.5L16 22.5L11.5 21.6L7 22.7Q5.8 23 5 21.8L1.5 16Q1 15 1.5 14L3.5 10Z M8.7 3.5L10.6 8L6 11.5 M10.6 8L15.5 11L20 9 M15.5 11L14 16.5L16.3 22 M14 16.5L8.7 17.5L6.5 14.8 M17 4L15.5 6.5",

        "ui:homeOrder" to "M4 3H12Q14 3 14 5V8Q14 10 12 10H4Q2 10 2 8V5Q2 3 4 3Z M12 14H20Q22 14 22 16V19Q22 21 20 21H12Q10 21 10 19V16Q10 14 12 14Z M17 4Q21 5.4 21 11L19 9M21 11L23 9 M7 20Q3 18.6 3 13L1 15M3 13L5 15",
        "ui:creative" to "M2 21L3 16L15.7 3.3Q17.6 1.4 19.5 3.3Q21.3 5.1 19.4 7L6.7 20Z M14 5L17.6 8.6 M3.7 2V7M1.2 4.5H6.2 M20 13L21.2 16.2L23 17.4L21.2 18.5L20 22L18.6 18.5L15.6 17.4L18.6 16.2Z",
        "d20/04" to translator, "tutor/04" to translator,
        "sport/19" to trainer, "d08/04" to trainer,
        "ui:fridge" to "M8 2H16Q18 2 18 4V20Q18 22 16 22H8Q6 22 6 20V4Q6 2 8 2Z M6 9H18 M9.5 5V7 M9.5 12V15.5 M8 22V23 M16 22V23",
        "ui:cart" to "M0 0m2.05 2.05 1.099-.028a1 1 0 0 1 1.008.815l2.69 14.347A1 1 0 0 0 7.83 18H18 M4.563 5h16.435a1 1 0 0 1 .981 1.204l-1.026 6.226A2 2 0 0 1 18.962 14H6.25 M16 20a2 2 0 1 0 4 0a2 2 0 1 0 -4 0Z M6 20a2 2 0 1 0 4 0a2 2 0 1 0 -4 0Z",
    )

    fun fixed(key: String) = key in fixedIcons

    fun fixedBitmap(key: String): android.graphics.Bitmap? {
        val path = fixedIcons[key]?.let { androidx.core.graphics.PathParser.createPathFromPathData(it) } ?: return null
        return android.graphics.Bitmap.createBitmap(144, 144, android.graphics.Bitmap.Config.ARGB_8888).also {
            val canvas = android.graphics.Canvas(it)
            canvas.scale(6f, 6f)
            canvas.drawPath(path, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                style = android.graphics.Paint.Style.STROKE
                strokeCap = android.graphics.Paint.Cap.ROUND
                strokeJoin = android.graphics.Paint.Join.ROUND
                color = android.graphics.Color.WHITE
                strokeWidth = stroke
            })
        }
    }

    fun path(key: String): Path? {
        val d = fixedIcons[key] ?: data[key] ?: return null
        return cache.get(d) ?: androidx.core.graphics.PathParser.createPathFromPathData(d)?.asComposePath()?.also { cache.put(d, it) }
    }
}

@Composable
internal fun EclipseSymbol(
    key: String, modifier: Modifier, tint: Color = Color.Unspecified, label: String? = null,
    mirror: Boolean = false, filled: Boolean = false,
) {
    val path = EclipseSymbols.path(key)
    val color = tint.takeOrElse { MaterialTheme.colorScheme.onSurface }
    val described = if (label == null) modifier else modifier.semantics {
        contentDescription = label
        role = Role.Image
    }
    Canvas(described) {
        if (path == null || size.minDimension <= 0f) return@Canvas
        val scale = size.minDimension / 24f
        val weight = EclipseSymbols.stroke.dp.toPx() / scale
        val rtl = mirror && layoutDirection == LayoutDirection.Rtl
        withTransform({
            translate(center.x, center.y)
            scale(if (rtl) -scale else scale, scale,
                pivot = androidx.compose.ui.geometry.Offset.Zero)
            translate(-12f, -12f)
        }) {
            if (filled) drawPath(path, color)
            drawPath(path, color, style = Stroke(weight, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

@Composable
fun Icon(
    imageVector: ImageVector, contentDescription: String?, modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
) {
    LocalLabelHolder.current?.takeIf { it.action }?.let { it.symbol = imageVector.name }
    val name = imageVector.name.substringAfterLast('.')
    val key = "md:" + name
    if (EclipseSymbols.path(key) == null) {
        androidx.compose.material3.Icon(imageVector, contentDescription, modifier, tint)
        return
    }
    EclipseSymbol(key, modifier.size(24.dp), tint, contentDescription, imageVector.autoMirror,
        filled = name == "Favorite" || name == "Star")
}

@Composable
internal fun EditPencil(label: String = "Изменить") {
    EclipseSymbol("ui:pencil", Modifier.size(20.dp), LocalContentColor.current, label)
}
