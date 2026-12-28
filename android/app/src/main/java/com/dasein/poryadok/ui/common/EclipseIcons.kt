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
    private const val trainer = "M1.5 6H4 M1.5 14.6H5 M3 18H7 M6.3 13 C4.5 11.6 3.8 9.5 5.3 7.9 L10.1 3.1 Q11.3 1.8 12 3.6 C12.8 6.1 14 6.3 16 6.4 Q17.7 6.5 18.5 8.3 L20.4 12.3 Q20.9 13.4 21.6 13.9 C23.5 15 23.2 20 20.7 20 H15.4 Q13.4 20 11.8 18.5 L9 16 M5.3 8 L13.7 15.9 Q14.9 17 16.7 17 H22.6 M17.9 7.7 L14 9.8 M19.2 10.4 L15.6 12.3"
    private val fixedIcons = mapOf(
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
                strokeWidth = 1.65f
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
    val dark = LocalExtra.current.dark
    val described = if (label == null) modifier else modifier.semantics {
        contentDescription = label
        role = Role.Image
    }
    Canvas(described) {
        if (path == null || size.minDimension <= 0f) return@Canvas
        val scale = size.minDimension / 24f
        val weight = if (size.minDimension < 19.dp.toPx()) 1.94f else if (dark) 1.58f else 1.68f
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
    if (!isEclipse) {
        androidx.compose.material3.Icon(imageVector, contentDescription, modifier, tint)
        return
    }
    val name = imageVector.name.substringAfterLast('.')
    val key = "md:" + name
    if (EclipseSymbols.path(key) == null) {
        androidx.compose.material3.Icon(imageVector, contentDescription, modifier, tint)
        return
    }
    EclipseSymbol(key, modifier.size(24.dp), tint, contentDescription, imageVector.autoMirror,
        filled = name == "Favorite" || name == "Star")
}
