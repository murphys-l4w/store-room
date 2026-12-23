package com.storeroom.app.ui

import android.content.Intent
import android.graphics.BitmapFactory
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.storeroom.app.ApiClient
import com.storeroom.app.MainActivity
import com.storeroom.app.MediaRef
import com.storeroom.app.R
import com.storeroom.app.RecentSummary
import com.storeroom.app.Session
import kotlinx.coroutines.launch

/** Home hub: greeting + latest photo/video cover cards + counts. Mirrors recent.php. */
class HubFragment : Fragment() {

    private lateinit var api: ApiClient
    private lateinit var swipe: SwipeRefreshLayout
    private lateinit var body: LinearLayout
    private lateinit var status: TextView

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val ctx = requireContext()
        val holder = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(ctx, 20f), Ui.dp(ctx, 16f), Ui.dp(ctx, 20f), Ui.dp(ctx, 24f))
        }
        swipe = SwipeRefreshLayout(ctx).apply {
            addView(android.widget.ScrollView(ctx).apply { addView(holder) })
            setOnRefreshListener { load() }
        }
        body = holder
        status = Ui.label(ctx, "Loading your room…", 14f)
        holder.addView(Ui.label(ctx, "OUR MEMORIES", 11f))
        holder.addView(Ui.title(ctx, "Hi ♡", 28f))
        holder.addView(TextView(ctx).apply {
            text = Session(ctx).username?.let { "Welcome back, $it." } ?: "Welcome back."
            textSize = 14f
            setTextColor(Ui.color(ctx, R.color.ink_soft))
        })
        holder.addView(status)
        api = ApiClient(ctx, Session(ctx))
        return swipe
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        load()
    }

    private fun load() {
        swipe.isRefreshing = true
        lifecycleScope.launch {
            try {
                val s = api.recent()
                render(s)
                status.text = ""
            } catch (e: Exception) {
                status.text = e.message ?: "Couldn't load. Pull to retry."
            } finally {
                swipe.isRefreshing = false
            }
        }
    }

    private fun render(s: RecentSummary) {
        body.removeViews(4, body.childCount - 4)
        val ctx = requireContext()

        fun card(title: String, count: Int, unit: String, latestRel: String?, type: String, onTap: () -> Unit) {
            val card = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                background = Ui.rounded(ctx, Ui.color(ctx, R.color.surface), 18f)
                setPadding(0, 0, 0, Ui.dp(ctx, 14f))
                isClickable = true
                isFocusable = true
                setOnClickListener { onTap() }
            }
            val img = ImageView(ctx).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                background = Ui.rounded(ctx, Ui.color(ctx, R.color.placeholder), 18f)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(ctx, 170f))
            }
            card.addView(img)
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(Ui.dp(ctx, 16f), Ui.dp(ctx, 10f), Ui.dp(ctx, 16f), 0)
            }
            row.addView(TextView(ctx).apply {
                text = title; textSize = 16f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setTextColor(Ui.color(ctx, R.color.ink))
            })
            row.addView(TextView(ctx).apply {
                text = "  ·  $count $unit"; textSize = 13f
                setTextColor(Ui.color(ctx, R.color.ink_soft))
            })
            card.addView(row)
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.bottomMargin = Ui.dp(ctx, 14f)
            card.layoutParams = lp
            body.addView(card)

            val latest = latestRel
            if (latest != null) {
                val file = latest.substringAfter("&file=", "").substringBefore("&")
                    .let { java.net.URLDecoder.decode(it, "UTF-8") }
                val ref = MediaRef(type, file, latest)
                lifecycleScope.launch {
                    val f = api.cachedMedia(ref)
                    if (f != null) {
                        val bmp = BitmapFactory.decodeFile(f.absolutePath)
                        if (bmp != null) img.setImageBitmap(bmp)
                    }
                }
            } else {
                img.setImageDrawable(null)
            }
        }

        card("Latest photo", s.photoCount, if (s.photoCount == 1) "photo" else "photos", s.latestPhotoRel, "photos") {
            (activity as? MainActivity)?.selectTab(MainActivity.TAB_PHOTOS)
        }
        card("Latest moment", s.videoCount, if (s.videoCount == 1) "moment" else "moments", null, "videos") {
            (activity as? MainActivity)?.selectTab(MainActivity.TAB_MOMENTS)
        }
        // Moments cover: downloading the first frame needs the video file;
        // use the latest video instead when available (cached on tap anyway).
        if (s.latestVideoRel != null) {
            val lastCard = body.getChildAt(body.childCount - 1) as LinearLayout
            val img = lastCard.getChildAt(0) as ImageView
            val file = s.latestVideoRel.substringAfter("&file=", "").substringBefore("&")
                .let { java.net.URLDecoder.decode(it, "UTF-8") }
            val ref = MediaRef("videos", file, s.latestVideoRel)
            lifecycleScope.launch {
                val f = api.cachedMedia(ref)
                if (f != null) {
                    val retriever = android.media.MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(f.absolutePath)
                        val bmp = retriever.getFrameAtTime(1_000_000)
                        if (bmp != null) img.setImageBitmap(bmp)
                    } catch (_: Exception) {
                    } finally {
                        retriever.release()
                    }
                }
            }
        }

        val info = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.rounded(ctx, Ui.color(ctx, R.color.surface), 18f)
            setPadding(Ui.dp(ctx, 16f), Ui.dp(ctx, 14f), Ui.dp(ctx, 16f), Ui.dp(ctx, 14f))
        }
        fun line(label: String, value: String?) {
            info.addView(TextView(ctx).apply {
                text = if (value.isNullOrBlank()) "$label —" else "$label · $value"
                textSize = 14f
                setTextColor(Ui.color(ctx, R.color.ink))
                setPadding(0, Ui.dp(ctx, 3f), 0, Ui.dp(ctx, 3f))
            })
        }
        line("🎵 Latest song", listOfNotNull(s.latestSongTitle, s.latestSongArtist).joinToString(" — ").ifBlank { null })
        line("🎬 Latest movie", s.latestMovieTitle?.let { "$it${if (s.latestMovieWatched) " ✓ watched" else ""}" })
        line("📁 Latest file", s.latestFileName)
        info.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        body.addView(info)
    }
}
