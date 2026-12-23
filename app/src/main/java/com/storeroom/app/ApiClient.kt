package com.storeroom.app

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID

/**
 * Talks to the Our Space PHP backend — the exact same endpoints the website
 * uses, authenticated with the PHP session cookie from php/login.php.
 *
 * No WebView anywhere: every screen is native, and media bytes (photos,
 * thumbnails, videos) are fetched over HTTP with the session cookie and
 * cached on disk so scrolling is smooth.
 */
class ApiClient(
    private val context: Context,
    private val session: Session
) {
    private val cacheDir: File by lazy {
        File(context.cacheDir, "media").apply { mkdirs() }
    }

    // ------------------------------------------------------------------ URLs

    fun absolute(rel: String): String {
        if (rel.startsWith("http://", true) || rel.startsWith("https://", true)) return rel
        val relPath = if (rel.startsWith("/")) rel.removePrefix("/") else rel
        return session.baseUrl + relPath
    }

    fun mediaAbsolute(ref: MediaRef): String = absolute(ref.relUrl)

    fun fileDownloadUrl(file: String): String =
        absolute("php/download_file.php?file=" + enc(file))

    // ------------------------------------------------------------------ auth

    /**
     * POST php/login.php. On success the server redirects to dashboard.php
     * and sets PHPSESSID; we follow redirects to detect bad credentials
     * (login.html?error=... means invalid) and keep the cookie.
     */
    suspend fun login(username: String, password: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val body = "username=${enc(username)}&password=${enc(password)}".toByteArray()
                val conn = openWithRedirects("php/login.php", "POST", body)
                val finalUrl = conn.url?.toString() ?: ""
                val html = readText(conn)
                val code = conn.responseCode
                conn.disconnect()
                if (finalUrl.contains("error=") || (html.contains("error") && finalUrl.contains("login"))) {
                    throw ApiException("Invalid username or password.")
                }
                if (code == 401 || code == 403) {
                    throw ApiException("Invalid username or password.")
                }
                if (session.cookieHeader.isNullOrBlank()) {
                    throw ApiException("Login failed — no session cookie returned.")
                }
                session.username = username.trim()
            }
        }

    fun logout() = session.clearSessionCookies()

    // ------------------------------------------------------------------ lists

    suspend fun recent(): RecentSummary = io {
        val obj = getJson("list_recent.php").optJSONObject("root") ?: JSONObject()
        fun section(key: String) = obj.optJSONObject(key) ?: JSONObject()
        val photos = section("photos")
        val videos = section("videos")
        val files = section("files")
        val songs = section("songs")
        val movies = section("movies")
        RecentSummary(
            photoCount = photos.optInt("count"),
            latestPhotoRel = photos.optString("latest").takeIf { it.isNotBlank() && it != "null" },
            videoCount = videos.optInt("count"),
            latestVideoRel = videos.optString("latest").takeIf { it.isNotBlank() && it != "null" },
            fileCount = files.optInt("count"),
            latestFileName = files.optJSONObject("latest")?.optString("name")?.takeIf { it.isNotBlank() },
            songCount = songs.optInt("count"),
            latestSongTitle = songs.optJSONObject("latest")?.optString("title"),
            latestSongArtist = songs.optJSONObject("latest")?.optString("artist"),
            latestSongLink = songs.optJSONObject("latest")?.optString("link"),
            movieCount = movies.optInt("count"),
            latestMovieTitle = movies.optJSONObject("latest")?.optString("title"),
            latestMovieWatched = movies.optJSONObject("latest")?.optInt("watched", 0) == 1
        )
    }

    suspend fun photos(): List<MediaRef> = io {
        val arr = getJson("list_photos.php").array()
        parseMediaList(arr, "photos")
    }

    suspend fun videos(): List<MediaRef> = io {
        val arr = getJson("list_videos.php").array()
        parseMediaList(arr, "videos")
    }

    suspend fun songs(): List<Song> = io {
        val arr = getJson("list_songs.php").array()
        (0 until arr.length()).map { i ->
            val o = arr.optJSONObject(i) ?: JSONObject()
            Song(
                id = o.optString("id"),
                title = o.optString("title"),
                artist = o.optString("artist"),
                link = o.optString("link"),
                createdAt = o.optString("created_at")
            )
        }
    }

    suspend fun movies(): List<Movie> = io {
        val arr = getJson("list_movies.php").array()
        (0 until arr.length()).map { i ->
            val o = arr.optJSONObject(i) ?: JSONObject()
            Movie(
                id = o.optString("id"),
                title = o.optString("title"),
                watched = o.optInt("watched") == 1
            )
        }
    }

    suspend fun files(): List<StoredFile> = io {
        val arr = getJson("list_files.php").array()
        (0 until arr.length()).map { i ->
            val o = arr.optJSONObject(i) ?: JSONObject()
            StoredFile(
                file = o.optString("file"),
                name = o.optString("name").ifBlank { o.optString("file") },
                extension = o.optString("extension"),
                sizeBytes = o.optLong("size"),
                modifiedEpochSec = o.optLong("modified")
            )
        }.sortedByDescending { it.modifiedEpochSec }
    }

    // ------------------------------------------------------------------ writes

    suspend fun addSong(title: String, artist: String, link: String) = io {
        postJson("save_song.php", mapOf("title" to title, "artist" to artist, "link" to link))
    }

    suspend fun deleteSong(id: String) = io {
        postJson("delete_song.php", mapOf("id" to id))
    }

    suspend fun addMovie(title: String) = io {
        postJson("save_movie.php", mapOf("title" to title))
    }

    suspend fun toggleMovie(id: String, watched: Boolean) = io {
        val r = postJson("toggle_movie.php", mapOf("id" to id, "watched" to if (watched) "1" else "0"))
        r.optString("message").takeIf { it.isNotBlank() }?.let { throw ApiException(it) }
    }

    suspend fun deleteMovie(id: String) = io {
        postJson("delete_movie.php", mapOf("id" to id))
    }

    suspend fun deleteMedia(ref: MediaRef) = io {
        postJson("delete_media.php", mapOf("type" to ref.type, "file" to ref.file))
    }

    suspend fun deleteStoredFile(file: String) = io {
        postJson("delete_file.php", mapOf("file" to file))
    }

    /**
     * Multipart upload. [field] is the $_FILES key the PHP endpoint expects:
     * "photos" (upload.php), "videos" (upload_video.php), "files" (upload_file.php).
     */
    suspend fun upload(field: String, endpoint: String, localFile: File, displayName: String) = io {
        val boundary = "----StoreRoom" + UUID.randomUUID().toString().replace("-", "")
        val conn = open(endpoint, followRedirects = false).apply {
            requestMethod = "POST"
            doOutput = true
            setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
        }
        conn.outputStream.use { out ->
            val head = "--$boundary\r\n" +
                "Content-Disposition: form-data; name=\"$field\"; filename=\"${displayName.escapeQuotes()}\"\r\n" +
                "Content-Type: ${mimeFor(displayName)}\r\n\r\n"
            out.write(head.toByteArray())
            localFile.inputStream().use { it.copyTo(out) }
            out.write("\r\n--$boundary--\r\n".toByteArray())
        }
        val text = readText(conn)
        conn.disconnect()
        val obj = runCatching { JSONObject(text) }.getOrNull()
        if (conn.responseCode == 401) throw SessionExpiredException()
        if (obj?.optBoolean("success") != true) {
            throw ApiException(obj?.optString("message")?.takeIf { it.isNotBlank() } ?: "Upload failed.")
        }
    }

    // ------------------------------------------------------------------ media bytes

    /**
     * Ensures [ref] is cached locally and returns the file. Downloads with
     * the session cookie; header Range isn't needed for our grid (full file).
     */
    suspend fun cachedMedia(ref: MediaRef): File? = withContext(Dispatchers.IO) {
        val target = File(cacheDir, "${ref.type}-${ref.file.hashCode()}-${ref.file.substringAfterLast('.', "")}")
        if (target.exists() && target.length() > 0) return@withContext target
        runCatching {
            val conn = open(ref.relUrl, followRedirects = true).apply { instanceFollowRedirects = true }
            if (conn.responseCode !in 200..299) {
                conn.disconnect()
                if (conn.responseCode == 401) throw SessionExpiredException()
                return@withContext null
            }
            val tmp = File(cacheDir, target.name + ".tmp")
            conn.inputStream.use { input -> tmp.outputStream().use { input.copyTo(it) } }
            conn.disconnect()
            if (tmp.length() == 0L) { tmp.delete(); return@withContext null }
            tmp.renameTo(target)
            target
        }.getOrNull()
    }

    /** Cached thumbnail bytes for a photo (downscaled on decode by callers). */
    suspend fun cachedBytes(url: String, cacheKey: String): ByteArray? =
        withContext(Dispatchers.IO) {
            runCatching {
                val conn = open(url, followRedirects = true)
                val bytes = conn.inputStream.use { it.readBytes() }
                conn.disconnect()
                bytes.takeIf { it.isNotEmpty() }
            }.getOrNull()
        }

    // ------------------------------------------------------------------ plumbing

    private fun open(rel: String, followRedirects: Boolean = true): HttpURLConnection {
        val url = URL(absolute(rel))
        return (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 30_000
            readTimeout = 120_000
            instanceFollowRedirects = followRedirects
            setRequestProperty("User-Agent", "StoreRoom-Android/1.0")
            session.cookieHeader?.let { setRequestProperty("Cookie", it) }
            if (rel.contains("view_media") || rel.contains("download_file")) {
                setRequestProperty("Accept", "*/*")
            }
        }
    }

    /**
     * Manual redirect walk used for login so the PHPSESSID set by
     * php/login.php (302 → dashboard.php) is captured even though
     * HttpURLConnection drops Set-Cookie across automatic redirects.
     * Returns the connection ready to read, and stashes any PHPSESSID seen.
     */
    private fun openWithRedirects(rel: String, method: String, body: ByteArray?): HttpURLConnection {
        var conn = open(rel, followRedirects = false)
        var currentMethod = method
        var currentBody = body
        var hops = 0
        while (true) {
            conn.requestMethod = currentMethod
            if (currentBody != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                conn.outputStream.use { it.write(currentBody) }
            }
            hops++
            val code = conn.responseCode
            // Capture the session cookie from ANY response (redirect or 200).
            extractSessionCookie(conn)?.let { session.cookieHeader = it }
            if (code !in 301..308 || hops > 5) return conn
            val location = conn.getHeaderField("Location") ?: return conn
            val next = try { URL(conn.url, location) } catch (e: Exception) { return conn }
            val nextConn = (next.openConnection() as HttpURLConnection).apply {
                connectTimeout = 30_000
                readTimeout = 120_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "StoreRoom-Android/1.0")
                session.cookieHeader?.let { setRequestProperty("Cookie", it) }
            }
            conn.disconnect()
            // 303 (and 301/302 after POST) become GET with no body.
            if (code == 303 || ((code == 301 || code == 302) && currentMethod == "POST")) {
                currentMethod = "GET"
                currentBody = null
            }
            conn = nextConn
        }
    }

    private fun readText(conn: HttpURLConnection): String {
        val stream = if (conn.responseCode in 200..399) conn.inputStream else conn.errorStream
        return stream?.bufferedReader()?.readText() ?: ""
    }

    private suspend fun getJson(path: String): JsonResult = io {
        val conn = open(path)
        val text = readText(conn)
        val code = conn.responseCode
        conn.disconnect()
        if (code == 401) throw SessionExpiredException()
        if (code !in 200..299) throw ApiException("Server error ($code)")
        JsonResult(text)
    }

    private suspend fun postJson(path: String, fields: Map<String, String>): JSONObject = io {
        val conn = open(path, followRedirects = false).apply {
            requestMethod = "POST"
            doOutput = true
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
        }
        val body = fields.entries.joinToString("&") { "${enc(it.key)}=${enc(it.value)}" }
        conn.outputStream.use { it.write(body.toByteArray()) }
        val text = readText(conn)
        val code = conn.responseCode
        conn.disconnect()
        if (code == 401) throw SessionExpiredException()
        val obj = runCatching { JSONObject(text) }.getOrNull()
            ?: throw ApiException("Unexpected server response.")
        if (obj.optBoolean("success") != true && code !in 200..299) {
            throw ApiException(obj.optString("message").takeIf { it.isNotBlank() } ?: "Request failed ($code)")
        }
        if (obj.optBoolean("success") != true) {
            throw ApiException(obj.optString("message").takeIf { it.isNotBlank() } ?: "Request failed")
        }
        obj
    }

    private fun extractSessionCookie(conn: HttpURLConnection): String? {
        // Header map sometimes keys cookies under null on some stacks; scan all.
        val all = conn.headerFields
        for ((key, values) in all) {
            if (key != null && key.equals("Set-Cookie", true)) {
                for (v in values) {
                    val first = v.split(";").firstOrNull()?.trim().orEmpty()
                    if (first.startsWith("PHPSESSID=", true)) return first
                }
            }
        }
        return null
    }

    private fun parseMediaList(arr: JSONArray, type: String): List<MediaRef> {
        val out = mutableListOf<MediaRef>()
        for (i in 0 until arr.length()) {
            val rel = arr.optString(i)
            if (rel.isBlank()) continue
            val file = fileParam(rel) ?: continue
            out += MediaRef(type = type, file = file, relUrl = rel)
        }
        return out
    }

    private fun fileParam(rel: String): String? {
        val q = rel.substringAfter("?", "")
        for (part in q.split("&")) {
            val (k, v) = part.split("=", limit = 2) + listOf("")
            if (k == "file") {
                val decoded = java.net.URLDecoder.decode(v, "UTF-8")
                return decoded.takeIf { it.isNotBlank() }
            }
        }
        return null
    }

    private fun mimeFor(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "gif" -> "image/gif"
            "mp4" -> "video/mp4"
            "webm" -> "video/webm"
            "mov" -> "video/quicktime"
            "ogg" -> "video/ogg"
            "pdf" -> "application/pdf"
            "txt" -> "text/plain"
            else -> "application/octet-stream"
        }
    }

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

    private fun String.escapeQuotes(): String = replace("\\", "\\\\").replace("\"", "'")

    private suspend fun <T> io(block: suspend () -> T): T =
        withContext(Dispatchers.IO) { block() }

    /** Tiny wrapper: JSON text that can be either an array or an object. */
    private class JsonResult(val text: String) {
        fun array(): JSONArray = runCatching { JSONArray(text) }.getOrNull() ?: JSONArray()
        fun optJSONObject(key: String): JSONObject? =
            runCatching { JSONObject(text).optJSONObject(key) }.getOrNull()
    }
}
