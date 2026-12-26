package com.storeroom.app.ui

import android.content.Intent
import android.os.Bundle
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.storeroom.app.ApiClient
import com.storeroom.app.MainActivity
import com.storeroom.app.R
import com.storeroom.app.Session
import com.storeroom.app.theme.AppTheme
import com.storeroom.app.theme.Drawables
import com.storeroom.app.theme.Themed
import kotlinx.coroutines.launch

class LoginActivity : AppCompatActivity() {

    private lateinit var session: Session
    private lateinit var api: ApiClient
    private lateinit var serverInput: EditText
    private lateinit var userInput: EditText
    private lateinit var passInput: EditText
    private lateinit var status: TextView
    private lateinit var loginButton: TextView
    private var theme: AppTheme = AppTheme.CUTE

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        session = Session(this)
        api = ApiClient(this, session)
        // Pre-login we don't know the user yet — Cute is the website default
        // for the login page; after login the app flips to their theme.
        theme = AppTheme.forUsername(session.username) ?: AppTheme.CUTE
        AppTheme.current = theme

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(this@LoginActivity, 24f), Ui.dp(this@LoginActivity, 48f),
                Ui.dp(this@LoginActivity, 24f), Ui.dp(this@LoginActivity, 24f))
            setBackgroundColor(theme.bg)
        }

        root.addView(TextView(this).apply {
            text = if (theme == AppTheme.CLI) "$" else "♡"
            textSize = 42f
            setTextColor(theme.accent)
            Themed.styleText(this, theme, theme.accent, bold = true, sizeSp = 42f)
        })
        root.addView(Ui.smallTitle(this, "our space, now on your phone", theme))
        root.addView(Ui.title(this, "Store Room", 34f, theme))
        root.addView(Ui.label(this, "Photos, moments, songs, movies and files — one shared room for the two of you.", 14f, theme = theme))
        root.addView(Ui.spacer(this, 20f))

        fun field(hint: String, password: Boolean = false): EditText = EditText(this).apply {
            this.hint = hint
            textSize = 16f
            setPadding(Ui.dp(this@LoginActivity, 14f), Ui.dp(this@LoginActivity, 12f),
                Ui.dp(this@LoginActivity, 14f), Ui.dp(this@LoginActivity, 12f))
            background = Drawables.card(this@LoginActivity, theme, theme.surface, theme.border, theme.inputRadiusDp, 1.5f)
            setTextColor(theme.ink)
            setHintTextColor(theme.inkSoft)
            Themed.styleText(this, theme, theme.ink, bold = false, sizeSp = 16f)
            if (password) inputType = android.text.InputType.TYPE_CLASS_TEXT or
                android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = Ui.dp(this@LoginActivity, 12f) }
        }

        serverInput = field("Server address").apply { setText(session.baseUrl) }
        userInput = field("Username")
        passInput = field("Password", password = true)
        session.username?.let { userInput.setText(it) }

        // Hint reacts to the typed username so each person sees their look
        // before logging in (Murphyslaw → CLI, anyone else → Cute).
        userInput.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {
                val t = AppTheme.forUsername(s?.toString())
                if (t != theme) restyle(t)
            }
            override fun afterTextChanged(s: android.text.Editable?) {}
        })

        root.addView(serverInput)
        root.addView(userInput)
        root.addView(passInput)

        status = Ui.labelColor(this, "", 13f, theme.accent, theme).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        root.addView(status)
        root.addView(Ui.spacer(this, 8f))

        loginButton = Ui.pill(this, "Log in ♡", primary = true, theme = theme).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this@LoginActivity, 52f))
            setOnClickListener { doLogin() }
        }
        root.addView(loginButton)
        root.addView(Ui.spacer(this, 14f))
        root.addView(Ui.label(this, "Default server is the live Our Space link. Change it only to point at a local/LAN copy.", 12f, theme = theme))

        setContentView(ScrollView(this).apply { addView(root) })

        if (session.isLoggedIn) {
            startActivity(Intent(this, MainActivity::class.java))
            finish()
        }
    }

    /** Live-preview the theme while typing the username. */
    private fun restyle(newTheme: AppTheme) {
        theme = newTheme
        AppTheme.current = newTheme
        recreate()
    }

    private fun doLogin() {
        val user = userInput.text.toString().trim()
        val pass = passInput.text.toString()
        if (user.isBlank() || pass.isBlank()) {
            status.text = "Enter your username and password."
            return
        }
        session.baseUrl = serverInput.text.toString().trim()
        loginButton.isEnabled = false
        loginButton.text = "Logging in…"
        status.text = ""
        lifecycleScope.launch {
            val result = api.login(user, pass)
            loginButton.isEnabled = true
            loginButton.text = "Log in ♡"
            result.onSuccess {
                // Flip to this user's exact website theme before entering.
                AppTheme.applyFor(user)
                startActivity(Intent(this@LoginActivity, MainActivity::class.java))
                finish()
            }.onFailure { e ->
                status.text = e.message ?: "Could not log in. Check the server address and try again."
            }
        }
    }
}
