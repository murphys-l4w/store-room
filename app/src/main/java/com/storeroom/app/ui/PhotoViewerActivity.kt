package com.storeroom.app.ui

import android.graphics.BitmapFactory
import android.os.Bundle
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.storeroom.app.ApiClient
import com.storeroom.app.MediaRef
import com.storeroom.app.R
import com.storeroom.app.Session
import kotlinx.coroutines.launch

/** Full-screen photo viewer with swipe left/right. */
class PhotoViewerActivity : AppCompatActivity() {

    private lateinit var api: ApiClient
    private lateinit var refs: List<MediaRef>
    private lateinit var image: ImageView
    private lateinit var counter: TextView
    private lateinit var loading: TextView
    private var index = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val session = Session(this)
        api = ApiClient(this, session)
        refs = (intent.getStringArrayExtra(EXTRA_URLS) ?: emptyArray())
            .mapNotNull { rel ->
                val file = rel.substringAfter("&file=", "").substringBefore("&")
                    .let { java.net.URLDecoder.decode(it, "UTF-8") }
                file.takeIf { it.isNotBlank() }?.let { MediaRef("photos", it, rel) }
            }
        index = intent.getIntExtra(EXTRA_INDEX, 0).coerceIn(0, (refs.size - 1).coerceAtLeast(0))

        val root = FrameLayout(this).apply { setBackgroundColor(android.graphics.Color.BLACK) }
        image = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT)
        }
        loading = TextView(this).apply {
            text = "Loading…"
            setTextColor(android.graphics.Color.WHITE)
            textSize = 15f
        }.also {
            val lp = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT)
            lp.gravity = android.view.Gravity.CENTER
            it.layoutParams = lp
            root.addView(it)
        }
        root.addView(image)
        counter = TextView(this).apply {
            setTextColor(android.graphics.Color.WHITE)
            textSize = 14f
            setPadding(Ui.dp(this@PhotoViewerActivity, 16f), Ui.dp(this@PhotoViewerActivity, 12f),
                Ui.dp(this@PhotoViewerActivity, 16f), Ui.dp(this@PhotoViewerActivity, 12f))
        }.also {
            val lp = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT)
            lp.gravity = android.view.Gravity.BOTTOM or android.view.Gravity.START
            it.layoutParams = lp
            root.addView(it)
        }
        setContentView(root)

        val detector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
                val dx = (e2.x - (e1?.x ?: 0f))
                if (kotlin.math.abs(dx) < 120f) return false
                if (dx < 0) show(index + 1) else show(index - 1)
                return true
            }
            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                finish(); return true
            }
        })
        root.setOnTouchListener { _, ev -> detector.onTouchEvent(ev) }

        show(index)
    }

    private fun show(i: Int) {
        if (refs.isEmpty()) { finish(); return }
        index = i.coerceIn(0, refs.lastIndex)
        counter.text = "${index + 1} / ${refs.size}"
        loading.visibility = View.VISIBLE
        val ref = refs[index]
        lifecycleScope.launch {
            val file = api.cachedMedia(ref)
            loading.visibility = View.GONE
            if (file != null) {
                val bmp = BitmapFactory.decodeFile(file.absolutePath)
                if (bmp != null) { image.setImageBitmap(bmp); return@launch }
            }
            Ui.toast(this@PhotoViewerActivity, "Couldn't load that photo.")
        }
    }

    companion object {
        const val EXTRA_URLS = "urls"
        const val EXTRA_INDEX = "index"
    }
}
