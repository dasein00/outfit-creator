package com.dasein.poryadok.ui.training

import android.annotation.SuppressLint
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.webkit.WebViewAssetLoader
import com.dasein.poryadok.Graph
import com.dasein.poryadok.data.Exercise
import com.dasein.poryadok.data.MoveKit
import com.dasein.poryadok.ui.common.AlertDialog
import com.dasein.poryadok.ui.common.LocalMotion
import com.dasein.poryadok.ui.common.Text
import com.dasein.poryadok.ui.common.TextButton
import com.dasein.poryadok.ui.common.TextInput
import com.dasein.poryadok.ui.common.sendFigureSize

internal data class Demo(val id: String, val title: String)

private fun String.normalizedDemo() = trim().lowercase().replace('ё', 'е')

internal class DemoCatalog(lines: Sequence<String>) {
    private val byKey = mutableMapOf<String, Demo>()
    private val byName = mutableMapOf<String, Demo>()
    val choices = lines.filter(String::isNotBlank).map { line ->
        val (id, title, seeds, aliases) = line.split('\t')
        val demo = Demo(id, title)
        seeds.split('|').filter(String::isNotBlank).forEach { byKey[it] = demo }
        (aliases.split('|') + title).filter { it != "-" }.forEach { byName[it.normalizedDemo()] = demo }
        demo
    }.sortedBy { it.title }.toList()
    val byId = choices.associateBy { it.id }

    fun match(ex: Exercise, moveKey: String?) =
        byKey[ex.seedKey] ?: byKey[moveKey] ?: byName[ex.name.normalizedDemo()]
}

internal object ExerciseDemos {
    val catalog by lazy {
        Graph.app.assets.open("exercise3d/catalog.tsv").bufferedReader().useLines { DemoCatalog(it) }
    }
    private val prefs by lazy { Graph.app.getSharedPreferences("training_setup", 0) }
    val version = mutableIntStateOf(0)
    private fun key(ex: Exercise) = "demo_${ex.id}_${ex.createdAt}"
    fun automatic(ex: Exercise) = catalog.match(ex, MoveKit.catalog.find(ex)?.key)
    fun preference(ex: Exercise) = prefs.getString(key(ex), "").orEmpty()
    fun selected(ex: Exercise, choice: String = preference(ex)): Demo? = when (choice) {
        "none" -> null
        "" -> automatic(ex)
        else -> catalog.byId[choice]
    }
    fun set(ex: Exercise, choice: String) {
        prefs.edit().putString(key(ex), choice).apply()
        version.intValue++
    }
}

@Composable
internal fun DemoChooser(ex: Exercise, choice: String, onChange: (String) -> Unit) {
    var show by rememberSaveable { mutableStateOf(false) }
    val demo = ExerciseDemos.selected(ex, choice)
    TextButton(onClick = { show = true }) {
        Text(demo?.let { "3D · ${it.title}" } ?: "Выбрать 3D-демонстрацию")
    }
    if (!show) return
    var query by rememberSaveable { mutableStateOf("") }
    fun pick(id: String) { onChange(id); show = false }
    AlertDialog(
        onDismissRequest = { show = false }, title = { Text("Движение в 3D") },
        text = {
            Column {
                com.dasein.poryadok.ui.common.OrbitSearch(query, { query = it }, "Поиск движения")
                val words = query.normalizedDemo().split(' ')
                val results = ExerciseDemos.catalog.choices.filter { d ->
                    val label = d.title.normalizedDemo()
                    words.all { it in label }
                }
                key(query) {
                    LazyColumn(Modifier.heightIn(max = 350.dp)) {
                        if (query.isBlank()) {
                            item { TextButton(onClick = { pick("") }) { Text("Подбирать автоматически") } }
                            item { TextButton(onClick = { pick("none") }) { Text("Без 3D") } }
                        }
                        items(results, key = { it.id }) { d ->
                            Text((if (demo == d) "✓  " else "") + d.title, fontSize = 15.sp,
                                modifier = Modifier.fillMaxWidth().clickable { pick(d.id) }
                                    .heightIn(min = 48.dp).padding(vertical = 12.dp))
                        }
                        if (results.isEmpty()) item { Text("Движений не найдено") }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { show = false }) { Text("Закрыть") } }
    )
}

/** Local-only player. The URL uses a catalog id, never a user-supplied exercise name. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun DemoPlayer(demo: Demo) = key(demo.id, LocalMotion.current) {
    val motion = LocalMotion.current
    var status by remember { mutableStateOf("loading") }
    var foreground by remember { mutableStateOf(false) }
    var visible by remember { mutableStateOf(true) }
    LaunchedEffect(status) {
        if (status == "loading") {
            kotlinx.coroutines.delay(10000)
            if (status == "loading") status = "unavailable"
        }
    }
    LifecycleResumeEffect(Unit) {
        foreground = true
        onPauseOrDispose { foreground = false }
    }
    if (status == "unavailable") {
        Text("Для 3D требуется поддержка WebGL 2 в Android WebView.", fontSize = 13.sp)
    } else {
        Box(Modifier.fillMaxWidth().heightIn(min = 306.dp, max = 454.dp).aspectRatio(.95f)
            .clip(RoundedCornerShape(18.dp)).onGloballyPositioned { visible = !it.boundsInWindow().isEmpty },
            contentAlignment = Alignment.Center) {
            AndroidView(
                modifier = Modifier.matchParentSize(),
                factory = { context ->
                    val assets = WebViewAssetLoader.Builder().addPathHandler(
                        "/assets/", WebViewAssetLoader.AssetsPathHandler(context)
                    ).build()
                    object : WebView(context) {
                        override fun onTouchEvent(event: android.view.MotionEvent): Boolean {
                            parent?.requestDisallowInterceptTouchEvent(
                                event.actionMasked != android.view.MotionEvent.ACTION_UP &&
                                    event.actionMasked != android.view.MotionEvent.ACTION_CANCEL)
                            return super.onTouchEvent(event)
                        }
                    }.apply {
                        setBackgroundColor(0xff101115.toInt())
                        isVerticalScrollBarEnabled = false
                        isHorizontalScrollBarEnabled = false
                        settings.javaScriptEnabled = true
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> sendFigureSize() }
                        webViewClient = object : WebViewClient() {
                            override fun onPageFinished(view: WebView, url: String?) = view.sendFigureSize()
                            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true
                            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest) =
                                assets.shouldInterceptRequest(request.url)
                                    ?: WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", emptyMap(), null)
                        }
                        webChromeClient = object : WebChromeClient() {
                            override fun onReceivedTitle(view: WebView, title: String?) {
                                if (title == "ready" || title == "unavailable") status = title
                            }
                        }
                        val still = if (motion) "" else "&still"
                        loadUrl("https://appassets.androidplatform.net/assets/exercise3d/index.html?move=${demo.id}$still")
                    }
                },
                onRelease = { it.webChromeClient = null; it.destroy() },
                update = { view ->
                    if (status == "ready") {
                        val active = foreground && visible
                        view.evaluateJavascript("window.setActive && window.setActive($active)", null)
                    }
                }
            )
            DemoLoading(status == "ready")
        }
    }
}
