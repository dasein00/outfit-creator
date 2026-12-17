package com.dasein.poryadok.ui.more

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Path
import android.graphics.Rect
import android.graphics.drawable.BitmapDrawable
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.View
import android.view.Window
import android.view.animation.PathInterpolator
import androidx.compose.ui.geometry.Offset
import kotlin.math.hypot
import kotlin.math.max

// За короткий свайп и обычное нажатие оставляем исходное время до затмения.
// После остановки пальца засчитываем часть ожидания, не ускоряя сам переход.
internal fun eclipseDelayMs(movingLens: Boolean, heldMs: Long): Long =
    if (!movingLens) 0L else 630L - (heldMs - 100L).coerceIn(0L, 180L)

/** One transient copy of the previous theme, only for the explicit switch gesture. */
internal class EclipseReveal(private val view: View, private val window: Window?) {
    var center = Offset.Zero
    var switchSize = androidx.compose.ui.geometry.Size.Zero
    private var generation = 0
    private var animation: ValueAnimator? = null

    fun cancel() {
        generation++
        animation?.cancel()
        animation = null
    }

    fun change(motion: Boolean, movingLens: Boolean, heldMs: Long, apply: () -> Unit) {
        cancel()
        val width = view.width
        val height = view.height
        if (!motion || window == null || !view.isAttachedToWindow || width <= 0 || height <= 0) {
            apply()
            return
        }
        val ticket = generation
        val origin = IntArray(2).also(view::getLocationInWindow)
        val rect = Rect(origin[0], origin[1], origin[0] + width, origin[1] + height)
        val x = center.x - rect.left
        val y = center.y - rect.top
        // Cap the temporary buffer on large displays. It never leaves this view.
        val scale = minOf(1f, 1600f / max(width, height))
        try {
            val bitmap = Bitmap.createBitmap((width * scale).toInt().coerceAtLeast(1),
                (height * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
            PixelCopy.request(window, rect, bitmap, { status ->
                if (ticket != generation || !view.isAttachedToWindow) return@request
                if (status == PixelCopy.SUCCESS && view.width == width && view.height == height) {
                    val cover = object : BitmapDrawable(view.resources, bitmap) {
                        val hole = Path()
                        fun open(radius: Float) {
                            hole.rewind()
                            if (movingLens) {
                                val w = switchSize.width / 2
                                val h = switchSize.height / 2
                                hole.addRoundRect(x - w, y - h, x + w, y + h, h, h, Path.Direction.CW)
                            }
                            if (radius > 0) hole.addCircle(x, y, radius, Path.Direction.CW)
                            invalidateSelf()
                        }
                        override fun draw(canvas: Canvas) {
                            val save = canvas.save()
                            canvas.clipOutPath(hole)
                            super.draw(canvas)
                            canvas.restoreToCount(save)
                        }
                    }
                    cover.setBounds(0, 0, width, height)
                    cover.open(0f)
                    view.overlay.add(cover)
                    val radius = hypot(max(x, width - x), max(y, height - y))
                    animation = ValueAnimator.ofFloat(0f, radius).apply {
                        startDelay = eclipseDelayMs(movingLens, heldMs)
                        duration = 680L
                        interpolator = PathInterpolator(.2f, .7f, .2f, 1f)
                        addUpdateListener {
                            cover.open(it.animatedValue as Float)
                        }
                        addListener(object : AnimatorListenerAdapter() {
                            override fun onAnimationEnd(animator: Animator) {
                                view.overlay.remove(cover)
                                animation = null
                            }
                        })
                        start()
                    }
                }
                apply()
            }, Handler(Looper.getMainLooper()))
        } catch (_: IllegalArgumentException) {
            apply()
        } catch (_: OutOfMemoryError) {
            apply()
        }
    }
}
