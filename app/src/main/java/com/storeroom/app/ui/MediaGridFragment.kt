package com.storeroom.app.ui

import android.app.Activity
import android.content.Intent
import android.graphics.BitmapFactory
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
import kotlinx.coroutines.launch
import java.io.File

/**
 * Shared Photos / Moments grid.
 *
 * Normal mode: tap → viewer/player.
 * Delete mode (the Delete button next to Add, like the website): tap toggles
 * selection (pink ring + ✓), the bar shows the count, "Delete selected"
 * asks once and removes them all. No WebView — thumbnails are decoded from
 * the cached downloads, videos show a ◆-play thumb.
 */
class MediaGridFragment : Fragment() {

    private lateinit var api: ApiClient
    private lateinit var swipe: SwipeRefreshLayout
    private lateinit var grid: RecyclerView
    private lateinit var emptyText: TextView
    private lateinit var countText: TextView
    private lateinit var addButton: TextView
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
        if (uris.isNotEmpty()) uris.forEach { uploadOne(it, "image/*", "photos", "upload.php") }
    }
    private val pickVideo = registerForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        if (uris.isNotEmpty()) uris.forEach { uploadOne(it, "video/*", "videos", "upload_video.php") }
    }

    var type: String = "photos"
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        type = arguments?.getString(ARG_TYPE) ?: "photos"
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val ctx = requireContext()
        api = ApiClient(ctx, Session(ctx))

        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(ctx, 16f), Ui.dp(ctx, 12f), Ui.dp(ctx, 16f), Ui.dp(ctx, 12f))
            setBackgroundColor(Ui.color(ctx, R.color.bg))
        }

        val heading = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        val titles = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        }
        titles.addView(Ui.label(ctx, if (type == "photos") "OUR MEMORIES" else "OUR MOMENTS", 11f))
        titles.addView(Ui.title(ctx, if (type == "photos") "📸 Our Photos" else "🎬 Our Moments", 26f))
        countText = Ui.label(ctx, "", 13f)
        titles.addView(countText)
        heading.addView(titles)

        val actions = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        addButton = Ui.pill(ctx, if (type == "photos") "+ Add photo" else "+ Add recording", primary = true).apply {
            layoutParams = LinearLayout.LayoutParams(-2, Ui.dp(ctx, 44f)).apply {
                rightMargin = Ui.dp(ctx, 8f)
            }
            setOnClickListener {
                if (type == "photos") pickPhoto.launch("image/*") else pickVideo.launch("video/*")
            }
        }
        deleteButton = Ui.pill(ctx, "Delete", primary = false).apply {
            layoutParams = LinearLayout.LayoutParams(-2, Ui.dp(ctx, 44f))
            setOnClickListener { setSelectMode(!selectMode) }
        }
        actions.addView(addButton)
        actions.addView(deleteButton)
        heading.addView(actions)
        root.addView(heading)
        root.addView(Ui.spacer(ctx, 10f))

        selectBar = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            background = Ui.rounded(ctx, Ui.color(ctx, R.color.accent_soft), 14f)
            setPadding(Ui.dp(ctx, 14f), Ui.dp(ctx, 10f), Ui.dp(ctx, 14f), Ui.dp(ctx, 10f))
            visibility = View.GONE
        }.also { bar ->
            selectCount = TextView(ctx).apply {
                text = "0 selected"; textSize = 14f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setTextColor(Ui.color(ctx, R.color.accent))
                layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
                gravity = android.view.Gravity.CENTER_VERTICAL
            }
            selectAll = Ui.pill(ctx, "Select all", primary = false).apply {
                layoutParams = LinearLayout.LayoutParams(-2, Ui.dp(ctx, 40f)).apply { rightMargin = Ui.dp(ctx, 8f) }
                setOnClickListener {
                    if (selected.size == items.size) selected.clear()
                    else items.forEach { selected.add(it.file) }
                    adapter.notifyDataSetChanged()
                    refreshSelectBar()
                }
            }
            selectConfirm = Ui.pill(ctx, "Delete selected", primary = true).apply {
                layoutParams = LinearLayout.LayoutParams(-2, Ui.dp(ctx, 40f))
                isEnabled = false
                alpha = 0.5f
                setOnClickListener { confirmDeleteSelected() }
            }
            (bar as LinearLayout).addView(selectCount)
            (bar as LinearLayout).addView(selectAll)
            (bar as LinearLayout).addView(selectConfirm)
            root.addView(bar)
            root.addView(Ui.spacer(ctx, 10f))
        }

        swipe = SwipeRefreshLayout(ctx).apply {
            setOnRefreshListener { load() }
        }
        val scrollHost = FrameLayout(ctx)
        grid = RecyclerView(ctx).apply {
            layoutManager = GridLayoutManager(ctx, 3)
            adapter = this@MediaGridFragment.adapter
            layoutParams = FrameLayout.LayoutParams(-1, -1)
            setHasFixedSize(true)
        }
        emptyText = TextView(ctx).apply {
            text = if (type == "photos") "No photos yet ♡\nTap + Add photo to keep your first memory."
                else "No moments yet ♡\nTap + Add recording to keep your first clip."
            textSize = 15f
            gravity = android.view.Gravity.CENTER
            setTextColor(Ui.color(ctx, R.color.ink_soft))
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
        deleteButton.background = Ui.rounded(requireContext(),
            Ui.color(requireContext(), if (on) R.color.accent else R.color.accent_soft), 50f)
        deleteButton.setTextColor(if (on) android.graphics.Color.WHITE else Ui.color(requireContext(), R.color.accent))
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

    private fun uploadOne(uri: Uri, mime: String, field: String, endpoint: String) {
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
                setTextColor(android.graphics.Color.WHITE)
                gravity = android.view.Gravity.CENTER
                visibility = View.GONE
            }
            val play = TextView(cell.context).apply {
                text = "▶"; textSize = 20f
                setTextColor(android.graphics.Color.WHITE)
                gravity = android.view.Gravity.CENTER
                visibility = if (type == "videos") View.VISIBLE else View.GONE
            }
            init {
                cell.addView(image)
                val bp = FrameLayout.LayoutParams(Ui.dp(cell.context, 26f), Ui.dp(cell.context, 26f))
                bp.gravity = android.view.Gravity.TOP or android.view.Gravity.LEFT
                bp.leftMargin = Ui.dp(cell.context, 6f); bp.topMargin = Ui.dp(cell.context, 6f)
                badge.layoutParams = bp
                cell.addView(badge)
                val pp = FrameLayout.LayoutParams(-2, -2)
                pp.gravity = android.view.Gravity.CENTER
                play.layoutParams = pp
                cell.addView(play)
            }
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val ctx = parent.context
            val side = (parent.width.coerceAtLeast(Ui.dp(ctx, 300f)) - Ui.dp(ctx, 32f)) / 3
            val cell = FrameLayout(ctx).apply {
                layoutParams = RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    (side - Ui.dp(ctx, 6f)).coerceAtLeast(Ui.dp(ctx, 90f)))
                background = Ui.rounded(ctx, Ui.color(ctx, R.color.placeholder), 12f)
                setPadding(0, 0, 0, 0)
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
            holder.cell.background = Ui.rounded(ctx,
                if (isSel) Ui.color(ctx, R.color.accent_soft) else Ui.color(ctx, R.color.placeholder), 12f)
            holder.cell.foreground = if (isSel) {
                android.graphics.drawable.ShapeDrawable().apply {
                    paint.color = Ui.color(ctx, R.color.accent)
                    paint.style = android.graphics.Paint.Style.STROKE
                    paint.strokeWidth = Ui.dp(ctx, 3f).toFloat()
                }
            } else null
            holder.badge.visibility = if (selectMode) View.VISIBLE else View.GONE
            holder.badge.text = if (isSel) "✓" else ""
            holder.badge.background = Ui.rounded(ctx,
                if (isSel) Ui.color(ctx, R.color.accent) else android.graphics.Color.TRANSPARENT, 50f)
            holder.play.visibility = if (type == "videos" && !selectMode) View.VISIBLE else View.GONE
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

            // Thumbnail: photos decode directly; videos grab a frame.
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
