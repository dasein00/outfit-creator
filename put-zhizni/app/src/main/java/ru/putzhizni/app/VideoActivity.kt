package ru.putzhizni.app

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.MediaController
import android.widget.TextView
import android.widget.VideoView

/** Системный проигрыватель видео рецепта: звук и кодеки (в т.ч. HEVC с записи экрана) работают как в галерее. */
class VideoActivity : Activity() {
    private var video: VideoView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val name = intent.getStringExtra("name") ?: run { finish(); return }
        val f = Videos.file(this, name) ?: run { finish(); return }

        val root = FrameLayout(this)
        root.setBackgroundColor(Color.BLACK)
        val v = VideoView(this)
        video = v
        root.addView(v, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER))
        val msg = TextView(this)
        msg.setTextColor(Color.WHITE); msg.textSize = 16f; msg.gravity = Gravity.CENTER; msg.setPadding(48, 48, 48, 48)
        msg.visibility = android.view.View.GONE
        root.addView(msg, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        setContentView(root)

        val mc = MediaController(this)
        mc.setAnchorView(v)
        v.setMediaController(mc)
        v.setOnPreparedListener { mp -> mp.setVolume(1f, 1f); v.start() }
        v.setOnErrorListener { _, _, _ ->
            msg.text = "Не удалось воспроизвести это видео на устройстве.\nПопробуйте выбрать файл другого формата (MP4, H.264)."
            msg.visibility = android.view.View.VISIBLE
            true
        }
        root.setOnClickListener { if (mc.isShowing) mc.hide() else mc.show(3000) }
        v.setVideoPath(f.absolutePath)
    }

    override fun onPause() { video?.pause(); super.onPause() }
}
