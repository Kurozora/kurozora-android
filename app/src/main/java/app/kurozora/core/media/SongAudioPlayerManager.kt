package app.kurozora.core.media

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kurozorakit.data.models.song.Song
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference

/**
 * Snapshot of live song preview playback state observed by UI chrome & synced lyrics.
 */
data class AudioPlaybackState(
    val activeSong: Song? = null,
    val isLoading: Boolean = false,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val previewSourceLabel: String? = null,
    val errorMessage: String? = null,
)

/**
 * Platform audio abstraction so [SongAudioPlayerManager] is 100% pure-JVM unit-testable.
 */
interface PlatformAudioEngine {
    fun prepareAndPlay(
        url: String,
        onPrepared: (durationMs: Long) -> Unit,
        onCompletion: () -> Unit,
        onError: (message: String) -> Unit,
        onExternalPause: () -> Unit = {},
    )

    fun pause()
    fun resume()
    fun seekTo(positionMs: Long)
    fun stop()
    fun currentPositionMs(): Long
    fun durationMs(): Long
    fun isPlaying(): Boolean
}

/**
 * Native Android [MediaPlayer] engine (minSdk 26+) using:
 * - [AudioAttributes] (`USAGE_MEDIA` / `CONTENT_TYPE_MUSIC`)
 * - [AudioFocusRequest] (`AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK`)
 * - `ACTION_AUDIO_BECOMING_NOISY` broadcast receiver to pause immediately when headphones unplug
 * - Full `reset()` + `release()`, focus abandonment, and receiver unregistration on stop/error/switch
 *   to prevent `MediaServer` audio-track leaks.
 */
class AndroidMediaPlayerEngine(
    context: Context,
) : PlatformAudioEngine {

    private val appContext: Context = context.applicationContext
    private val audioManager: AudioManager? =
        appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

    private val lock = Any()
    private var mediaPlayer: MediaPlayer? = null
    private var isPrepared: Boolean = false
    private var externalPauseCallback: (() -> Unit)? = null
    private var noisyReceiverRegistered: Boolean = false
    private var focusRequest: AudioFocusRequest? = null

    private val audioAttributes: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        .build()

    private val becomingNoisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) {
                val callback = synchronized(lock) {
                    val player = mediaPlayer
                    if (isPrepared && player != null && runCatching { player.isPlaying }.getOrDefault(false)) {
                        runCatching { player.pause() }
                        unregisterNoisyReceiverLocked()
                        externalPauseCallback
                    } else {
                        null
                    }
                }
                callback?.invoke()
            }
        }
    }

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                synchronized(lock) {
                    runCatching { mediaPlayer?.setVolume(0.25f, 0.25f) }
                }
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                synchronized(lock) {
                    runCatching { mediaPlayer?.setVolume(1.0f, 1.0f) }
                }
            }
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                val callback = synchronized(lock) {
                    val player = mediaPlayer
                    val wasPlaying = isPrepared && player != null && runCatching { player.isPlaying }.getOrDefault(false)
                    if (wasPlaying) {
                        runCatching { player?.pause() }
                        unregisterNoisyReceiverLocked()
                    }
                    if (focusChange == AudioManager.AUDIOFOCUS_LOSS) {
                        abandonAudioFocusLocked()
                    }
                    if (wasPlaying) externalPauseCallback else null
                }
                callback?.invoke()
            }
        }
    }

    override fun prepareAndPlay(
        url: String,
        onPrepared: (durationMs: Long) -> Unit,
        onCompletion: () -> Unit,
        onError: (message: String) -> Unit,
        onExternalPause: () -> Unit,
    ) {
        val player = synchronized(lock) {
            releaseInternalLocked()
            externalPauseCallback = onExternalPause
            MediaPlayer().also { mp ->
                mediaPlayer = mp
            }
        }

        try {
            player.setAudioAttributes(audioAttributes)
            player.setOnPreparedListener { mp ->
                val preparedDuration = synchronized(lock) {
                    if (mediaPlayer !== mp) return@setOnPreparedListener
                    isPrepared = true
                    requestAudioFocusLocked()
                    registerNoisyReceiverLocked()
                    runCatching { mp.setVolume(1.0f, 1.0f) }
                    runCatching { mp.start() }
                    runCatching { mp.duration.toLong().coerceAtLeast(0L) }.getOrDefault(0L)
                }
                onPrepared(preparedDuration)
            }
            player.setOnCompletionListener { mp ->
                val shouldNotify = synchronized(lock) {
                    if (mediaPlayer !== mp) {
                        false
                    } else {
                        unregisterNoisyReceiverLocked()
                        abandonAudioFocusLocked()
                        true
                    }
                }
                if (shouldNotify) {
                    onCompletion()
                }
            }
            player.setOnErrorListener { mp, what, extra ->
                val shouldNotify = synchronized(lock) {
                    if (mediaPlayer !== mp) {
                        false
                    } else {
                        releaseInternalLocked()
                        true
                    }
                }
                if (shouldNotify) {
                    onError("Unable to play audio preview (error $what/$extra).")
                }
                true
            }
            player.setDataSource(url)
            player.prepareAsync()
        } catch (t: Throwable) {
            synchronized(lock) {
                if (mediaPlayer === player) {
                    releaseInternalLocked()
                } else {
                    runCatching { player.reset() }
                    runCatching { player.release() }
                }
            }
            onError(t.message?.takeIf { it.isNotBlank() } ?: "Unable to start audio preview.")
        }
    }

    override fun pause() {
        synchronized(lock) {
            val player = mediaPlayer ?: return
            if (isPrepared && runCatching { player.isPlaying }.getOrDefault(false)) {
                runCatching { player.pause() }
                unregisterNoisyReceiverLocked()
            }
        }
    }

    override fun resume() {
        synchronized(lock) {
            val player = mediaPlayer ?: return
            if (!isPrepared) return
            if (!runCatching { player.isPlaying }.getOrDefault(false)) {
                val duration = runCatching { player.duration }.getOrDefault(0)
                val pos = runCatching { player.currentPosition }.getOrDefault(0)
                if (duration > 0 && pos >= duration - 150) {
                    runCatching { player.seekTo(0) }
                }
                requestAudioFocusLocked()
                registerNoisyReceiverLocked()
                runCatching { player.setVolume(1.0f, 1.0f) }
                runCatching { player.start() }
            }
        }
    }

    override fun seekTo(positionMs: Long) {
        synchronized(lock) {
            val player = mediaPlayer ?: return
            if (!isPrepared) return
            val duration = runCatching { player.duration.toLong().coerceAtLeast(0L) }.getOrDefault(0L)
            val clamped = if (duration > 0L) positionMs.coerceIn(0L, duration) else positionMs.coerceAtLeast(0L)
            runCatching { player.seekTo(clamped.toInt()) }
        }
    }

    override fun stop() {
        synchronized(lock) {
            releaseInternalLocked()
        }
    }

    override fun currentPositionMs(): Long = synchronized(lock) {
        val player = mediaPlayer ?: return@synchronized 0L
        if (!isPrepared) return@synchronized 0L
        runCatching { player.currentPosition.toLong().coerceAtLeast(0L) }.getOrDefault(0L)
    }

    override fun durationMs(): Long = synchronized(lock) {
        val player = mediaPlayer ?: return@synchronized 0L
        if (!isPrepared) return@synchronized 0L
        runCatching { player.duration.toLong().coerceAtLeast(0L) }.getOrDefault(0L)
    }

    override fun isPlaying(): Boolean = synchronized(lock) {
        val player = mediaPlayer ?: return@synchronized false
        if (!isPrepared) return@synchronized false
        runCatching { player.isPlaying }.getOrDefault(false)
    }

    private fun releaseInternalLocked() {
        unregisterNoisyReceiverLocked()
        abandonAudioFocusLocked()
        val player = mediaPlayer
        mediaPlayer = null
        isPrepared = false
        externalPauseCallback = null
        if (player != null) {
            runCatching {
                if (player.isPlaying) {
                    player.stop()
                }
            }
            runCatching { player.reset() }
            runCatching { player.release() }
        }
    }

    private fun requestAudioFocusLocked() {
        val am = audioManager ?: return
        if (focusRequest == null) {
            focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(audioAttributes)
                .setOnAudioFocusChangeListener(focusChangeListener)
                .build()
        }
        focusRequest?.let { req ->
            runCatching { am.requestAudioFocus(req) }
        }
    }

    private fun abandonAudioFocusLocked() {
        val am = audioManager ?: return
        focusRequest?.let { req ->
            runCatching { am.abandonAudioFocusRequest(req) }
        }
    }

    private fun registerNoisyReceiverLocked() {
        if (noisyReceiverRegistered) return
        val filter = IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
        runCatching {
            ContextCompat.registerReceiver(
                appContext,
                becomingNoisyReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            noisyReceiverRegistered = true
        }
    }

    private fun unregisterNoisyReceiverLocked() {
        if (!noisyReceiverRegistered) return
        runCatching { appContext.unregisterReceiver(becomingNoisyReceiver) }
        noisyReceiverRegistered = false
    }
}

/**
 * Coordinates zero-auth preview URL resolution ([SongPreviewResolver]), native audio playback
 * ([PlatformAudioEngine]), race-free generation guarding ([AtomicLong]), and a 100ms position
 * ticker active exclusively while `isPlaying == true`.
 */
class SongAudioPlayerManager(
    private val previewResolver: SongPreviewResolver,
    private val audioEngine: PlatformAudioEngine,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
    private val tickerIntervalMs: Long = 100L,
) {

    private val _state = MutableStateFlow(AudioPlaybackState())
    val state: StateFlow<AudioPlaybackState> = _state.asStateFlow()

    private val requestGeneration = AtomicLong(0L)
    private val resolveJobRef = AtomicReference<Job?>(null)
    private val tickerJobRef = AtomicReference<Job?>(null)

    @Volatile
    private var hasPreparedAudio: Boolean = false

    @Volatile
    private var lastPreviewSource: MusicPreviewSource = MusicPreviewSource.AUTO

    fun playOrToggle(
        song: Song,
        previewSource: MusicPreviewSource = MusicPreviewSource.AUTO,
    ) {
        val current = _state.value
        if (current.activeSong?.id == song.id) {
            if (current.isLoading) {
                return
            }
            if (current.errorMessage == null && (current.isPlaying || hasPreparedAudio)) {
                togglePlayPause()
                return
            }
        }

        lastPreviewSource = previewSource
        val generation = requestGeneration.incrementAndGet()
        cancelResolveJob()
        stopPositionTicker()
        hasPreparedAudio = false
        audioEngine.stop()

        _state.value = AudioPlaybackState(
            activeSong = song,
            isLoading = true,
            isPlaying = false,
            positionMs = 0L,
            durationMs = 0L,
            previewSourceLabel = null,
            errorMessage = null,
        )

        val job = scope.launch {
            val resolved = try {
                previewResolver.resolvePreview(song, previewSource)
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                null
            }

            if (requestGeneration.get() != generation) return@launch

            if (resolved == null) {
                _state.value = AudioPlaybackState(
                    activeSong = song,
                    isLoading = false,
                    isPlaying = false,
                    positionMs = 0L,
                    durationMs = 0L,
                    previewSourceLabel = null,
                    errorMessage = NO_PREVIEW_ERROR_MESSAGE,
                )
                return@launch
            }

            _state.update {
                if (requestGeneration.get() != generation) it
                else it.copy(
                    previewSourceLabel = resolved.sourceLabel,
                    durationMs = resolved.durationHintMs,
                )
            }

            audioEngine.prepareAndPlay(
                url = resolved.url,
                onPrepared = { preparedDurationMs ->
                    if (requestGeneration.get() != generation) return@prepareAndPlay
                    hasPreparedAudio = true
                    val effectiveDuration = preparedDurationMs.takeIf { it > 0L } ?: resolved.durationHintMs
                    _state.update {
                        it.copy(
                            activeSong = song,
                            isLoading = false,
                            isPlaying = true,
                            positionMs = 0L,
                            durationMs = effectiveDuration,
                            previewSourceLabel = resolved.sourceLabel,
                            errorMessage = null,
                        )
                    }
                    startPositionTicker(generation)
                },
                onCompletion = {
                    if (requestGeneration.get() != generation) return@prepareAndPlay
                    stopPositionTicker()
                    _state.update {
                        it.copy(
                            isLoading = false,
                            isPlaying = false,
                            positionMs = 0L,
                        )
                    }
                },
                onError = { message ->
                    if (requestGeneration.get() != generation) return@prepareAndPlay
                    stopPositionTicker()
                    hasPreparedAudio = false
                    _state.update {
                        it.copy(
                            isLoading = false,
                            isPlaying = false,
                            errorMessage = message.ifBlank { GENERIC_PLAYBACK_ERROR_MESSAGE },
                        )
                    }
                },
                onExternalPause = {
                    if (requestGeneration.get() != generation) return@prepareAndPlay
                    stopPositionTicker()
                    _state.update { it.copy(isPlaying = false) }
                },
            )
        }
        resolveJobRef.getAndSet(job)?.cancel()
    }

    fun togglePlayPause() {
        val current = _state.value
        val song = current.activeSong ?: return
        if (current.isLoading) return

        if (current.errorMessage != null || !hasPreparedAudio) {
            playOrToggle(song, lastPreviewSource)
            return
        }

        if (current.isPlaying) {
            audioEngine.pause()
            stopPositionTicker()
            val maxDur = current.durationMs.coerceAtLeast(0L)
            val currentPos = audioEngine.currentPositionMs().let { p ->
                if (maxDur > 0L) p.coerceIn(0L, maxDur) else p.coerceAtLeast(0L)
            }
            _state.update { it.copy(isPlaying = false, positionMs = currentPos) }
        } else {
            val generation = requestGeneration.get()
            audioEngine.resume()
            _state.update { it.copy(isPlaying = true, errorMessage = null) }
            startPositionTicker(generation)
        }
    }

    fun seekTo(positionMs: Long) {
        val current = _state.value
        if (current.activeSong == null) return
        val maxDuration = current.durationMs.takeIf { it > 0L }
            ?: audioEngine.durationMs().coerceAtLeast(0L)
        val clamped = if (maxDuration > 0L) {
            positionMs.coerceIn(0L, maxDuration)
        } else {
            positionMs.coerceAtLeast(0L)
        }
        if (hasPreparedAudio) {
            audioEngine.seekTo(clamped)
        }
        _state.update { it.copy(positionMs = clamped) }
    }

    fun stop() {
        requestGeneration.incrementAndGet()
        cancelResolveJob()
        stopPositionTicker()
        hasPreparedAudio = false
        audioEngine.stop()
        _state.value = AudioPlaybackState()
    }

    private fun startPositionTicker(generation: Long) {
        val newJob = scope.launch {
            while (isActive && requestGeneration.get() == generation && _state.value.isPlaying) {
                delay(tickerIntervalMs)
                if (requestGeneration.get() != generation || !_state.value.isPlaying) break
                val engineDuration = audioEngine.durationMs()
                val enginePosition = audioEngine.currentPositionMs()
                _state.update { current ->
                    if (!current.isPlaying) return@update current
                    val effectiveDuration = engineDuration.takeIf { it > 0L } ?: current.durationMs
                    val clampedPos = if (effectiveDuration > 0L) {
                        enginePosition.coerceIn(0L, effectiveDuration)
                    } else {
                        enginePosition.coerceAtLeast(0L)
                    }
                    current.copy(positionMs = clampedPos, durationMs = effectiveDuration)
                }
            }
        }
        tickerJobRef.getAndSet(newJob)?.cancel()
    }

    private fun stopPositionTicker() {
        tickerJobRef.getAndSet(null)?.cancel()
    }

    private fun cancelResolveJob() {
        resolveJobRef.getAndSet(null)?.cancel()
    }

    companion object {
        const val NO_PREVIEW_ERROR_MESSAGE: String = "No audio preview available for this track."
        const val GENERIC_PLAYBACK_ERROR_MESSAGE: String = "Unable to play audio preview."
    }
}
