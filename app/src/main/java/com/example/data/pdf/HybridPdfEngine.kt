package com.example.data.pdf

import android.content.Context
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.Log
import com.example.data.model.BookParagraphEntity
import com.example.data.model.ExtractionSource
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext
import java.io.File
import java.io.FileOutputStream

data class PdfImportResult(
    val title: String,
    val author: String,
    val totalPages: Int,
    val paragraphs: List<BookParagraphEntity>,
    val ocrPageCount: Int,
    val digitalPageCount: Int,
    val hasLowConfidencePages: Boolean,
    val localFilePath: String = ""
)

data class SinglePageExtractionResult(
    val pageNumber: Int,
    val paragraphs: List<BookParagraphEntity>,
    val method: ExtractionSource,
    val qualityScore: Float,
    val isLowConfidence: Boolean
)

object HybridPdfEngine {
    private const val TAG = "HybridPdfEngine"

    suspend fun processPdf(
        context: Context,
        pdfUri: Uri,
        originalFileName: String,
        selectedLanguage: OcrLanguage = OcrLanguage.SPANISH,
        onProgress: (page: Int, totalPages: Int, statusText: String) -> Unit
    ): PdfImportResult = withContext(Dispatchers.IO) {
        PDFBoxResourceLoader.init(context)

        val directFile = if (pdfUri.scheme == "file" || pdfUri.scheme == null) {
            File(pdfUri.path ?: pdfUri.toString())
        } else {
            null
        }
        val localPdfFile = if (directFile != null && directFile.exists()) {
            directFile
        } else {
            copyUriToInternalStorage(context, pdfUri, originalFileName)
        }
        val fileDescriptor = ParcelFileDescriptor.open(localPdfFile, ParcelFileDescriptor.MODE_READ_ONLY)
        val pdfRenderer = PdfRenderer(fileDescriptor)
        val totalPages = pdfRenderer.pageCount

        val pdDocument = try {
            PDDocument.load(localPdfFile)
        } catch (e: Exception) {
            Log.w(TAG, "PDFBox load failed: ${e.message}, falling back strictly to renderer+OCR")
            null
        }

        val allParagraphs = mutableListOf<BookParagraphEntity>()
        var ocrPageCount = 0
        var digitalPageCount = 0
        var hasLowConfidencePages = false
        var currentGlobalParagraphIndex = 0

        try {
            var currentChapter = "Capítulo 1"
            for (pageIndex in 0 until totalPages) {
                coroutineContext.ensureActive()
                val pageNumber = pageIndex + 1
                onProgress(pageNumber, totalPages, "Analizando página $pageNumber de $totalPages...")

                var digitalText = ""
                if (pdDocument != null) {
                    try {
                        val stripper = PDFTextStripper()
                        stripper.startPage = pageNumber
                        stripper.endPage = pageNumber
                        digitalText = stripper.getText(pdDocument).trim()
                    } catch (e: Exception) {
                        Log.e(TAG, "Digital extraction error on page $pageNumber: ${e.message}")
                    }
                }

                val digitalQuality = TextQualityAnalyzer.evaluate(digitalText)
                val needsOcr = digitalText.isBlank() || digitalQuality.isCorrupted || digitalQuality.totalWords < 5

                val (pageParagraphs, method, pageQuality) = if (needsOcr) {
                    onProgress(pageNumber, totalPages, "Aplicando OCR inteligente a página $pageNumber (escaneada/antigua)...")
                    val page = pdfRenderer.openPage(pageIndex)
                    val ocrResult = try {
                        OcrProcessor.recognizePage(page, pageNumber, selectedLanguage)
                    } finally {
                        page.close()
                    }

                    ocrPageCount++
                    val qScore = ocrResult.qualityScore
                    val isLowConf = qScore < 0.65f || ocrResult.paragraphs.isEmpty()
                    if (isLowConf) hasLowConfidencePages = true

                    Triple(ocrResult.paragraphs, ExtractionSource.OCR, qScore)
                } else {
                    digitalPageCount++
                    val reconstructed = TextReconstructor.reconstructStructured(
                        rawText = digitalText,
                        previousPageTrailingHyphen = null,
                        pageNumber = pageNumber,
                        preserveOriginalGlyphs = true
                    ).bodyParagraphs
                    Triple(reconstructed, ExtractionSource.DIGITAL, digitalQuality.score)
                }


                for (pText in pageParagraphs) {
                    if (TextReconstructor.isChapterHeading(pText)) {
                        currentChapter = pText
                    }

                    allParagraphs.add(
                        BookParagraphEntity(
                            bookId = 0L,
                            paragraphIndex = currentGlobalParagraphIndex++,
                            pageNumber = pageNumber,
                            chapterTitle = currentChapter,
                            text = pText,
                            originalText = pText,
                            extractionMethod = method.name,
                            qualityScore = pageQuality,
                            isLowConfidence = pageQuality < 0.65f
                        )
                    )
                }
            }
        } finally {
            pdDocument?.close()
            pdfRenderer.close()
            fileDescriptor.close()
        }

        val bookTitle = originalFileName.removeSuffix(".pdf").replace("_", " ").trim()
        PdfImportResult(
            title = bookTitle,
            author = "Autor Desconocido",
            totalPages = totalPages,
            paragraphs = allParagraphs,
            ocrPageCount = ocrPageCount,
            digitalPageCount = digitalPageCount,
            hasLowConfidencePages = hasLowConfidencePages,
            localFilePath = localPdfFile.absolutePath
        )
    }

    suspend fun extractSinglePage(
        context: Context,
        pdfFilePath: String,
        pageNumber: Int,
        bookId: Long,
        language: OcrLanguage = OcrLanguage.SPANISH,
        paragraphIndexBase: Int = pageNumber * 1000
    ): SinglePageExtractionResult = withContext(Dispatchers.IO) {
        PDFBoxResourceLoader.init(context)

        val file = File(pdfFilePath)
        if (!file.exists()) {
            return@withContext SinglePageExtractionResult(
                pageNumber = pageNumber,
                paragraphs = emptyList(),
                method = ExtractionSource.OCR,
                qualityScore = 0f,
                isLowConfidence = true
            )
        }

        val fileDescriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        val pdfRenderer = PdfRenderer(fileDescriptor)
        val pdDocument = try {
            PDDocument.load(file)
        } catch (e: Exception) {
            Log.w(TAG, "PDFBox single-page load failed: ${e.message}, falling back to OCR")
            null
        }

        try {
            coroutineContext.ensureActive()
            if (pdfRenderer.pageCount <= 0) {
                return@withContext SinglePageExtractionResult(
                    pageNumber = pageNumber,
                    paragraphs = emptyList(),
                    method = ExtractionSource.OCR,
                    qualityScore = 0f,
                    isLowConfidence = true
                )
            }
            val safePageNumber = pageNumber.coerceIn(1, pdfRenderer.pageCount)
            val pageIndex = (safePageNumber - 1).coerceIn(0, pdfRenderer.pageCount - 1)

            var digitalText = ""
            if (pdDocument != null) {
                try {
                    val stripper = PDFTextStripper()
                    stripper.startPage = safePageNumber
                    stripper.endPage = safePageNumber
                    digitalText = stripper.getText(pdDocument).trim()
                } catch (e: Exception) {
                    Log.e(TAG, "Digital extraction error on page $safePageNumber: ${e.message}")
                }
            }

            val digitalQuality = TextQualityAnalyzer.evaluate(digitalText)
            val needsOcr = digitalText.isBlank() || digitalQuality.isCorrupted || digitalQuality.totalWords < 5

            val (pageParagraphs, method, pageQuality, isLowConf) = if (needsOcr) {
                val page = pdfRenderer.openPage(pageIndex)
                val ocrResult = try {
                    OcrProcessor.recognizePage(page, safePageNumber, language)
                } finally {
                    page.close()
                }
                val qScore = ocrResult.qualityScore
                val lowConf = qScore < 0.65f || ocrResult.paragraphs.isEmpty()
                SinglePageTemp(ocrResult.paragraphs, ExtractionSource.OCR, qScore, lowConf)
            } else {
                val reconstructed = TextReconstructor.reconstructStructured(
                    rawText = digitalText,
                    previousPageTrailingHyphen = null,
                    pageNumber = safePageNumber,
                    preserveOriginalGlyphs = true
                ).bodyParagraphs
                SinglePageTemp(reconstructed, ExtractionSource.DIGITAL, digitalQuality.score, digitalQuality.score < 0.65f)
            }

            var currentChapter = "Página $safePageNumber"
            val entities = pageParagraphs.mapIndexed { idx, pText ->
                if (TextReconstructor.isChapterHeading(pText)) {
                    currentChapter = pText
                }
                BookParagraphEntity(
                    bookId = bookId,
                    paragraphIndex = paragraphIndexBase + idx,
                    pageNumber = safePageNumber,
                    chapterTitle = currentChapter,
                    text = pText,
                    originalText = pText,
                    extractionMethod = method.name,
                    qualityScore = pageQuality,
                    isLowConfidence = isLowConf
                )
            }

            SinglePageExtractionResult(
                pageNumber = safePageNumber,
                paragraphs = entities,
                method = method,
                qualityScore = pageQuality,
                isLowConfidence = isLowConf
            )
        } finally {
            pdDocument?.close()
            pdfRenderer.close()
            fileDescriptor.close()
        }
    }

    private data class SinglePageTemp(
        val paragraphs: List<String>,
        val method: ExtractionSource,
        val qualityScore: Float,
        val isLowConfidence: Boolean
    )

    suspend fun reprocessSinglePageWithOcr(
        context: Context,
        pdfFilePath: String,
        pageNumber: Int,
        bookId: Long,
        language: OcrLanguage = OcrLanguage.SPANISH,
        forcedPreprocessing: PreprocessingMode? = null,
        paragraphIndexBase: Int = 0,
        onOcrMetadata: ((OcrPageMetadata) -> Unit)? = null
    ): List<BookParagraphEntity> = withContext(Dispatchers.IO) {
        val file = File(pdfFilePath)
        if (!file.exists()) {
            return@withContext emptyList()
        }

        val fileDescriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        val pdfRenderer = PdfRenderer(fileDescriptor)
        try {
            coroutineContext.ensureActive()
            if (pdfRenderer.pageCount <= 0) {
                return@withContext emptyList()
            }
            val pageIndex = (pageNumber - 1).coerceIn(0, pdfRenderer.pageCount - 1)
            val page = pdfRenderer.openPage(pageIndex)
            val ocrResult = try {
                OcrProcessor.recognizePage(page, pageNumber, language, forcedPreprocessing)
            } finally {
                page.close()
            }
            onOcrMetadata?.invoke(ocrResult.toMetadata(pageNumber))

            var currentChapter = "Página $pageNumber"
            ocrResult.paragraphs.mapIndexed { idx, pText ->
                if (TextReconstructor.isChapterHeading(pText)) {
                    currentChapter = pText
                }
                BookParagraphEntity(
                    bookId = bookId,
                    paragraphIndex = paragraphIndexBase + idx,
                    pageNumber = pageNumber,
                    chapterTitle = currentChapter,
                    text = pText,
                    originalText = pText,
                    extractionMethod = ExtractionSource.OCR.name,
                    qualityScore = ocrResult.qualityScore,
                    isLowConfidence = ocrResult.qualityScore < 0.65f,
                    isUserEdited = false
                )
            }
        } finally {
            pdfRenderer.close()
            fileDescriptor.close()
        }
    }

    private fun copyUriToInternalStorage(context: Context, uri: Uri, fileName: String): File {
        val pdfDir = File(context.filesDir, "imported_pdfs")
        if (!pdfDir.exists()) pdfDir.mkdirs()

        val safeFileName = "${System.currentTimeMillis()}_${fileName.replace("[^a-zA-Z0-9._-]".toRegex(), "_")}"
        val destFile = File(pdfDir, safeFileName)

        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(destFile).use { output ->
                input.copyTo(output)
            }
        }
        return destFile
    }
}
