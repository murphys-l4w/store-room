package com.storeroom.app.ui

import android.media.MediaPlayer
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.FrameLayout
import android.widget.MediaController
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.VideoView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.storeroom.app.ApiClient
import com.storeroom.app.MediaRef
import com.storeroom.app.Session
import kotlinx.coroutines.launch
import java.io.File

/**
 * Native moment player. Downloads the clip into cache (VideoView can't send
 * the session cookie by itself) then plays it with the standard controller.
 * Clips are small on this app, so caching-first is fine and reliable.
 */
class VideoPlayerActivity : AppCompatActivity() {

    private lateinit var video: VideoView
    private lateinit var spinner: ProgressBar
    private lateinit var statusText: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val session = Session(this)
        val api = ApiClient(this, session)
        val rel = intent.getStringExtra(EXTRA_URL) ?: run { finish(); return }
        val type = intent.getStringExtra(EXTRA_TYPE) ?: "videos"
        val fileName = rel.substringAfter("&file=", "").substringBefore("&")
            .let { java.net.URLDecoder.decode(it, "UTF-8") }
        val ref = MediaRef(type, fileName, rel)

        val root = FrameLayout(this).apply { setBackgroundColor(android.graphics.Color.BLACK) }
        video = VideoView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        }
        spinner = ProgressBar(this).apply {
            isIndeterminate = true
            indeterminateTintList = android.content.res.ColorStateList.valueOf(android.graphics.Color.WHITE)
        }.also {
            val lp = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT)
            lp.gravity = android.view.Gravity.CENTER
            it.layoutParams = lp
            root.addView(it)
        }
        statusText = TextView(this).apply {
            text = "Getting your moment…"
            setTextColor(android.graphics.Color.WHITE)
            textSize = 14f
        }.also {
            val lp = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT)
            lp.gravity = android.view.Gravity.BOTTOM or android.view.Gravity.CENTER_HORIZONTAL
            it.layoutParams = lp
            root.addView(it)
        }
        root.addView(video)
        setContentView(root)

        val controller = MediaController(this).apply {
            setAnchorView(video)
            setMediaPlayer(video)
        }
        video.setMediaController(controller)

        lifecycleScope.launch {
            val file: File? = api.cachedMedia(ref)
            spinner.visibility = View.GONE
            if (file == null) {
                statusText.text = "Couldn't load that moment."
                return@launch
            }
            statusText.visibility = View.GONE
            video.setVideoURI(Uri.fromFile(file))
            video.setOnPreparedListener { mp: MediaPlayer ->
                mp.setOnVideoSizeChangedListener { _, _, _ -> }
                video.start()
            }
            video.setOnErrorListener { _, what, extra ->
                statusText.visibility = View.VISIBLE
                statusText.text = "That video couldn't play on this phone ($what/$extra)."
                true
            }
        }
    }

    override fun onPause() {
        super.onPause()
        if (::video.isInitialized && video.isPlaying) video.pause()
    }

    override fun onDestroy() {
        if (::video.isInitialized) video.stopPlayback()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_URL = "url"
        const val EXTRA_TYPE = "type"
    }
}
