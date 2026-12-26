package com.storeroom.app.ui

import android.graphics.Color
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
import com.storeroom.app.theme.AppTheme
import com.storeroom.app.theme.Drawables
import com.storeroom.app.theme.Themed
import kotlinx.coroutines.launch

/**
 * Movie watchlist, themed like movies.php:
 *  - CLI: dark surface rows, dimmed watched titles, amber badge border.
 *  - Cute: scrapbook rows, ★ sticker on the note area, pink watched badge.
 */
class MoviesFragment : Fragment() {

    private lateinit var api: ApiClient
    private lateinit var theme: AppTheme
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
        titles.addView(Ui.smallTitle(ctx, "watch together", theme))
        titles.addView(Ui.title(ctx, "🎬 Movies", 24f, theme))
        countText = Ui.label(ctx, "", 13f, theme = theme)
        titles.addView(countText)
        heading.addView(titles)
        val actions = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(Ui.pill(ctx, "+ Add movie", primary = true, theme = theme).apply {
            layoutParams = LinearLayout.LayoutParams(-2, Ui.dp(ctx, 44f)).apply { rightMargin = Ui.dp(ctx, 8f) }
            setOnClickListener { showAddDialog() }
        })
        deleteButton = Ui.pill(ctx, "Delete", primary = false, theme = theme).apply {
            layoutParams = LinearLayout.LayoutParams(-2, Ui.dp(ctx, 44f))
            setOnClickListener { setSelectMode(!selectMode) }
        }
        actions.addView(deleteButton)
        heading.addView(actions)
        root.addView(heading)

        // Note card (mirrors .movie-note-card: Cute washi + star, CLI plain surface)
        val noteWrap = FrameLayout(ctx)
        val note = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.cardBg(ctx, theme)
            setPadding(Ui.dp(ctx, 16f), Ui.dp(ctx, if (theme == AppTheme.CUTE) 18f else 12f),
                Ui.dp(ctx, 16f), Ui.dp(ctx, 12f))
            layoutParams = FrameLayout.LayoutParams(-1, -2).apply { topMargin = Ui.dp(ctx, 12f) }
        }
        note.addView(TextView(ctx).apply {
            text = if (theme == AppTheme.CLI) "Queue a film, tick it off together ✓" else "Your next watch-night picks ♡"
            textSize = 13f
            setTextColor(theme.inkSoft)
            Themed.styleText(this, theme, theme.inkSoft, bold = false, sizeSp = 13f)
        })
        noteWrap.addView(note)
        if (theme == AppTheme.CUTE) {
            val tape = View(ctx).apply {
                background = Drawables.washiTape(ctx, 0xD9FFCE96.toInt(), 0xF2FFF0D6.toInt())
                layoutParams = FrameLayout.LayoutParams(Ui.dp(ctx, 96f), Ui.dp(ctx, 18f)).apply {
                    gravity = android.view.Gravity.TOP or android.view.Gravity.CENTER_HORIZONTAL
                    topMargin = Ui.dp(ctx, 3f)
                }
                rotation = 1.5f
            }
            noteWrap.addView(tape)
            val star = TextView(ctx).apply {
                text = "★"; textSize = 24f
                setTextColor(0xFFC48A29.toInt())
                gravity = android.view.Gravity.CENTER
                layoutParams = FrameLayout.LayoutParams(Ui.dp(ctx, 40f), Ui.dp(ctx, 40f)).apply {
                    gravity = android.view.Gravity.TOP or android.view.Gravity.END
                    rightMargin = Ui.dp(ctx, 14f); topMargin = Ui.dp(ctx, 2f)
                }
                rotation = 10f
            }
            noteWrap.addView(star)
        }
        root.addView(noteWrap)
        root.addView(Ui.spacer(ctx, 10f))

        selectBar = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            background = Drawables.card(ctx, theme, theme.accentSoft, theme.border, 14f, 1.5f)
            setPadding(Ui.dp(ctx, 14f), Ui.dp(ctx, 10f), Ui.dp(ctx, 14f), Ui.dp(ctx, 10f))
            visibility = View.GONE
        }.also { bar ->
            val b = bar as LinearLayout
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
                    if (selected.size == movies.size) selected.clear()
                    else movies.forEach { selected.add(it.id) }
                    adapter.notifyDataSetChanged(); refreshSelectBar()
                }
            }
            selectConfirm = Ui.pill(ctx, "Delete selected", primary = true, theme = theme).apply {
                layoutParams = LinearLayout.LayoutParams(-2, Ui.dp(ctx, 40f))
                isEnabled = false; alpha = 0.5f
                setOnClickListener { confirmDeleteSelected() }
            }
            b.addView(selectCount); b.addView(selectAll); b.addView(selectConfirm)
            root.addView(b)
            root.addView(Ui.spacer(ctx, 10f))
        }

        swipe = SwipeRefreshLayout(ctx).apply {
            setColorSchemeColors(theme.accent)
            setOnRefreshListener { load() }
        }
        val host = FrameLayout(ctx)
        list = RecyclerView(ctx).apply {
            layoutManager = LinearLayoutManager(ctx)
            adapter = this@MoviesFragment.adapter
            layoutParams = FrameLayout.LayoutParams(-1, -1)
        }
        emptyText = TextView(ctx).apply {
            text = "Nothing on the list yet ♡\nTap + Add movie to queue your next watch together."
            textSize = 15f; gravity = android.view.Gravity.CENTER
            setTextColor(theme.inkSoft)
            Themed.styleText(this, theme, theme.inkSoft, bold = false, sizeSp = 15f)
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
            background = Drawables.card(ctx, theme, theme.bgElevated, theme.border, theme.inputRadiusDp, 1.5f)
            setPadding(Ui.dp(ctx, 12f), Ui.dp(ctx, 10f), Ui.dp(ctx, 12f), Ui.dp(ctx, 10f))
            setTextColor(theme.ink)
            Themed.styleText(this, theme, theme.ink, bold = false, sizeSp = 15f)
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
            }
            val info = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
            }
            val titleView = TextView(ctx).apply {
                textSize = 16f
                maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END
            }
            val stateView = TextView(ctx).apply {
                textSize = 13f
            }
            info.addView(titleView); info.addView(stateView)
            val watchedBadge = TextView(ctx).apply {
                text = "✓ watched"; textSize = 12f
                setPadding(Ui.dp(ctx, 10f), Ui.dp(ctx, 6f), Ui.dp(ctx, 10f), Ui.dp(ctx, 6f))
            }
            row.addView(check); row.addView(poster); row.addView(info); row.addView(watchedBadge)
            return Holder(row, check, poster, titleView, stateView, watchedBadge)
        }

        override fun getItemCount(): Int = movies.size

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val movie = movies[position]
            val ctx = holder.row.context
            val isSel = selected.contains(movie.id)
            holder.check.visibility = if (selectMode) View.VISIBLE else View.GONE
            holder.check.text = if (isSel) "✓" else ""
            holder.check.background = Drawables.card(ctx, theme,
                if (isSel) theme.accent else theme.accentSoft,
                if (isSel) theme.accent else theme.border, 50f, 1f)
            holder.check.setTextColor(if (isSel) (if (theme == AppTheme.CLI) theme.onAccent else Color.WHITE) else theme.accentDeep)
            holder.poster.background = Drawables.card(ctx, theme,
                if (theme == AppTheme.CLI) theme.bg else 0xFFFFF0F6.toInt(),
                theme.border, if (theme == AppTheme.CLI) 4f else 10f, 1f)
            holder.title.text = movie.title
            holder.title.setTextColor(if (movie.watched) theme.inkSoft else theme.ink)
            holder.title.alpha = if (movie.watched) 0.65f else 1f
            Themed.styleText(holder.title, theme, holder.title.currentTextColor, bold = true, sizeSp = 16f)
            holder.state.text = if (movie.watched) "Watched together ✓" else "On the watch list"
            holder.state.setTextColor(theme.inkSoft)
            Themed.styleText(holder.state, theme, theme.inkSoft, bold = false, sizeSp = 13f)
            holder.watchedBadge.visibility = if (movie.watched && !selectMode) View.VISIBLE else View.GONE
            when (theme) {
                AppTheme.CLI -> {
                    holder.watchedBadge.background = Drawables.card(ctx, theme, theme.bg, theme.accent, 4f, 1f)
                    holder.watchedBadge.setTextColor(theme.accent)
                }
                AppTheme.CUTE -> {
                    holder.watchedBadge.background = Drawables.fill(ctx, theme, theme.accent, 50f)
                    holder.watchedBadge.setTextColor(Color.WHITE)
                }
            }
            Themed.styleText(holder.watchedBadge, theme, holder.watchedBadge.currentTextColor, bold = true, sizeSp = 12f)
            holder.row.background = Drawables.card(ctx, theme,
                if (isSel) theme.accentSoft else theme.surface,
                if (isSel) theme.accent else theme.border, theme.cardRadiusDp, if (theme == AppTheme.CUTE) 1.5f else 1f)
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
            val poster: TextView,
            val title: TextView,
            val state: TextView,
            val watchedBadge: TextView
        ) : RecyclerView.ViewHolder(row)
    }
}
