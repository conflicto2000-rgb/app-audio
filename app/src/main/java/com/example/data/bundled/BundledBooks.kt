package com.example.data.bundled

import android.content.Context
import com.example.R
import com.example.data.model.Book
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

data class BundledBookSpec(
    val title: String,
    val subtitle: String,
    val author: String,
    val volumeNumber: Int,
    val assetFileName: String,
    val pageCount: Int,
    val fileSizeBytes: Long,
    val coverDrawableRes: Int
)

object BundledBooks {
    private const val ASSETS_BOOKS_DIR = "books"
    private const val INTERNAL_BOOKS_DIR = "books"

    fun getAllSpecs(): List<BundledBookSpec> = listOf(
        BundledBookSpec(
            title = "Filosofía Oculta — Volumen 1",
            subtitle = "La Magia Natural",
            author = "Cornelio Agrippa",
            volumeNumber = 1,
            assetFileName = "Filosofia Oculta Volumen 1.pdf",
            pageCount = 114,
            fileSizeBytes = 749217L,
            coverDrawableRes = R.drawable.img_cover_filosofia_vol_1
        ),
        BundledBookSpec(
            title = "Filosofía Oculta — Volumen 2",
            subtitle = "La Magia Celeste",
            author = "Cornelio Agrippa",
            volumeNumber = 2,
            assetFileName = "Filosofia Oculta Volumen 2.pdf",
            pageCount = 129,
            fileSizeBytes = 1219010L,
            coverDrawableRes = R.drawable.img_cover_filosofia_vol_2
        ),
        BundledBookSpec(
            title = "Filosofía Oculta — Volumen 3",
            subtitle = "La Magia Ceremonial",
            author = "Cornelio Agrippa",
            volumeNumber = 3,
            assetFileName = "Filosofia Oculta Volumen 3.pdf",
            pageCount = 161,
            fileSizeBytes = 1143160L,
            coverDrawableRes = R.drawable.img_cover_filosofia_vol_3
        )
    )

    fun specForAsset(assetFileName: String?): BundledBookSpec? {
        if (assetFileName.isNullOrBlank()) return null
        return getAllSpecs().firstOrNull { it.assetFileName == assetFileName }
    }

    fun subtitleFor(book: Book): String? {
        if (!book.isBundled) return null
        return specForAsset(book.assetFileName)?.subtitle
    }

    fun targetFile(context: Context, assetFileName: String): File {
        val booksDir = File(context.filesDir, INTERNAL_BOOKS_DIR)
        if (!booksDir.exists()) {
            booksDir.mkdirs()
        }
        return File(booksDir, assetFileName)
    }

    /**
     * Copies the bundled PDF from assets/books/ to context.filesDir/books/ idempotently.
     * Avoids re-copying when the destination file already exists with the expected size.
     */
    suspend fun ensureAssetCopiedToInternalStorage(
        context: Context,
        spec: BundledBookSpec
    ): File = withContext(Dispatchers.IO) {
        val destFile = targetFile(context, spec.assetFileName)
        if (destFile.exists() && destFile.length() == spec.fileSizeBytes && spec.fileSizeBytes > 0L) {
            return@withContext destFile
        }
        if (destFile.exists() && destFile.length() > 0L && spec.fileSizeBytes <= 0L) {
            return@withContext destFile
        }

        val tempFile = File(destFile.parentFile, "${spec.assetFileName}.tmp")
        try {
            if (tempFile.exists()) {
                tempFile.delete()
            }
            val assetPath = "$ASSETS_BOOKS_DIR/${spec.assetFileName}"
            context.assets.open(assetPath).use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE * 4)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                    }
                    output.flush()
                }
            }
            if (destFile.exists()) {
                destFile.delete()
            }
            if (!tempFile.renameTo(destFile)) {
                tempFile.copyTo(destFile, overwrite = true)
                tempFile.delete()
            }
        } catch (e: Exception) {
            if (tempFile.exists()) {
                tempFile.delete()
            }
            throw e
        }
        destFile
    }

    fun toBookEntity(spec: BundledBookSpec, localFilePath: String, nowMs: Long = System.currentTimeMillis()): Book {
        return Book(
            id = 0L,
            title = spec.title,
            author = spec.author,
            filePath = localFilePath,
            coverPath = null,
            coverDrawableRes = spec.coverDrawableRes,
            totalPages = spec.pageCount,
            totalParagraphs = 0,
            currentParagraphIndex = 0,
            currentPage = 1,
            progressPercent = 0f,
            isFavorite = false,
            lastReadTimestamp = 0L,
            createdAt = nowMs + spec.volumeNumber,
            fileSizeBytes = spec.fileSizeBytes,
            isOcrProcessed = false,
            hasLowConfidencePages = false,
            ocrPageCount = 0,
            digitalPageCount = 0,
            isBundled = true,
            volumeNumber = spec.volumeNumber,
            assetFileName = spec.assetFileName,
            savedSpeechRate = null
        )
    }
}
