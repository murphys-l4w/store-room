package com.storeroom.app

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import com.storeroom.app.theme.AppTheme
import com.storeroom.app.theme.Drawables
import com.storeroom.app.theme.Themed
import com.storeroom.app.ui.HubFragment
import com.storeroom.app.ui.LoginActivity
import com.storeroom.app.ui.MediaGridFragment
import com.storeroom.app.ui.MoviesFragment
import com.storeroom.app.ui.SongsFragment
import com.storeroom.app.ui.StorageFragment
import com.storeroom.app.ui.Ui

/**
 * Store Room shell: native tabs (Home · Photos · Moments · Songs · Movies ·
 * Storage) over the Our Space PHP backend. Bottom tab bar + top bar.
 * Chrome follows the signed-in user's website theme (CLI vs Cute).
 */
class MainActivity : AppCompatActivity() {

    private lateinit var session: Session
    private lateinit var theme: AppTheme
    private lateinit var content: FrameLayout
    private lateinit var tabBar: LinearLayout
    private val tabButtons = mutableListOf<TextView>()
    private var currentTab = TAB_HOME

    private val fragments: Map<Int, Fragment> by lazy {
        mapOf(
            TAB_HOME to HubFragment(),
            TAB_PHOTOS to MediaGridFragment.photos(),
            TAB_MOMENTS to MediaGridFragment.videos(),
            TAB_SONGS to SongsFragment(),
            TAB_MOVIES to MoviesFragment(),
            TAB_STORAGE to StorageFragment()
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        session = Session(this)

        if (!session.isLoggedIn) {
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
            return
        }

        theme = AppTheme.forUsername(session.username)
        AppTheme.current = theme
        applySystemBars(theme)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(theme.bg)
        }

        // Top bar — mirrors .topbar in both website themes.
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(Ui.dp(this@MainActivity, 16f), Ui.dp(this@MainActivity, 10f),
                Ui.dp(this@MainActivity, 16f), Ui.dp(this@MainActivity, 8f))
            background = Drawables.fill(this@MainActivity, theme,
                if (theme == AppTheme.CLI) 0xEB100B08.toInt() else 0xE6FFFAFC.toInt(), 0f)
        }
        // bottom border line
        val borderLine = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(-1, Ui.dp(this@MainActivity, if (theme == AppTheme.CUTE) 1.5f else 1f))
            setBackgroundColor(theme.border)
        }

        top.addView(TextView(this).apply {
            text = Themed.brandText(theme)
            textSize = 17f
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
            setTextColor(if (theme == AppTheme.CLI) theme.accent else theme.accentDeep)
            Themed.styleText(this, theme, textColors.defaultColor, bold = true, sizeSp = 17f)
            if (theme == AppTheme.CUTE) letterSpacing = -0.01f
        })
        // welcome-user pill: [username] for CLI, plain pill for Cute
        top.addView(Ui.pill(this, session.baseUrl.hostLabel(), primary = false).apply {
            textSize = 11f
            setOnClickListener { showServerDialog() }
        }.also {
            it.setPadding(Ui.dp(this@MainActivity, 10f), Ui.dp(this@MainActivity, 6f),
                Ui.dp(this@MainActivity, 10f), Ui.dp(this@MainActivity, 6f))
            if (theme == AppTheme.CLI) {
                it.background = Drawables.card(this@MainActivity, theme, theme.bgElevated, theme.border, 4f, 1f)
                it.setTextColor(theme.accent)
            }
        })
        top.addView(Ui.pill(this, if (theme == AppTheme.CLI) ": logout" else "Log out", primary = false).apply {
            textSize = 11f
            layoutParams = LinearLayout.LayoutParams(-2, -2).apply { leftMargin = Ui.dp(this@MainActivity, 8f) }
            setPadding(Ui.dp(this@MainActivity, 10f), Ui.dp(this@MainActivity, 6f),
                Ui.dp(this@MainActivity, 10f), Ui.dp(this@MainActivity, 6f))
            setOnClickListener { confirmLogout() }
            if (theme == AppTheme.CLI) {
                background = Drawables.card(this@MainActivity, theme, theme.bgElevated, theme.border, 4f, 1f)
                setTextColor(theme.accent)
            }
        })
        root.addView(top)
        root.addView(borderLine)

        content = FrameLayout(this).apply { id = R.id.tab_content }
        root.addView(content, LinearLayout.LayoutParams(-1, 0, 1f))

        // Bottom tab bar — site has no bottom bar; keep native chrome themed.
        tabBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = Drawables.fill(this@MainActivity, theme,
                if (theme == AppTheme.CLI) theme.bgElevated else theme.surface, 0f)
            setPadding(Ui.dp(this@MainActivity, 4f), Ui.dp(this@MainActivity, 6f),
                Ui.dp(this@MainActivity, 4f), Ui.dp(this@MainActivity, 6f))
        }
        val tabs = listOf(
            TAB_HOME to "⌂\nHome",
            TAB_PHOTOS to "📸\nPhotos",
            TAB_MOMENTS to "🎬\nMoments",
            TAB_SONGS to "🎵\nSongs",
            TAB_MOVIES to "🍿\nMovies",
            TAB_STORAGE to "📁\nFiles"
        )
        for ((tab, label) in tabs) {
            val btn = TextView(this).apply {
                text = label
                textSize = 11f
                gravity = Gravity.CENTER
                setPadding(Ui.dp(this@MainActivity, 4f), Ui.dp(this@MainActivity, 6f),
                    Ui.dp(this@MainActivity, 4f), Ui.dp(this@MainActivity, 6f))
                layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
                setOnClickListener { selectTab(tab) }
            }
            tabButtons.add(btn)
            tabBar.addView(btn)
        }
        val tabTopLine = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(-1, Ui.dp(this@MainActivity, 1f))
            setBackgroundColor(theme.border)
        }
        root.addView(tabTopLine)
        root.addView(tabBar)

        setContentView(root)
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(
                v.paddingLeft + bars.left,
                v.paddingTop + bars.top,
                v.paddingRight + bars.right,
                v.paddingBottom + bars.bottom
            )
            insets
        }
        ViewCompat.requestApplyInsets(root)
        selectTab(if (savedInstanceState == null) TAB_HOME else currentTab)
        handleSessionExpiry()
    }

    private fun applySystemBars(theme: AppTheme) {
        val w = window
        val bg = if (theme == AppTheme.CLI) theme.bgElevated else theme.bg
        w.statusBarColor = bg
        w.navigationBarColor = bg
        val controller = androidx.core.view.WindowCompat.getInsetsController(w, w.decorView)
        controller.isAppearanceLightStatusBars = !theme.darkBars
        controller.isAppearanceLightNavigationBars = !theme.darkBars
    }

    fun selectTab(tab: Int) {
        if (tab !in fragments) return
        currentTab = tab
        val fm = supportFragmentManager
        val tx = fm.beginTransaction()
        for ((t, frag) in fragments) {
            if (t == tab) {
                if (!frag.isAdded) tx.add(R.id.tab_content, frag)
                tx.show(frag)
            } else if (frag.isAdded) {
                tx.hide(frag)
            }
        }
        tx.commitAllowingStateLoss()

        val order = listOf(TAB_HOME, TAB_PHOTOS, TAB_MOMENTS, TAB_SONGS, TAB_MOVIES, TAB_STORAGE)
        tabButtons.forEachIndexed { i, btn ->
            val active = order[i] == tab
            btn.setTextColor(if (active) theme.accentDeep else theme.inkSoft)
            Themed.styleText(btn, theme, btn.currentTextColor, bold = active, sizeSp = 11f)
            btn.background = if (active) {
                when (theme) {
                    AppTheme.CLI -> Drawables.card(this, theme, theme.accentSoft, theme.border, 4f, 1f)
                    AppTheme.CUTE -> Drawables.fill(this, theme, theme.accentSoft, 50f)
                }
            } else null
        }
    }

    private fun showServerDialog() {
        val input = android.widget.EditText(this).apply {
            setText(session.baseUrl)
            hint = "https://your-server/our-space/"
            textSize = 14f
            setSelection(text.length)
            background = Drawables.card(this@MainActivity, theme, theme.bgElevated, theme.border, theme.inputRadiusDp, 1.5f)
            setPadding(Ui.dp(this@MainActivity, 12f), Ui.dp(this@MainActivity, 10f), Ui.dp(this@MainActivity, 12f), Ui.dp(this@MainActivity, 10f))
            setTextColor(theme.ink)
        }
        val wrap = LinearLayout(this).apply {
            setPadding(Ui.dp(this@MainActivity, 20f), Ui.dp(this@MainActivity, 8f), Ui.dp(this@MainActivity, 20f), 0)
            orientation = LinearLayout.VERTICAL
            addView(input)
            addView(Ui.label(this@MainActivity,
                "Changes the server this app talks to. You'll need to log in again.", 12f, theme = theme))
        }
        AlertDialog.Builder(this)
            .setTitle("Server address")
            .setView(wrap)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save") { _, _ ->
                val value = input.text.toString().trim()
                if (value.isNotBlank()) {
                    session.baseUrl = value
                    session.clearSessionCookies()
                    startActivity(Intent(this, LoginActivity::class.java))
                    finish()
                }
            }.show()
    }

    private fun confirmLogout() {
        AlertDialog.Builder(this)
            .setTitle("Log out of Store Room?")
            .setMessage("You'll need your Our Space username and password to get back in.")
            .setNegativeButton("Stay", null)
            .setPositiveButton("Log out") { _, _ ->
                session.clearSessionCookies()
                startActivity(Intent(this, LoginActivity::class.java))
                finish()
            }.show()
    }

    private fun handleSessionExpiry() {
        content.postDelayed(object : Runnable {
            override fun run() {
                if (isFinishing || isDestroyed) return
                if (!session.isLoggedIn) {
                    startActivity(Intent(this@MainActivity, LoginActivity::class.java))
                    finish()
                    return
                }
                content.postDelayed(this, 5_000)
            }
        }, 5_000)
    }

    private fun String.hostLabel(): String = try {
        java.net.URL(this).host
    } catch (e: Exception) { "Server" }

    companion object {
        const val TAB_HOME = 0
        const val TAB_PHOTOS = 1
        const val TAB_MOMENTS = 2
        const val TAB_SONGS = 3
        const val TAB_MOVIES = 4
        const val TAB_STORAGE = 5
    }
}
