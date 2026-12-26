package com.storeroom.app.ui

import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.ShapeDrawable
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.storeroom.app.ApiClient
import com.storeroom.app.MediaRef
import com.storeroom.app.R
import com.storeroom.app.Session
import com.storeroom.app.theme.AppTheme
import com.storeroom.app.theme.Drawables
import com.storeroom.app.theme.Themed
import kotlinx.coroutines.launch
import java.io.File

/**
 * Shared Photos / Moments grid, themed like the website:
 *  - Cute: white polaroid frames (5dp), scrapbook dashed gallery, ▶ pill.
 *  - CLI: bordered dark tiles with amber play chip.
 * Normal mode: tap → viewer/player. Delete mode: select → confirm → gone.
 */
class MediaGridFragment : Fragment() {

    private lateinit var api: ApiClient
    private lateinit var theme: AppTheme
    private lateinit var swipe: SwipeRefreshLayout
    private lateinit var grid: RecyclerView
    private lateinit var emptyText: TextView
    private lateinit var countText: TextView
    private lateinit var deleteButton: TextView
    private lateinit var selectBar: View
    private lateinit var selectCount: TextView
    private lateinit var selectAll: TextView
    private lateinit var selectConfirm: TextView

    private var items: List<MediaRef> = emptyList()
    private var selectMode = false
    private val selected = mutableSetOf<String>()
    private val adapter = MediaAdapter()

    private val pickPhoto = registerForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        if (uris.isNotEmpty()) uris.forEach { uploadOne(it, "photos", "upload.php") }
    }
    private val pickVideo = registerForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        if (uris.isNotEmpty()) uris.forEach { uploadOne(it, "videos", "upload_video.php") }
    }

    var type: String = "photos"
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        type = arguments?.getString(ARG_TYPE) ?: "photos"
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val ctx = requireContext()
        theme = AppTheme.current
        api = ApiClient(ctx, Session(ctx))

        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(ctx, 16f), Ui.dp(ctx, 12f), Ui.dp(ctx, 16f), Ui.dp(ctx, 12f))
            setBackgroundColor(theme.bg)
        }

        val heading = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        val titles = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        }
        titles.addView(Ui.smallTitle(ctx, if (type == "photos") "our memories" else "our moments", theme))
        titles.addView(Ui.title(ctx, if (type == "photos") "📸 Our Photos" else "🎬 Our Moments", 26f, theme))
        countText = Ui.label(ctx, "", 13f, theme = theme)
        titles.addView(countText)
        heading.addView(titles)

        val actions = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(Ui.pill(ctx, if (type == "photos") "+ Add photo" else "+ Add recording", primary = true, theme = theme).apply {
            layoutParams = LinearLayout.LayoutParams(-2, Ui.dp(ctx, 44f)).apply { rightMargin = Ui.dp(ctx, 8f) }
            setOnClickListener {
                if (type == "photos") pickPhoto.launch("image/*") else pickVideo.launch("video/*")
            }
        })
        deleteButton = Ui.pill(ctx, "Delete", primary = false, theme = theme).apply {
            layoutParams = LinearLayout.LayoutParams(-2, Ui.dp(ctx, 44f))
            setOnClickListener { setSelectMode(!selectMode) }
        }
        actions.addView(deleteButton)
        heading.addView(actions)
        root.addView(heading)
        root.addView(Ui.spacer(ctx, 10f))

        selectBar = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            background = Drawables.card(ctx, theme, theme.accentSoft, theme.border, 14f, 1.5f)
            setPadding(Ui.dp(ctx, 14f), Ui.dp(ctx, 10f), Ui.dp(ctx, 14f), Ui.dp(ctx, 10f))
            visibility = View.GONE
        }.also { bar ->
            selectCount = TextView(ctx).apply {
                text = "0 selected"; textSize = 14f
                setTextColor(theme.accentDeep)
                Themed.styleText(this, theme, theme.accentDeep, bold = true, sizeSp = 14f)
                layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
                gravity = android.view.Gravity.CENTER_VERTICAL
            }
            selectAll = Ui.pill(ctx, "Select all", primary = false, theme = theme).apply {
                layoutParams = LinearLayout.LayoutParams(-2, Ui.dp(ctx, 40f)).apply { rightMargin = Ui.dp(ctx, 8f) }
                setOnClickListener {
                    if (selected.size == items.size) selected.clear()
                    else items.forEach { selected.add(it.file) }
                    adapter.notifyDataSetChanged()
                    refreshSelectBar()
                }
            }
            selectConfirm = Ui.pill(ctx, "Delete selected", primary = true, theme = theme).apply {
                layoutParams = LinearLayout.LayoutParams(-2, Ui.dp(ctx, 40f))
                isEnabled = false; alpha = 0.5f
                setOnClickListener { confirmDeleteSelected() }
            }
            (bar as LinearLayout).addView(selectCount)
            (bar as LinearLayout).addView(selectAll)
            (bar as LinearLayout).addView(selectConfirm)
            root.addView(bar)
            root.addView(Ui.spacer(ctx, 10f))
        }

        swipe = SwipeRefreshLayout(ctx).apply {
            setColorSchemeColors(theme.accent)
            setOnRefreshListener { load() }
        }
        val scrollHost = FrameLayout(ctx)
        grid = RecyclerView(ctx).apply {
            layoutManager = GridLayoutManager(ctx, 3)
            adapter = this@MediaGridFragment.adapter
            layoutParams = FrameLayout.LayoutParams(-1, -1)
            setHasFixedSize(true)
            if (theme == AppTheme.CUTE) {
                // scrapbook dashed gallery backing
                background = Drawables.cardDashed(ctx, theme, 0xE0FFFFFF.toInt(), theme.border, 16f)
                foreground = Drawables.dashedStroke(ctx, theme, 0x57C94E7A, 16f)
                val p = Ui.dp(ctx, 10f)
                setPadding(p, p, p, p)
                clipToPadding = false
            }
        }
        emptyText = TextView(ctx).apply {
            text = if (type == "photos") "No photos yet ♡\nTap + Add photo to keep your first memory."
                else "No moments yet ♡\nTap + Add recording to keep your first clip."
            textSize = 15f
            gravity = android.view.Gravity.CENTER
            setTextColor(theme.inkSoft)
            Themed.styleText(this, theme, theme.inkSoft, bold = false, sizeSp = 15f)
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(-1, -2).apply {
                gravity = android.view.Gravity.CENTER
                topMargin = Ui.dp(ctx, 60f)
            }
        }
        scrollHost.addView(grid)
        scrollHost.addView(emptyText)
        swipe.addView(scrollHost)
        root.addView(swipe, LinearLayout.LayoutParams(-1, 0, 1f))

        return root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) = load()

    private fun load() {
        swipe.isRefreshing = true
        lifecycleScope.launch {
            try {
                val loaded = if (type == "photos") api.photos() else api.videos()
                items = loaded
                selected.retainAll(loaded.map { it.file }.toSet())
                countText.text = loaded.size.toString()
                emptyText.visibility = if (loaded.isEmpty()) View.VISIBLE else View.GONE
                adapter.notifyDataSetChanged()
                refreshSelectBar()
                deleteButton.isEnabled = loaded.isNotEmpty() || selectMode
                deleteButton.alpha = if (deleteButton.isEnabled) 1f else 0.45f
            } catch (e: Exception) {
                Ui.toast(requireContext(), e.message ?: "Couldn't load.")
            } finally {
                swipe.isRefreshing = false
            }
        }
    }

    private fun setSelectMode(on: Boolean) {
        selectMode = on
        selected.clear()
        selectBar.visibility = if (on) View.VISIBLE else View.GONE
        deleteButton.text = if (on) "Cancel" else "Delete"
        // restyle delete toggle for active state
        deleteButton.background = when (theme) {
            AppTheme.CLI -> if (on) Drawables.card(requireContext(), theme, theme.accent, theme.accent, theme.buttonRadiusDp, 1f)
                else Drawables.card(requireContext(), theme, theme.bgElevated, theme.border, theme.buttonRadiusDp, 1f)
            AppTheme.CUTE -> if (on) Drawables.diagonalGradient(requireContext(), theme.buttonRadiusDp, 0xFFD85685.toInt(), 0xFFB53A66.toInt())
                else Drawables.card(requireContext(), theme, 0xFFFFF0F6.toInt(), theme.border, theme.buttonRadiusDp, 1f)
        }
        deleteButton.setTextColor(if (on) (if (theme == AppTheme.CLI) theme.onAccent else Color.WHITE) else theme.accentDeep)
        adapter.notifyDataSetChanged()
        refreshSelectBar()
    }

    private fun refreshSelectBar() {
        val n = selected.size
        selectCount.text = "$n selected"
        selectConfirm.isEnabled = n > 0
        selectConfirm.alpha = if (n > 0) 1f else 0.5f
        selectAll.text = if (items.isNotEmpty() && n == items.size) "Clear all" else "Select all"
    }

    private fun confirmDeleteSelected() {
        val files = selected.toList()
        if (files.isEmpty()) return
        val noun = if (type == "photos") "photo" else "moment"
        AlertDialog.Builder(requireContext())
            .setTitle("Delete ${files.size} $noun${if (files.size == 1) "" else "s"}?")
            .setMessage("This cannot be undone.")
            .setNegativeButton("Keep them", null)
            .setPositiveButton("Delete") { _, _ ->
                selectConfirm.isEnabled = false
                selectConfirm.text = "Deleting…"
                lifecycleScope.launch {
                    var done = 0; var failed = 0
                    for (f in files) {
                        try { api.deleteMedia(MediaRef(type, f, "")); done++ }
                        catch (e: Exception) { failed++ }
                    }
                    selectConfirm.text = "Delete selected"
                    setSelectMode(false)
                    load()
                    Ui.toast(requireContext(),
                        if (failed > 0) "$done deleted, $failed failed ♡" else "$done $noun${if (done == 1) "" else "s"} removed ♡")
                }
            }
            .show()
    }

    private fun uploadOne(uri: Uri, field: String, endpoint: String) {
        val ctx = requireContext()
        Ui.toast(ctx, "Uploading…")
        lifecycleScope.launch {
            try {
                val tmp = File(ctx.cacheDir, "upload-${System.currentTimeMillis()}")
                ctx.contentResolver.openInputStream(uri)?.use { input ->
                    tmp.outputStream().use { input.copyTo(it) }
                } ?: throw IllegalStateException("Couldn't read that file.")
                val name = displayName(uri) ?: tmp.name
                api.upload(field, endpoint, tmp, name)
                tmp.delete()
                Ui.toast(ctx, "Added ♡")
                load()
            } catch (e: Exception) {
                Ui.toast(ctx, e.message ?: "Upload failed.")
            }
        }
    }

    private fun displayName(uri: Uri): String? {
        return try {
            requireContext().contentResolver.query(uri, null, null, null, null)?.use { c ->
                val idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (c.moveToFirst() && idx >= 0) c.getString(idx) else null
            }
        } catch (e: Exception) { null }
    }

    private inner class MediaAdapter : RecyclerView.Adapter<MediaAdapter.Holder>() {
        inner class Holder(val cell: FrameLayout) : RecyclerView.ViewHolder(cell) {
            val image = ImageView(cell.context).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                layoutParams = FrameLayout.LayoutParams(-1, -1)
            }
            val badge = TextView(cell.context).apply {
                textSize = 12f
                setTextColor(Color.WHITE)
                gravity = android.view.Gravity.CENTER
                visibility = View.GONE
            }
            val play = TextView(cell.context).apply {
                text = "▶"; textSize = 20f
                gravity = android.view.Gravity.CENTER
                visibility = if (type == "videos") View.VISIBLE else View.GONE
            }
            val heart = TextView(cell.context).apply {
                text = "♡"; textSize = 13f
                gravity = android.view.Gravity.CENTER
                visibility = View.GONE
            }
            init {
                cell.addView(image)
                val bp = FrameLayout.LayoutParams(Ui.dp(cell.context, 26f), Ui.dp(cell.context, 26f))
                bp.gravity = android.view.Gravity.TOP or android.view.Gravity.LEFT
                bp.leftMargin = Ui.dp(cell.context, 6f); bp.topMargin = Ui.dp(cell.context, 6f)
                badge.layoutParams = bp
                cell.addView(badge)
                val pp = FrameLayout.LayoutParams(Ui.dp(cell.context, 40f), Ui.dp(cell.context, 40f))
                pp.gravity = android.view.Gravity.CENTER
                play.layoutParams = pp
                cell.addView(play)
                val hp = FrameLayout.LayoutParams(Ui.dp(cell.context, 28f), Ui.dp(cell.context, 28f))
                hp.gravity = android.view.Gravity.BOTTOM or android.view.Gravity.END
                hp.rightMargin = Ui.dp(cell.context, 8f); hp.bottomMargin = Ui.dp(cell.context, 8f)
                heart.layoutParams = hp
                cell.addView(heart)
            }
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val ctx = parent.context
            val side = (parent.width.coerceAtLeast(Ui.dp(ctx, 300f)) - Ui.dp(ctx, 32f)) / 3
            val cell = FrameLayout(ctx).apply {
                layoutParams = RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    (side - Ui.dp(ctx, 6f)).coerceAtLeast(Ui.dp(ctx, 90f)))
                isClickable = true
                isFocusable = true
            }
            val lp = cell.layoutParams as RecyclerView.LayoutParams
            lp.bottomMargin = Ui.dp(ctx, 6f)
            return Holder(cell)
        }

        override fun getItemCount(): Int = items.size

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val ref = items[position]
            val ctx = holder.cell.context
            val isSel = selected.contains(ref.file)

            // Cell chrome per theme
            when (theme) {
                AppTheme.CUTE -> {
                    // polaroid: white frame + padding so image sits inside
                    val frame = Ui.dp(ctx, 5f)
                    holder.cell.setPadding(frame, frame, frame, frame)
                    holder.cell.background = Drawables.card(ctx, theme,
                        if (isSel) 0xFFFFF0F6.toInt() else 0xFFFFFFFF.toInt(),
                        if (isSel) theme.accent else theme.border, 6f, if (isSel) 2f else 1f)
                    holder.image.clipToOutline = true
                    holder.play.background = Drawables.fill(ctx, theme, 0xE6FFF8FC.toInt(), 50f)
                    holder.play.setTextColor(theme.accentDeep)
                    holder.heart.background = Drawables.fill(ctx, theme, 0xE6FFFFFF.toInt(), 50f)
                    holder.heart.setTextColor(theme.accentDeep)
                }
                AppTheme.CLI -> {
                    holder.cell.setPadding(0, 0, 0, 0)
                    holder.cell.background = Drawables.card(ctx, theme,
                        theme.surface, if (isSel) theme.accent else theme.border, theme.cardRadiusDp, 1f)
                    holder.play.background = Drawables.card(ctx, theme, 0xD918110C.toInt(), theme.accent, 4f, 1f)
                    holder.play.setTextColor(theme.accent)
                    holder.heart.visibility = View.GONE
                }
            }
            holder.cell.foreground = if (isSel && theme == AppTheme.CLI) {
                ShapeDrawable().apply {
                    paint.color = theme.accent
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = Ui.dp(ctx, 3f).toFloat()
                }
            } else null

            holder.badge.visibility = if (selectMode) View.VISIBLE else View.GONE
            holder.badge.text = if (isSel) "✓" else ""
            holder.badge.background = Drawables.fill(ctx, theme, if (isSel) theme.accent else Color.TRANSPARENT, 50f)
            holder.play.visibility = if (type == "videos" && !selectMode) View.VISIBLE else View.GONE
            holder.heart.visibility = if (type == "photos" && theme == AppTheme.CUTE && !selectMode) View.VISIBLE else View.GONE
            holder.image.setImageBitmap(null)

            holder.cell.setOnClickListener {
                if (selectMode) {
                    if (!selected.add(ref.file)) selected.remove(ref.file)
                    notifyItemChanged(position)
                    refreshSelectBar()
                } else if (type == "photos") {
                    val intent = Intent(ctx, PhotoViewerActivity::class.java).apply {
                        putExtra(PhotoViewerActivity.EXTRA_URLS, items.map { it.relUrl }.toTypedArray())
                        putExtra(PhotoViewerActivity.EXTRA_INDEX, position)
                    }
                    ctx.startActivity(intent)
                } else {
                    val intent = Intent(ctx, VideoPlayerActivity::class.java).apply {
                        putExtra(VideoPlayerActivity.EXTRA_URL, ref.relUrl)
                        putExtra(VideoPlayerActivity.EXTRA_TYPE, ref.type)
                    }
                    ctx.startActivity(intent)
                }
            }

            lifecycleScope.launch {
                val f = api.cachedMedia(ref) ?: return@launch
                try {
                    if (type == "photos") {
                        val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                        val bmp = BitmapFactory.decodeFile(f.absolutePath, opts)
                        if (bmp != null && holder.bindingAdapterPosition == position) holder.image.setImageBitmap(bmp)
                    } else {
                        val retriever = android.media.MediaMetadataRetriever()
                        try {
                            retriever.setDataSource(f.absolutePath)
                            val bmp = retriever.getFrameAtTime(1_000_000)
                            if (bmp != null && holder.bindingAdapterPosition == position) holder.image.setImageBitmap(bmp)
                        } catch (_: Exception) {
                        } finally {
                            retriever.release()
                        }
                    }
                } catch (_: Exception) { }
            }
        }
    }

    companion object {
        private const val ARG_TYPE = "type"
        fun photos() = MediaGridFragment().apply {
            arguments = Bundle().apply { putString(ARG_TYPE, "photos") }
        }
        fun videos() = MediaGridFragment().apply {
            arguments = Bundle().apply { putString(ARG_TYPE, "videos") }
        }
    }
}
