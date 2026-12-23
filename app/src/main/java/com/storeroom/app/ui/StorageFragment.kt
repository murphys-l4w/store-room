package com.storeroom.app.ui

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.storeroom.app.ApiClient
import com.storeroom.app.R
import com.storeroom.app.Session
import com.storeroom.app.StoredFile
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Storage — every uploaded file from the website, with download + delete. */
class StorageFragment : Fragment() {

    private lateinit var api: ApiClient
    private lateinit var swipe: SwipeRefreshLayout
    private lateinit var list: RecyclerView
    private lateinit var emptyText: TextView
    private lateinit var countText: TextView
    private lateinit var deleteButton: TextView
    private lateinit var selectBar: View
    private lateinit var selectCount: TextView
    private lateinit var selectAll: TextView
    private lateinit var selectConfirm: TextView

    private var files: List<StoredFile> = emptyList()
    private var selectMode = false
    private val selected = mutableSetOf<String>()
    private val adapter = FileAdapter()

    private val pickFile = registerForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris ->
        if (uris.isNotEmpty()) uris.forEach { uploadOne(it) }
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
        titles.addView(Ui.title(ctx, "📁 Storage", 24f))
        countText = Ui.label(ctx, "", 13f)
        titles.addView(countText)
        heading.addView(titles)
        val actions = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(Ui.pill(ctx, "+ Add file", primary = true).apply {
            layoutParams = LinearLayout.LayoutParams(-2, Ui.dp(ctx, 44f)).apply { rightMargin = Ui.dp(ctx, 8f) }
            setOnClickListener { pickFile.launch("*/*") }
        })
        deleteButton = Ui.pill(ctx, "Delete", primary = false).apply {
            layoutParams = LinearLayout.LayoutParams(-2, Ui.dp(ctx, 44f))
            setOnClickListener { setSelectMode(!selectMode) }
        }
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
            val b = bar as LinearLayout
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
                    if (selected.size == files.size) selected.clear()
                    else files.forEach { selected.add(it.file) }
                    adapter.notifyDataSetChanged(); refreshSelectBar()
                }
            }
            selectConfirm = Ui.pill(ctx, "Delete selected", primary = true).apply {
                layoutParams = LinearLayout.LayoutParams(-2, Ui.dp(ctx, 40f))
                isEnabled = false; alpha = 0.5f
                setOnClickListener { confirmDeleteSelected() }
            }
            b.addView(selectCount); b.addView(selectAll); b.addView(selectConfirm)
            root.addView(b)
            root.addView(Ui.spacer(ctx, 10f))
        }

        swipe = SwipeRefreshLayout(ctx).apply { setOnRefreshListener { load() } }
        val host = FrameLayout(ctx)
        list = RecyclerView(ctx).apply {
            layoutManager = LinearLayoutManager(ctx)
            adapter = this@StorageFragment.adapter
            layoutParams = FrameLayout.LayoutParams(-1, -1)
        }
        emptyText = TextView(ctx).apply {
            text = "No files yet ♡\nTap + Add file to stash something safe."
            textSize = 15f; gravity = android.view.Gravity.CENTER
            setTextColor(Ui.color(ctx, R.color.ink_soft))
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(-1, -2).apply {
                gravity = android.view.Gravity.CENTER
                topMargin = Ui.dp(ctx, 50f)
            }
        }
        host.addView(list); host.addView(emptyText)
        swipe.addView(host)
        root.addView(swipe, LinearLayout.LayoutParams(-1, 0, 1f))
        return root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) = load()

    private fun load() {
        swipe.isRefreshing = true
        lifecycleScope.launch {
            try {
                files = api.files()
                val total = files.sumOf { it.sizeBytes }
                countText.text = "${files.size} file${if (files.size == 1) "" else "s"} · ${Ui.formatBytes(total)}"
                emptyText.visibility = if (files.isEmpty()) View.VISIBLE else View.GONE
                adapter.notifyDataSetChanged()
                refreshSelectBar()
                deleteButton.isEnabled = files.isNotEmpty() || selectMode
                deleteButton.alpha = if (deleteButton.isEnabled) 1f else 0.45f
            } catch (e: Exception) {
                Ui.toast(requireContext(), e.message ?: "Couldn't load files.")
            } finally { swipe.isRefreshing = false }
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
        selectAll.text = if (files.isNotEmpty() && n == files.size) "Clear all" else "Select all"
    }

    private fun confirmDeleteSelected() {
        val names = selected.toList()
        if (names.isEmpty()) return
        AlertDialog.Builder(requireContext())
            .setTitle("Delete ${names.size} file${if (names.size == 1) "" else "s"}?")
            .setMessage("This cannot be undone.")
            .setNegativeButton("Keep them", null)
            .setPositiveButton("Delete") { _, _ ->
                selectConfirm.isEnabled = false
                selectConfirm.text = "Deleting…"
                lifecycleScope.launch {
                    var done = 0; var failed = 0
                    for (f in names) {
                        try { api.deleteStoredFile(f); done++ } catch (e: Exception) { failed++ }
                    }
                    selectConfirm.text = "Delete selected"
                    setSelectMode(false)
                    load()
                    Ui.toast(requireContext(),
                        if (failed > 0) "$done deleted, $failed failed ♡" else "$done file${if (done == 1) "" else "s"} removed ♡")
                }
            }.show()
    }

    private fun uploadOne(uri: Uri) {
        val ctx = requireContext()
        Ui.toast(ctx, "Uploading…")
        lifecycleScope.launch {
            try {
                val tmp = File(ctx.cacheDir, "upload-${System.currentTimeMillis()}")
                ctx.contentResolver.openInputStream(uri)?.use { input ->
                    tmp.outputStream().use { input.copyTo(it) }
                } ?: throw IllegalStateException("Couldn't read that file.")
                val name = displayName(uri) ?: tmp.name
                api.upload("files", "upload_file.php", tmp, name)
                tmp.delete()
                Ui.toast(ctx, "File added ♡")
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

    /**
     * Download through DownloadManager so the file lands in Downloads/StoreRoom.
     * The session cookie rides along as a request header.
     */
    private fun download(file: StoredFile) {
        val ctx = requireContext()
        val sessionCookie = Session(ctx).cookieHeader
        val dm = ctx.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val req = DownloadManager.Request(Uri.parse(api.fileDownloadUrl(file.file))).apply {
            setTitle(file.name)
            setDescription("Store Room")
            setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "StoreRoom/${file.name}")
            } else {
                @Suppress("DEPRECATION")
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "StoreRoom/${file.name}")
            }
            if (!sessionCookie.isNullOrBlank()) addRequestHeader("Cookie", sessionCookie)
        }
        try {
            dm.enqueue(req)
            Ui.toast(ctx, "Downloading ${file.name} ♡\nCheck Downloads/StoreRoom when it finishes.")
        } catch (e: Exception) {
            // Fallback: open in the browser (they'll need to log in there).
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(api.fileDownloadUrl(file.file))))
            } catch (_: Exception) {
                Ui.toast(ctx, "Couldn't start the download ♡")
            }
        }
    }

    private fun iconFor(ext: String): String = when (ext.lowercase()) {
        "pdf" -> "📕"
        "doc", "docx" -> "📄"
        "xls", "xlsx" -> "📊"
        "zip", "rar", "7z" -> "🗜"
        "png", "jpg", "jpeg", "webp", "gif" -> "🖼"
        "mp3", "wav", "ogg" -> "🎵"
        "mp4", "mov", "webm" -> "🎬"
        "txt" -> "📝"
        else -> "📁"
    }

    private inner class FileAdapter : RecyclerView.Adapter<FileAdapter.Holder>() {
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val ctx = parent.context
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                setPadding(Ui.dp(ctx, 12f), Ui.dp(ctx, 12f), Ui.dp(ctx, 12f), Ui.dp(ctx, 12f))
                background = Ui.rounded(ctx, Ui.color(ctx, R.color.surface), 16f)
                isClickable = true; isFocusable = true
            }
            val check = TextView(ctx).apply {
                textSize = 13f; gravity = android.view.Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 26f), Ui.dp(ctx, 26f))
                visibility = View.GONE
            }
            val icon = TextView(ctx).apply {
                textSize = 22f; gravity = android.view.Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 46f), Ui.dp(ctx, 46f)).apply {
                    rightMargin = Ui.dp(ctx, 10f)
                }
                background = Ui.rounded(ctx, Ui.color(ctx, R.color.accent_soft), 12f)
            }
            val info = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
            }
            val nameView = TextView(ctx).apply {
                textSize = 15f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setTextColor(Ui.color(ctx, R.color.ink))
                maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END
            }
            val metaView = TextView(ctx).apply {
                textSize = 12f
                setTextColor(Ui.color(ctx, R.color.ink_soft))
            }
            info.addView(nameView); info.addView(metaView)
            val dl = Ui.pill(ctx, "⬇", primary = false).apply {
                textSize = 15f
                layoutParams = LinearLayout.LayoutParams(-2, -2)
            }
            row.addView(check); row.addView(icon); row.addView(info); row.addView(dl)
            return Holder(row, check, icon, nameView, metaView, dl)
        }

        override fun getItemCount(): Int = files.size

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val file = files[position]
            val ctx = holder.row.context
            val isSel = selected.contains(file.file)
            holder.check.visibility = if (selectMode) View.VISIBLE else View.GONE
            holder.check.text = if (isSel) "✓" else ""
            holder.check.background = Ui.rounded(ctx,
                if (isSel) Ui.color(ctx, R.color.accent) else Ui.color(ctx, R.color.accent_soft), 50f)
            holder.check.setTextColor(if (isSel) android.graphics.Color.WHITE else Ui.color(ctx, R.color.accent))
            holder.icon.text = iconFor(file.extension)
            holder.name.text = file.name
            val date = if (file.modifiedEpochSec > 0)
                SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
                    .format(Date(file.modifiedEpochSec * 1000))
            else ""
            holder.meta.text = listOf(
                Ui.formatBytes(file.sizeBytes),
                file.extension.uppercase(),
                date
            ).filter { it.isNotBlank() }.joinToString(" · ")
            holder.download.visibility = if (selectMode) View.GONE else View.VISIBLE
            holder.row.background = Ui.rounded(ctx,
                if (isSel) Ui.color(ctx, R.color.accent_soft) else Ui.color(ctx, R.color.surface), 16f)
            holder.row.setOnClickListener {
                if (selectMode) {
                    if (!selected.add(file.file)) selected.remove(file.file)
                    notifyItemChanged(position); refreshSelectBar()
                } else {
                    download(file)
                }
            }
            holder.download.setOnClickListener { download(file) }
        }

        inner class Holder(
            val row: LinearLayout,
            val check: TextView,
            val icon: TextView,
            val name: TextView,
            val meta: TextView,
            val download: TextView
        ) : RecyclerView.ViewHolder(row)
    }
}
