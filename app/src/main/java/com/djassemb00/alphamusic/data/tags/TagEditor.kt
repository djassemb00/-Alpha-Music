package com.djassemb00.alphamusic.data.tags

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.djassemb00.alphamusic.data.analysis.RenameOutcome
import com.djassemb00.alphamusic.data.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Editable tag values shown in the tag editor dialog (R25). */
data class TagValues(
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val track: Int = 0,
    val year: Int = 0,
    val genre: String = "",
)

/**
 * Full tag editor (R25): reads and writes MediaStore metadata columns
 * (title/artist/album/track/year) plus genre membership through the
 * Genres table — never the media table, and never the file name (that
 * stays the rename engine's job). Foreign files reuse the one-time
 * MediaStore write consent from R24, so they prompt instead of failing.
 */
class TagEditor(
    private val context: Context,
    private val requestWriteAccess: suspend (List<Uri>) -> Boolean = { false },
) {

    /** Current values for the dialog, including the year MediaStore keeps. */
    suspend fun read(song: Song): TagValues = withContext(Dispatchers.IO) {
        var year = 0
        runCatching {
            context.contentResolver.query(
                uriOf(song.id),
                arrayOf(MediaStore.Audio.Media.YEAR),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst() && !cursor.isNull(0)) {
                    year = cursor.getInt(0)
                }
            }
        }
        TagValues(
            title = song.title,
            artist = song.artist,
            album = song.album,
            track = song.track,
            year = year,
            genre = song.genres.firstOrNull().orEmpty(),
        )
    }

    /**
     * Writes the metadata columns and, when it changed, the genre
     * membership. Returns [RenameOutcome.RESTRICTED] when the user denies
     * the system write consent for a file the app does not own.
     */
    suspend fun save(song: Song, values: TagValues): RenameOutcome =
        withContext(Dispatchers.IO) {
            val uri = uriOf(song.id)
            val currentGenre = song.genres.firstOrNull().orEmpty()
            val genreChanged = values.genre.trim() != currentGenre
            val metadata = ContentValues().apply {
                put(MediaStore.Audio.Media.TITLE, values.title.trim())
                put(MediaStore.Audio.Media.ARTIST, values.artist.trim())
                put(MediaStore.Audio.Media.ALBUM, values.album.trim())
                if (values.track > 0) {
                    put(MediaStore.Audio.Media.TRACK, values.track)
                } else {
                    putNull(MediaStore.Audio.Media.TRACK)
                }
                if (values.year > 0) {
                    put(MediaStore.Audio.Media.YEAR, values.year)
                } else {
                    putNull(MediaStore.Audio.Media.YEAR)
                }
            }
            suspend fun commit(): RenameOutcome {
                context.contentResolver.update(uri, metadata, null, null)
                if (genreChanged) {
                    writeGenre(song.id, values.genre.trim())
                }
                return RenameOutcome.OK
            }
            try {
                commit()
            } catch (e: SecurityException) {
                val granted = runCatching { requestWriteAccess(listOf(uri)) }
                    .getOrDefault(false)
                if (granted) {
                    try {
                        commit()
                    } catch (e2: SecurityException) {
                        RenameOutcome.RESTRICTED
                    }
                } else {
                    RenameOutcome.RESTRICTED
                }
            } catch (e: Exception) {
                RenameOutcome.FAILED
            }
        }

    /** Replaces the audio's genre memberships (Genres table, not media). */
    private fun writeGenre(audioId: Long, genre: String) {
        val volume = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.VOLUME_EXTERNAL_PRIMARY
        } else {
            "external"
        }
        val membership = MediaStore.Audio.Genres.getContentUriForAudioId(volume, audioId.toInt())
        val resolver = context.contentResolver
        resolver.delete(membership, null, null)
        if (genre.isNotBlank()) {
            resolver.insert(
                membership,
                ContentValues().apply { put(MediaStore.Audio.Genres.NAME, genre) },
            )
        }
    }

    private fun uriOf(id: Long): Uri =
        ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
}
