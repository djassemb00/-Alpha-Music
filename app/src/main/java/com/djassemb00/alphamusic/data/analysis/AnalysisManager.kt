package com.djassemb00.alphamusic.data.analysis

import com.djassemb00.alphamusic.data.db.SongAnalysisDao
import com.djassemb00.alphamusic.data.db.SongAnalysisEntity
import com.djassemb00.alphamusic.data.model.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Counters of one analysis pass over the library. */
data class AnalysisCounts(
    val total: Int = 0,
    val analyzed: Int = 0,
    val skipped: Int = 0,
    val failed: Int = 0,
)

/**
 * Runs the local analysis pass (R19): parses filenames, normalizes
 * titles/artists, records quality and a fingerprint per song. Rows whose
 * DATE_MODIFIED did not change are skipped, so repeat runs are cheap.
 * Recognition (R20) and renaming (R21) extend this same pipeline.
 */
class AnalysisManager(
    private val dao: SongAnalysisDao,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _running = MutableStateFlow(false)
    val running: StateFlow<Boolean> = _running

    private val _counts = MutableStateFlow(AnalysisCounts())
    val counts: StateFlow<AnalysisCounts> = _counts

    /** Analyzes [songs] sequentially; safe to call again after it finishes. */
    fun analyzeAll(songs: List<Song>) {
        if (_running.value || songs.isEmpty()) return
        _running.value = true
        _counts.value = AnalysisCounts(total = songs.size)
        scope.launch {
            var analyzed = 0
            var skipped = 0
            var failed = 0
            songs.forEach { song ->
                runCatching {
                    val existing = dao.get(song.id)
                    if (existing != null && existing.dateModified == song.dateModified) {
                        skipped++
                        return@runCatching
                    }
                    val parsed = SongAnalyzer.parseFilename(
                        song.displayName.ifBlank { song.title },
                    )
                    val normTitle = SongAnalyzer.normalize(
                        parsed.title.ifBlank { song.title },
                    )
                    val normArtist = SongAnalyzer.normalize(
                        parsed.artist.ifBlank { song.artist },
                    )
                    dao.upsert(
                        SongAnalysisEntity(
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
                            // Preserve recognition/undo data from earlier rounds.
                            status = existing?.status ?: 0,
                            analyzedAt = System.currentTimeMillis(),
                            bestTitle = existing?.bestTitle,
                            bestArtist = existing?.bestArtist,
                            bestAlbum = existing?.bestAlbum,
                            bestGenre = existing?.bestGenre,
                            bestArtworkUrl = existing?.bestArtworkUrl,
                            confidence = existing?.confidence ?: 0f,
                            recognizedAt = existing?.recognizedAt ?: 0L,
                            prevTitle = existing?.prevTitle,
                            prevArtist = existing?.prevArtist,
                            prevFileName = existing?.prevFileName,
                        ),
                    )
                    analyzed++
                }.onFailure { failed++ }
            }
            _counts.value = AnalysisCounts(
                total = songs.size,
                analyzed = analyzed,
                skipped = skipped,
                failed = failed,
            )
            _running.value = false
        }
    }
}
