package com.example.data.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.documentfile.provider.DocumentFile
import com.example.data.model.Book
import com.example.data.model.ScannedFolderEntity
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.FileOutputStream

data class PdfScanProgress(
    val isScanning: Boolean = false,
    val scannedFilesCount: Int = 0,
    val newPdfsFound: Int = 0,
    val currentFileName: String? = null,
    val currentFolderDisplayName: String? = null
)

data class PdfScanSummary(
    val totalPdfsScanned: Int,
    val newBooksAdded: Int,
    val duplicateOrExistingCount: Int,
    val errorCount: Int,
    val newBooks: List<Book>
)

data class ScannedPdfDocument(
    val uri: Uri,
    val fileName: String,
    val relativePath: String,
    val sizeBytes: Long,
    val lastModified: Long,
    val folderDisplayName: String,
    val isAlreadyInLibrary: Boolean = false,
    val existingBookId: Long? = null
)

object PdfFolderScanner {

    private const val TAG = "PdfFolderScanner"
    private const val MAX_SUBFOLDER_DEPTH = 5

    /**
     * Discovers PDF files inside an authorized SAF folder tree (internal storage or SD card)
     * without extracting page contents or creating duplicates. Marks documents that already exist
     * in the local library so the UI can show "Abrir PDF" / "Escuchar" or skip re-importing.
     */
    suspend fun discoverPdfsInFolder(
        context: Context,
        folderUri: Uri,
        folderDisplayName: String,
        existingBooks: List<Book>,
        alreadyDiscoveredUris: Set<String> = emptySet(),
        onProgress: (scannedEntries: Int, pdfsFound: Int, currentName: String) -> Unit = { _, _, _ -> }
    ): List<ScannedPdfDocument> {
        val rootDoc = try {
            DocumentFile.fromTreeUri(context, folderUri)
        } catch (e: Exception) {
            Log.e(TAG, "Cannot access tree URI $folderUri: ${e.message}")
            return emptyList()
        } ?: return emptyList()

        val existingByPath = existingBooks.associateBy { it.filePath }
        val existingByTitleAndSize = existingBooks.associateBy {
            "${it.title.trim().lowercase()}|${it.fileSizeBytes}"
        }
        val existingByTitle = existingBooks.associateBy { it.title.trim().lowercase() }
        val seenUris = alreadyDiscoveredUris.toHashSet()

        val discovered = mutableListOf<ScannedPdfDocument>()
        var scannedCounter = 0

        suspend fun traverse(dir: DocumentFile, depth: Int, relPath: String) {
            currentCoroutineContext().ensureActive()
            if (depth > MAX_SUBFOLDER_DEPTH) return

            val files = try {
                dir.listFiles()
            } catch (e: Exception) {
                Log.w(TAG, "Failed to list files in ${dir.name}: ${e.message}")
                emptyArray<DocumentFile>()
            }

            for (file in files) {
                currentCoroutineContext().ensureActive()
                scannedCounter++
                val name = file.name ?: "documento.pdf"

                val isDir = try { file.isDirectory } catch (_: Exception) { false }
                val isFile = try { file.isFile } catch (_: Exception) { false }

                if (isDir) {
                    val nextRel = if (relPath.isBlank()) name else "$relPath/$name"
                    traverse(file, depth + 1, nextRel)
                } else if (isFile && isPdfFile(file, name)) {
                    val uriStr = file.uri.toString()
                    if (!seenUris.add(uriStr)) {
                        continue
                    }

                    val sizeBytes = try { file.length() } catch (_: Exception) { 0L }
                    val lastMod = try { file.lastModified() } catch (_: Exception) { 0L }
                    val cleanTitle = cleanPdfTitle(name).lowercase()

                    val existingBook = existingByPath[uriStr]
                        ?: if (sizeBytes > 0L) existingByTitleAndSize["$cleanTitle|$sizeBytes"] else null
                        ?: existingByTitle[cleanTitle]

                    val displayPath = if (relPath.isBlank()) folderDisplayName else "$folderDisplayName/$relPath"
                    discovered.add(
                        ScannedPdfDocument(
                            uri = file.uri,
                            fileName = name,
                            relativePath = displayPath,
                            sizeBytes = sizeBytes,
                            lastModified = lastMod,
                            folderDisplayName = folderDisplayName,
                            isAlreadyInLibrary = existingBook != null,
                            existingBookId = existingBook?.id
                        )
                    )
                    onProgress(scannedCounter, discovered.size, name)
                }
            }
        }

        traverse(rootDoc, 0, "")
        return discovered
    }

    /**
     * Traverses authorized folder tree via Storage Access Framework (SAF) DocumentFile,
     * discovering PDFs and extracting metadata + page 0 thumbnails non-destructively.
     */
    suspend fun scanFolder(
        context: Context,
        folderUri: Uri,
        existingBooks: List<Book>,
        onProgress: (scanned: Int, newFound: Int, fileName: String) -> Unit
    ): List<Book> {
        val rootDoc = try {
            DocumentFile.fromTreeUri(context, folderUri)
        } catch (e: Exception) {
            Log.e(TAG, "Cannot access tree URI $folderUri: ${e.message}")
            return emptyList()
        } ?: return emptyList()

        val existingPaths = existingBooks.map { it.filePath }.toHashSet()
        val existingTitles = existingBooks.map { it.title.trim().lowercase() }.toHashSet()

        val discoveredBooks = mutableListOf<Book>()
        var scannedCounter = 0

        suspend fun traverse(dir: DocumentFile, depth: Int) {
            currentCoroutineContext().ensureActive()
            if (depth > MAX_SUBFOLDER_DEPTH) return

            val files = try {
                dir.listFiles()
            } catch (e: Exception) {
                Log.w(TAG, "Failed to list files in ${dir.name}: ${e.message}")
                emptyArray<DocumentFile>()
            }

            for (file in files) {
                currentCoroutineContext().ensureActive()
                scannedCounter++
                val name = file.name ?: "documento.pdf"

                if (file.isDirectory) {
                    traverse(file, depth + 1)
                } else if (file.isFile && isPdfFile(file, name)) {
                    val uriString = file.uri.toString()
                    val cleanTitle = cleanPdfTitle(name)

                    // Skip duplicate if already in library
                    if (existingPaths.contains(uriString) || existingTitles.contains(cleanTitle.lowercase())) {
                        continue
                    }

                    onProgress(scannedCounter, discoveredBooks.size + 1, name)

                    // Extract metadata & cover
                    val book = extractPdfQuickMetadata(context, file.uri, name, file.length())
                    discoveredBooks.add(book)
                    existingPaths.add(uriString)
                    existingTitles.add(cleanTitle.lowercase())
                }
            }
        }

        traverse(rootDoc, 0)
        return discoveredBooks
    }

    private fun isPdfFile(file: DocumentFile, name: String): Boolean {
        val type = file.type
        val isPdfMime = type != null && type.equals("application/pdf", ignoreCase = true)
        val isPdfExt = name.endsWith(".pdf", ignoreCase = true)
        return isPdfMime || isPdfExt
    }

    fun cleanPdfTitle(fileName: String): String {
        val withoutExt = if (fileName.endsWith(".pdf", ignoreCase = true)) {
            fileName.dropLast(4)
        } else {
            fileName
        }
        return withoutExt
            .replace("_", " ")
            .replace("-", " ")
            .trim()
            .ifBlank { "Libro PDF" }
    }

    /**
     * Extracts quick metadata (page count, size, first page thumbnail) without heavy text extraction.
     * Keeps startup scan light, responsive, and robust against corrupt or encrypted PDFs.
     */
    fun extractPdfQuickMetadata(
        context: Context,
        pdfUri: Uri,
        fileName: String,
        fileSizeBytes: Long
    ): Book {
        var pageCount = 1
        var coverPath: String? = null
        val cleanTitle = cleanPdfTitle(fileName)

        var pfd: ParcelFileDescriptor? = null
        var renderer: PdfRenderer? = null

        try {
            pfd = context.contentResolver.openFileDescriptor(pdfUri, "r")
            if (pfd != null) {
                renderer = PdfRenderer(pfd)
                pageCount = renderer.pageCount.coerceAtLeast(1)

                // Render first page as thumbnail cover
                if (pageCount > 0) {
                    val page = renderer.openPage(0)
                    val width = (page.width / 2).coerceIn(160, 360)
                    val height = (page.height / 2).coerceIn(220, 500)
                    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    page.close()

                    val coversDir = File(context.cacheDir, "pdf_covers").apply { mkdirs() }
                    val coverFile = File(coversDir, "cover_${pdfUri.toString().hashCode()}.jpg")
                    FileOutputStream(coverFile).use { fos ->
                        bmp.compress(Bitmap.CompressFormat.JPEG, 85, fos)
                    }
                    bmp.recycle()
                    coverPath = coverFile.absolutePath
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Quick metadata extraction warning for $fileName: ${e.message}")
        } finally {
            try {
                renderer?.close()
                pfd?.close()
            } catch (_: Exception) {}
        }

        return Book(
            title = cleanTitle,
            author = "Documento local",
            filePath = pdfUri.toString(),
            coverPath = coverPath,
            totalPages = pageCount,
            totalParagraphs = 0,
            currentPage = 1,
            currentParagraphIndex = 0,
            progressPercent = 0f,
            isFavorite = false,
            fileSizeBytes = fileSizeBytes,
            createdAt = System.currentTimeMillis(),
            lastReadTimestamp = System.currentTimeMillis()
        )
    }

    /**
     * Scans all authorized folders registered by the user, aggregating results.
     */
    suspend fun scanAllFolders(
        context: Context,
        folders: List<ScannedFolderEntity>,
        existingBooks: List<Book>,
        onProgress: (scanned: Int, newFound: Int, fileName: String, folderName: String) -> Unit
    ): PdfScanSummary {
        var totalScanned = 0
        var duplicates = 0
        var errors = 0
        val allNewBooks = mutableListOf<Book>()
        val currentBookList = existingBooks.toMutableList()

        for (folder in folders) {
            currentCoroutineContext().ensureActive()
            try {
                val folderUri = Uri.parse(folder.uriString)
                val newFromFolder = scanFolder(
                    context = context,
                    folderUri = folderUri,
                    existingBooks = currentBookList,
                    onProgress = { scanned, newFound, fileName ->
                        totalScanned++
                        onProgress(totalScanned, allNewBooks.size + newFound, fileName, folder.displayName)
                    }
                )

                allNewBooks.addAll(newFromFolder)
                currentBookList.addAll(newFromFolder)
            } catch (e: Exception) {
                Log.e(TAG, "Error scanning folder ${folder.displayName}: ${e.message}")
                errors++
            }
        }

        return PdfScanSummary(
            totalPdfsScanned = totalScanned,
            newBooksAdded = allNewBooks.size,
            duplicateOrExistingCount = duplicates,
            errorCount = errors,
            newBooks = allNewBooks
        )
    }
}
