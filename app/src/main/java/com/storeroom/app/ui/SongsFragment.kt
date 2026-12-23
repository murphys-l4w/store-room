package com.storeroom.app.ui

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import com.storeroom.app.ApiClient
import com.storeroom.app.R
import com.storeroom.app.Session
import com.storeroom.app.Song
import kotlinx.coroutines.launch

/** Our soundtrack. Tap a row to feature it; Open ↗ starts the link. */
class SongsFragment : Fragment() {

    private lateinit var api: ApiClient
    private lateinit var swipe: SwipeRefreshLayout
    private lateinit var list: RecyclerView
    private lateinit var emptyText: TextView
    private lateinit var featuredTitle: TextView
    private lateinit var featuredArtist: TextView
    private lateinit var countText: TextView
    private lateinit var deleteButton: TextView
    private lateinit var selectBar: View
    private lateinit var selectCount: TextView
    private lateinit var selectAll: TextView
    private lateinit var selectConfirm: TextView

    private var songs: List<Song> = emptyList()
    private var activeIndex = -1
    private var selectMode = false
    private val selected = mutableSetOf<String>()
    private val adapter = SongAdapter()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val ctx = requireContext()
        api = ApiClient(ctx, Session(ctx))

        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(ctx, 16f), Ui.dp(ctx, 12f), Ui.dp(ctx, 16f), Ui.dp(ctx, 12f))
            setBackgroundColor(Ui.color(ctx, R.color.bg))
        }

        // Featured now-playing card
        val featured = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.rounded(ctx, Ui.color(ctx, R.color.ink), 20f)
            setPadding(Ui.dp(ctx, 18f), Ui.dp(ctx, 16f), Ui.dp(ctx, 18f), Ui.dp(ctx, 16f))
        }
        featured.addView(Ui.label(ctx, "NOW SOUNDTRACKING US", 10f, R.color.accent_soft))
        featuredTitle = TextView(ctx).apply {
            text = "Our soundtrack starts here."
            textSize = 20f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(android.graphics.Color.WHITE)
        }
        featuredArtist = TextView(ctx).apply {
            text = "Add a song to begin ♡"
            textSize = 14f
            setTextColor(Ui.color(ctx, R.color.accent_soft))
        }
        featured.addView(featuredTitle)
        featured.addView(featuredArtist)
        root.addView(featured)
        root.addView(Ui.spacer(ctx, 14f))

        val heading = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        val titles = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        }
        titles.addView(Ui.title(ctx, "🎵 Our Songs", 24f))
        countText = Ui.label(ctx, "", 13f)
        titles.addView(countText)
        heading.addView(titles)
        val actions = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(Ui.pill(ctx, "+ Add song", primary = true).apply {
            layoutParams = LinearLayout.LayoutParams(-2, Ui.dp(ctx, 44f)).apply { rightMargin = Ui.dp(ctx, 8f) }
            setOnClickListener { showAddDialog() }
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
                    if (selected.size == songs.size) selected.clear()
                    else songs.forEach { selected.add(it.id) }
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
            adapter = this@SongsFragment.adapter
            layoutParams = FrameLayout.LayoutParams(-1, -1)
        }
        emptyText = TextView(ctx).apply {
            text = "No songs yet ♡\nTap + Add song to start your soundtrack."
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
                songs = api.songs()
                if (activeIndex !in songs.indices) activeIndex = songs.lastIndex
                countText.text = "${songs.size} song${if (songs.size == 1) "" else "s"}"
                emptyText.visibility = if (songs.isEmpty()) View.VISIBLE else View.GONE
                updateFeatured()
                adapter.notifyDataSetChanged()
                refreshSelectBar()
                deleteButton.isEnabled = songs.isNotEmpty() || selectMode
                deleteButton.alpha = if (deleteButton.isEnabled) 1f else 0.45f
            } catch (e: Exception) {
                Ui.toast(requireContext(), e.message ?: "Couldn't load songs.")
            } finally { swipe.isRefreshing = false }
        }
    }

    private fun updateFeatured() {
        val ctx = requireContext()
        val song = songs.getOrNull(activeIndex)
        if (song == null) {
            featuredTitle.text = "Our soundtrack starts here."
            featuredArtist.text = "Add a song to begin ♡"
        } else {
            featuredTitle.text = song.title
            featuredArtist.text = song.artist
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
        selectAll.text = if (songs.isNotEmpty() && n == songs.size) "Clear all" else "Select all"
    }

    private fun confirmDeleteSelected() {
        val ids = selected.toList()
        if (ids.isEmpty()) return
        AlertDialog.Builder(requireContext())
            .setTitle("Delete ${ids.size} song${if (ids.size == 1) "" else "s"}?")
            .setMessage("This cannot be undone.")
            .setNegativeButton("Keep them", null)
            .setPositiveButton("Delete") { _, _ ->
                selectConfirm.isEnabled = false
                selectConfirm.text = "Deleting…"
                lifecycleScope.launch {
                    var done = 0; var failed = 0
                    for (id in ids) {
                        try { api.deleteSong(id); done++ } catch (e: Exception) { failed++ }
                    }
                    selectConfirm.text = "Delete selected"
                    setSelectMode(false)
                    load()
                    Ui.toast(requireContext(),
                        if (failed > 0) "$done deleted, $failed failed ♡" else "$done song${if (done == 1) "" else "s"} removed ♡")
                }
            }.show()
    }

    private fun showAddDialog() {
        val ctx = requireContext()
        val form = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(ctx, 20f), Ui.dp(ctx, 8f), Ui.dp(ctx, 20f), 0)
        }
        fun input(hint: String) = EditText(ctx).apply {
            this.hint = hint; textSize = 15f
            layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = Ui.dp(ctx, 10f) }
        }
        val title = input("Title")
        val artist = input("Artist")
        val link = input("Link (YouTube, Spotify…)")
        form.addView(title); form.addView(artist); form.addView(link)
        AlertDialog.Builder(ctx)
            .setTitle("Add a song")
            .setView(form)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save") { _, _ ->
                val t = title.text.toString().trim()
                val a = artist.text.toString().trim()
                val l = link.text.toString().trim()
                if (t.isBlank() || a.isBlank() || l.isBlank()) {
                    Ui.toast(ctx, "All fields are required ♡"); return@setPositiveButton
                }
                lifecycleScope.launch {
                    try {
                        api.addSong(t, a, l)
                        Ui.toast(ctx, "Song added ♡")
                        load()
                    } catch (e: Exception) {
                        Ui.toast(ctx, e.message ?: "Couldn't save the song ♡")
                    }
                }
            }.show()
    }

    private fun openLink(link: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)))
        } catch (e: Exception) {
            Ui.toast(requireContext(), "Couldn't open that link ♡")
        }
    }

    private inner class SongAdapter : RecyclerView.Adapter<SongAdapter.Holder>() {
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
            val num = TextView(ctx).apply {
                textSize = 13f
                setTextColor(Ui.color(ctx, R.color.ink_soft))
                layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 34f), -2)
            }
            val cover = TextView(ctx).apply {
                text = "🎵"; textSize = 20f; gravity = android.view.Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 44f), Ui.dp(ctx, 44f)).apply {
                    rightMargin = Ui.dp(ctx, 10f)
                }
                background = Ui.rounded(ctx, Ui.color(ctx, R.color.accent_soft), 12f)
            }
            val info = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
            }
            val titleView = TextView(ctx).apply {
                textSize = 16f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setTextColor(Ui.color(ctx, R.color.ink))
                maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
            }
            val artistView = TextView(ctx).apply {
                textSize = 13f
                setTextColor(Ui.color(ctx, R.color.ink_soft))
                maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
            }
            info.addView(titleView); info.addView(artistView)
            val open = Ui.pill(ctx, "Open ↗", primary = false).apply {
                textSize = 12f
                layoutParams = LinearLayout.LayoutParams(-2, -2)
            }
            row.addView(check); row.addView(num); row.addView(cover); row.addView(info); row.addView(open)
            val lp = row.layoutParams ?: LinearLayout.LayoutParams(-1, -2)
            return Holder(row, check, num, titleView, artistView, open)
        }

        override fun getItemCount(): Int = songs.size

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val song = songs[position]
            val ctx = holder.row.context
            val isSel = selected.contains(song.id)
            val isActive = !selectMode && position == activeIndex
            holder.check.visibility = if (selectMode) View.VISIBLE else View.GONE
            holder.check.text = if (isSel) "✓" else ""
            holder.check.background = Ui.rounded(ctx,
                if (isSel) Ui.color(ctx, R.color.accent) else Ui.color(ctx, R.color.accent_soft), 50f)
            holder.check.setTextColor(if (isSel) android.graphics.Color.WHITE else Ui.color(ctx, R.color.accent))
            holder.num.text = (position + 1).toString().padStart(2, '0')
            holder.num.visibility = if (selectMode) View.GONE else View.VISIBLE
            holder.title.text = song.title
            holder.artist.text = song.artist
            holder.open.visibility = if (selectMode) View.GONE else View.VISIBLE
            holder.row.background = Ui.rounded(ctx,
                when {
                    isSel -> Ui.color(ctx, R.color.accent_soft)
                    isActive -> Ui.color(ctx, R.color.accent_soft)
                    else -> Ui.color(ctx, R.color.surface)
                }, 16f)
            holder.row.setOnClickListener {
                if (selectMode) {
                    if (!selected.add(song.id)) selected.remove(song.id)
                    notifyItemChanged(position); refreshSelectBar()
                } else {
                    activeIndex = position
                    updateFeatured()
                    notifyDataSetChanged()
                }
            }
            holder.open.setOnClickListener { openLink(song.link) }
        }

        inner class Holder(
            val row: LinearLayout,
            val check: TextView,
            val num: TextView,
            val title: TextView,
            val artist: TextView,
            val open: TextView
        ) : RecyclerView.ViewHolder(row)
    }
}
