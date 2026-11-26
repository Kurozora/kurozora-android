package app.kurozora.core.media

import app.kurozora.core.util.ExternalLinkUtils
import kurozorakit.data.models.song.Song
import kurozorakit.data.models.song.lyric.SongLyric
import java.util.Locale

/**
 * Karaoke word timing state for word-by-word synced lyric highlighting.
 */
enum class WordHighlightState {
    UPCOMING,
    ACTIVE,
    SUNG,
}

/**
 * Pure JVM-testable timing and formatting helpers for live synced lyrics & audio scrubbers.
 */
object SyncedLyricsHelper {

    /**
     * Applies [lyricOffsetMs] compensation cleanly without letting the effective position drop below 0.
     */
    fun computeEffectiveLyricPositionMs(
        playbackPositionMs: Long,
        lyricOffsetMs: Int?,
    ): Long = (playbackPositionMs + (lyricOffsetMs ?: 0).toLong()).coerceAtLeast(0L)

    /**
     * Converts a lyric timestamp back into audio playback coordinates by reversing [lyricOffsetMs].
     */
    fun lyricTimestampToPlaybackMs(
        lyricTimestampMs: Long,
        lyricOffsetMs: Int?,
    ): Long = (lyricTimestampMs - (lyricOffsetMs ?: 0).toLong()).coerceAtLeast(0L)

    /**
     * Finds the active line index for [effectivePositionMs], returning `-1` when [lines] is empty
     * or playback has not yet reached the first timed line.
     */
    fun findActiveLineIndex(
        lines: List<SongLyric.Line>,
        effectivePositionMs: Long,
    ): Int {
        if (lines.isEmpty()) return -1
        return lines.indexOfLast { line ->
            val begin = line.beginMs?.toLong() ?: return@indexOfLast false
            begin <= effectivePositionMs
        }
    }

    /**
     * Returns true when [line] contains word-level timing entries (`words` with at least one `beginMs`).
     */
    fun hasTimedWords(line: SongLyric.Line): Boolean =
        line.words.isNotEmpty() && line.words.any { it.beginMs != null }

    /**
     * Resolves whether an individual [SongLyric.Word] is [WordHighlightState.UPCOMING],
     * [WordHighlightState.ACTIVE], or [WordHighlightState.SUNG] at [effectivePositionMs].
     */
    fun resolveWordHighlightState(
        word: SongLyric.Word,
        effectivePositionMs: Long,
        lineIsActive: Boolean,
        lineIsPast: Boolean,
    ): WordHighlightState {
        if (!lineIsActive) {
            return if (lineIsPast) WordHighlightState.SUNG else WordHighlightState.UPCOMING
        }
        val begin = word.beginMs?.toLong() ?: return WordHighlightState.ACTIVE
        val end = word.endMs?.toLong()
        return when {
            effectivePositionMs < begin -> WordHighlightState.UPCOMING
            end != null && effectivePositionMs > end -> WordHighlightState.SUNG
            else -> WordHighlightState.ACTIVE
        }
    }

    /**
     * Resolves the best display duration for the audio scrubber / progress bar.
     */
    fun resolveEffectiveDurationMs(
        playbackDurationMs: Long,
        activeLyric: SongLyric?,
    ): Long {
        if (playbackDurationMs > 0L) return playbackDurationMs
        activeLyric?.attributes?.durationMs?.toLong()?.takeIf { it > 0L }?.let { return it }
        activeLyric?.attributes?.lines?.lastOrNull()?.let { last ->
            (last.endMs ?: last.beginMs)?.toLong()?.takeIf { it > 0L }?.let { return it }
        }
        return SongPreviewResolver.DEFAULT_PREVIEW_DURATION_MS
    }

    /**
     * Formats milliseconds as `mm:ss` for media scrubber labels.
     */
    fun formatPlaybackTime(ms: Long): String {
        val totalSeconds = ms.coerceAtLeast(0L) / 1000L
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        return String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }

    /**
     * Picks the most relevant external music service display name honoring [preferred].
     */
    fun preferredExternalService(
        song: Song,
        preferred: MusicStreamingService = MusicStreamingService.AUTO,
    ): String = ExternalLinkUtils.resolvePreferredStreamingService(song, preferred).displayName

    /**
     * Returns `(serviceDisplayName, fallbackServiceUrl)` honoring [preferred].
     */
    fun preferredExternalServiceWithUrl(
        song: Song,
        preferred: MusicStreamingService = MusicStreamingService.AUTO,
    ): Pair<String, String> {
        val service = ExternalLinkUtils.resolvePreferredStreamingService(song, preferred)
        return service.displayName to ExternalLinkUtils.buildSongServiceUrl(song, service)
    }
}
