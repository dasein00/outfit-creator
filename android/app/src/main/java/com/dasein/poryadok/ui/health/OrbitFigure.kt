package com.dasein.poryadok.ui.health

import android.annotation.SuppressLint
import android.graphics.Color.TRANSPARENT
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebViewAssetLoader
import com.dasein.poryadok.ui.common.Text
import org.json.JSONObject

private fun WebView.sendFigureSize() {
    if (width > 0 && height > 0) {
        evaluateJavascript("window.setFigureSize && window.setFigureSize($width,$height)", null)
    }
}

/** Модель и текстуры читаются из APK. Горизонтальный жест обрабатывает Compose рядом с вкладками. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun OrbitFigure(male: Boolean, selected: String?, modifier: Modifier) = key(male) {
    var ready by remember { mutableStateOf(false) }
    var degrees by rememberSaveable { mutableFloatStateOf(0f) }
    var width by remember { mutableIntStateOf(1) }
    val accent = MaterialTheme.colorScheme.primary.toArgb()
    val ink = MaterialTheme.colorScheme.onPrimary.toArgb()
    fun turn(delta: Float) { degrees = ((degrees + delta) % 360f + 360f) % 360f }
    Box(modifier.padding(vertical = 4.dp).onSizeChanged { width = it.width.coerceAtLeast(1) }) {
        AndroidView(
            modifier = Modifier.matchParentSize().padding(bottom = 16.dp),
            factory = { ctx ->
                val assets = WebViewAssetLoader.Builder()
                    .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(ctx)).build()
                WebView(ctx).apply {
                    setBackgroundColor(TRANSPARENT)
                    isVerticalScrollBarEnabled = false
                    isHorizontalScrollBarEnabled = false
                    importantForAccessibility = android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO
                    settings.javaScriptEnabled = true
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> sendFigureSize() }
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView, url: String?) = view.sendFigureSize()

                        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse =
                            assets.shouldInterceptRequest(request.url)
                                ?: WebResourceResponse("text/plain", "UTF-8", 404, "Not Found", emptyMap(), null)
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true
                    }
                    webChromeClient = object : WebChromeClient() {
                        private var revision = 0L

                        override fun onReceivedTitle(view: WebView, title: String?) {
                            revision++
                            if (title == "ready") {
                                view.postVisualStateCallback(revision, object : WebView.VisualStateCallback() {
                                    override fun onComplete(requestId: Long) {
                                        if (requestId == revision) ready = true
                                    }
                                })
                            } else {
                                ready = false
                            }
                        }
                    }
                    val variant = if (male) "male" else "female"
                    loadUrl("https://appassets.androidplatform.net/assets/measure3d/viewer.html?$variant")
                }
            },
            onRelease = { it.webChromeClient = null; it.destroy() },
            update = { view ->
                if (ready) {
                    val region = JSONObject.quote(selected ?: "waist")
                    view.evaluateJavascript("window.setFigure($degrees,$region,$accent,$ink)", null)
                }
            },
        )
        if (!ready) MeasurementFigure(male, selected, Modifier.matchParentSize())
        if (ready) Box(Modifier.matchParentSize()
            .draggable(rememberDraggableState { dx -> turn(180f * dx / width) }, Orientation.Horizontal)
            .semantics {
                contentDescription = "Модель тела в 3D, ${degrees.toInt()}°. Проведите влево или вправо, чтобы повернуть."
                customActions = listOf(
                    CustomAccessibilityAction("Повернуть влево") { turn(-45f); true },
                    CustomAccessibilityAction("Повернуть вправо") { turn(45f); true },
                    CustomAccessibilityAction("Вид спереди") { degrees = 0f; true },
                )
            })
        if (ready) Text("↔ 360°", Modifier.align(Alignment.BottomCenter), fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
