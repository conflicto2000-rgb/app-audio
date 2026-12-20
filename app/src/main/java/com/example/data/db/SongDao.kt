package com.example.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.music.SongEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SongDao {

    @Query("SELECT * FROM songs ORDER BY dateAdded DESC")
    fun getAllSongsFlow(): Flow<List<SongEntity>>

    @Query("SELECT * FROM songs ORDER BY dateAdded DESC")
    suspend fun getAllSongs(): List<SongEntity>

    @Query("SELECT * FROM songs WHERE id = :id LIMIT 1")
    suspend fun getSongById(id: Long): SongEntity?

    @Query("SELECT * FROM songs WHERE uriString = :uriString LIMIT 1")
    suspend fun getSongByUri(uriString: String): SongEntity?

    @Query("SELECT * FROM songs WHERE isFavorite = 1 ORDER BY dateAdded DESC")
    fun getFavoriteSongsFlow(): Flow<List<SongEntity>>

    @Query("SELECT * FROM songs WHERE lastPlayedTimestamp > 0 ORDER BY lastPlayedTimestamp DESC LIMIT :limit")
    fun getRecentSongsFlow(limit: Int = 20): Flow<List<SongEntity>>

    @Query("SELECT * FROM songs WHERE lastPlayedTimestamp > 0 ORDER BY lastPlayedTimestamp DESC LIMIT 1")
    suspend fun getLastPlayedSong(): SongEntity?

    @Query("SELECT * FROM songs WHERE contentType = 'AUDIOBOOK' ORDER BY lastPlayedTimestamp DESC")
    fun getAudiobooksFlow(): Flow<List<SongEntity>>

    @Query("SELECT * FROM songs WHERE contentType != 'AUDIOBOOK' ORDER BY dateAdded DESC")
    fun getMusicFlow(): Flow<List<SongEntity>>

    @Query("UPDATE songs SET contentType = :contentType WHERE id = :id")
    suspend fun updateContentType(id: Long, contentType: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSong(song: SongEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSongs(songs: List<SongEntity>): List<Long>

    @Update
    suspend fun updateSong(song: SongEntity)

    @Delete
    suspend fun deleteSong(song: SongEntity)

    @Query("UPDATE songs SET isFavorite = :isFavorite WHERE id = :id")
    suspend fun updateFavorite(id: Long, isFavorite: Boolean)

    @Query("UPDATE songs SET lastPlayedTimestamp = :timestamp, lastPositionMs = :positionMs WHERE id = :id")
    suspend fun updatePlaybackPosition(id: Long, timestamp: Long, positionMs: Long)

    @Query("UPDATE songs SET lyricsLrcContent = :lrcContent, lyricsIsVerified = :isVerified, lyricsOffsetMs = :offsetMs WHERE id = :id")
    suspend fun updateLyrics(id: Long, lrcContent: String?, isVerified: Boolean, offsetMs: Long)

    @Query("SELECT COUNT(*) FROM songs")
    suspend fun getSongCount(): Int
}
