package com.example.data.music

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.io.FileOutputStream

data class ExtractedAudioMetadata(
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val coverPath: String?,
    val fileSizeBytes: Long
)

object AudioMetadataHelper {

    /**
     * Extracts tags (Title, Artist, Album, Duration, Embedded Artwork) from an audio URI
     * using MediaMetadataRetriever and SAF document details.
     */
    fun extractMetadata(context: Context, uri: Uri): ExtractedAudioMetadata {
        var rawFileName = "audio.mp3"
        var fileSize = 0L

        try {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (cursor.moveToFirst()) {
                    if (nameIndex != -1) {
                        rawFileName = cursor.getString(nameIndex) ?: "audio.mp3"
                    }
                    if (sizeIndex != -1) {
                        fileSize = cursor.getLong(sizeIndex)
                    }
                }
            }
        } catch (_: Exception) {}

        var metaTitle: String? = null
        var metaArtist: String? = null
        var metaAlbum: String? = null
        var metaDuration = 0L
        var coverFilePath: String? = null

        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            metaTitle = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
            metaArtist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
            metaAlbum = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
            val durationStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            metaDuration = durationStr?.toLongOrNull() ?: 0L

            val picBytes = retriever.embeddedPicture
            if (picBytes != null && picBytes.isNotEmpty()) {
                val coversDir = File(context.cacheDir, "music_covers").apply { mkdirs() }
                val coverFile = File(coversDir, "cover_${uri.toString().hashCode()}.jpg")
                FileOutputStream(coverFile).use { fos ->
                    fos.write(picBytes)
                }
                coverFilePath = coverFile.absolutePath
            }
        } catch (_: Exception) {
            // Some formats might not be readable by MediaMetadataRetriever
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {}
        }

        // Clean up fallback from file name
        val cleanFileName = rawFileName
            .substringBeforeLast(".")
            .replace("_", " ")
            .trim()

        val finalTitle: String
        val finalArtist: String

        if (!metaTitle.isNullOrBlank()) {
            finalTitle = metaTitle.trim()
            finalArtist = if (!metaArtist.isNullOrBlank()) metaArtist.trim() else "Artista desconocido"
        } else {
            // Attempt to split "Artist - Title" pattern if present in filename
            if (cleanFileName.contains(" - ")) {
                val parts = cleanFileName.split(" - ", limit = 2)
                finalArtist = parts[0].trim()
                finalTitle = parts[1].trim()
            } else {
                finalTitle = cleanFileName.ifBlank { "Canción sin título" }
                finalArtist = if (!metaArtist.isNullOrBlank()) metaArtist.trim() else "Artista desconocido"
            }
        }

        val finalAlbum = if (!metaAlbum.isNullOrBlank()) metaAlbum.trim() else "Álbum desconocido"

        return ExtractedAudioMetadata(
            title = finalTitle,
            artist = finalArtist,
            album = finalAlbum,
            durationMs = metaDuration,
            coverPath = coverFilePath,
            fileSizeBytes = fileSize
        )
    }
}
