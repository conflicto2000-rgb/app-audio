package com.example.data.music

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "songs")
data class SongEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val title: String,
    val artist: String,
    val album: String = "",
    val durationMs: Long = 0L,
    val uriString: String,
    val coverPath: String? = null,
    val isFavorite: Boolean = false,
    val lastPlayedTimestamp: Long = 0L,
    val lastPositionMs: Long = 0L,
    val lyricsLrcContent: String? = null,
    val lyricsIsVerified: Boolean = false,
    val lyricsOffsetMs: Long = 0L,
    val dateAdded: Long = System.currentTimeMillis(),
    val fileSizeBytes: Long = 0L,
    val contentType: String = "MUSIC" // "MUSIC" or "AUDIOBOOK"
)

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "playlist_song_cross_ref",
    primaryKeys = ["playlistId", "songId"],
    foreignKeys = [
        ForeignKey(
            entity = PlaylistEntity::class,
            parentColumns = ["id"],
            childColumns = ["playlistId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = SongEntity::class,
            parentColumns = ["id"],
            childColumns = ["songId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["playlistId"]), Index(value = ["songId"])]
)
data class PlaylistSongCrossRef(
    val playlistId: Long,
    val songId: Long,
    val orderIndex: Int = 0
)

enum class RepeatMode {
    OFF, ALL, ONE
}

enum class MusicSortOption {
    RECENT, TITLE, ARTIST, DURATION
}

enum class MusicFilterOption {
    ALL, FAVORITES, WITH_LYRICS
}
