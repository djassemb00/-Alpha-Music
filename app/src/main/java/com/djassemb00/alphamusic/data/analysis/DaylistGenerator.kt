package com.djassemb00.alphamusic.data.analysis

import com.djassemb00.alphamusic.data.model.Song
import kotlin.random.Random

/**
 * R37 — local "Daylist": a deterministic per-slot daily mix built from the
 * library, favorites and play history. The seed is day + time slot, so the
 * mix stays stable within a slot and refreshes at slot boundaries — the
 * daily-mix experience without any cloud dependency.
 *
 * Scoring: favorites are boosted, very recently played tracks are gently
 * penalised (freshness), and an artist cap keeps the mix varied. All
 * randomness is seeded, so the same inputs always yield the same mix.
 */
object DaylistGenerator {

    const val TARGET = 25
    private const val FAVORITE_BOOST = 2.5
    private const val RECENT_PENALTY_WINDOW = 15

    /**0 morning (05–10),1 afternoon (11–16),2 evening (17–20),3 night (21–04). */
    fun slotFor(nowMs: Long): Int {
        val hour = java.util.Calendar.getInstance().apply {
            timeInMillis = nowMs
        }.get(java.util.Calendar.HOUR_OF_DAY)
        return when (hour) {
            in 5..10 -> 0
            in 11..16 -> 1
            in 17..20 -> 2
            else -> 3
        }
    }

    /**
     * Builds the mix for [slot]. [recentFirst] is the play history newest
     * first; [favoriteIds] are liked local song ids. Deterministic for a
     * given (day, slot, inputs).
     */
    fun build(
        all: List<Song>,
        favoriteIds: Set<Long>,
        recentFirst: List<Song>,
        slot: Int,
        dayKey: Int = dayKey(),
    ): List<Song> {
        if (all.isEmpty()) return emptyList()
        val rng = Random(dayKey * 100L + slot)
        val recentRank = HashMap<Long, Int>()
        recentFirst.take(40).forEachIndexed { i, s -> recentRank[s.id] = i }

        data class Scored(val song: Song, val score: Double)
        val pool = ArrayList<Scored>(all.size)
        for (song in all) {
            var score = 1.0 + rng.nextDouble() * 0.5
            if (song.id in favoriteIds) score += FAVORITE_BOOST
            val rank = recentRank[song.id]
            if (rank != null && rank < RECENT_PENALTY_WINDOW) {
                score -= (RECENT_PENALTY_WINDOW - rank) * 0.12
            }
            pool.add(Scored(song, score))
        }

        val artistCount = HashMap<String, Int>()
        val picked = ArrayList<Song>(TARGET)
        while (picked.size < TARGET && pool.isNotEmpty()) {
            // Weighted-random draw from the top of the remaining pool.
            val window = minOf(50, pool.size)
            var total = 0.0
            for (i in 0 until window) total += pool[i].score
            var r = rng.nextDouble() * total
            var idx = 0
            for (i in 0 until window) {
                r -= pool[i].score
                if (r <= 0.0) {
                    idx = i
                    break
                }
            }
            val chosen = pool.removeAt(idx)
            val key = chosen.song.artist.lowercase()
            val cap = if (chosen.song.id in favoriteIds) 4 else 2
            val count = artistCount[key] ?: 0
            if (count < cap) {
                artistCount[key] = count + 1
                picked.add(chosen.song)
            }
        }

        // Open with a favorite when the mix has one — feels personal.
        val firstFav = picked.indexOfFirst { it.id in favoriteIds }
        if (firstFav > 0) {
            val tmp = picked[0]
            picked[0] = picked[firstFav]
            picked[firstFav] = tmp
        }
        return picked
    }

    private fun dayKey(): Int {
        val cal = java.util.Calendar.getInstance()
        return cal.get(java.util.Calendar.DAY_OF_YEAR) * 1000 +
            (cal.get(java.util.Calendar.YEAR) % 1000)
    }
}
