package com.example.music

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import com.example.data.music.RepeatMode
import com.example.data.music.SongEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class MusicPlaybackManager(
    private val context: Context,
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.Main + Job())
) {

    private var mediaPlayer: MediaPlayer? = null
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var audioFocusRequest: AudioFocusRequest? = null

    // Playback state
    private val _currentSong = MutableStateFlow<SongEntity?>(null)
    val currentSong: StateFlow<SongEntity?> = _currentSong.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _currentPositionMs = MutableStateFlow(0L)
    val currentPositionMs: StateFlow<Long> = _currentPositionMs.asStateFlow()

    private val _durationMs = MutableStateFlow(0L)
    val durationMs: StateFlow<Long> = _durationMs.asStateFlow()

    private val _queue = MutableStateFlow<List<SongEntity>>(emptyList())
    val queue: StateFlow<List<SongEntity>> = _queue.asStateFlow()

    private val _queueIndex = MutableStateFlow(0)
    val queueIndex: StateFlow<Int> = _queueIndex.asStateFlow()

    private val _isShuffle = MutableStateFlow(false)
    val isShuffle: StateFlow<Boolean> = _isShuffle.asStateFlow()

    private val _repeatMode = MutableStateFlow(RepeatMode.OFF)
    val repeatMode: StateFlow<RepeatMode> = _repeatMode.asStateFlow()

    private var unShuffledQueue: List<SongEntity> = emptyList()
    private var positionTrackerJob: Job? = null
    private var resumeOnFocusGain = false

    var onPlaybackPositionSaved: ((songId: Long, positionMs: Long) -> Unit)? = null

    private val audioFocusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                pause()
                resumeOnFocusGain = false
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                if (_isPlaying.value) {
                    pause()
                    resumeOnFocusGain = true
                }
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                mediaPlayer?.setVolume(0.2f, 0.2f)
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                mediaPlayer?.setVolume(1.0f, 1.0f)
                if (resumeOnFocusGain) {
                    resume()
                    resumeOnFocusGain = false
                }
            }
        }
    }

    init {
        initAudioFocus()
    }

    private fun initAudioFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val audioAttributes = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()

            audioFocusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(audioAttributes)
                .setAcceptsDelayedFocusGain(true)
                .setOnAudioFocusChangeListener(audioFocusChangeListener)
                .build()
        }
    }

    private fun requestAudioFocus(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioFocusRequest?.let {
                audioManager.requestAudioFocus(it) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            } ?: false
        } else {
            @Suppress("DEPRECATION")
            audioManager.requestAudioFocus(
                audioFocusChangeListener,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN
            ) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        }
    }

    private fun abandonAudioFocus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioFocusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
        } else {
            @Suppress("DEPRECATION")
            audioManager.abandonAudioFocus(audioFocusChangeListener)
        }
    }

    fun playQueue(songs: List<SongEntity>, startIndex: Int = 0, startPositionMs: Long = 0L) {
        if (songs.isEmpty()) return
        unShuffledQueue = songs
        val safeIndex = startIndex.coerceIn(0, songs.size - 1)

        val workingQueue = if (_isShuffle.value) {
            val selected = songs[safeIndex]
            val others = songs.filterIndexed { index, _ -> index != safeIndex }.shuffled()
            listOf(selected) + others
        } else {
            songs
        }

        _queue.value = workingQueue
        _queueIndex.value = if (_isShuffle.value) 0 else safeIndex

        loadAndPlay(workingQueue[_queueIndex.value], startPositionMs)
    }

    fun playSong(song: SongEntity, startPositionMs: Long = 0L) {
        val existingIndex = _queue.value.indexOfFirst { it.id == song.id }
        if (existingIndex != -1) {
            _queueIndex.value = existingIndex
            loadAndPlay(song, startPositionMs)
        } else {
            val newQueue = listOf(song) + _queue.value
            unShuffledQueue = newQueue
            _queue.value = newQueue
            _queueIndex.value = 0
            loadAndPlay(song, startPositionMs)
        }
    }

    private fun loadAndPlay(song: SongEntity, initialPositionMs: Long = 0L) {
        if (!requestAudioFocus()) {
            // Could not gain audio focus
            return
        }

        releasePlayer()

        try {
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .build()
                )
                setDataSource(context, Uri.parse(song.uriString))
                setOnPreparedListener { mp ->
                    val dur = mp.duration.toLong().coerceAtLeast(0L)
                    _durationMs.value = if (dur > 0L) dur else song.durationMs
                    if (initialPositionMs > 0L && initialPositionMs < _durationMs.value) {
                        mp.seekTo(initialPositionMs.toInt())
                        _currentPositionMs.value = initialPositionMs
                    } else {
                        _currentPositionMs.value = 0L
                    }
                    mp.start()
                    _isPlaying.value = true
                    startPositionTracker()
                    startService()
                }
                setOnCompletionListener {
                    handlePlaybackComplete()
                }
                setOnErrorListener { _, what, extra ->
                    _isPlaying.value = false
                    stopPositionTracker()
                    true
                }
                prepareAsync()
            }
            mediaPlayer = player
            _currentSong.value = song
        } catch (_: Exception) {
            _isPlaying.value = false
        }
    }

    fun resume() {
        val player = mediaPlayer
        if (player != null && !player.isPlaying) {
            if (requestAudioFocus()) {
                player.start()
                _isPlaying.value = true
                startPositionTracker()
                startService()
            }
        } else if (_currentSong.value != null && player == null) {
            _currentSong.value?.let { loadAndPlay(it, _currentPositionMs.value) }
        }
    }

    fun pause() {
        mediaPlayer?.let {
            if (it.isPlaying) {
                it.pause()
            }
        }
        _isPlaying.value = false
        stopPositionTracker()
        saveCurrentPosition()
        startService() // update notification
    }

    fun togglePlayPause() {
        if (_isPlaying.value) {
            pause()
        } else {
            resume()
        }
    }

    fun seekTo(positionMs: Long) {
        mediaPlayer?.let {
            val target = positionMs.coerceIn(0L, _durationMs.value)
            it.seekTo(target.toInt())
            _currentPositionMs.value = target
        }
    }

    fun seekRelative(offsetDeltaMs: Long) {
        val target = (_currentPositionMs.value + offsetDeltaMs).coerceIn(0L, _durationMs.value)
        seekTo(target)
    }

    fun skipNext() {
        val q = _queue.value
        if (q.isEmpty()) return

        val nextIndex = _queueIndex.value + 1
        if (nextIndex < q.size) {
            _queueIndex.value = nextIndex
            loadAndPlay(q[nextIndex], 0L)
        } else if (_repeatMode.value == RepeatMode.ALL) {
            _queueIndex.value = 0
            loadAndPlay(q[0], 0L)
        }
    }

    fun skipPrevious() {
        val q = _queue.value
        if (q.isEmpty()) return

        // If played more than 3 seconds, restart current song
        if (_currentPositionMs.value > 3000L) {
            seekTo(0L)
            return
        }

        val prevIndex = _queueIndex.value - 1
        if (prevIndex >= 0) {
            _queueIndex.value = prevIndex
            loadAndPlay(q[prevIndex], 0L)
        } else if (_repeatMode.value == RepeatMode.ALL) {
            _queueIndex.value = q.size - 1
            loadAndPlay(q[q.size - 1], 0L)
        } else {
            seekTo(0L)
        }
    }

    private fun handlePlaybackComplete() {
        saveCurrentPosition()
        when (_repeatMode.value) {
            RepeatMode.ONE -> {
                seekTo(0L)
                mediaPlayer?.start()
                _isPlaying.value = true
                startPositionTracker()
            }
            RepeatMode.ALL -> {
                skipNext()
            }
            RepeatMode.OFF -> {
                if (_queueIndex.value < _queue.value.size - 1) {
                    skipNext()
                } else {
                    _isPlaying.value = false
                    _currentPositionMs.value = 0L
                    stopPositionTracker()
                    abandonAudioFocus()
                    stopService()
                }
            }
        }
    }

    fun toggleShuffle() {
        val newShuffle = !_isShuffle.value
        _isShuffle.value = newShuffle
        val current = _currentSong.value

        if (newShuffle) {
            if (current != null) {
                val others = unShuffledQueue.filter { it.id != current.id }.shuffled()
                _queue.value = listOf(current) + others
                _queueIndex.value = 0
            }
        } else {
            _queue.value = unShuffledQueue
            if (current != null) {
                val idx = unShuffledQueue.indexOfFirst { it.id == current.id }
                _queueIndex.value = if (idx != -1) idx else 0
            }
        }
    }

    fun cycleRepeatMode() {
        _repeatMode.value = when (_repeatMode.value) {
            RepeatMode.OFF -> RepeatMode.ALL
            RepeatMode.ALL -> RepeatMode.ONE
            RepeatMode.ONE -> RepeatMode.OFF
        }
    }

    private fun startPositionTracker() {
        stopPositionTracker()
        positionTrackerJob = scope.launch {
            while (isActive) {
                mediaPlayer?.let { player ->
                    if (player.isPlaying) {
                        _currentPositionMs.value = player.currentPosition.toLong()
                    }
                }
                delay(200)
            }
        }
    }

    private fun stopPositionTracker() {
        positionTrackerJob?.cancel()
        positionTrackerJob = null
    }

    private fun saveCurrentPosition() {
        _currentSong.value?.let { song ->
            onPlaybackPositionSaved?.invoke(song.id, _currentPositionMs.value)
        }
    }

    private fun releasePlayer() {
        stopPositionTracker()
        mediaPlayer?.let {
            try {
                if (it.isPlaying) it.stop()
                it.reset()
                it.release()
            } catch (_: Exception) {}
        }
        mediaPlayer = null
    }

    fun release() {
        saveCurrentPosition()
        releasePlayer()
        abandonAudioFocus()
        stopService()
    }

    private fun startService() {
        val song = _currentSong.value ?: return
        try {
            val intent = Intent(context, MusicPlaybackService::class.java).apply {
                action = MusicPlaybackService.ACTION_UPDATE_NOTIFICATION
                putExtra(MusicPlaybackService.EXTRA_TITLE, song.title)
                putExtra(MusicPlaybackService.EXTRA_ARTIST, song.artist)
                putExtra(MusicPlaybackService.EXTRA_IS_PLAYING, _isPlaying.value)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        } catch (_: Exception) {}
    }

    private fun stopService() {
        try {
            val intent = Intent(context, MusicPlaybackService::class.java).apply {
                action = MusicPlaybackService.ACTION_STOP
            }
            context.startService(intent)
        } catch (_: Exception) {}
    }
}
