package com.djassemb00.alphamusic.data.analysis

import com.djassemb00.alphamusic.data.db.SongAnalysisDao
import com.djassemb00.alphamusic.data.db.SongAnalysisEntity
import com.djassemb00.alphamusic.data.model.Song
import com.djassemb00.alphamusic.util.ConnectivityObserver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Counters of one analysis/recognition pass over the library. */
data class AnalysisCounts(
    val total: Int = 0,
    val analyzed: Int = 0,
    val skipped: Int = 0,
    val failed: Int = 0,
    val recognized: Int = 0,
)

/**
 * Runs the local analysis pass (R19) and the online recognition stage
 * (R20) over the library: parses filenames, normalizes titles/artists,
 * records quality and a fingerprint, then looks unmatched rows up on the
 * iTunes Search API when connectivity allows. Rows whose DATE_MODIFIED
 * did not change are skipped; recognition results are cached until the
 * file changes. Gentle pacing (250 ms) sits between network lookups.
 */
class AnalysisManager(
    private val dao: SongAnalysisDao,
    private val connectivity: ConnectivityObserver? = null,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _running = MutableStateFlow(false)
    val running: StateFlow<Boolean> = _running

    private val _counts = MutableStateFlow(AnalysisCounts())
    val counts: StateFlow<AnalysisCounts> = _counts

    private val isOnline: Boolean
        get() = connectivity?.isOnline?.value == true

    /** Analyzes [songs] sequentially and recognizes new rows when online. */
    fun analyzeAll(songs: List<Song>) {
        if (_running.value || songs.isEmpty()) return
        _running.value = true
        _counts.value = AnalysisCounts(total = songs.size)
        scope.launch {
            var analyzed = 0
            var skipped = 0
            var failed = 0
            var recognized = 0
            val online = isOnline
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
                            // File changed → previous recognition is stale.
                            status = 0,
                            analyzedAt = System.currentTimeMillis(),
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
     * when connectivity returns or a fresh snapshot arrives (R20).
     */
    fun recognizePending(songs: List<Song>) {
        if (_running.value || songs.isEmpty() || !isOnline) return
        _running.value = true
        scope.launch {
            var recognized = 0
            songs.forEach { song ->
                runCatching {
                    val entity = dao.get(song.id) ?: return@runCatching
                    if (!RecognitionService.needsRecognition(
                            entity.recognizedAt,
                            isOnline,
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

    /**
     * One iTunes lookup for [song]; stores the best candidate with its
     * confidence score (any tier is cached — the rename UI (R21) filters
     * by tier, which also prevents re-hammering the API).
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

    private companion object {
        /** Gentle pacing between iTunes requests (sequential queue). */
        const val REQUEST_PAUSE_MS = 250L
    }
}
