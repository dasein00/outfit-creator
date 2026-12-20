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

    fun path(key: String): Path? {
        val d = data[key] ?: return null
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
