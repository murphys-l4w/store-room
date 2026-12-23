package com.storeroom.app

import android.content.Intent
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
import com.storeroom.app.ui.HubFragment
import com.storeroom.app.ui.LoginActivity
import com.storeroom.app.ui.MediaGridFragment
import com.storeroom.app.ui.MoviesFragment
import com.storeroom.app.ui.SongsFragment
import com.storeroom.app.ui.StorageFragment
import com.storeroom.app.ui.Ui

/**
 * Store Room shell: native tabs (Home · Photos · Moments · Songs · Movies ·
 * Storage) over the Our Space PHP backend. Bottom tab bar + top bar with
 * server / log-out actions. No WebView — every screen is native.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var session: Session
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

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Ui.color(this@MainActivity, R.color.bg))
        }

        // Top bar
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(Ui.dp(this@MainActivity, 16f), Ui.dp(this@MainActivity, 10f),
                Ui.dp(this@MainActivity, 16f), Ui.dp(this@MainActivity, 6f))
        }
        top.addView(TextView(this).apply {
            text = "♡ Store Room"
            textSize = 17f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(Ui.color(this@MainActivity, R.color.ink))
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        })
        top.addView(Ui.pill(this, session.baseUrl.hostLabel(), primary = false).apply {
            textSize = 11f
            setOnClickListener { showServerDialog() }
        }.also { it.setPadding(Ui.dp(this@MainActivity, 10f), Ui.dp(this@MainActivity, 6f), Ui.dp(this@MainActivity, 10f), Ui.dp(this@MainActivity, 6f)) })
        top.addView(Ui.pill(this, "Log out", primary = false).apply {
            textSize = 11f
            layoutParams = LinearLayout.LayoutParams(-2, -2).apply { leftMargin = Ui.dp(this@MainActivity, 8f) }
            setPadding(Ui.dp(this@MainActivity, 10f), Ui.dp(this@MainActivity, 6f), Ui.dp(this@MainActivity, 10f), Ui.dp(this@MainActivity, 6f))
            setOnClickListener { confirmLogout() }
        })
        root.addView(top)

        content = FrameLayout(this).apply { id = R.id.tab_content }
        root.addView(content, LinearLayout.LayoutParams(-1, 0, 1f))

        // Bottom tab bar
        tabBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = Ui.rounded(this@MainActivity, Ui.color(this@MainActivity, R.color.surface), 0f)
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
        root.addView(tabBar)

        setContentView(root)
        // Pad for status/navigation bars so nothing hides under the cutout.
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
            btn.setTextColor(Ui.color(this, if (active) R.color.accent else R.color.ink_soft))
            btn.setTypeface(btn.typeface, if (active) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)
            btn.background = if (active) Ui.rounded(this, Ui.color(this, R.color.accent_soft), 50f) else null
        }
    }

    private fun showServerDialog() {
        val input = android.widget.EditText(this).apply {
            setText(session.baseUrl)
            hint = "https://your-server/our-space/"
            textSize = 14f
            setSelection(text.length)
        }
        val wrap = LinearLayout(this).apply {
            setPadding(Ui.dp(this@MainActivity, 20f), Ui.dp(this@MainActivity, 8f), Ui.dp(this@MainActivity, 20f), 0)
            orientation = LinearLayout.VERTICAL
            addView(input)
            addView(TextView(this@MainActivity).apply {
                text = "Changes the server this app talks to. You'll need to log in again."
                textSize = 12f
                setTextColor(Ui.color(this@MainActivity, R.color.ink_soft))
            })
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

    /**
     * Poll: if the PHP session cookie disappears (expired elsewhere), bounce
     * to login. Cheap and reliable — fragments themselves just toast errors.
     */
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
