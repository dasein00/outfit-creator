package com.dasein.poryadok.ui.common

import android.webkit.WebView

/** Android WebView can report a zero-height CSS viewport. Supply the measured pixels instead. */
internal fun WebView.sendFigureSize() {
    if (width > 0 && height > 0) {
        evaluateJavascript("window.setFigureSize && window.setFigureSize($width,$height)", null)
    }
}
