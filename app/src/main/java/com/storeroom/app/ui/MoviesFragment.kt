package com.storeroom.app.ui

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
import com.storeroom.app.Movie
import com.storeroom.app.R
import com.storeroom.app.Session
import kotlinx.coroutines.launch

/** Movie watchlist — tap the poster to toggle watched, long-press to delete. */
class MoviesFragment : Fragment() {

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

    private var movies: List<Movie> = emptyList()
    private var selectMode = false
    private val selected = mutableSetOf<String>()
    private val adapter = MovieAdapter()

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
        titles.addView(Ui.title(ctx, "🎬 Movies", 24f))
        countText = Ui.label(ctx, "", 13f)
        titles.addView(countText)
        heading.addView(titles)
        val actions = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(Ui.pill(ctx, "+ Add movie", primary = true).apply {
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
                    if (selected.size == movies.size) selected.clear()
                    else movies.forEach { selected.add(it.id) }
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
            adapter = this@MoviesFragment.adapter
            layoutParams = FrameLayout.LayoutParams(-1, -1)
        }
        emptyText = TextView(ctx).apply {
            text = "Nothing on the list yet ♡\nTap + Add movie to queue your next watch together."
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
                movies = api.movies()
                val watched = movies.count { it.watched }
                countText.text = "${movies.size} movie${if (movies.size == 1) "" else "s"} · $watched watched"
                emptyText.visibility = if (movies.isEmpty()) View.VISIBLE else View.GONE
                adapter.notifyDataSetChanged()
                refreshSelectBar()
                deleteButton.isEnabled = movies.isNotEmpty() || selectMode
                deleteButton.alpha = if (deleteButton.isEnabled) 1f else 0.45f
            } catch (e: Exception) {
                Ui.toast(requireContext(), e.message ?: "Couldn't load movies.")
            } finally { swipe.isRefreshing = false }
        }
    }

    private fun toggle(movie: Movie, position: Int) {
        lifecycleScope.launch {
            try {
                api.toggleMovie(movie.id, !movie.watched)
                movies = movies.toMutableList().also { it[position] = movie.copy(watched = !movie.watched) }
                val watched = movies.count { it.watched }
                countText.text = "${movies.size} movie${if (movies.size == 1) "" else "s"} · $watched watched"
                adapter.notifyItemChanged(position)
            } catch (e: Exception) {
                Ui.toast(requireContext(), e.message ?: "Couldn't update ♡")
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
        selectAll.text = if (movies.isNotEmpty() && n == movies.size) "Clear all" else "Select all"
    }

    private fun confirmDeleteSelected() {
        val ids = selected.toList()
        if (ids.isEmpty()) return
        AlertDialog.Builder(requireContext())
            .setTitle("Delete ${ids.size} movie${if (ids.size == 1) "" else "s"}?")
            .setMessage("This cannot be undone.")
            .setNegativeButton("Keep them", null)
            .setPositiveButton("Delete") { _, _ ->
                selectConfirm.isEnabled = false
                selectConfirm.text = "Deleting…"
                lifecycleScope.launch {
                    var done = 0; var failed = 0
                    for (id in ids) {
                        try { api.deleteMovie(id); done++ } catch (e: Exception) { failed++ }
                    }
                    selectConfirm.text = "Delete selected"
                    setSelectMode(false)
                    load()
                    Ui.toast(requireContext(),
                        if (failed > 0) "$done deleted, $failed failed ♡" else "$done movie${if (done == 1) "" else "s"} removed ♡")
                }
            }.show()
    }

    private fun showAddDialog() {
        val ctx = requireContext()
        val input = EditText(ctx).apply {
            hint = "Movie name"; textSize = 15f
        }
        val wrap = LinearLayout(ctx).apply {
            setPadding(Ui.dp(ctx, 20f), Ui.dp(ctx, 8f), Ui.dp(ctx, 20f), 0)
            addView(input)
        }
        AlertDialog.Builder(ctx)
            .setTitle("Add a movie")
            .setView(wrap)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save") { _, _ ->
                val t = input.text.toString().trim()
                if (t.isBlank()) { Ui.toast(ctx, "Movie name is required ♡"); return@setPositiveButton }
                lifecycleScope.launch {
                    try {
                        api.addMovie(t)
                        Ui.toast(ctx, "Added to the list ♡")
                        load()
                    } catch (e: Exception) {
                        Ui.toast(ctx, e.message ?: "Couldn't save the movie ♡")
                    }
                }
            }.show()
    }

    private inner class MovieAdapter : RecyclerView.Adapter<MovieAdapter.Holder>() {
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
            val poster = TextView(ctx).apply {
                text = "🎬"; textSize = 24f; gravity = android.view.Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, 48f), Ui.dp(ctx, 62f)).apply {
                    rightMargin = Ui.dp(ctx, 12f)
                }
                background = Ui.rounded(ctx, Ui.color(ctx, R.color.accent_soft), 10f)
            }
            val info = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
            }
            val titleView = TextView(ctx).apply {
                textSize = 16f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setTextColor(Ui.color(ctx, R.color.ink))
                maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END
            }
            val stateView = TextView(ctx).apply {
                textSize = 13f
                setTextColor(Ui.color(ctx, R.color.ink_soft))
            }
            info.addView(titleView); info.addView(stateView)
            val watchedBadge = TextView(ctx).apply {
                text = "✓ watched"; textSize = 12f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                setTextColor(android.graphics.Color.WHITE)
                setPadding(Ui.dp(ctx, 10f), Ui.dp(ctx, 6f), Ui.dp(ctx, 10f), Ui.dp(ctx, 6f))
                background = Ui.rounded(ctx, Ui.color(ctx, R.color.accent), 50f)
            }
            row.addView(check); row.addView(poster); row.addView(info); row.addView(watchedBadge)
            return Holder(row, check, titleView, stateView, watchedBadge)
        }

        override fun getItemCount(): Int = movies.size

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val movie = movies[position]
            val ctx = holder.row.context
            val isSel = selected.contains(movie.id)
            holder.check.visibility = if (selectMode) View.VISIBLE else View.GONE
            holder.check.text = if (isSel) "✓" else ""
            holder.check.background = Ui.rounded(ctx,
                if (isSel) Ui.color(ctx, R.color.accent) else Ui.color(ctx, R.color.accent_soft), 50f)
            holder.check.setTextColor(if (isSel) android.graphics.Color.WHITE else Ui.color(ctx, R.color.accent))
            holder.title.text = movie.title
            holder.state.text = if (movie.watched) "Watched together ✓" else "On the watch list"
            holder.watchedBadge.visibility = if (movie.watched && !selectMode) View.VISIBLE else View.GONE
            holder.row.background = Ui.rounded(ctx,
                if (isSel) Ui.color(ctx, R.color.accent_soft) else Ui.color(ctx, R.color.surface), 16f)
            holder.row.setOnClickListener {
                if (selectMode) {
                    if (!selected.add(movie.id)) selected.remove(movie.id)
                    notifyItemChanged(position); refreshSelectBar()
                } else {
                    toggle(movie, position)
                }
            }
        }

        inner class Holder(
            val row: LinearLayout,
            val check: TextView,
            val title: TextView,
            val state: TextView,
            val watchedBadge: TextView
        ) : RecyclerView.ViewHolder(row)
    }
}
