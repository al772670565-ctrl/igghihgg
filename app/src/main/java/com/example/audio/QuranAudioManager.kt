package com.example.audio

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.data.local.user.MishkahUserDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.QuranRepository
import com.example.data.work.AudioDownloadWorker
import com.example.domain.model.Ayah
import com.example.domain.model.ReciterCatalog
import com.example.domain.model.ReciterInfo
import com.example.domain.model.RepeatConfig
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class AudioPlaybackState(
    val isPlaying: Boolean = false,
    val isActive: Boolean = false,
    val currentAyah: Ayah? = null,
    val currentSurahName: String = "",
    val reciter: ReciterInfo = ReciterCatalog.reciters.first(),
    val currentIteration: Int = 1,
    val totalIterations: Int = 1,
    val moveToNextAfterFinish: Boolean = false,
    val playbackSpeed: Float = 1.0f,
    val volume: Float = 1.0f,
    val statusMessage: String? = null
)

/**
 * Unified Media3 player manager supporting:
 * - Background playback via `PlaybackService` (`MediaSessionService`) with seamless local ExoPlayer fallback
 * - Ayah/Surah playback, repeat counts, playback speed (0.5x..2.0x), volume control
 * - Local offline cache priority + WorkManager prefetching + persistent last playback position
 */
class QuranAudioManager(
    private val context: Context,
    private val quranRepository: QuranRepository,
    private val preferencesRepository: UserPreferencesRepository,
    private val scope: CoroutineScope
) {
    private val _playbackState = MutableStateFlow(AudioPlaybackState())
    val playbackState: StateFlow<AudioPlaybackState> = _playbackState.asStateFlow()

    private var activePlayer: Player? = null
    private var controllerFutureCreated = false
    private var activeQueue: List<Ayah> = emptyList()
    private var activeIndex: Int = 0
    private var activeRepeatConfig: RepeatConfig = RepeatConfig()
    private var completedIterations: Int = 0
    private var activeReciter: ReciterInfo = ReciterCatalog.reciters.first()
    private var activeSpeed: Float = 1.0f
    private var activeVolume: Float = 1.0f

    private val downloadDao by lazy {
        MishkahUserDatabase.getInstance(context).downloadMetadataDao()
    }

    init {
        scope.launch {
            val prefs = preferencesRepository.preferencesFlow.first()
            activeSpeed = prefs.playbackSpeed
            activeVolume = prefs.audioVolume
            activeReciter = ReciterCatalog.findById(prefs.selectedReciterId)
            _playbackState.update {
                it.copy(
                    reciter = activeReciter,
                    playbackSpeed = activeSpeed,
                    volume = activeVolume
                )
            }
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _playbackState.update { it.copy(isPlaying = isPlaying) }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) {
                handleAyahFinished()
            }
        }
    }

    private fun ensurePlayer(onReady: (Player) -> Unit) {
        val current = activePlayer
        if (current != null) {
            onReady(current)
            return
        }

        if (!controllerFutureCreated) {
            controllerFutureCreated = true
            try {
                val sessionToken = SessionToken(context, ComponentName(context, PlaybackService::class.java))
                val future = MediaController.Builder(context, sessionToken).buildAsync()
                future.addListener({
                    val controller = runCatching { future.get() }.getOrNull()
                    if (controller != null) {
                        controller.addListener(playerListener)
                        controller.playbackParameters = PlaybackParameters(activeSpeed)
                        controller.volume = activeVolume
                        activePlayer = controller
                        onReady(controller)
                    } else {
                        val fallback = createFallbackPlayer()
                        onReady(fallback)
                    }
                }, MoreExecutors.directExecutor())
                return
            } catch (_: Throwable) {
                // Fallback safely in unit/Robolectric environments
            }
        }
        onReady(createFallbackPlayer())
    }

    private fun createFallbackPlayer(): Player {
        activePlayer?.let { return it }
        return ExoPlayer.Builder(context).build().apply {
            addListener(playerListener)
            playbackParameters = PlaybackParameters(activeSpeed)
            volume = activeVolume
            activePlayer = this
        }
    }

    fun playSurah(surahId: Int, startAyahNumber: Int = 1, reciterId: Int) {
        scope.launch {
            val ayahs = quranRepository.getAyahsForSurah(surahId)
            val startIndex = ayahs.indexOfFirst { it.ayahNumber >= startAyahNumber }.coerceAtLeast(0)
            if (ayahs.isNotEmpty()) {
                playAyahs(
                    ayahs = ayahs.drop(startIndex),
                    reciterId = reciterId,
                    repeatConfig = RepeatConfig(repeatCount = 1, moveToNextAfterFinish = true)
                )
            }
        }
    }

    fun playAyahs(
        ayahs: List<Ayah>,
        reciterId: Int,
        repeatConfig: RepeatConfig = RepeatConfig()
    ) {
        if (ayahs.isEmpty()) return
        val ordered = ayahs.sortedBy { it.id }
        activeQueue = ordered
        activeIndex = 0
        completedIterations = 0
        activeRepeatConfig = repeatConfig
        activeReciter = ReciterCatalog.findById(reciterId)

        startCurrentItem()
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        activeSpeed = clamped
        activePlayer?.playbackParameters = PlaybackParameters(clamped)
        _playbackState.update { it.copy(playbackSpeed = clamped) }
        scope.launch { preferencesRepository.setPlaybackSpeed(clamped) }
    }

    fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        activeVolume = clamped
        activePlayer?.volume = clamped
        _playbackState.update { it.copy(volume = clamped) }
        scope.launch { preferencesRepository.setAudioVolume(clamped) }
    }

    private fun startCurrentItem() {
        val ayah = activeQueue.getOrNull(activeIndex) ?: run {
            stop()
            return
        }

        scope.launch {
            val surahName = quranRepository.getSurahById(ayah.surahId)?.nameArabic ?: ""
            preferencesRepository.setLastAudioPosition(ayah.surahId, ayah.ayahNumber)

            _playbackState.value = AudioPlaybackState(
                isPlaying = true,
                isActive = true,
                currentAyah = ayah,
                currentSurahName = surahName,
                reciter = activeReciter,
                currentIteration = completedIterations + 1,
                totalIterations = activeRepeatConfig.repeatCount,
                moveToNextAfterFinish = activeRepeatConfig.moveToNextAfterFinish,
                playbackSpeed = activeSpeed,
                volume = activeVolume,
                statusMessage = null
            )

            val cacheKey = "${activeReciter.id}_${ayah.verseKey}"
            val cached = withContext(Dispatchers.IO) { downloadDao.getAudioCache(cacheKey) }
            val localFile = cached?.localFilePath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0L }
            val remoteUrl = activeReciter.buildAyahAudioUrl(ayah.surahId, ayah.ayahNumber)

            val uri = if (localFile != null) {
                Uri.fromFile(localFile)
            } else {
                AudioDownloadWorker.enqueuePrefetch(context, activeReciter.id, ayah.verseKey, remoteUrl)
                Uri.parse(remoteUrl)
            }

            withContext(Dispatchers.Main) {
                ensurePlayer { player ->
                    val item = MediaItem.Builder()
                        .setUri(uri)
                        .setMediaMetadata(
                            MediaMetadata.Builder()
                                .setTitle("سورة $surahName — آية ${ayah.ayahNumber}")
                                .setArtist(activeReciter.nameArabic)
                                .build()
                        )
                        .build()
                    player.setMediaItem(item)
                    player.playbackParameters = PlaybackParameters(activeSpeed)
                    player.volume = activeVolume
                    player.prepare()
                    player.playWhenReady = true
                }
            }
        }
    }

    private fun handleAyahFinished() {
        if (activeQueue.isEmpty()) {
            stop()
            return
        }

        if (activeIndex + 1 < activeQueue.size) {
            activeIndex += 1
            startCurrentItem()
        } else {
            completedIterations += 1
            if (completedIterations < activeRepeatConfig.repeatCount) {
                activeIndex = 0
                startCurrentItem()
            } else if (activeRepeatConfig.moveToNextAfterFinish) {
                val lastId = activeQueue.last().id
                val nextId = lastId + 1
                if (nextId <= 6236) {
                    scope.launch {
                        val nextAyah = quranRepository.getAyahById(nextId)
                        if (nextAyah != null) {
                            activeQueue = listOf(nextAyah)
                            activeIndex = 0
                            completedIterations = 0
                            startCurrentItem()
                        } else {
                            stop()
                        }
                    }
                } else {
                    stop()
                }
            } else {
                stop()
            }
        }
    }

    fun togglePlayPause() {
        val player = activePlayer ?: return
        if (player.isPlaying) {
            player.pause()
        } else {
            player.play()
        }
    }

    fun stop() {
        activePlayer?.stop()
        activeQueue = emptyList()
        activeIndex = 0
        completedIterations = 0
        _playbackState.update {
            it.copy(
                isPlaying = false,
                isActive = false,
                currentAyah = null
            )
        }
    }

    fun release() {
        activePlayer?.release()
        activePlayer = null
    }
}
