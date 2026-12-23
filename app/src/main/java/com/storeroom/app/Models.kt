package com.storeroom.app

/** A photo or moment video as returned by list_photos.php / list_videos.php. */
data class MediaRef(
    /** "photos" or "videos" — matches view_media.php / delete_media.php. */
    val type: String,
    /** Stored filename, e.g. "63576647c7fdb3028da7bfeb25f5efb8.jpg". */
    val file: String,
    /** Server-relative URL, e.g. "php/view_media.php?type=photos&file=...". */
    val relUrl: String
)

data class Song(
    val id: String,
    val title: String,
    val artist: String,
    val link: String,
    val createdAt: String
)

data class Movie(
    val id: String,
    val title: String,
    val watched: Boolean
)

/** A file in Storage (list_files.php). Names on the server are random-safe. */
data class StoredFile(
    val file: String,
    val name: String,
    val extension: String,
    val sizeBytes: Long,
    val modifiedEpochSec: Long
)

/** Summary from list_recent.php, used on the home hub. */
data class RecentSummary(
    val photoCount: Int,
    val latestPhotoRel: String?,
    val videoCount: Int,
    val latestVideoRel: String?,
    val fileCount: Int,
    val latestFileName: String?,
    val songCount: Int,
    val latestSongTitle: String?,
    val latestSongArtist: String?,
    val latestSongLink: String?,
    val movieCount: Int,
    val latestMovieTitle: String?,
    val latestMovieWatched: Boolean
)

class ApiException(message: String) : Exception(message)

/** Thrown when the server says 401 — the PHP session is gone, log in again. */
class SessionExpiredException : Exception("Session expired")
