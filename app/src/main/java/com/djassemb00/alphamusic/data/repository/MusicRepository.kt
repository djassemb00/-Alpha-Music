package com.djassemb00.alphamusic.data.repository

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.IntentSender
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import com.djassemb00.alphamusic.data.model.Song
import java.io.File
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn

/**
 * Reads the local music library from MediaStore and re-emits whenever the
 * collection changes.
 */
class MusicRepository(private val context: Context) {

    private val artworkBaseUri: Uri = Uri.parse("content://media/external/audio/albumart")

    /**
     * Asks the system to delete the local songs with the given MediaStore
     * ids. On API 30+ the platform shows its own confirmation sheet and
     * this returns the [IntentSender] the UI must launch; on older versions
     * the rows are deleted directly and null is returned.
     */
    fun createDeleteIntentSender(ids: List<Long>): IntentSender? {
        if (ids.isEmpty()) return null
        val uris = ids.map {
            ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, it)
        }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                MediaStore.createDeleteRequest(context.contentResolver, uris).intentSender
            }.getOrNull()
        } else {
            runCatching {
                uris.forEach { uri -> context.contentResolver.delete(uri, null, null) }
            }
            null
        }
    }

    fun observeSongs(): Flow<List<Song>> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(querySongs())
            }
        }
        val resolver = context.contentResolver
        resolver.registerContentObserver(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            true,
            observer,
        )
        trySend(querySongs())
        awaitClose { resolver.unregisterContentObserver(observer) }
    }.flowOn(Dispatchers.IO)

    private fun querySongs(): List<Song> = runCatching { querySongsInternal() }.getOrDefault(emptyList())

    private fun querySongsInternal(): List<Song> {
        val genreMap = queryGenreMap()
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DATE_ADDED,
        )
        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"
        val sort = "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"

        val songs = mutableListOf<Song>()
        context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            projection,
            selection,
            null,
            sort,
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            val dateAddedCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val albumId = cursor.getLong(albumIdCol)
                val contentUri = ContentUris.withAppendedId(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    id,
                )
                val artworkUri = if (albumId > 0) {
                    ContentUris.withAppendedId(artworkBaseUri, albumId)
                } else {
                    null
                }
                songs += Song(
                    id = id,
                    title = cursor.getString(titleCol).orEmpty(),
                    artist = cursor.getString(artistCol).orEmpty(),
                    album = cursor.getString(albumCol).orEmpty(),
                    durationMs = cursor.getLong(durationCol),
                    uri = contentUri,
                    artworkUri = artworkUri,
                    genres = genreMap[id].orEmpty(),
                    // MediaStore reports DATE_ADDED in seconds.
                    dateAdded = cursor.getLong(dateAddedCol) * 1000,
                )
            }
        }
        return songs
    }

    /**
     * Maps audio ids to their MediaStore genre tags. Genre membership is
     * queried once per genre (there are typically only a handful).
     */
    private fun queryGenreMap(): Map<Long, List<String>> {
        val result = mutableMapOf<Long, MutableList<String>>()
        val resolver = context.contentResolver
        resolver.query(
            MediaStore.Audio.Genres.EXTERNAL_CONTENT_URI,
            arrayOf(MediaStore.Audio.Genres._ID, MediaStore.Audio.Genres.NAME),
            null,
            null,
            null,
        )?.use { genres ->
            val idIdx = genres.getColumnIndexOrThrow(MediaStore.Audio.Genres._ID)
            val nameIdx = genres.getColumnIndexOrThrow(MediaStore.Audio.Genres.NAME)
            while (genres.moveToNext()) {
                val genreId = genres.getLong(idIdx)
                val name = genres.getString(nameIdx) ?: continue
                val membersUri = MediaStore.Audio.Genres.Members.getContentUri("external", genreId)
                resolver.query(
                    membersUri,
                    arrayOf(MediaStore.Audio.Genres.Members.AUDIO_ID),
                    null,
                    null,
                    null,
                )?.use { members ->
                    val audioIdx = members.getColumnIndexOrThrow(MediaStore.Audio.Genres.Members.AUDIO_ID)
                    while (members.moveToNext()) {
                        result.getOrPut(members.getLong(audioIdx)) { mutableListOf() }.add(name)
                    }
                }
            }
        }
        return result
    }

    // ---------------------------------------------------- M3U support (#10)

    /** Filesystem path of a MediaStore item, or null when unavailable. */
    fun pathForId(id: Long): String? = runCatching {
        context.contentResolver.query(
            ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id),
            arrayOf(MediaStore.Audio.Media.DATA),
            null,
            null,
            null,
        )?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
    }.getOrNull()

    /** Resolves an absolute file path back to a library song (M3U import). */
    fun findByPath(path: String): Song? = runCatching {
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DATE_ADDED,
        )
        context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            projection,
            "${MediaStore.Audio.Media.DATA} = ?",
            arrayOf(path),
            null,
        )?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            val id = cursor.getLong(0)
            val albumId = cursor.getLong(5)
            Song(
                id = id,
                title = cursor.getString(1).orEmpty(),
                artist = cursor.getString(2).orEmpty(),
                album = cursor.getString(3).orEmpty(),
                durationMs = cursor.getLong(4),
                uri = ContentUris.withAppendedId(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    id,
                ),
                artworkUri = if (albumId > 0) {
                    ContentUris.withAppendedId(artworkBaseUri, albumId)
                } else {
                    null
                },
                dateAdded = cursor.getLong(6) * 1000,
            )
        }
    }.getOrNull()

    /** Reads a document picked with SAF as UTF-8 text (M3U import). */
    fun readText(uri: Uri): String? = runCatching {
        context.contentResolver.openInputStream(uri)?.use { input ->
            input.readBytes().toString(Charsets.UTF_8)
        }
    }.getOrNull()

    /** Writes UTF-8 bytes to a SAF document (M3U export). */
    fun writeText(uri: Uri, text: String): Boolean = runCatching {
        context.contentResolver.openOutputStream(uri)?.use { output ->
            output.write(text.toByteArray(Charsets.UTF_8))
            true
        } ?: false
    }.getOrDefault(false)

    /** Display name of a SAF document, used as the imported playlist name. */
    fun displayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(
            uri,
            arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull()

    // -------------------------------------------------- live downloads (#14)

    /**
     * Copies an online stream into <Music>/AlphaMusic so it shows up in
     * the local library. On Q+ the scoped-storage insert needs no
     * permission; below that WRITE_EXTERNAL_STORAGE must be granted.
     * Returns true when the file was fully written.
     */
    fun downloadStream(url: String, title: String, artist: String): Boolean {
        val safeName = "$artist - $title"
            .replace(Regex("[^\\p{L}\\p{N} _-]"), "")
            .trim()
            .ifBlank { "Audius" }
        val ext = url.substringAfterLast('.', "")
            .takeIf { it.length in 2..5 && it.all(Char::isLetterOrDigit) }
            ?.lowercase()
            ?: "mp3"
        val resolver = context.contentResolver
        var inserted: Uri? = null
        return runCatching {
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.TITLE, title)
                put(MediaStore.Audio.Media.ARTIST, artist)
                put(MediaStore.Audio.Media.DISPLAY_NAME, "$safeName.$ext")
                put(MediaStore.Audio.Media.MIME_TYPE, "audio/$ext")
                put(MediaStore.Audio.Media.IS_MUSIC, 1)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.put(
                    MediaStore.Audio.Media.RELATIVE_PATH,
                    "${Environment.DIRECTORY_MUSIC}/AlphaMusic",
                )
                values.put(MediaStore.Audio.Media.IS_PENDING, 1)
            } else {
                val dir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC),
                    "AlphaMusic",
                )
                dir.mkdirs()
                values.put(
                    MediaStore.Audio.Media.DATA,
                    File(dir, "$safeName.$ext").absolutePath,
                )
            }
            val target = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("insert failed")
            inserted = target
            val connection = URL(url).openConnection().apply {
                connectTimeout = 8_000
                readTimeout = 60_000
            }
            connection.getInputStream().use { input ->
                val output = resolver.openOutputStream(target) ?: error("no stream")
                output.use { input.copyTo(it) }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                resolver.update(
                    target,
                    ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) },
                    null,
                    null,
                )
            }
            true
        }.getOrElse {
            inserted?.let { uri -> runCatching { resolver.delete(uri, null, null) } }
            false
        }
    }
}
