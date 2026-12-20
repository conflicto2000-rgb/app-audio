package com.example.ui

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.db.AppDatabase
import com.example.data.music.LrcDocument
import com.example.data.music.LrcLine
import com.example.data.music.LrcParser
import com.example.data.music.MusicFilterOption
import com.example.data.music.MusicRepository
import com.example.data.music.MusicSortOption
import com.example.data.music.PlaylistEntity
import com.example.data.music.RepeatMode
import com.example.data.music.SongEntity
import com.example.music.MusicPlaybackManager
import com.example.music.MusicPlaybackService
import com.example.music.SpeechLyricsHelper
import com.example.data.music.ScanProgress
import com.example.data.music.ScanResultSummary
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.InputStreamReader

class MusicViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getInstance(application)
    private val repository = MusicRepository(db.songDao(), db.playlistDao())
    val playbackManager = MusicPlaybackManager(application, viewModelScope)
    val speechHelper = SpeechLyricsHelper(application)

    // Data flows from DB
    val allSongs: StateFlow<List<SongEntity>> = repository.allSongs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favoriteSongs: StateFlow<List<SongEntity>> = repository.favoriteSongs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val audiobooks: StateFlow<List<SongEntity>> = repository.audiobooks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val musicSongs: StateFlow<List<SongEntity>> = repository.musicSongs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentSongs: StateFlow<List<SongEntity>> = repository.recentSongs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allPlaylists: StateFlow<List<PlaylistEntity>> = repository.allPlaylists
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // UI filters & search
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _currentFilter = MutableStateFlow(MusicFilterOption.ALL)
    val currentFilter: StateFlow<MusicFilterOption> = _currentFilter.asStateFlow()

    private val _currentSort = MutableStateFlow(MusicSortOption.RECENT)
    val currentSort: StateFlow<MusicSortOption> = _currentSort.asStateFlow()

    // Playlist viewing
    private val _selectedPlaylist = MutableStateFlow<PlaylistEntity?>(null)
    val selectedPlaylist: StateFlow<PlaylistEntity?> = _selectedPlaylist.asStateFlow()

    private val _playlistSongs = MutableStateFlow<List<SongEntity>>(emptyList())
    val playlistSongs: StateFlow<List<SongEntity>> = _playlistSongs.asStateFlow()

    // Filtered songs
    val filteredSongs: StateFlow<List<SongEntity>> = combine(
        allSongs, _searchQuery, _currentFilter, _currentSort
    ) { songs, query, filter, sort ->
        var list = songs

        if (query.isNotBlank()) {
            list = list.filter {
                it.title.contains(query, ignoreCase = true) ||
                it.artist.contains(query, ignoreCase = true) ||
                it.album.contains(query, ignoreCase = true)
            }
        }

        list = when (filter) {
            MusicFilterOption.ALL -> list
            MusicFilterOption.FAVORITES -> list.filter { it.isFavorite }
            MusicFilterOption.WITH_LYRICS -> list.filter { !it.lyricsLrcContent.isNullOrBlank() }
        }

        list = when (sort) {
            MusicSortOption.RECENT -> list.sortedByDescending { it.dateAdded }
            MusicSortOption.TITLE -> list.sortedBy { it.title.lowercase() }
            MusicSortOption.ARTIST -> list.sortedBy { it.artist.lowercase() }
            MusicSortOption.DURATION -> list.sortedByDescending { it.durationMs }
        }

        list
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Playback state forwarded from playback manager
    val currentSong: StateFlow<SongEntity?> = playbackManager.currentSong
    val isPlaying: StateFlow<Boolean> = playbackManager.isPlaying
    val currentPositionMs: StateFlow<Long> = playbackManager.currentPositionMs
    val durationMs: StateFlow<Long> = playbackManager.durationMs
    val queue: StateFlow<List<SongEntity>> = playbackManager.queue
    val isShuffle: StateFlow<Boolean> = playbackManager.isShuffle
    val repeatMode: StateFlow<RepeatMode> = playbackManager.repeatMode

    // Synced Lyrics state
    private val _currentLrcDocument = MutableStateFlow<LrcDocument?>(null)
    val currentLrcDocument: StateFlow<LrcDocument?> = _currentLrcDocument.asStateFlow()

    private val _activeLyricIndex = MutableStateFlow(-1)
    val activeLyricIndex: StateFlow<Int> = _activeLyricIndex.asStateFlow()

    private val _manualLyricOffsetMs = MutableStateFlow(0L)
    val manualLyricOffsetMs: StateFlow<Long> = _manualLyricOffsetMs.asStateFlow()

    private val _autoScrollEnabled = MutableStateFlow(true)
    val autoScrollEnabled: StateFlow<Boolean> = _autoScrollEnabled.asStateFlow()

    private val _lyricFontSizeSp = MutableStateFlow(18f)
    val lyricFontSizeSp: StateFlow<Float> = _lyricFontSizeSp.asStateFlow()

    private val _showLyricsView = MutableStateFlow(false)
    val showLyricsView: StateFlow<Boolean> = _showLyricsView.asStateFlow()

    // Import and action statuses
    private val _statusNotification = MutableStateFlow<String?>(null)
    val statusNotification: StateFlow<String?> = _statusNotification.asStateFlow()

    // Device scan states
    private val _scanProgress = MutableStateFlow(ScanProgress())
    val scanProgress: StateFlow<ScanProgress> = _scanProgress.asStateFlow()

    private val _scanSummary = MutableStateFlow<ScanResultSummary?>(null)
    val scanSummary: StateFlow<ScanResultSummary?> = _scanSummary.asStateFlow()

    private var scanJob: Job? = null

    init {
        // Connect playback position saving
        playbackManager.onPlaybackPositionSaved = { songId, posMs ->
            viewModelScope.launch {
                repository.updatePlaybackPosition(songId, posMs)
            }
        }

        // Notification media button receiver
        MusicPlaybackService.playbackActionCallback = { action ->
            when (action) {
                MusicPlaybackService.ACTION_PLAY_PAUSE -> playbackManager.togglePlayPause()
                MusicPlaybackService.ACTION_NEXT -> playbackManager.skipNext()
                MusicPlaybackService.ACTION_PREV -> playbackManager.skipPrevious()
            }
        }

        // Seed sample tracks if empty
        viewModelScope.launch {
            repository.checkAndSeedInitialSongs()
        }

        // Monitor current song changes to update LRC document
        viewModelScope.launch {
            currentSong.collect { song ->
                if (song != null) {
                    _manualLyricOffsetMs.value = song.lyricsOffsetMs
                    val rawLrc = song.lyricsLrcContent
                    if (!rawLrc.isNullOrBlank()) {
                        _currentLrcDocument.value = LrcParser.parse(rawLrc)
                    } else {
                        _currentLrcDocument.value = null
                    }
                } else {
                    _currentLrcDocument.value = null
                }
            }
        }

        // Monitor playback position to update active lyric line
        viewModelScope.launch {
            combine(currentPositionMs, _currentLrcDocument, _manualLyricOffsetMs) { pos, doc, manualOffset ->
                if (doc != null && doc.lines.isNotEmpty()) {
                    LrcParser.findActiveLineIndex(
                        lines = doc.lines,
                        currentPositionMs = pos,
                        userManualOffsetMs = manualOffset,
                        fileOffsetMs = doc.fileOffsetMs
                    )
                } else {
                    -1
                }
            }.collect { activeIdx ->
                _activeLyricIndex.value = activeIdx
            }
        }
    }

    // Playback actions
    fun playSong(song: SongEntity) {
        playbackManager.playSong(song)
    }

    fun playQueue(songs: List<SongEntity>, startIndex: Int = 0) {
        playbackManager.playQueue(songs, startIndex)
    }

    fun togglePlayPause() {
        playbackManager.togglePlayPause()
    }

    fun skipNext() {
        playbackManager.skipNext()
    }

    fun skipPrevious() {
        playbackManager.skipPrevious()
    }

    fun seekTo(positionMs: Long) {
        playbackManager.seekTo(positionMs)
    }

    fun seekRelative(offsetMs: Long) {
        playbackManager.seekRelative(offsetMs)
    }

    fun toggleShuffle() {
        playbackManager.toggleShuffle()
    }

    fun cycleRepeatMode() {
        playbackManager.cycleRepeatMode()
    }

    // Lyrics actions
    fun toggleLyricsView() {
        _showLyricsView.value = !_showLyricsView.value
    }

    fun setLyricsView(show: Boolean) {
        _showLyricsView.value = show
    }

    fun setAutoScrollEnabled(enabled: Boolean) {
        _autoScrollEnabled.value = enabled
    }

    fun adjustManualLyricOffset(deltaMs: Long) {
        val newOffset = _manualLyricOffsetMs.value + deltaMs
        _manualLyricOffsetMs.value = newOffset
        currentSong.value?.let { song ->
            viewModelScope.launch {
                repository.updateLyrics(song.id, song.lyricsLrcContent, song.lyricsIsVerified, newOffset)
            }
        }
    }

    fun resetManualLyricOffset() {
        _manualLyricOffsetMs.value = 0L
        currentSong.value?.let { song ->
            viewModelScope.launch {
                repository.updateLyrics(song.id, song.lyricsLrcContent, song.lyricsIsVerified, 0L)
            }
        }
    }

    fun setLyricFontSize(sizeSp: Float) {
        _lyricFontSizeSp.value = sizeSp.coerceIn(12f, 32f)
    }

    fun importLrcFromUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            try {
                val sb = StringBuilder()
                context.contentResolver.openInputStream(uri)?.use { inputStream ->
                    BufferedReader(InputStreamReader(inputStream)).use { reader ->
                        var line = reader.readLine()
                        while (line != null) {
                            sb.append(line).append("\n")
                            line = reader.readLine()
                        }
                    }
                }
                val content = sb.toString()
                if (content.isNotBlank()) {
                    val parsed = LrcParser.parse(content)
                    _currentLrcDocument.value = parsed
                    currentSong.value?.let { song ->
                        repository.updateLyrics(song.id, content, isVerified = true, offsetMs = 0L)
                    }
                    _statusNotification.value = "Letra LRC importada y sincronizada (${parsed.lines.size} líneas)"
                } else {
                    _statusNotification.value = "El archivo LRC está vacío."
                }
            } catch (e: Exception) {
                _statusNotification.value = "Error al leer archivo LRC: ${e.message}"
            }
        }
    }

    fun saveLyricsContent(lrcText: String, isVerified: Boolean) {
        val parsed = LrcParser.parse(lrcText)
        _currentLrcDocument.value = parsed
        currentSong.value?.let { song ->
            viewModelScope.launch {
                repository.updateLyrics(song.id, lrcText, isVerified, _manualLyricOffsetMs.value)
            }
        }
        _statusNotification.value = if (isVerified) "Letra verificada guardada" else "Transcripción provisional guardada"
    }

    fun clearLyricsForCurrentSong() {
        _currentLrcDocument.value = null
        currentSong.value?.let { song ->
            viewModelScope.launch {
                repository.updateLyrics(song.id, null, isVerified = false, 0L)
            }
        }
        _statusNotification.value = "Letra eliminada de la canción"
    }

    // Experimental voice recognition
    fun startVoiceRecognitionAtCurrentTimestamp() {
        val currentMs = currentPositionMs.value
        speechHelper.startListeningAtTimestamp(currentMs) { line ->
            // Add recognized line to lyrics
            val currentDoc = _currentLrcDocument.value ?: LrcDocument()
            val updatedLines = (currentDoc.lines + line).sortedBy { it.timestampMs }
            val newDoc = currentDoc.copy(lines = updatedLines)
            _currentLrcDocument.value = newDoc

            currentSong.value?.let { song ->
                val serialized = LrcParser.serialize(newDoc)
                viewModelScope.launch {
                    repository.updateLyrics(song.id, serialized, isVerified = false, _manualLyricOffsetMs.value)
                }
            }
        }
    }

    // Song management
    fun importAudioFiles(context: Context, uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val imported = repository.importAudioUris(context, uris)
            _statusNotification.value = "Se importaron ${imported.size} canciones a la biblioteca"
        }
    }

    fun toggleFavorite(song: SongEntity) {
        viewModelScope.launch {
            repository.toggleFavorite(song)
        }
    }

    fun deleteSong(song: SongEntity) {
        viewModelScope.launch {
            repository.deleteSong(song)
            _statusNotification.value = "Elemento eliminado del catálogo"
        }
    }

    fun reclassifySong(song: SongEntity, newContentType: String) {
        viewModelScope.launch {
            repository.updateContentType(song.id, newContentType)
            val label = if (newContentType == "AUDIOBOOK") "Audiolibro" else "Música"
            _statusNotification.value = "\"${song.title}\" clasificado como $label"
        }
    }

    // Playlist management
    fun createPlaylist(name: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.createPlaylist(name)
            _statusNotification.value = "Lista \"${name.trim()}\" creada"
        }
    }

    fun deletePlaylist(playlist: PlaylistEntity) {
        viewModelScope.launch {
            repository.deletePlaylist(playlist)
            if (_selectedPlaylist.value?.id == playlist.id) {
                _selectedPlaylist.value = null
            }
            _statusNotification.value = "Lista eliminada"
        }
    }

    fun addSongToPlaylist(playlistId: Long, songId: Long) {
        viewModelScope.launch {
            repository.addSongToPlaylist(playlistId, songId)
            _statusNotification.value = "Canción agregada a la lista"
        }
    }

    fun removeSongFromPlaylist(playlistId: Long, songId: Long) {
        viewModelScope.launch {
            repository.removeSongFromPlaylist(playlistId, songId)
            _statusNotification.value = "Canción removida de la lista"
        }
    }

    fun selectPlaylist(playlist: PlaylistEntity?) {
        _selectedPlaylist.value = playlist
        if (playlist != null) {
            viewModelScope.launch {
                repository.getSongsForPlaylistFlow(playlist.id).collect { songs ->
                    _playlistSongs.value = songs
                }
            }
        } else {
            _playlistSongs.value = emptyList()
        }
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setFilter(filter: MusicFilterOption) {
        _currentFilter.value = filter
    }

    fun setSort(sort: MusicSortOption) {
        _currentSort.value = sort
    }

    fun clearStatusNotification() {
        _statusNotification.value = null
    }

    // Device scanning operations
    fun startDeviceScan(context: Context) {
        if (_scanProgress.value.isScanning) return
        _scanSummary.value = null
        _scanProgress.value = ScanProgress(isScanning = true)

        scanJob = viewModelScope.launch {
            try {
                val summary = repository.scanAndIndexDeviceMusic(context) { progress ->
                    _scanProgress.value = progress
                }
                _scanProgress.value = ScanProgress(isScanning = false)
                _scanSummary.value = summary
            } catch (e: Exception) {
                _scanProgress.value = ScanProgress(isScanning = false)
                _statusNotification.value = "Error durante el escaneo: ${e.message}"
            }
        }
    }

    fun cancelDeviceScan() {
        scanJob?.cancel()
        scanJob = null
        val currentProg = _scanProgress.value
        _scanProgress.value = currentProg.copy(isScanning = false)
        _statusNotification.value = "Escaneo cancelado por el usuario"
    }

    fun dismissScanSummary() {
        _scanSummary.value = null
    }

    override fun onCleared() {
        super.onCleared()
        playbackManager.release()
        speechHelper.release()
    }
}
