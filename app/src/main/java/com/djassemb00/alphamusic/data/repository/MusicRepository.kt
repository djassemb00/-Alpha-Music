package com.djassemb00.alphamusic.data.repository

import android.content.ContentUris
import android.content.Context
import android.content.IntentSender
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import com.djassemb00.alphamusic.data.model.Song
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
        // BITRATE only exists on API 29+; older devices fall back to an estimate.
        fun estimateKbps(sizeBytes: Long, durationMs: Long): Int =
            if (sizeBytes > 0 && durationMs > 0) {
                ((sizeBytes * 8) / durationMs).toInt().coerceAtLeast(1)
            } else {
                0
            }
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.DATE_MODIFIED,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.TRACK,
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
            val dateModifiedCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_MODIFIED)
            val displayNameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
            val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
            val trackCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TRACK)
            val bitrateCol = if (android.os.Build.VERSION.SDK_INT >= 29) {
                cursor.getColumnIndex(MediaStore.Audio.Media.BITRATE)
            } else {
                -1
            }

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val albumId = cursor.getLong(albumIdCol)
                val durationMs = cursor.getLong(durationCol)
                val sizeBytes = cursor.getLong(sizeCol)
                val contentUri = ContentUris.withAppendedId(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    id,
                )
                val artworkUri = if (albumId > 0) {
                    ContentUris.withAppendedId(artworkBaseUri, albumId)
                } else {
                    null
                }
                val reportedBitrate = if (bitrateCol >= 0) cursor.getLong(bitrateCol) else 0L
                songs += Song(
                    id = id,
                    title = cursor.getString(titleCol).orEmpty(),
                    artist = cursor.getString(artistCol).orEmpty(),
                    album = cursor.getString(albumCol).orEmpty(),
                    durationMs = durationMs,
                    uri = contentUri,
                    artworkUri = artworkUri,
                    genres = genreMap[id].orEmpty(),
                    // MediaStore reports DATE_ADDED in seconds.
                    dateAdded = cursor.getLong(dateAddedCol) * 1000,
                    dateModified = cursor.getLong(dateModifiedCol) * 1000,
                    displayName = cursor.getString(displayNameCol).orEmpty(),
                    sizeBytes = sizeBytes,
                    track = cursor.getInt(trackCol),
                    bitrateKbps = if (reportedBitrate > 0) {
                        reportedBitrate.toInt()
                    } else {
                        estimateKbps(sizeBytes, durationMs)
                    },
                )
            }
        }
        return songs
    }

    /**
     * Maps each local audio id to its file path (R25 folder browser).
     * One narrow [_ID, DATA] query — no Song model changes needed.
     */
    suspend fun audioPaths(): Map<Long, String> = kotlinx.coroutines.withContext(Dispatchers.IO) {
        val result = mutableMapOf<Long, String>()
        runCatching {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.DATA),
                "${MediaStore.Audio.Media.IS_MUSIC} != 0",
                null,
                null,
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val pathCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
                while (cursor.moveToNext()) {
                    val path = cursor.getString(pathCol)
                    if (!path.isNullOrBlank()) {
                        result[cursor.getLong(idCol)] = path
                    }
                }
            }
        }
        result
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
        // "wt" truncates first: required to overwrite an existing document
        // (auto backup to a picked SAF/Drive folder, R55).
        context.contentResolver.openOutputStream(uri, "wt")?.use { output ->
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

}
