package com.storeroom.app

import android.content.Context
import android.content.SharedPreferences
import java.net.URL

/**
 * Local session state for Store Room: server address, the PHPSESSID cookie
 * from Our Space's php/login.php, and the signed-in username.
 *
 * The server URL defaults to the live Our Space link but is editable on the
 * login screen (so the app can also point at a LAN / local copy).
 */
class Session(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("storeroom", Context.MODE_PRIVATE)

    /** Normalized base URL ending in "/", e.g. https://murphysl4w.rf.gd/our-space/ */
    var baseUrl: String
        get() = prefs.getString(KEY_BASE, null) ?: DEFAULT_BASE
        set(value) {
            prefs.edit().putString(KEY_BASE, normalizeBase(value)).apply()
        }

    /** Full Cookie header value ("PHPSESSID=..."), or null when signed out. */
    var cookieHeader: String?
        get() = prefs.getString(KEY_COOKIE, null)
        set(value) {
            val e = prefs.edit()
            if (value.isNullOrBlank()) e.remove(KEY_COOKIE) else e.putString(KEY_COOKIE, value)
            e.apply()
        }

    var username: String?
        get() = prefs.getString(KEY_USER, null)
        set(value) {
            val e = prefs.edit()
            if (value.isNullOrBlank()) e.remove(KEY_USER) else e.putString(KEY_USER, value)
            e.apply()
        }

    val isLoggedIn: Boolean get() = !cookieHeader.isNullOrBlank()

    /** Theme chosen for this user ("cli" / "cute"), derived from username
     *  exactly like the website (Murphyslaw → CLI, everyone else → Cute). */
    val themeName: String?
        get() = com.storeroom.app.theme.AppTheme.forUsername(username).id

    fun clearSessionCookies() {
        cookieHeader = null
        username = null
    }

    companion object {
        private const val KEY_BASE = "base_url"
        private const val KEY_COOKIE = "cookie_header"
        private const val KEY_USER = "username"

        const val DEFAULT_BASE = "https://murphysl4w.rf.gd/our-space/"

        /**
         * Accepts "murphysl4w.rf.gd", "murphysl4w.rf.gd/our-space",
         * "http://192.168.1.5:8080/our-space/" and "http://192.168.1.5:8080/"
         * (app served from docroot). Returns scheme + host + trailing slash.
         * A bare public host (no scheme, no port, no path) gets "/our-space/"
         * since the live app lives in that subfolder; an explicit URL is
         * always respected exactly as typed.
         */
        fun normalizeBase(raw: String): String {
            var s = raw.trim()
            if (s.isEmpty()) return DEFAULT_BASE
            val hadScheme = s.startsWith("http://", true) || s.startsWith("https://", true)
            if (!hadScheme) s = "https://$s"
            val url = try {
                URL(s)
            } catch (e: Exception) {
                return DEFAULT_BASE
            }
            var path = url.path ?: ""
            if (path.isBlank() || path == "/") {
                // Bare host typed without scheme/port/path → live subfolder.
                // Anything explicit (scheme, port, or path) is respected.
                path = if (!hadScheme && url.port == -1 && url.host.contains(".")) "/our-space/" else "/"
            }
            if (!path.endsWith("/")) path += "/"
            val port = if (url.port != -1) ":${url.port}" else ""
            return "${url.protocol}://${url.host}$port$path"
        }
    }
}
