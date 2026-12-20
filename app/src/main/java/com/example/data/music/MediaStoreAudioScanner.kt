package com.example.data.music

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File

data class ScanProgress(
    val isScanning: Boolean = false,
    val totalFound: Int = 0,
    val addedCount: Int = 0,
    val skippedCount: Int = 0,
    val duplicateCount: Int = 0,
    val currentFileName: String? = null,
    val progressPercent: Float = 0f
)

data class ScanResultSummary(
    val totalFound: Int,
    val addedCount: Int,
    val skippedCount: Int,
    val duplicateCount: Int,
    val newSongs: List<SongEntity>
)

object MediaStoreAudioScanner {

    private val SUPPORTED_EXTENSIONS = setOf(
        "mp3", "m4a", "aac", "flac", "wav", "ogg", "opus", "wma"
    )

    private val SUPPORTED_MIME_TYPES = setOf(
        "audio/mpeg",
        "audio/mp3",
        "audio/mp4",
        "audio/m4a",
        "audio/aac",
        "audio/flac",
        "audio/x-wav",
        "audio/wav",
        "audio/ogg",
        "application/ogg",
        "audio/x-matroska",
        "audio/opus"
    )

    const val MIN_DURATION_MS = 15000L // 15 seconds: ignore notification and UI sounds
    const val MIN_FILE_SIZE_BYTES = 50 * 1024L // 50 KB

    /**
     * Scans MediaStore for audio files, filtering out ringtones/notifications/short noises,
     * and returns validated SongEntity objects while detecting duplicates.
     */
    suspend fun scanDeviceAudio(
        context: Context,
        existingSongs: List<SongEntity>,
        onProgress: (ScanProgress) -> Unit
    ): ScanResultSummary {
        val contentResolver = context.contentResolver
        val newSongs = mutableListOf<SongEntity>()

        var totalFound = 0
        var skippedCount = 0
        var duplicateCount = 0

        val existingUriSet = existingSongs.map { it.uriString }.toHashSet()
        val existingTitleArtistMap = existingSongs.map {
            "${it.title.trim().lowercase()}|${it.artist.trim().lowercase()}"
        }.toHashSet()

        val collectionUri: Uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.MIME_TYPE,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.IS_MUSIC,
            MediaStore.Audio.Media.ALBUM_ID
        )

        // Query songs that are marked as music or have duration >= 15 seconds
        val selection = "${MediaStore.Audio.Media.DURATION} >= ?"
        val selectionArgs = arrayOf(MIN_DURATION_MS.toString())
        val sortOrder = "${MediaStore.Audio.Media.DATE_ADDED} DESC"

        try {
            contentResolver.query(
                collectionUri,
                projection,
                selection,
                selectionArgs,
                sortOrder
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndex(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndex(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM)
                val durationCol = cursor.getColumnIndex(MediaStore.Audio.Media.DURATION)
                val mimeCol = cursor.getColumnIndex(MediaStore.Audio.Media.MIME_TYPE)
                val sizeCol = cursor.getColumnIndex(MediaStore.Audio.Media.SIZE)
                val nameCol = cursor.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)
                val isMusicCol = cursor.getColumnIndex(MediaStore.Audio.Media.IS_MUSIC)
                val albumIdCol = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM_ID)

                val totalCursorCount = cursor.count

                while (cursor.moveToNext()) {
                    currentCoroutineContext().ensureActive()

                    totalFound++

                    val id = if (idCol != -1) cursor.getLong(idCol) else -1L
                    val rawTitle = if (titleCol != -1) cursor.getString(titleCol) else null
                    val rawArtist = if (artistCol != -1) cursor.getString(artistCol) else null
                    val rawAlbum = if (albumCol != -1) cursor.getString(albumCol) else null
                    val duration = if (durationCol != -1) cursor.getLong(durationCol) else 0L
                    val mimeType = if (mimeCol != -1) cursor.getString(mimeCol) else null
                    val sizeBytes = if (sizeCol != -1) cursor.getLong(sizeCol) else 0L
                    val displayName = if (nameCol != -1) cursor.getString(nameCol) ?: "audio.mp3" else "audio.mp3"
                    val isMusicFlag = if (isMusicCol != -1) cursor.getInt(isMusicCol) else 1
                    val albumId = if (albumIdCol != -1) cursor.getLong(albumIdCol) else -1L

                    // 1. Validation checks
                    if (id == -1L || sizeBytes < MIN_FILE_SIZE_BYTES || duration < MIN_DURATION_MS) {
                        skippedCount++
                        continue
                    }

                    // Check supported extension or mime type
                    val ext = displayName.substringAfterLast(".", "").lowercase()
                    val isExtSupported = SUPPORTED_EXTENSIONS.contains(ext)
                    val isMimeSupported = mimeType != null && SUPPORTED_MIME_TYPES.contains(mimeType.lowercase())

                    if (!isExtSupported && !isMimeSupported) {
                        skippedCount++
                        continue
                    }

                    // Check if MediaStore explicitly flagged as non-music when isMusic flag is available
                    if (isMusicCol != -1 && isMusicFlag == 0 && !isExtSupported) {
                        skippedCount++
                        continue
                    }

                    val songContentUri = ContentUris.withAppendedId(collectionUri, id)
                    val songUriString = songContentUri.toString()

                    // Clean titles
                    val cleanFileName = displayName.substringBeforeLast(".").replace("_", " ").trim()
                    val finalTitle = if (!rawTitle.isNullOrBlank() && rawTitle != "<unknown>") {
                        rawTitle.trim()
                    } else if (cleanFileName.contains(" - ")) {
                        cleanFileName.split(" - ", limit = 2)[1].trim()
                    } else {
                        cleanFileName.ifBlank { "Canción sin título" }
                    }

                    val finalArtist = if (!rawArtist.isNullOrBlank() && rawArtist != "<unknown>") {
                        rawArtist.trim()
                    } else if (cleanFileName.contains(" - ")) {
                        cleanFileName.split(" - ", limit = 2)[0].trim()
                    } else {
                        "Artista desconocido"
                    }

                    val finalAlbum = if (!rawAlbum.isNullOrBlank() && rawAlbum != "<unknown>") {
                        rawAlbum.trim()
                    } else {
                        "Álbum desconocido"
                    }

                    // 2. Duplicate detection
                    val titleArtistKey = "${finalTitle.lowercase()}|${finalArtist.lowercase()}"
                    if (existingUriSet.contains(songUriString) || existingTitleArtistMap.contains(titleArtistKey)) {
                        duplicateCount++
                        continue
                    }

                    // Album artwork reference
                    var coverPath: String? = null
                    if (albumId != -1L) {
                        try {
                            val albumArtUri = ContentUris.withAppendedId(
                                Uri.parse("content://media/external/audio/albumart"),
                                albumId
                            )
                            coverPath = albumArtUri.toString()
                        } catch (_: Exception) {}
                    }

                    // Intelligent classification: Audiobooks vs Music
                    val isLikelyAudiobook = duration >= 900_000L || // 15+ minutes
                        finalTitle.contains("audiolibro", ignoreCase = true) ||
                        finalTitle.contains("audiobook", ignoreCase = true) ||
                        finalTitle.contains("capítulo", ignoreCase = true) ||
                        finalTitle.contains("capitulo", ignoreCase = true) ||
                        finalTitle.contains("chapter", ignoreCase = true) ||
                        finalAlbum.contains("audiolibro", ignoreCase = true) ||
                        finalAlbum.contains("audiobook", ignoreCase = true) ||
                        displayName.contains("audiolibro", ignoreCase = true) ||
                        displayName.contains("audiobook", ignoreCase = true)

                    val detectedContentType = if (isLikelyAudiobook) "AUDIOBOOK" else "MUSIC"

                    val newSong = SongEntity(
                        title = finalTitle,
                        artist = finalArtist,
                        album = finalAlbum,
                        durationMs = duration,
                        uriString = songUriString,
                        coverPath = coverPath,
                        fileSizeBytes = sizeBytes,
                        dateAdded = System.currentTimeMillis(),
                        contentType = detectedContentType
                    )

                    newSongs.add(newSong)
                    existingUriSet.add(songUriString)
                    existingTitleArtistMap.add(titleArtistKey)

                    // Report progress
                    val currentProgress = if (totalCursorCount > 0) totalFound.toFloat() / totalCursorCount.toFloat() else 0f
                    onProgress(
                        ScanProgress(
                            isScanning = true,
                            totalFound = totalFound,
                            addedCount = newSongs.size,
                            skippedCount = skippedCount,
                            duplicateCount = duplicateCount,
                            currentFileName = displayName,
                            progressPercent = currentProgress.coerceIn(0f, 1f)
                        )
                    )
                }
            }
        } catch (e: Exception) {
            // Permission or cursor query error handled
        }

        return ScanResultSummary(
            totalFound = totalFound,
            addedCount = newSongs.size,
            skippedCount = skippedCount,
            duplicateCount = duplicateCount,
            newSongs = newSongs
        )
    }
}
