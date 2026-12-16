package com.djassemb00.alphamusic.data.analysis

import android.content.ContentValues
import android.content.Context
import android.provider.MediaStore
import com.djassemb00.alphamusic.data.db.SongAnalysisDao
import com.djassemb00.alphamusic.data.db.SongAnalysisEntity
import com.djassemb00.alphamusic.data.model.Song
import com.djassemb00.alphamusic.data.repository.SettingsRepository
import com.djassemb00.alphamusic.util.ConnectivityObserver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Result of an apply/undo rename attempt (R21). */
enum class RenameOutcome { OK, RESTRICTED, FAILED }

/** Counters of one analysis/recognition pass over the library. */
data class AnalysisCounts(
    val total: Int = 0,
    val analyzed: Int = 0,
    val skipped: Int = 0,
    val failed: Int = 0,
    val recognized: Int = 0,
)

/**
 * Runs the local analysis pass (R19), the online recognition stage (R20),
 * the consent-based rename engine (R21) and the automation gates (R23)
 * over the library: parses filenames, normalizes titles/artists, records
 * quality and a fingerprint, looks unmatched rows up on the iTunes Search
 * API when connectivity (and the Wi-Fi-only setting) allow, then applies
 * recognized metadata back to MediaStore with a full undo record. Rows
 * whose DATE_MODIFIED did not change are skipped; recognition results are
 * cached until the file changes. Gentle pacing (250 ms) sits between
 * network lookups.
 */
class AnalysisManager(
    private val context: Context,
    private val dao: SongAnalysisDao,
    private val connectivity: ConnectivityObserver? = null,
    private val settings: SettingsRepository? = null,
    private val requestWriteAccess: suspend (List<android.net.Uri>) -> Boolean = { false },
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _running = MutableStateFlow(false)
    val running: StateFlow<Boolean> = _running

    private val _counts = MutableStateFlow(AnalysisCounts())
    val counts: StateFlow<AnalysisCounts> = _counts

    private val isOnline: Boolean
        get() = connectivity?.isOnline?.value == true

    /** Lookups only when online and Wi-Fi-only mode permits (R23). */
    private val recognitionAllowed: Boolean
        get() = RecognitionService.recognitionAllowed(
            isOnline = isOnline,
            wifiOnly = settings?.wifiOnlyDownloads?.value == true,
            isMetered = connectivity?.isMetered() == true,
        )

    /** Analyzes [songs] sequentially and recognizes new rows when allowed. */
    fun analyzeAll(songs: List<Song>) {
        if (_running.value || songs.isEmpty()) return
        _running.value = true
        _counts.value = AnalysisCounts(total = songs.size)
        scope.launch {
            var analyzed = 0
            var skipped = 0
            var failed = 0
            var recognized = 0
            val online = recognitionAllowed
            songs.forEach { song ->
                runCatching {
                    val existing = dao.get(song.id)
                    val stale = existing == null ||
                        existing.dateModified != song.dateModified
                    var entity = existing
                    if (stale) {
                        val parsed = SongAnalyzer.parseFilename(
                            song.displayName.ifBlank { song.title },
                        )
                        val normTitle = SongAnalyzer.normalize(
                            parsed.title.ifBlank { song.title },
                        )
                        val normArtist = SongAnalyzer.normalize(
                            parsed.artist.ifBlank { song.artist },
                        )
                        // A rename we applied changes DATE_MODIFIED: keep the
                        // undo record and its recognition (R23 auto-rescan).
                        val keepRename = existing?.status == 2
                        entity = SongAnalysisEntity(
                            mediaStoreId = song.id,
                            dateModified = song.dateModified,
                            fileName = song.displayName,
                            parsedTrack = parsed.trackNo,
                            parsedArtist = parsed.artist,
                            parsedTitle = parsed.title,
                            normalizedTitle = normTitle,
                            normalizedArtist = normArtist,
                            bitrateKbps = song.bitrateKbps,
                            sizeBytes = song.sizeBytes,
                            fingerprint = SongAnalyzer.fingerprint(
                                song.sizeBytes,
                                song.durationMs,
                                normTitle,
                            ),
                            status = if (keepRename) 2 else 0,
                            analyzedAt = System.currentTimeMillis(),
                            bestTitle = if (keepRename) existing?.bestTitle else null,
                            bestArtist = if (keepRename) existing?.bestArtist else null,
                            bestAlbum = if (keepRename) existing?.bestAlbum else null,
                            bestGenre = if (keepRename) existing?.bestGenre else null,
                            bestArtworkUrl = if (keepRename) existing?.bestArtworkUrl else null,
                            confidence = if (keepRename) existing?.confidence ?: 0f else 0f,
                            recognizedAt = if (keepRename) existing?.recognizedAt ?: 0L else 0L,
                            prevTitle = existing?.prevTitle,
                            prevArtist = existing?.prevArtist,
                            prevFileName = existing?.prevFileName,
                        )
                        dao.upsert(entity)
                        analyzed++
                    } else {
                        skipped++
                    }
                    val current = entity ?: return@runCatching
                    if (RecognitionService.needsRecognition(
                            current.recognizedAt,
                            online,
                        )
                    ) {
                        if (recognizeOne(song, current)) recognized++
                        delay(REQUEST_PAUSE_MS)
                    }
                }.onFailure { failed++ }
            }
            _counts.value = AnalysisCounts(
                total = songs.size,
                analyzed = analyzed,
                skipped = skipped,
                failed = failed,
                recognized = recognized,
            )
            _running.value = false
        }
    }

    /**
     * Recognizes rows analyzed while offline — triggered by the library
     * when connectivity returns or a fresh snapshot arrives (R20), and
     * gated by the Wi-Fi-only setting (R23).
     */
    fun recognizePending(songs: List<Song>) {
        if (_running.value || songs.isEmpty() || !recognitionAllowed) return
        _running.value = true
        scope.launch {
            var recognized = 0
            songs.forEach { song ->
                runCatching {
                    val entity = dao.get(song.id) ?: return@runCatching
                    if (!RecognitionService.needsRecognition(
                            entity.recognizedAt,
                            recognitionAllowed,
                        )
                    ) {
                        return@runCatching
                    }
                    if (recognizeOne(song, entity)) recognized++
                    delay(REQUEST_PAUSE_MS)
                }
            }
            if (recognized > 0) {
                _counts.value = _counts.value
                    .copy(recognized = _counts.value.recognized + recognized)
            }
            _running.value = false
        }
    }

    // --- Rename engine (R21) ----------------------------------------------

    /** Rows with a stored suggestion that are not renamed yet (or restricted). */
    suspend fun suggestionRows(): List<SongAnalysisEntity> =
        dao.getAll().filter { it.bestTitle != null && it.status != 2 }

    /** Rows renamed earlier, ready for undo. */
    suspend fun renamedRows(): List<SongAnalysisEntity> =
        dao.getAll().filter { it.status == 2 && it.prevTitle != null }

    /**
     * Applies the recognized metadata to MediaStore (title/artist/album +
     * display-name file rename). Previous values are recorded first so
     * [undoRename] can restore them. Files created by other apps raise a
     * SecurityException on Android 11+; the engine then asks the user once
     * through the system consent dialog and retries, or marks the row
     * RESTRICTED instead of crashing.
     */
    suspend fun applyRename(song: Song, requestGrantIfBlocked: Boolean = true): RenameOutcome {
        val entity = dao.get(song.id) ?: return RenameOutcome.FAILED
        if (entity.status == 2) return RenameOutcome.FAILED
        val newTitle = entity.bestTitle?.takeIf { it.isNotBlank() }
            ?: return RenameOutcome.FAILED
        val newArtist = entity.bestArtist?.takeIf { it.isNotBlank() }
            ?: song.artist
        val newFileName = buildFileName(newArtist, newTitle, entity.fileName)
        val unchanged = newTitle == song.title &&
            newArtist == song.artist &&
            (entity.bestAlbum ?: song.album) == song.album &&
            (newFileName.isBlank() || newFileName == song.displayName)
        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.TITLE, newTitle)
            put(MediaStore.Audio.Media.ARTIST, newArtist)
            entity.bestAlbum?.takeIf { it.isNotBlank() }?.let {
                put(MediaStore.Audio.Media.ALBUM, it)
            }
            if (newFileName.isNotBlank()) {
                put(MediaStore.Audio.Media.DISPLAY_NAME, newFileName)
            }
        }
        val uri = android.content.ContentUris.withAppendedId(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            song.id,
        )
        suspend fun commit(): RenameOutcome {
            val updated = context.contentResolver.update(uri, values, null, null)
            return if (updated <= 0 && !unchanged) {
                dao.upsert(entity.copy(status = 3))
                RenameOutcome.RESTRICTED
            } else {
                dao.upsert(
                    entity.copy(
                        status = 2,
                        prevTitle = song.title,
                        prevArtist = song.artist,
                        prevFileName = song.displayName,
                    ),
                )
                RenameOutcome.OK
            }
        }
        return try {
            commit()
        } catch (e: SecurityException) {
            // Files owned by other apps (Android 11+): one system consent
            // dialog, then the same write is retried.
            val granted = if (requestGrantIfBlocked) {
                runCatching { requestWriteAccess(listOf(uri)) }.getOrDefault(false)
            } else {
                false
            }
            if (granted) {
                try {
                    commit()
                } catch (e2: SecurityException) {
                    runCatching { dao.upsert(entity.copy(status = 3)) }
                    RenameOutcome.RESTRICTED
                }
            } else {
                runCatching { dao.upsert(entity.copy(status = 3)) }
                RenameOutcome.RESTRICTED
            }
        } catch (e: Exception) {
            RenameOutcome.FAILED
        }
    }

    /** Restores the pre-rename title/artist/fileName (R21 undo). */
    suspend fun undoRename(song: Song): RenameOutcome {
        val entity = dao.get(song.id) ?: return RenameOutcome.FAILED
        val prevTitle = entity.prevTitle ?: return RenameOutcome.FAILED
        val prevArtist = entity.prevArtist ?: song.artist
        val prevFileName = entity.prevFileName ?: song.displayName
        val restoredAlready = prevTitle == song.title &&
            prevArtist == song.artist
        val values = ContentValues().apply {
            put(MediaStore.Audio.Media.TITLE, prevTitle)
            put(MediaStore.Audio.Media.ARTIST, prevArtist)
            if (prevFileName.isNotBlank()) {
                put(MediaStore.Audio.Media.DISPLAY_NAME, prevFileName)
            }
        }
        val outcome = if (restoredAlready) {
            RenameOutcome.OK
        } else {
            val uri = android.content.ContentUris.withAppendedId(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                song.id,
            )
            suspend fun commit(): RenameOutcome {
                val updated = context.contentResolver.update(uri, values, null, null)
                return if (updated <= 0) RenameOutcome.RESTRICTED else RenameOutcome.OK
            }
            try {
                commit()
            } catch (e: SecurityException) {
                // Same one-time system consent as applyRename (Android 11+).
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
        if (outcome == RenameOutcome.OK) {
            dao.upsert(
                entity.copy(
                    prevTitle = null,
                    prevArtist = null,
                    prevFileName = null,
                    status = if (entity.recognizedAt > 0L) 1 else 0,
                ),
            )
        }
        return outcome
    }

    // --- shared helpers -----------------------------------------------------

    /** Distinct recognized genres for the R22 genre browser. */
    suspend fun recognizedGenres(): List<String> =
        dao.getAll()
            .mapNotNull { it.bestGenre?.takeIf { g -> g.isNotBlank() } }
            .distinct()

    /** MediaStore ids whose recognized metadata carries [genre] (R22). */
    suspend fun idsWithGenre(genre: String): List<Long> {
        val target = SongAnalyzer.normalize(genre)
        if (target.isBlank()) return emptyList()
        return dao.getAll()
            .filter {
                SongAnalyzer.normalize(it.bestGenre.orEmpty()) == target
            }
            .map { it.mediaStoreId }
    }

    /**
     * One iTunes lookup for [song]; stores the best candidate with its
     * confidence score (any tier is cached — the rename UI filters by
     * tier, which also prevents re-hammering the API).
     */
    private suspend fun recognizeOne(
        song: Song,
        entity: SongAnalysisEntity,
    ): Boolean {
        val term = RecognitionService.buildQuery(
            entity.parsedTitle.ifBlank { song.title },
            entity.parsedArtist.ifBlank { song.artist },
        )
        val candidates = RecognitionService.search(term)
        if (candidates.isEmpty()) return false
        val best = candidates
            .map { candidate ->
                candidate to RecognitionService.scoreMatch(
                    title = song.title,
                    artist = song.artist,
                    durationMs = song.durationMs,
                    genres = song.genres,
                    candidate = candidate,
                )
            }
            .maxByOrNull { it.second } ?: return false
        val (candidate, score) = best
        dao.upsert(
            entity.copy(
                status = 1,
                bestTitle = candidate.title,
                bestArtist = candidate.artist,
                bestAlbum = candidate.album,
                bestGenre = candidate.genre,
                bestArtworkUrl = candidate.artworkUrl
                    .takeIf { it.isNotBlank() },
                confidence = score.toFloat(),
                recognizedAt = System.currentTimeMillis(),
            ),
        )
        return true
    }

    /** "Artist - Title.ext" with filesystem-illegal characters stripped. */
    private fun buildFileName(artist: String, title: String, current: String): String {
        val ext = current.substringAfterLast('.', "").let {
            if (it.isEmpty()) "" else ".$it"
        }
        val base = listOf(artist.trim(), title.trim())
            .filter { it.isNotBlank() }
            .joinToString(" - ")
            .replace(Regex("""[\\/:*?"<>|]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
        return base + ext
    }

    private companion object {
        /** Gentle pacing between iTunes requests (sequential queue). */
        const val REQUEST_PAUSE_MS = 250L
    }
}
