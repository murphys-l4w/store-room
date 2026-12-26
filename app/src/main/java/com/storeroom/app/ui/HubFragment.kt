package com.storeroom.app.ui

import android.graphics.BitmapFactory
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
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
import com.storeroom.app.theme.AppTheme
import com.storeroom.app.theme.Drawables
import com.storeroom.app.theme.Themed
import kotlinx.coroutines.launch

/**
 * Home hub — mirrors dashboard.php / recent.php in the active theme:
 * CLI gets the terminal surface + "UPTIME"-style counters, Cute gets the
 * scrapbook cards with washi tape and corner stickers.
 */
class HubFragment : Fragment() {

    private lateinit var api: ApiClient
    private lateinit var theme: AppTheme
    private lateinit var swipe: SwipeRefreshLayout
    private lateinit var body: LinearLayout
    private lateinit var status: TextView

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val ctx = requireContext()
        theme = AppTheme.current
        val holder = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(ctx, 20f), Ui.dp(ctx, 16f), Ui.dp(ctx, 20f), Ui.dp(ctx, 24f))
            setBackgroundColor(theme.bg)
        }
        swipe = SwipeRefreshLayout(ctx).apply {
            setColorSchemeColors(theme.accent)
            addView(android.widget.ScrollView(ctx).apply { addView(holder) })
            setOnRefreshListener { load() }
        }
        body = holder
        status = Ui.label(ctx, "Loading your room…", 14f, theme = theme)
        holder.addView(Ui.smallTitle(ctx, "our memories", theme))
        holder.addView(Ui.title(ctx, "Hi", 28f, theme))
        holder.addView(TextView(ctx).apply {
            text = Session(ctx).username?.let { "Welcome back, $it." } ?: "Welcome back."
            textSize = 14f
            setTextColor(theme.inkSoft)
            Themed.styleText(this, theme, theme.inkSoft, bold = false, sizeSp = 14f)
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

        // Uptime-style stat strip (mirrors .days-card / .photo-stats)
        val stats = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = Ui.dp(ctx, 14f) }
        }
        fun stat(value: String, label: String) {
            val box = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                gravity = android.view.Gravity.CENTER
                setPadding(Ui.dp(ctx, 10f), Ui.dp(ctx, 12f), Ui.dp(ctx, 10f), Ui.dp(ctx, 12f))
                background = Ui.cardBg(ctx, theme)
                layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply {
                    if (childCount > 0) leftMargin = Ui.dp(ctx, 8f)
                }
            }
            box.addView(TextView(ctx).apply {
                text = value; textSize = 20f
                setTextColor(theme.accentDeep)
                Themed.styleText(this, theme, theme.accentDeep, bold = true, sizeSp = 20f)
                gravity = android.view.Gravity.CENTER
            })
            box.addView(TextView(ctx).apply {
                text = label; textSize = 11f
                setTextColor(theme.inkSoft)
                Themed.styleText(this, theme, theme.inkSoft, bold = theme == AppTheme.CUTE, sizeSp = 11f)
                gravity = android.view.Gravity.CENTER
            })
            stats.addView(box)
        }
        stat(s.photoCount.toString(), "photos")
        stat(s.videoCount.toString(), "moments")
        stat(s.songCount.toString(), "songs")
        stat(s.movieCount.toString(), "movies")
        body.addView(stats)

        fun card(title: String, count: Int, unit: String, latestRel: String?, type: String, isVideo: Boolean, onTap: () -> Unit) {
            val wrap = FrameLayout(ctx)
            val card = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                background = Ui.cardBg(ctx, theme)
                setPadding(0, 0, 0, Ui.dp(ctx, 14f))
                isClickable = true
                isFocusable = true
                setOnClickListener { onTap() }
            }
            fun setCardPaddingTop() {
                if (theme == AppTheme.CUTE) card.setPadding(0, Ui.dp(ctx, 10f), 0, Ui.dp(ctx, 14f))
            }
            setCardPaddingTop()
            val img = ImageView(ctx).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                background = Drawables.fill(ctx, theme, theme.placeholder, theme.cardRadiusDp)
                layoutParams = LinearLayout.LayoutParams(-1, Ui.dp(ctx, 170f))
            }
            if (isVideo) {
                val play = TextView(ctx).apply {
                    text = "▶"; textSize = 22f
                    setTextColor(if (theme == AppTheme.CLI) theme.accent else theme.accentDeep)
                    gravity = android.view.Gravity.CENTER
                    background = Drawables.fill(ctx, theme,
                        if (theme == AppTheme.CLI) 0xD918110C.toInt() else 0xE6FFF8FC.toInt(), if (theme == AppTheme.CLI) 4f else 50f)
                    layoutParams = FrameLayout.LayoutParams(Ui.dp(ctx, 44f), Ui.dp(ctx, 44f))
                        .apply { gravity = android.view.Gravity.CENTER }
                }
                val frame = FrameLayout(ctx).apply { addView(img); addView(play) }
                card.addView(frame, 0)
            } else {
                card.addView(img)
            }
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(Ui.dp(ctx, 16f), Ui.dp(ctx, 10f), Ui.dp(ctx, 16f), 0)
            }
            row.addView(TextView(ctx).apply {
                text = title; textSize = 16f
                setTextColor(theme.ink)
                Themed.styleText(this, theme, theme.ink, bold = true, sizeSp = 16f)
            })
            row.addView(TextView(ctx).apply {
                text = "  ·  $count $unit"; textSize = 13f
                setTextColor(theme.inkSoft)
                Themed.styleText(this, theme, theme.inkSoft, bold = false, sizeSp = 13f)
            })
            card.addView(row)
            val lp = LinearLayout.LayoutParams(-1, -2)
            lp.bottomMargin = Ui.dp(ctx, 14f)
            wrap.layoutParams = lp
            wrap.addView(card)

            // Cute: washi tape on top of each cover card (like .days-card::before)
            if (theme == AppTheme.CUTE) {
                val tape = View(ctx).apply {
                    background = Drawables.washiTape(ctx,
                        0xD9FFA6C8.toInt(), 0xEBFFE4EC.toInt())
                    layoutParams = FrameLayout.LayoutParams(Ui.dp(ctx, 84f), Ui.dp(ctx, 20f)).apply {
                        gravity = android.view.Gravity.TOP or android.view.Gravity.CENTER_HORIZONTAL
                        topMargin = -Ui.dp(ctx, 8f)
                    }
                    rotation = -2f
                }
                wrap.addView(tape)
            }

            body.addView(wrap)

            val latest = latestRel
            if (latest != null) {
                val file = latest.substringAfter("&file=", "").substringBefore("&")
                    .let { java.net.URLDecoder.decode(it, "UTF-8") }
                val ref = MediaRef(type, file, latest)
                lifecycleScope.launch {
                    val f = api.cachedMedia(ref)
                    if (f != null && isAdded) {
                        if (isVideo) {
                            val retriever = android.media.MediaMetadataRetriever()
                            try {
                                retriever.setDataSource(f.absolutePath)
                                val bmp = retriever.getFrameAtTime(1_000_000)
                                if (bmp != null) img.setImageBitmap(bmp)
                            } catch (_: Exception) {
                            } finally { retriever.release() }
                        } else {
                            val bmp = BitmapFactory.decodeFile(f.absolutePath)
                            if (bmp != null) img.setImageBitmap(bmp)
                        }
                    }
                }
            }
        }

        card("Latest photo", s.photoCount, if (s.photoCount == 1) "photo" else "photos", s.latestPhotoRel, "photos", false) {
            (activity as? MainActivity)?.selectTab(MainActivity.TAB_PHOTOS)
        }
        card("Latest moment", s.videoCount, if (s.videoCount == 1) "moment" else "moments", s.latestVideoRel, "videos", true) {
            (activity as? MainActivity)?.selectTab(MainActivity.TAB_MOMENTS)
        }

        val info = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.cardBg(ctx, theme)
            setPadding(Ui.dp(ctx, 16f), Ui.dp(ctx, 14f), Ui.dp(ctx, 16f), Ui.dp(ctx, 14f))
            layoutParams = LinearLayout.LayoutParams(-1, -2)
        }
        if (theme == AppTheme.CLI) {
            info.addView(Ui.labelColor(ctx, "UPTIME", 10f, theme.accent, theme, bold = true).apply {
                letterSpacing = 0.2f
            })
        }
        fun line(label: String, value: String?) {
            info.addView(TextView(ctx).apply {
                text = if (value.isNullOrBlank()) "$label —" else "$label · $value"
                textSize = 14f
                setTextColor(theme.ink)
                Themed.styleText(this, theme, theme.ink, bold = false, sizeSp = 14f)
                setPadding(0, Ui.dp(ctx, 3f), 0, Ui.dp(ctx, 3f))
            })
        }
        line("🎵 Latest song", listOfNotNull(s.latestSongTitle, s.latestSongArtist).joinToString(" — ").ifBlank { null })
        line("🎬 Latest movie", s.latestMovieTitle?.let { "$it${if (s.latestMovieWatched) " ✓ watched" else ""}" })
        line("📁 Latest file", s.latestFileName)
        body.addView(info)
    }
}
