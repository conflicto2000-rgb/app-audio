package com.example.data.music

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.data.db.PlaylistDao
import com.example.data.db.SongDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class MusicRepository(
    private val songDao: SongDao,
    private val playlistDao: PlaylistDao
) {

    val allSongs: Flow<List<SongEntity>> = songDao.getAllSongsFlow()
    val audiobooks: Flow<List<SongEntity>> = songDao.getAudiobooksFlow()
    val musicSongs: Flow<List<SongEntity>> = songDao.getMusicFlow()
    val favoriteSongs: Flow<List<SongEntity>> = songDao.getFavoriteSongsFlow()
    val recentSongs: Flow<List<SongEntity>> = songDao.getRecentSongsFlow()
    val allPlaylists: Flow<List<PlaylistEntity>> = playlistDao.getAllPlaylistsFlow()

    suspend fun updateContentType(songId: Long, newType: String) = withContext(Dispatchers.IO) {
        songDao.updateContentType(songId, newType)
    }

    suspend fun isSongFileAccessible(context: Context, song: SongEntity): Boolean = withContext(Dispatchers.IO) {
        try {
            if (song.uriString.startsWith("android.resource://")) return@withContext true
            val uri = Uri.parse(song.uriString)
            if (uri.scheme == "content") {
                context.contentResolver.openFileDescriptor(uri, "r")?.use { true } ?: false
            } else if (uri.scheme == "file" || uri.path != null) {
                val f = java.io.File(uri.path ?: song.uriString)
                f.exists() && f.canRead()
            } else {
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    suspend fun getSongById(id: Long): SongEntity? = withContext(Dispatchers.IO) {
        songDao.getSongById(id)
    }

    suspend fun getLastPlayedSong(): SongEntity? = withContext(Dispatchers.IO) {
        songDao.getLastPlayedSong()
    }

    suspend fun scanAndIndexDeviceMusic(
        context: Context,
        onProgress: (ScanProgress) -> Unit
    ): ScanResultSummary = withContext(Dispatchers.IO) {
        val existing = songDao.getAllSongs()
        val summary = MediaStoreAudioScanner.scanDeviceAudio(context, existing, onProgress)
        if (summary.newSongs.isNotEmpty()) {
            songDao.insertSongs(summary.newSongs)
        }
        summary
    }

    suspend fun importAudioUris(context: Context, uris: List<Uri>): List<SongEntity> = withContext(Dispatchers.IO) {
        val importedList = mutableListOf<SongEntity>()

        for (uri in uris) {
            // Attempt to take persistable URI permission for internal or SD Card SAF files
            try {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {}

            val existing = songDao.getSongByUri(uri.toString())
            if (existing != null) {
                importedList.add(existing)
                continue
            }

            val meta = AudioMetadataHelper.extractMetadata(context, uri)
            val newSong = SongEntity(
                title = meta.title,
                artist = meta.artist,
                album = meta.album,
                durationMs = meta.durationMs,
                uriString = uri.toString(),
                coverPath = meta.coverPath,
                fileSizeBytes = meta.fileSizeBytes,
                dateAdded = System.currentTimeMillis()
            )

            val id = songDao.insertSong(newSong)
            importedList.add(newSong.copy(id = id))
        }

        importedList
    }

    suspend fun toggleFavorite(song: SongEntity) = withContext(Dispatchers.IO) {
        val updated = !song.isFavorite
        songDao.updateFavorite(song.id, updated)
    }

    suspend fun updatePlaybackPosition(songId: Long, positionMs: Long) = withContext(Dispatchers.IO) {
        songDao.updatePlaybackPosition(songId, System.currentTimeMillis(), positionMs)
    }

    suspend fun updateLyrics(
        songId: Long,
        lrcContent: String?,
        isVerified: Boolean,
        offsetMs: Long = 0L
    ) = withContext(Dispatchers.IO) {
        songDao.updateLyrics(songId, lrcContent, isVerified, offsetMs)
    }

    suspend fun deleteSong(song: SongEntity) = withContext(Dispatchers.IO) {
        songDao.deleteSong(song)
    }

    suspend fun createPlaylist(name: String): Long = withContext(Dispatchers.IO) {
        playlistDao.insertPlaylist(PlaylistEntity(name = name.trim()))
    }

    suspend fun deletePlaylist(playlist: PlaylistEntity) = withContext(Dispatchers.IO) {
        playlistDao.deletePlaylist(playlist)
    }

    suspend fun addSongToPlaylist(playlistId: Long, songId: Long) = withContext(Dispatchers.IO) {
        val count = playlistDao.getSongCountInPlaylist(playlistId)
        playlistDao.addSongToPlaylist(PlaylistSongCrossRef(playlistId, songId, orderIndex = count))
    }

    suspend fun removeSongFromPlaylist(playlistId: Long, songId: Long) = withContext(Dispatchers.IO) {
        playlistDao.removeSongFromPlaylist(playlistId, songId)
    }

    fun getSongsForPlaylistFlow(playlistId: Long): Flow<List<SongEntity>> {
        return playlistDao.getSongsForPlaylistFlow(playlistId)
    }

    suspend fun checkAndSeedInitialSongs() = withContext(Dispatchers.IO) {
        if (songDao.getSongCount() == 0) {
            // Seed sample tracks with full synchronized LRC lyrics
            val sampleLyrics1 = """
                [ti:Cyber Pulse]
                [ar:Eskeler & Synthwave]
                [al:Futuristic Echoes]
                [offset:0]
                [00:00.00] (Instrumental sintético futurista)
                [00:05.00] Luces de neón en la ciudad silenciosa
                [00:10.50] Señales cuánticas viajan por la red
                [00:16.00] Ecos del mañana resonando en el pulso
                [00:22.50] Despertando la memoria de los bytes
                [00:28.00] Frecuencias cian cruzando el horizonte
                [00:34.50] La música fluye en un bucle sin fin
                [00:40.00] (Solo de sintetizador espacial)
                [00:48.00] Transmisión completada con éxito
            """.trimIndent()

            val sampleLyrics2 = """
                [ti:Medianoche Cuántica]
                [ar:AudioBook Reader Soundscape]
                [al:Ambientes Nocturnos]
                [offset:0]
                [00:00.00] (Resonancia armónica inicial)
                [00:06.00] El reloj digital marca las doce
                [00:12.00] Páginas de libros y notas flotando
                [00:18.50] Sincronía perfecta entre voz y melodía
                [00:25.00] Calma profunda para leer y soñar
                [00:32.00] El algoritmo reposa en paz
            """.trimIndent()

            val sampleSong1 = SongEntity(
                title = "Cyber Pulse",
                artist = "Eskeler & Synthwave",
                album = "Futuristic Echoes",
                durationMs = 54000L,
                uriString = "android.resource://com.example/raw/sample_cyber_pulse",
                lyricsLrcContent = sampleLyrics1,
                lyricsIsVerified = true,
                isFavorite = true,
                dateAdded = System.currentTimeMillis() - 86400000L
            )

            val sampleSong2 = SongEntity(
                title = "Medianoche Cuántica",
                artist = "AudioBook Reader Soundscape",
                album = "Ambientes Nocturnos",
                durationMs = 38000L,
                uriString = "android.resource://com.example/raw/sample_quantum_midnight",
                lyricsLrcContent = sampleLyrics2,
                lyricsIsVerified = true,
                isFavorite = false,
                dateAdded = System.currentTimeMillis() - 43200000L
            )

            val sampleSong3 = SongEntity(
                title = "Nebula Ambient (Sin letra)",
                artist = "Synthesizer Lab",
                album = "Deep Space",
                durationMs = 45000L,
                uriString = "android.resource://com.example/raw/sample_nebula_ambient",
                lyricsLrcContent = null,
                lyricsIsVerified = false,
                isFavorite = false,
                dateAdded = System.currentTimeMillis()
            )

            val id1 = songDao.insertSong(sampleSong1)
            val id2 = songDao.insertSong(sampleSong2)
            val id3 = songDao.insertSong(sampleSong3)

            val playlistId = playlistDao.insertPlaylist(PlaylistEntity(name = "Favoritos del Futuro"))
            playlistDao.addSongToPlaylist(PlaylistSongCrossRef(playlistId, id1, 0))
            playlistDao.addSongToPlaylist(PlaylistSongCrossRef(playlistId, id2, 1))
        }
    }
}
