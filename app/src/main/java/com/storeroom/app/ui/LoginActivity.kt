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
import kotlinx.coroutines.launch

class LoginActivity : AppCompatActivity() {

    private lateinit var session: Session
    private lateinit var api: ApiClient
    private lateinit var serverInput: EditText
    private lateinit var userInput: EditText
    private lateinit var passInput: EditText
    private lateinit var status: TextView
    private lateinit var loginButton: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        session = Session(this)
        api = ApiClient(this, session)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(this@LoginActivity, 24f), Ui.dp(this@LoginActivity, 48f),
                Ui.dp(this@LoginActivity, 24f), Ui.dp(this@LoginActivity, 24f))
            setBackgroundColor(Ui.color(this@LoginActivity, R.color.bg))
        }

        root.addView(TextView(this).apply {
            text = "♡"
            textSize = 42f
            setTextColor(Ui.color(this@LoginActivity, R.color.accent))
        })
        root.addView(Ui.label(this, "OUR SPACE, NOW ON YOUR PHONE", 11f))
        root.addView(Ui.title(this, "Store Room", 34f))
        root.addView(Ui.label(this, "Photos, moments, songs, movies and files — one shared room for the two of you."))
        root.addView(Ui.spacer(this, 20f))

        fun field(hint: String, password: Boolean = false): EditText = EditText(this).apply {
            this.hint = hint
            textSize = 16f
            setPadding(Ui.dp(this@LoginActivity, 14f), Ui.dp(this@LoginActivity, 12f),
                Ui.dp(this@LoginActivity, 14f), Ui.dp(this@LoginActivity, 12f))
            background = Ui.rounded(this@LoginActivity, Ui.color(this@LoginActivity, R.color.surface), 14f)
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

        root.addView(serverInput)
        root.addView(userInput)
        root.addView(passInput)

        status = Ui.label(this, "", 13f, R.color.accent).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        root.addView(status)
        root.addView(Ui.spacer(this, 8f))

        loginButton = Ui.pill(this, "Log in ♡", primary = true).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this@LoginActivity, 52f))
            setOnClickListener { doLogin() }
        }
        root.addView(loginButton)
        root.addView(Ui.spacer(this, 14f))
        root.addView(Ui.label(this, "Default server is the live Our Space link. Change it only to point at a local/LAN copy.", 12f))

        setContentView(ScrollView(this).apply { addView(root) })

        if (session.isLoggedIn) {
            startActivity(Intent(this, MainActivity::class.java))
            finish()
        }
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
                startActivity(Intent(this@LoginActivity, MainActivity::class.java))
                finish()
            }.onFailure { e ->
                status.text = e.message ?: "Could not log in. Check the server address and try again."
            }
        }
    }
}
