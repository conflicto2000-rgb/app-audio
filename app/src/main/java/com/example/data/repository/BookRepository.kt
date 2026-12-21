package com.example.data.repository

import android.content.Context
import com.example.data.db.BookDao
import com.example.data.db.ParagraphDao
import com.example.data.model.Book
import com.example.data.model.BookParagraphEntity
import com.example.data.pdf.HybridPdfEngine
import com.example.data.bundled.BundledBooks
import com.example.data.sample.SampleBooks
import android.content.Intent
import android.net.Uri
import com.example.data.db.ScannedFolderDao
import com.example.data.model.ScannedFolderEntity
import com.example.data.pdf.PdfFolderScanner
import com.example.data.pdf.PdfScanSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File

class BookRepository(
    private val bookDao: BookDao,
    private val paragraphDao: ParagraphDao,
    private val scannedFolderDao: ScannedFolderDao
) {
    val allBooks: Flow<List<Book>> = bookDao.getAllBooks()
    val favoriteBooks: Flow<List<Book>> = bookDao.getFavoriteBooks()
    val scannedFolders: Flow<List<ScannedFolderEntity>> = scannedFolderDao.getAllFoldersFlow()

    fun getBookById(id: Long): Flow<Book?> = bookDao.getBookById(id)

    suspend fun getBookByIdSync(id: Long): Book? = bookDao.getBookByIdSync(id)

    fun getParagraphsForBook(bookId: Long): Flow<List<BookParagraphEntity>> =
        paragraphDao.getParagraphsForBook(bookId)

    suspend fun getParagraphsForBookSync(bookId: Long): List<BookParagraphEntity> =
        paragraphDao.getParagraphsForBookSync(bookId)

    suspend fun addScannedFolder(
        context: Context,
        folderUri: Uri,
        displayName: String
    ): ScannedFolderEntity = withContext(Dispatchers.IO) {
        try {
            context.contentResolver.takePersistableUriPermission(
                folderUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: Exception) {}

        val uriStr = folderUri.toString()
        val existing = scannedFolderDao.getFolderByUri(uriStr)
        if (existing != null) {
            existing
        } else {
            val entity = ScannedFolderEntity(
                uriString = uriStr,
                displayName = displayName.ifBlank { "Carpeta de libros" },
                dateAdded = System.currentTimeMillis()
            )
            val id = scannedFolderDao.insertFolder(entity)
            entity.copy(id = id)
        }
    }

    suspend fun removeScannedFolder(folder: ScannedFolderEntity) = withContext(Dispatchers.IO) {
        scannedFolderDao.deleteFolder(folder)
    }

    suspend fun scanAllAuthorizedFolders(
        context: Context,
        onProgress: (scanned: Int, newFound: Int, fileName: String, folderName: String) -> Unit
    ): PdfScanSummary = withContext(Dispatchers.IO) {
        val folders = scannedFolderDao.getAllFoldersSync()
        val existingBooks = bookDao.getAllBooksSync()
        val summary = PdfFolderScanner.scanAllFolders(
            context = context,
            folders = folders,
            existingBooks = existingBooks,
            onProgress = onProgress
        )

        if (summary.newBooks.isNotEmpty()) {
            bookDao.insertBooks(summary.newBooks)
        }

        // Update scan statistics for folders
        for (folder in folders) {
            val countForFolder = summary.newBooks.count { it.filePath.startsWith(folder.uriString) }
            scannedFolderDao.updateScanStats(folder.id, System.currentTimeMillis(), countForFolder)
        }

        summary
    }

    suspend fun isBookFileAccessible(context: Context, book: Book): Boolean = withContext(Dispatchers.IO) {
        try {
            if (book.filePath.startsWith("android.resource://") || book.filePath.startsWith("sample://")) {
                return@withContext true
            }
            val uri = Uri.parse(book.filePath)
            if (uri.scheme == "content") {
                context.contentResolver.openFileDescriptor(uri, "r")?.use { true } ?: false
            } else {
                val f = File(book.filePath)
                f.exists() && f.canRead()
            }
        } catch (_: Exception) {
            false
        }
    }

    suspend fun ensureInitialSampleBooks() {
        val count = bookDao.getBookCount()
        if (count == 0) {
            val samples = SampleBooks.getInitialBooks()
            for ((book, paragraphs) in samples) {
                val newBookId = bookDao.insertBook(book)
                val mappedParas = paragraphs.map { it.copy(bookId = newBookId) }
                paragraphDao.insertParagraphs(mappedParas)
            }
        }
    }

    suspend fun ensureBundledBooksPresent(context: Context) = withContext(Dispatchers.IO) {
        val nowMs = System.currentTimeMillis()
        for (spec in BundledBooks.getAllSpecs()) {
            val file = BundledBooks.ensureAssetCopiedToInternalStorage(context, spec)
            val existing = bookDao.getBookByAssetFileName(spec.assetFileName)
            if (existing == null) {
                bookDao.insertBook(
                    BundledBooks.toBookEntity(
                        spec = spec,
                        localFilePath = file.absolutePath,
                        nowMs = nowMs
                    )
                )
            } else if (existing.filePath != file.absolutePath) {
                bookDao.updateBookFilePath(existing.id, file.absolutePath)
            }
        }
    }

    suspend fun ensureBundledBookFileReady(context: Context, book: Book): Book = withContext(Dispatchers.IO) {
        if (!book.isBundled || book.assetFileName.isNullOrBlank()) return@withContext book
        val spec = BundledBooks.specForAsset(book.assetFileName) ?: return@withContext book
        val file = BundledBooks.ensureAssetCopiedToInternalStorage(context, spec)
        if (book.filePath != file.absolutePath) {
            bookDao.updateBookFilePath(book.id, file.absolutePath)
            book.copy(filePath = file.absolutePath)
        } else {
            book
        }
    }

    suspend fun getParagraphsForPageSync(bookId: Long, pageNumber: Int): List<BookParagraphEntity> =
        paragraphDao.getParagraphsForPageSync(bookId, pageNumber)

    suspend fun saveParagraphsForPage(
        bookId: Long,
        pageNumber: Int,
        paragraphs: List<BookParagraphEntity>
    ) {
        paragraphDao.deleteParagraphsForPage(bookId, pageNumber)
        if (paragraphs.isNotEmpty()) {
            paragraphDao.insertParagraphs(paragraphs)
        }
    }

    suspend fun updateSavedSpeechRate(bookId: Long, rate: Float) {
        bookDao.updateSavedSpeechRate(bookId, rate)
    }

    suspend fun updateBookMetadata(book: Book) {
        bookDao.updateBook(book)
    }

    suspend fun insertImportedBook(
        book: Book,
        paragraphs: List<BookParagraphEntity>
    ): Long {
        val newBookId = bookDao.insertBook(book)
        val mappedParas = paragraphs.map { it.copy(bookId = newBookId) }
        paragraphDao.insertParagraphs(mappedParas)
        return newBookId
    }

    suspend fun getAllBooksSync(): List<Book> = bookDao.getAllBooksSync()

    suspend fun getAllFoldersSync(): List<ScannedFolderEntity> = scannedFolderDao.getAllFoldersSync()

    suspend fun getBookByFilePath(filePath: String): Book? = bookDao.getBookByFilePath(filePath)

    suspend fun updateBookWithParagraphs(
        book: Book,
        paragraphs: List<BookParagraphEntity>
    ) {
        bookDao.updateBook(book)
        paragraphDao.deleteParagraphsForBook(book.id)
        if (paragraphs.isNotEmpty()) {
            paragraphDao.insertParagraphs(paragraphs.map { it.copy(bookId = book.id) })
        }
    }

    suspend fun updateReadingProgress(
        bookId: Long,
        paragraphIndex: Int,
        page: Int,
        progressPercent: Float
    ) {
        bookDao.updateReadingProgress(
            bookId = bookId,
            paragraphIndex = paragraphIndex,
            page = page,
            progressPercent = progressPercent
        )
    }

    suspend fun toggleFavorite(bookId: Long) {
        bookDao.toggleFavorite(bookId)
    }

    suspend fun deleteBook(bookId: Long) {
        val book = bookDao.getBookByIdSync(bookId) ?: return
        if (book.isBundled) return
        if (book.filePath.isNotBlank()) {
            try {
                val file = File(book.filePath)
                if (file.exists()) file.delete()
            } catch (_: Exception) {}
        }
        paragraphDao.deleteParagraphsForBook(bookId)
        bookDao.deleteBook(bookId)
    }

    suspend fun updateParagraphText(bookId: Long, paragraphIndex: Int, newText: String) {
        paragraphDao.updateParagraphText(bookId, paragraphIndex, newText)
    }

    suspend fun reprocessPageWithOcr(
        context: Context,
        book: Book,
        pageNumber: Int,
        language: com.example.data.pdf.OcrLanguage = com.example.data.pdf.OcrLanguage.SPANISH,
        forcedPreprocessing: com.example.data.pdf.PreprocessingMode? = null,
        onOcrMetadata: ((com.example.data.pdf.OcrPageMetadata) -> Unit)? = null
    ): List<BookParagraphEntity> {
        val indexBase = if (book.isBundled) pageNumber * 1000 else 0
        val newParas = HybridPdfEngine.reprocessSinglePageWithOcr(
            context = context,
            pdfFilePath = book.filePath,
            pageNumber = pageNumber,
            bookId = book.id,
            language = language,
            forcedPreprocessing = forcedPreprocessing,
            paragraphIndexBase = indexBase,
            onOcrMetadata = onOcrMetadata
        )

        if (newParas.isNotEmpty()) {
            paragraphDao.deleteParagraphsForPage(book.id, pageNumber)
            paragraphDao.insertParagraphs(newParas)
            return paragraphDao.getParagraphsForBookSync(book.id)
        }
        return paragraphDao.getParagraphsForBookSync(book.id)
    }
}
