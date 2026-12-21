package com.example.ui

import android.app.Application
import android.net.Uri
import android.speech.tts.Voice
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.db.AppDatabase
import com.example.data.model.Book
import com.example.data.model.BookParagraphEntity
import com.example.data.model.ExtractionSource
import com.example.data.pdf.HistoricalOrthographyNormalizer
import com.example.data.pdf.HybridPdfEngine
import com.example.data.pdf.DetectedLanguage
import com.example.data.pdf.OcrCandidate
import com.example.data.pdf.OcrEngineStatus
import com.example.data.pdf.OcrLanguage
import com.example.data.pdf.OcrPageMetadata
import com.example.data.pdf.OcrProcessor
import com.example.data.pdf.PreprocessingMode
import com.example.data.pdf.TextQualityAnalyzer
import com.example.data.pdf.TextReconstructor
import com.example.data.repository.BookRepository
import com.example.tts.TextToSpeechManager
import android.content.Context
import com.example.data.model.ReadingStats
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class BookFilter {
    ALL, FAVORITES, OCR_SCANNED, FINISHED
}

enum class BookSort {
    RECENT, TITLE, AUTHOR, PROGRESS
}

enum class TextDisplayMode {
    ORIGINAL, LECTURA_MODERNA
}

class AudioBookViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getInstance(application)
    private val repository = BookRepository(db.bookDao(), db.paragraphDao(), db.scannedFolderDao())
    val ttsManager = TextToSpeechManager(application)

    val allBooks: StateFlow<List<Book>> = repository.allBooks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val bundledBooks: StateFlow<List<Book>> = allBooks
        .map { list -> list.filter { it.isBundled }.sortedBy { it.volumeNumber } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val scannedFolders: StateFlow<List<com.example.data.model.ScannedFolderEntity>> = repository.scannedFolders
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _pdfScanProgress = MutableStateFlow(com.example.data.pdf.PdfScanProgress())
    val pdfScanProgress: StateFlow<com.example.data.pdf.PdfScanProgress> = _pdfScanProgress.asStateFlow()

    private val _pdfScanSummary = MutableStateFlow<com.example.data.pdf.PdfScanSummary?>(null)
    val pdfScanSummary: StateFlow<com.example.data.pdf.PdfScanSummary?> = _pdfScanSummary.asStateFlow()

    private var folderScanJob: Job? = null

    // Interactive PDF Scanner (PdfScanScreen) state
    private val _pdfScanCandidates = MutableStateFlow<List<PdfScanCandidate>>(emptyList())
    val pdfScanCandidates: StateFlow<List<PdfScanCandidate>> = _pdfScanCandidates.asStateFlow()

    private val _isDiscoveringPdfs = MutableStateFlow(false)
    val isDiscoveringPdfs: StateFlow<Boolean> = _isDiscoveringPdfs.asStateFlow()

    private val _pdfDiscoveryStatusText = MutableStateFlow("")
    val pdfDiscoveryStatusText: StateFlow<String> = _pdfDiscoveryStatusText.asStateFlow()

    private val _pdfDiscoveryError = MutableStateFlow<String?>(null)
    val pdfDiscoveryError: StateFlow<String?> = _pdfDiscoveryError.asStateFlow()

    private val _selectedScanFolderName = MutableStateFlow<String?>(null)
    val selectedScanFolderName: StateFlow<String?> = _selectedScanFolderName.asStateFlow()

    private val _batchImportState = MutableStateFlow(BatchPdfImportState())
    val batchImportState: StateFlow<BatchPdfImportState> = _batchImportState.asStateFlow()

    private var pdfDiscoveryJob: Job? = null
    private var batchImportJob: Job? = null

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _currentFilter = MutableStateFlow(BookFilter.ALL)
    val currentFilter: StateFlow<BookFilter> = _currentFilter.asStateFlow()

    private val _currentSort = MutableStateFlow(BookSort.RECENT)
    val currentSort: StateFlow<BookSort> = _currentSort.asStateFlow()

    val filteredBooks: StateFlow<List<Book>> = combine(
        allBooks, _searchQuery, _currentFilter, _currentSort
    ) { books, query, filter, sort ->
        var list = books.filter { !it.isBundled }

        if (query.isNotBlank()) {
            list = list.filter {
                it.title.contains(query, ignoreCase = true) || it.author.contains(query, ignoreCase = true)
            }
        }

        list = when (filter) {
            BookFilter.ALL -> list
            BookFilter.FAVORITES -> list.filter { it.isFavorite }
            BookFilter.OCR_SCANNED -> list.filter { it.isOcrProcessed }
            BookFilter.FINISHED -> list.filter { it.progressPercent >= 0.99f }
        }

        list = when (sort) {
            BookSort.RECENT -> list.sortedByDescending { it.lastReadTimestamp }
            BookSort.TITLE -> list.sortedBy { it.title.lowercase() }
            BookSort.AUTHOR -> list.sortedBy { it.author.lowercase() }
            BookSort.PROGRESS -> list.sortedByDescending { it.progressPercent }
        }

        list
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val readingStats: StateFlow<ReadingStats> = allBooks.map { books ->
        val total = books.size
        val finished = books.count { it.progressPercent >= 0.95f || (it.totalPages > 1 && it.currentPage >= it.totalPages) }
        val favorites = books.count { it.isFavorite }
        val totalMinutes = books.sumOf { (it.currentParagraphIndex * 15) / 60 + (it.currentPage * 2) }
        ReadingStats(
            totalBooks = total,
            totalFinished = finished,
            totalReadingTimeMinutes = totalMinutes,
            favoriteCount = favorites
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ReadingStats(0, 0, 0, 0))

    // Bookmarks for active book
    private val _bookmarkedPages = MutableStateFlow<Set<Int>>(emptySet())
    val bookmarkedPages: StateFlow<Set<Int>> = _bookmarkedPages.asStateFlow()

    // Active playback state
    private val _currentBook = MutableStateFlow<Book?>(null)
    val currentBook: StateFlow<Book?> = _currentBook.asStateFlow()

    private val _currentParagraphs = MutableStateFlow<List<BookParagraphEntity>>(emptyList())
    val currentParagraphs: StateFlow<List<BookParagraphEntity>> = _currentParagraphs.asStateFlow()

    private val _currentParagraphIndex = MutableStateFlow(0)
    val currentParagraphIndex: StateFlow<Int> = _currentParagraphIndex.asStateFlow()

    val isPlaying: StateFlow<Boolean> = ttsManager.isPlaying
    val speechRate: StateFlow<Float> = ttsManager.speechRate
    val speechPitch: StateFlow<Float> = ttsManager.speechPitch
    val availableVoices: StateFlow<List<Voice>> = ttsManager.availableVoices
    val selectedVoice: StateFlow<Voice?> = ttsManager.selectedVoice

    private val _sleepTimerMinutesLeft = MutableStateFlow<Int?>(null)
    val sleepTimerMinutesLeft: StateFlow<Int?> = _sleepTimerMinutesLeft.asStateFlow()
    private var sleepTimerJob: Job? = null

    // Synchronization mode & book finished state
    private val _readingSyncMode = MutableStateFlow(com.example.data.model.ReadingSyncMode.AUTOMATICA)
    val readingSyncMode: StateFlow<com.example.data.model.ReadingSyncMode> = _readingSyncMode.asStateFlow()

    private val _isBookFinished = MutableStateFlow(false)
    val isBookFinished: StateFlow<Boolean> = _isBookFinished.asStateFlow()

    val currentNarratedPage: StateFlow<Int> = combine(_currentParagraphIndex, _currentParagraphs, _currentBook) { idx, paras, book ->
        paras.getOrNull(idx)?.pageNumber ?: (book?.currentPage ?: 1)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 1)

    // Preferences
    private val _readerFontSize = MutableStateFlow(18)
    val readerFontSize: StateFlow<Int> = _readerFontSize.asStateFlow()

    private val _readerTheme = MutableStateFlow("dark")
    val readerTheme: StateFlow<String> = _readerTheme.asStateFlow()

    // Import progress state
    private val _isImporting = MutableStateFlow(false)
    val isImporting: StateFlow<Boolean> = _isImporting.asStateFlow()

    private val _importProgress = MutableStateFlow(0f)
    val importProgress: StateFlow<Float> = _importProgress.asStateFlow()

    private val _importStatusText = MutableStateFlow("")
    val importStatusText: StateFlow<String> = _importStatusText.asStateFlow()

    private val _importErrorMessage = MutableStateFlow<String?>(null)
    val importErrorMessage: StateFlow<String?> = _importErrorMessage.asStateFlow()

    private var importJob: Job? = null

    // Single-page OCR reprocessing state
    private val _isReprocessingPage = MutableStateFlow(false)
    val isReprocessingPage: StateFlow<Boolean> = _isReprocessingPage.asStateFlow()

    private val _selectedOcrLanguage = MutableStateFlow(OcrLanguage.SPANISH)
    val selectedOcrLanguage: StateFlow<OcrLanguage> = _selectedOcrLanguage.asStateFlow()

    private val _selectedPreprocessingMode = MutableStateFlow(PreprocessingMode.VINTAGE_BOOK)
    val selectedPreprocessingMode: StateFlow<PreprocessingMode> = _selectedPreprocessingMode.asStateFlow()

    private val _ocrEngineStatus = MutableStateFlow<OcrEngineStatus?>(null)
    val ocrEngineStatus: StateFlow<OcrEngineStatus?> = _ocrEngineStatus.asStateFlow()

    private val ocrMetadataPrefs by lazy {
        getApplication<Application>().getSharedPreferences("ocr_v2_metadata", Context.MODE_PRIVATE)
    }

    private val _ocrPageMetadataMap = MutableStateFlow<Map<Pair<Long, Int>, OcrPageMetadata>>(emptyMap())
    val ocrPageMetadataMap: StateFlow<Map<Pair<Long, Int>, OcrPageMetadata>> = _ocrPageMetadataMap.asStateFlow()

    private val _selectedTextMode = MutableStateFlow(TextDisplayMode.ORIGINAL)
    val selectedTextMode: StateFlow<TextDisplayMode> = _selectedTextMode.asStateFlow()

    private val _autosaveStatusText = MutableStateFlow<String?>(null)
    val autosaveStatusText: StateFlow<String?> = _autosaveStatusText.asStateFlow()

    init {
        viewModelScope.launch {
            loadOcrMetadata()
            repository.ensureInitialSampleBooks()
            repository.ensureBundledBooksPresent(application)
            _ocrEngineStatus.value = OcrProcessor.checkEngineStatus(application)
        }

        ttsManager.onParagraphCompleted = {
            advanceToNextParagraph()
        }
    }

    fun setTextDisplayMode(mode: TextDisplayMode) {
        _selectedTextMode.value = mode
        _autosaveStatusText.value = when (mode) {
            TextDisplayMode.ORIGINAL -> "Mostrando texto original (fiel al OCR)"
            TextDisplayMode.LECTURA_MODERNA -> "Modo Lectura Moderna activo (original preservado)"
        }
    }

    fun selectCandidateForPage(pageNumber: Int, candidateId: String) {
        val book = _currentBook.value ?: return
        val key = book.id to pageNumber
        val meta = _ocrPageMetadataMap.value[key] ?: return
        val candidate = meta.candidates.firstOrNull { it.id == candidateId } ?: return

        viewModelScope.launch {
            try {
                val allCurrent = _currentParagraphs.value
                val pageParas = allCurrent.filter { it.pageNumber == pageNumber }
                val baseIdx = pageParas.minOfOrNull { it.paragraphIndex }
                    ?: if (book.isBundled) pageNumber * 1000 else 0
                val chapterTitle = pageParas.firstOrNull()?.chapterTitle ?: "Página $pageNumber"

                val reconstructed = TextReconstructor.reconstructStructured(
                    rawText = candidate.fullText,
                    preserveOriginalGlyphs = true
                )
                val bodyTexts = if (reconstructed.bodyParagraphs.isNotEmpty()) {
                    reconstructed.bodyParagraphs
                } else {
                    listOf(candidate.fullText.trim()).filter { it.isNotEmpty() }
                }

                val isLowConf = candidate.qualityScore < 0.70f || candidate.doubtfulCount >= 3
                val updatedPageParas = bodyTexts.mapIndexed { offset, text ->
                    BookParagraphEntity(
                        bookId = book.id,
                        paragraphIndex = baseIdx + offset,
                        pageNumber = pageNumber,
                        chapterTitle = chapterTitle,
                        text = text,
                        originalText = text,
                        extractionMethod = "OCR_V2_${candidate.mode.name}",
                        qualityScore = candidate.qualityScore,
                        isLowConfidence = isLowConf,
                        isUserEdited = false
                    )
                }

                repository.saveParagraphsForPage(book.id, pageNumber, updatedPageParas)
                _currentParagraphs.value = repository.getParagraphsForBookSync(book.id)

                val updatedMeta = meta.copy(
                    preprocessingUsed = candidate.mode,
                    qualityScore = candidate.qualityScore,
                    legitimateWordRatio = candidate.legitimateWordRatio,
                    doubtfulCount = candidate.doubtfulCount,
                    selectedCandidateId = candidate.id,
                    needsManualReview = isLowConf
                )
                _ocrPageMetadataMap.value = _ocrPageMetadataMap.value + (key to updatedMeta)
                persistOcrMetadata()

                val ts = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
                _autosaveStatusText.value = "Candidato aplicado (${candidate.mode.displayName}) · $ts"
            } catch (_: Exception) {
                _autosaveStatusText.value = "No se pudo aplicar el candidato OCR"
            }
        }
    }

    private fun loadOcrMetadata() {
        try {
            val raw = ocrMetadataPrefs.getString("page_metadata_json", null) ?: return
            val root = JSONObject(raw)
            val loaded = mutableMapOf<Pair<Long, Int>, OcrPageMetadata>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val compositeKey = keys.next()
                val parts = compositeKey.split(":")
                if (parts.size != 2) continue
                val bookId = parts[0].toLongOrNull() ?: continue
                val pageNumber = parts[1].toIntOrNull() ?: continue
                val obj = root.optJSONObject(compositeKey) ?: continue

                val modeName = obj.optString("preprocessingUsed", PreprocessingMode.AUTO_HISTORICAL.name)
                val mode = PreprocessingMode.entries.firstOrNull { it.name == modeName }
                    ?: PreprocessingMode.AUTO_HISTORICAL
                val langName = obj.optString("detectedLanguage", DetectedLanguage.UNKNOWN.name)
                val detectedLang = DetectedLanguage.entries.firstOrNull { it.name == langName }
                    ?: DetectedLanguage.UNKNOWN

                val footnotesList = mutableListOf<String>()
                val fnArr = obj.optJSONArray("footnotes")
                if (fnArr != null) {
                    for (i in 0 until fnArr.length()) {
                        fnArr.optString(i).takeIf { it.isNotBlank() }?.let { footnotesList.add(it) }
                    }
                }

                val candidatesList = mutableListOf<OcrCandidate>()
                val candArr = obj.optJSONArray("candidates")
                if (candArr != null) {
                    for (i in 0 until candArr.length()) {
                        val cObj = candArr.optJSONObject(i) ?: continue
                        val cModeName = cObj.optString("mode", PreprocessingMode.STANDARD.name)
                        val cMode = PreprocessingMode.entries.firstOrNull { it.name == cModeName }
                            ?: PreprocessingMode.STANDARD
                        candidatesList.add(
                            OcrCandidate(
                                id = cObj.optString("id"),
                                mode = cMode,
                                fullText = cObj.optString("fullText"),
                                modernText = cObj.optString("modernText"),
                                qualityScore = cObj.optDouble("qualityScore", 0.0).toFloat(),
                                legitimateWordRatio = cObj.optDouble("legitimateWordRatio", 0.0).toFloat(),
                                doubtfulCount = cObj.optInt("doubtfulCount", 0),
                                blockCount = cObj.optInt("blockCount", 0),
                                rankScore = cObj.optDouble("rankScore", 0.0).toFloat(),
                                summary = cObj.optString("summary")
                            )
                        )
                    }
                }

                val selectedCandId = if (obj.has("selectedCandidateId") && !obj.isNull("selectedCandidateId")) {
                    obj.optString("selectedCandidateId").takeIf { it.isNotBlank() }
                } else null

                loaded[bookId to pageNumber] = OcrPageMetadata(
                    pageNumber = obj.optInt("pageNumber", pageNumber),
                    preprocessingUsed = mode,
                    detectedLanguage = detectedLang,
                    qualityScore = obj.optDouble("qualityScore", 0.0).toFloat(),
                    legitimateWordRatio = obj.optDouble("legitimateWordRatio", 0.0).toFloat(),
                    doubtfulCount = obj.optInt("doubtfulCount", 0),
                    doubtfulTokensSummary = obj.optString("doubtfulTokensSummary"),
                    typographySummary = obj.optString("typographySummary"),
                    selectedModelId = obj.optString("selectedModelId", OcrProcessor.MLKIT_LATIN_MODEL_ID),
                    selectedCandidateId = selectedCandId,
                    candidates = candidatesList,
                    footnotes = footnotesList,
                    needsManualReview = obj.optBoolean("needsManualReview", false),
                    detectedAngle = obj.optDouble("detectedAngle", 0.0).toFloat(),
                    isMultiColumn = obj.optBoolean("isMultiColumn", false)
                )
            }
            _ocrPageMetadataMap.value = loaded
        } catch (_: Exception) {
        }
    }

    private fun persistOcrMetadata() {
        try {
            val root = JSONObject()
            for ((key, meta) in _ocrPageMetadataMap.value) {
                val obj = JSONObject()
                obj.put("pageNumber", meta.pageNumber)
                obj.put("preprocessingUsed", meta.preprocessingUsed.name)
                obj.put("detectedLanguage", meta.detectedLanguage.name)
                obj.put("qualityScore", meta.qualityScore.toDouble())
                obj.put("legitimateWordRatio", meta.legitimateWordRatio.toDouble())
                obj.put("doubtfulCount", meta.doubtfulCount)
                obj.put("doubtfulTokensSummary", meta.doubtfulTokensSummary)
                obj.put("typographySummary", meta.typographySummary)
                obj.put("selectedModelId", meta.selectedModelId)
                obj.put("selectedCandidateId", meta.selectedCandidateId ?: JSONObject.NULL)
                obj.put("needsManualReview", meta.needsManualReview)
                obj.put("detectedAngle", meta.detectedAngle.toDouble())
                obj.put("isMultiColumn", meta.isMultiColumn)

                val fnArr = JSONArray()
                meta.footnotes.forEach { fnArr.put(it) }
                obj.put("footnotes", fnArr)

                val candArr = JSONArray()
                meta.candidates.forEach { c ->
                    val cObj = JSONObject()
                    cObj.put("id", c.id)
                    cObj.put("mode", c.mode.name)
                    cObj.put("fullText", c.fullText)
                    cObj.put("modernText", c.modernText)
                    cObj.put("qualityScore", c.qualityScore.toDouble())
                    cObj.put("legitimateWordRatio", c.legitimateWordRatio.toDouble())
                    cObj.put("doubtfulCount", c.doubtfulCount)
                    cObj.put("blockCount", c.blockCount)
                    cObj.put("rankScore", c.rankScore.toDouble())
                    cObj.put("summary", c.summary)
                    candArr.put(cObj)
                }
                obj.put("candidates", candArr)

                root.put("${key.first}:${key.second}", obj)
            }
            ocrMetadataPrefs.edit().putString("page_metadata_json", root.toString()).apply()
        } catch (_: Exception) {
        }
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setFilter(filter: BookFilter) {
        _currentFilter.value = filter
    }

    fun setSort(sort: BookSort) {
        _currentSort.value = sort
    }

    fun openBook(book: Book, autoPlay: Boolean = false, startParagraphIndex: Int = -1) {
        viewModelScope.launch {
            val readyBook = if (book.isBundled) {
                repository.ensureBundledBookFileReady(getApplication(), book)
            } else book
            readyBook.savedSpeechRate?.let { ttsManager.setSpeechRate(it) }
            _currentBook.value = readyBook
            val paras = repository.getParagraphsForBookSync(readyBook.id)
            _currentParagraphs.value = paras

            val startIdx = if (startParagraphIndex >= 0) {
                startParagraphIndex.coerceIn(0, (paras.size - 1).coerceAtLeast(0))
            } else {
                readyBook.currentParagraphIndex.coerceIn(0, (paras.size - 1).coerceAtLeast(0))
            }
            _currentParagraphIndex.value = startIdx

            if (autoPlay && paras.isNotEmpty()) {
                playCurrentParagraph()
            }
        }
    }

    fun openBookForReview(book: Book) {
        viewModelScope.launch {
            val readyBook = if (book.isBundled) {
                repository.ensureBundledBookFileReady(getApplication(), book)
            } else book
            _currentBook.value = readyBook
            val paras = repository.getParagraphsForBookSync(readyBook.id)
            _currentParagraphs.value = paras
        }
    }

    fun openBookForPdf(book: Book) {
        viewModelScope.launch {
            val readyBook = if (book.isBundled) {
                repository.ensureBundledBookFileReady(getApplication(), book)
            } else book
            readyBook.savedSpeechRate?.let { ttsManager.setSpeechRate(it) }
            _currentBook.value = readyBook
            val paras = repository.getParagraphsForBookSync(readyBook.id)
            _currentParagraphs.value = paras
            loadBookmarksForBook(readyBook.id)
        }
    }

    private fun loadBookmarksForBook(bookId: Long) {
        val prefs = getApplication<Application>().getSharedPreferences("pdf_bookmarks", Context.MODE_PRIVATE)
        val saved = prefs.getStringSet("book_$bookId", emptySet()) ?: emptySet()
        _bookmarkedPages.value = saved.mapNotNull { it.toIntOrNull() }.toSet()
    }

    fun toggleBookmark(pageNumber: Int) {
        val book = _currentBook.value ?: return
        val current = _bookmarkedPages.value.toMutableSet()
        if (current.contains(pageNumber)) {
            current.remove(pageNumber)
        } else {
            current.add(pageNumber)
        }
        _bookmarkedPages.value = current
        val prefs = getApplication<Application>().getSharedPreferences("pdf_bookmarks", Context.MODE_PRIVATE)
        prefs.edit().putStringSet("book_${book.id}", current.map { it.toString() }.toSet()).apply()
    }

    fun saveCurrentPage(pageNumber: Int) {
        val book = _currentBook.value ?: return
        val totalPages = book.totalPages.coerceAtLeast(1)
        val safePage = pageNumber.coerceIn(1, totalPages)
        val progress = safePage.toFloat() / totalPages.toFloat()

        val paras = _currentParagraphs.value
        val matchedIdx = paras.indexOfFirst { it.pageNumber == safePage }.takeIf { it != -1 } ?: book.currentParagraphIndex

        viewModelScope.launch {
            repository.updateReadingProgress(book.id, matchedIdx, safePage, progress)
            _currentBook.value = _currentBook.value?.copy(
                currentPage = safePage,
                currentParagraphIndex = matchedIdx,
                progressPercent = progress
            )
        }
    }

    private suspend fun extractAndCachePageIfNeeded(
        book: Book,
        pageNumber: Int,
        skipBlankForward: Boolean = true
    ): Int? {
        val readyBook = if (book.isBundled) {
            repository.ensureBundledBookFileReady(getApplication(), book)
        } else book

        val maxPage = readyBook.totalPages.coerceAtLeast(1)
        var candidate = pageNumber.coerceIn(1, maxPage)

        while (candidate <= maxPage) {
            val cachedPage = repository.getParagraphsForPageSync(readyBook.id, candidate)
            if (cachedPage.isNotEmpty()) break

            val result = HybridPdfEngine.extractSinglePage(
                context = getApplication(),
                pdfFilePath = readyBook.filePath,
                pageNumber = candidate,
                bookId = readyBook.id,
                language = _selectedOcrLanguage.value,
                paragraphIndexBase = candidate * 1000
            )
            if (result.paragraphs.isNotEmpty()) {
                repository.saveParagraphsForPage(readyBook.id, candidate, result.paragraphs)
                val allCached = repository.getParagraphsForBookSync(readyBook.id)
                val ocrCount = allCached.filter { it.extractionMethod == "OCR" || it.extractionMethod == "HYBRID" }
                    .map { it.pageNumber }.distinct().size
                val digitalCount = allCached.filter { it.extractionMethod == "DIGITAL" }
                    .map { it.pageNumber }.distinct().size
                val hasLowConf = allCached.any { it.isLowConfidence }
                val usedOcr = result.method == ExtractionSource.OCR || result.method == ExtractionSource.HYBRID

                repository.updateBookMetadata(
                    readyBook.copy(
                        totalParagraphs = allCached.size,
                        isOcrProcessed = readyBook.isOcrProcessed || usedOcr || ocrCount > 0,
                        hasLowConfidencePages = readyBook.hasLowConfidencePages || hasLowConf,
                        ocrPageCount = ocrCount,
                        digitalPageCount = digitalCount
                    )
                )
                break
            }

            if (skipBlankForward && candidate < maxPage) {
                candidate++
            } else {
                break
            }
        }

        val allCached = repository.getParagraphsForBookSync(readyBook.id)
        _currentParagraphs.value = allCached
        _currentBook.value = repository.getBookByIdSync(readyBook.id) ?: readyBook
        return allCached.indexOfFirst { it.pageNumber == candidate }.takeIf { it >= 0 }
    }

    fun playPageTextWithTts(pageNumber: Int) {
        val paras = _currentParagraphs.value
        val pageParas = paras.filter { it.pageNumber == pageNumber }
        if (pageParas.isNotEmpty()) {
            val firstIdx = paras.indexOfFirst { it.pageNumber == pageNumber }
            if (firstIdx != -1) {
                playParagraph(firstIdx)
            }
        } else {
            val book = _currentBook.value
            if (book != null && book.isBundled) {
                viewModelScope.launch {
                    val idx = extractAndCachePageIfNeeded(book, pageNumber, skipBlankForward = true)
                    if (idx != null) {
                        playParagraph(idx)
                    } else {
                        ttsManager.speak("Página $pageNumber. No hay texto reconocido para reproducir.")
                    }
                }
            } else if (book != null && paras.isEmpty() && book.filePath.isNotBlank() && !book.filePath.startsWith("sample://")) {
                ensureBookTextExtractedAndPlay(book, startPage = pageNumber) {}
            } else {
                ttsManager.speak("Página $pageNumber. No hay texto reconocido para reproducir.")
            }
        }
    }

    /**
     * Ensures a PDF book has extracted text/OCR paragraphs before sending it to the
     * existing audiobook player (TextToSpeechManager + PlayerScreen).
     * Preserves reading progress, favorites, and existing book ID.
     */
    fun ensureBookTextExtractedAndPlay(
        book: Book,
        startPage: Int = book.currentPage,
        onReady: (Book) -> Unit
    ) {
        if (_batchImportState.value.isImporting || _isImporting.value) {
            _importErrorMessage.value = "Hay una importación de PDF en curso. Espera a que termine antes de extraer este documento."
            return
        }

        viewModelScope.launch {
            if (book.isBundled) {
                val readyBook = repository.ensureBundledBookFileReady(getApplication(), book)
                readyBook.savedSpeechRate?.let { ttsManager.setSpeechRate(it) }
                _currentBook.value = readyBook

                val targetPage = startPage.coerceIn(1, readyBook.totalPages.coerceAtLeast(1))
                val cachedTarget = repository.getParagraphsForPageSync(readyBook.id, targetPage)
                val idx = if (cachedTarget.isNotEmpty()) {
                    val allCached = repository.getParagraphsForBookSync(readyBook.id)
                    _currentParagraphs.value = allCached
                    allCached.indexOfFirst { it.pageNumber == targetPage }.takeIf { it >= 0 }
                } else {
                    extractAndCachePageIfNeeded(readyBook, targetPage, skipBlankForward = true)
                }

                if (idx != null && _currentParagraphs.value.isNotEmpty()) {
                    _currentParagraphIndex.value = idx
                    playCurrentParagraph()
                }
                onReady(_currentBook.value ?: readyBook)
                return@launch
            }

            val existingParas = repository.getParagraphsForBookSync(book.id)
            if (existingParas.isNotEmpty() || book.filePath.isBlank() || book.filePath.startsWith("sample://")) {
                val startIdx = existingParas.indexOfFirst { it.pageNumber == startPage }
                    .takeIf { it >= 0 } ?: book.currentParagraphIndex
                openBook(book = book, autoPlay = true, startParagraphIndex = startIdx)
                onReady(book)
                return@launch
            }

            // Quick-scanned PDF without extracted text yet -> extract using HybridPdfEngine + OCR
            _isImporting.value = true
            _importProgress.value = 0f
            _importStatusText.value = "Extrayendo texto de \"${book.title}\"..."
            _importErrorMessage.value = null

            try {
                val uri = Uri.parse(book.filePath)
                val result = HybridPdfEngine.processPdf(
                    context = getApplication(),
                    pdfUri = uri,
                    originalFileName = "${book.title}.pdf",
                    selectedLanguage = _selectedOcrLanguage.value
                ) { page, total, statusText ->
                    _importProgress.value = if (total > 0) page.toFloat() / total.toFloat() else 0f
                    _importStatusText.value = statusText
                }

                val updatedBook = book.copy(
                    author = if (book.author == "Documento local") result.author else book.author,
                    filePath = result.localFilePath.ifBlank { book.filePath },
                    totalPages = result.totalPages.coerceAtLeast(book.totalPages),
                    totalParagraphs = result.paragraphs.size,
                    isOcrProcessed = result.ocrPageCount > 0,
                    hasLowConfidencePages = result.hasLowConfidencePages,
                    ocrPageCount = result.ocrPageCount,
                    digitalPageCount = result.digitalPageCount
                )

                repository.updateBookWithParagraphs(updatedBook, result.paragraphs)
                val savedParas = repository.getParagraphsForBookSync(updatedBook.id)
                _currentBook.value = updatedBook
                _currentParagraphs.value = savedParas

                val startIdx = savedParas.indexOfFirst { it.pageNumber == startPage }
                    .takeIf { it >= 0 } ?: 0
                _currentParagraphIndex.value = startIdx
                _isImporting.value = false

                if (savedParas.isNotEmpty()) {
                    playCurrentParagraph()
                }
                onReady(updatedBook)
            } catch (e: Exception) {
                _isImporting.value = false
                _importErrorMessage.value = "No se pudo extraer texto de \"${book.title}\": ${e.message ?: "Archivo inaccesible o dañado"}"
            }
        }
    }

    fun saveParagraphEdit(paragraphIndex: Int, newText: String) {
        val book = _currentBook.value ?: return
        viewModelScope.launch {
            repository.updateParagraphText(book.id, paragraphIndex, newText)
            val updated = _currentParagraphs.value.map { p ->
                if (p.paragraphIndex == paragraphIndex) {
                    p.copy(text = newText, isUserEdited = true)
                } else p
            }
            _currentParagraphs.value = updated
            val ts = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
            _autosaveStatusText.value = "Guardado automáticamente · $ts"
        }
    }

    fun normalizeBookForNarration() {
        _selectedTextMode.value = TextDisplayMode.LECTURA_MODERNA
        _autosaveStatusText.value = "Modo Lectura Moderna activo (original preservado)"
    }

    fun setOcrLanguage(language: OcrLanguage) {
        _selectedOcrLanguage.value = language
    }

    fun setPreprocessingMode(mode: PreprocessingMode) {
        _selectedPreprocessingMode.value = mode
    }

    fun reprocessPageWithOcr(
        pageNumber: Int,
        language: OcrLanguage = _selectedOcrLanguage.value,
        mode: PreprocessingMode = _selectedPreprocessingMode.value
    ) {
        val book = _currentBook.value ?: return
        viewModelScope.launch {
            _isReprocessingPage.value = true
            try {
                val updatedParas = repository.reprocessPageWithOcr(
                    context = getApplication(),
                    book = book,
                    pageNumber = pageNumber,
                    language = language,
                    forcedPreprocessing = mode,
                    onOcrMetadata = { meta ->
                        val key = book.id to pageNumber
                        _ocrPageMetadataMap.value = _ocrPageMetadataMap.value + (key to meta)
                        persistOcrMetadata()
                    }
                )
                _currentParagraphs.value = updatedParas
                val ts = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
                _autosaveStatusText.value = "OCR actualizado (pág. $pageNumber) · $ts"
            } catch (_: Exception) {
                _autosaveStatusText.value = "Error al reprocesar OCR en pág. $pageNumber"
            } finally {
                _isReprocessingPage.value = false
            }
        }
    }

    fun saveLensReaderDocument(
        title: String,
        paragraphs: List<String>,
        imagePath: String?,
        onSuccess: (Book) -> Unit
    ) {
        viewModelScope.launch {
            val cleanTitle = title.ifBlank { "Lectura Lens" }
            val book = Book(
                title = cleanTitle,
                author = "Lens Reader (OCR)",
                filePath = imagePath ?: "",
                coverPath = imagePath,
                totalPages = 1,
                totalParagraphs = paragraphs.size,
                currentParagraphIndex = 0,
                currentPage = 1,
                progressPercent = 0f,
                isFavorite = false,
                isOcrProcessed = true,
                hasLowConfidencePages = false,
                ocrPageCount = 1,
                digitalPageCount = 0
            )

            val paragraphEntities = paragraphs.mapIndexed { idx, pText ->
                val qReport = TextQualityAnalyzer.evaluate(pText)
                BookParagraphEntity(
                    bookId = 0L,
                    paragraphIndex = idx,
                    pageNumber = 1,
                    chapterTitle = "Página Reconocida",
                    text = pText,
                    originalText = pText,
                    extractionMethod = "LENS_OCR",
                    qualityScore = qReport.score,
                    isLowConfidence = qReport.isCorrupted,
                    isUserEdited = false
                )
            }

            val newBookId = repository.insertImportedBook(book, paragraphEntities)
            val insertedBook = repository.getBookByIdSync(newBookId) ?: book.copy(id = newBookId)
            _currentBook.value = insertedBook
            _currentParagraphs.value = paragraphEntities.map { it.copy(bookId = newBookId) }
            _currentParagraphIndex.value = 0

            onSuccess(insertedBook)
        }
    }

    fun importPdf(uri: Uri, fileName: String, onSuccess: (Book) -> Unit) {
        if (_isImporting.value || _batchImportState.value.isImporting) {
            _importErrorMessage.value = "Ya hay una importación en curso. Espera a que finalice antes de iniciar otra."
            return
        }

        importJob = viewModelScope.launch {
            _isImporting.value = true
            _importProgress.value = 0f
            _importStatusText.value = "Iniciando análisis del PDF..."
            _importErrorMessage.value = null

            try {
                val result = HybridPdfEngine.processPdf(
                    context = getApplication(),
                    pdfUri = uri,
                    originalFileName = fileName,
                    selectedLanguage = _selectedOcrLanguage.value
                ) { page, total, statusText ->
                    _importProgress.value = if (total > 0) page.toFloat() / total.toFloat() else 0f
                    _importStatusText.value = statusText
                }

                val sizeBytes = try {
                    getApplication<Application>().contentResolver
                        .openFileDescriptor(uri, "r")?.use { it.statSize.coerceAtLeast(0L) } ?: 0L
                } catch (_: Exception) { 0L }

                val book = Book(
                    title = result.title,
                    author = result.author,
                    filePath = result.localFilePath.ifBlank { uri.toString() },
                    totalPages = result.totalPages,
                    totalParagraphs = result.paragraphs.size,
                    currentParagraphIndex = 0,
                    currentPage = 1,
                    progressPercent = 0f,
                    fileSizeBytes = sizeBytes,
                    isOcrProcessed = result.ocrPageCount > 0,
                    hasLowConfidencePages = result.hasLowConfidencePages,
                    ocrPageCount = result.ocrPageCount,
                    digitalPageCount = result.digitalPageCount
                )

                val newBookId = repository.insertImportedBook(book, result.paragraphs)
                val insertedBook = repository.getBookByIdSync(newBookId) ?: book.copy(id = newBookId)

                _currentBook.value = insertedBook
                _currentParagraphs.value = result.paragraphs.map { it.copy(bookId = newBookId) }
                _currentParagraphIndex.value = 0

                _isImporting.value = false
                onSuccess(insertedBook)
            } catch (e: kotlinx.coroutines.CancellationException) {
                _isImporting.value = false
                throw e
            } catch (e: Exception) {
                _isImporting.value = false
                _importErrorMessage.value = "No se pudo procesar el archivo: ${e.message ?: "Formato no compatible"}"
            }
        }
    }

    fun cancelImport() {
        importJob?.cancel()
        _isImporting.value = false
        _importProgress.value = 0f
        _importStatusText.value = ""
    }

    fun clearImportError() {
        _importErrorMessage.value = null
    }

    fun togglePlayPause() {
        if (isPlaying.value) {
            ttsManager.stop()
        } else {
            playCurrentParagraph()
        }
    }

    fun playParagraph(index: Int) {
        val paras = _currentParagraphs.value
        if (index in paras.indices) {
            _currentParagraphIndex.value = index
            updateProgressInDb(index)
            playCurrentParagraph()
        }
    }

    private fun playCurrentParagraph() {
        val paras = _currentParagraphs.value
        val idx = _currentParagraphIndex.value
        if (idx in paras.indices) {
            val rawText = paras[idx].text
            val textToSpeak = if (_selectedTextMode.value == TextDisplayMode.LECTURA_MODERNA) {
                HistoricalOrthographyNormalizer.normalizeForNarration(rawText, _selectedOcrLanguage.value)
            } else {
                rawText
            }
            ttsManager.speak(textToSpeak)
            updateProgressInDb(idx)
        }
    }

    private fun advanceToNextParagraph() {
        val paras = _currentParagraphs.value
        val nextIdx = _currentParagraphIndex.value + 1
        if (nextIdx < paras.size) {
            _currentParagraphIndex.value = nextIdx
            updateProgressInDb(nextIdx)
            playCurrentParagraph()
        } else {
            val book = _currentBook.value
            if (book != null && book.isBundled) {
                val curPage = paras.getOrNull(_currentParagraphIndex.value)?.pageNumber ?: book.currentPage
                if (curPage < book.totalPages) {
                    viewModelScope.launch {
                        val nextPageIdx = extractAndCachePageIfNeeded(book, curPage + 1, skipBlankForward = true)
                        if (nextPageIdx != null) {
                            _currentParagraphIndex.value = nextPageIdx
                            updateProgressInDb(nextPageIdx)
                            playCurrentParagraph()
                        } else {
                            ttsManager.stop()
                            _isBookFinished.value = true
                            val lastIdx = (_currentParagraphs.value.size - 1).coerceAtLeast(0)
                            _currentParagraphIndex.value = lastIdx
                            updateProgressInDb(lastIdx)
                        }
                    }
                    return
                }
            }
            ttsManager.stop()
            _isBookFinished.value = true
            val lastIdx = (paras.size - 1).coerceAtLeast(0)
            _currentParagraphIndex.value = lastIdx
            updateProgressInDb(lastIdx)
        }
    }

    fun setReadingSyncMode(mode: com.example.data.model.ReadingSyncMode) {
        _readingSyncMode.value = mode
    }

    fun dismissBookFinished() {
        _isBookFinished.value = false
    }

    fun onUserChangedPage(newPage: Int, continueNarrationIfPlaying: Boolean = true) {
        val book = _currentBook.value ?: return
        val totalPages = book.totalPages.coerceAtLeast(1)
        val safePage = newPage.coerceIn(1, totalPages)
        val progress = safePage.toFloat() / totalPages.toFloat()
        val paras = _currentParagraphs.value

        viewModelScope.launch {
            if (book.isBundled && paras.none { it.pageNumber == safePage }) {
                extractAndCachePageIfNeeded(book, safePage, skipBlankForward = false)
            }
            val activeParas = _currentParagraphs.value
            val activeIdx = activeParas.indexOfFirst { it.pageNumber == safePage }.takeIf { it != -1 }
                ?: _currentParagraphIndex.value

            repository.updateReadingProgress(book.id, activeIdx, safePage, progress)
            _currentBook.value = _currentBook.value?.copy(
                currentPage = safePage,
                currentParagraphIndex = activeIdx,
                progressPercent = progress
            )
            _currentParagraphIndex.value = activeIdx

            if (continueNarrationIfPlaying && isPlaying.value) {
                if (activeIdx in activeParas.indices) {
                    playCurrentParagraph()
                } else {
                    ttsManager.stop()
                }
            }
        }
    }

    fun nextParagraph() {
        advanceToNextParagraph()
    }

    fun previousParagraph() {
        val prevIdx = (_currentParagraphIndex.value - 1).coerceAtLeast(0)
        _currentParagraphIndex.value = prevIdx
        updateProgressInDb(prevIdx)
        if (isPlaying.value) {
            playCurrentParagraph()
        }
    }

    fun skipForward15Sec() {
        nextParagraph()
    }

    fun skipBackward15Sec() {
        previousParagraph()
    }

    fun nextChapter() {
        val paras = _currentParagraphs.value
        val currentIdx = _currentParagraphIndex.value
        val currentChapter = paras.getOrNull(currentIdx)?.chapterTitle ?: ""
        val nextChapterIdx = paras.indexOfFirst { it.paragraphIndex > currentIdx && it.chapterTitle != currentChapter }
        if (nextChapterIdx != -1) {
            playParagraph(nextChapterIdx)
        }
    }

    fun previousChapter() {
        val paras = _currentParagraphs.value
        val currentIdx = _currentParagraphIndex.value
        val currentChapter = paras.getOrNull(currentIdx)?.chapterTitle ?: ""
        val prevChapterIdx = paras.indexOfLast { it.paragraphIndex < currentIdx && it.chapterTitle != currentChapter }
        if (prevChapterIdx != -1) {
            playParagraph(prevChapterIdx)
        }
    }

    private fun updateProgressInDb(paragraphIndex: Int) {
        val book = _currentBook.value ?: return
        val total = _currentParagraphs.value.size
        val page = _currentParagraphs.value.getOrNull(paragraphIndex)?.pageNumber ?: book.currentPage
        val progress = if (book.isBundled) {
            (page.toFloat() / book.totalPages.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
        } else if (total > 0) {
            paragraphIndex.toFloat() / total.toFloat()
        } else 0f

        viewModelScope.launch {
            repository.updateReadingProgress(book.id, paragraphIndex, page, progress)
            _currentBook.value = _currentBook.value?.copy(
                currentParagraphIndex = paragraphIndex,
                currentPage = page,
                progressPercent = progress
            )
        }
    }

    fun toggleFavorite(book: Book) {
        viewModelScope.launch {
            repository.toggleFavorite(book.id)
            if (_currentBook.value?.id == book.id) {
                _currentBook.value = _currentBook.value?.copy(isFavorite = !book.isFavorite)
            }
        }
    }

    fun deleteBook(book: Book) {
        if (book.isBundled) return
        viewModelScope.launch {
            if (_currentBook.value?.id == book.id) {
                ttsManager.stop()
                _currentBook.value = null
                _currentParagraphs.value = emptyList()
            }
            repository.deleteBook(book.id)
        }
    }

    fun setSpeechRate(rate: Float) {
        ttsManager.setSpeechRate(rate)
        val book = _currentBook.value
        if (book != null && book.isBundled) {
            viewModelScope.launch {
                repository.updateSavedSpeechRate(book.id, rate)
                _currentBook.value = _currentBook.value?.copy(savedSpeechRate = rate)
            }
        }
    }

    fun setSpeechPitch(pitch: Float) {
        ttsManager.setSpeechPitch(pitch)
    }

    fun setVoice(voice: Voice) {
        ttsManager.setVoice(voice)
    }

    fun playSampleVoice(voice: Voice) {
        ttsManager.setVoice(voice)
        ttsManager.speak("Esta es una muestra de voz para AudioBook Reader.")
    }

    fun startSleepTimer(minutes: Int) {
        sleepTimerJob?.cancel()
        _sleepTimerMinutesLeft.value = minutes

        sleepTimerJob = viewModelScope.launch {
            var mins = minutes
            while (mins > 0) {
                delay(60_000)
                mins--
                _sleepTimerMinutesLeft.value = mins
            }
            ttsManager.stop()
            _sleepTimerMinutesLeft.value = null
        }
    }

    fun cancelSleepTimer() {
        sleepTimerJob?.cancel()
        _sleepTimerMinutesLeft.value = null
    }

    fun setReaderFontSize(size: Int) {
        _readerFontSize.value = size.coerceIn(12, 32)
    }

    fun setReaderTheme(theme: String) {
        _readerTheme.value = theme
    }

    fun scanAuthorizedFolders(context: Context) {
        if (_pdfScanProgress.value.isScanning) return
        _pdfScanSummary.value = null
        _pdfScanProgress.value = com.example.data.pdf.PdfScanProgress(isScanning = true)

        folderScanJob = viewModelScope.launch {
            try {
                val summary = repository.scanAllAuthorizedFolders(context) { scanned, newFound, fileName, folderName ->
                    _pdfScanProgress.value = com.example.data.pdf.PdfScanProgress(
                        isScanning = true,
                        scannedFilesCount = scanned,
                        newPdfsFound = newFound,
                        currentFileName = fileName,
                        currentFolderDisplayName = folderName
                    )
                }
                _pdfScanProgress.value = com.example.data.pdf.PdfScanProgress(isScanning = false)
                _pdfScanSummary.value = summary
            } catch (e: Exception) {
                _pdfScanProgress.value = com.example.data.pdf.PdfScanProgress(isScanning = false)
            }
        }
    }

    fun addFolderAndScan(context: Context, folderUri: Uri, displayName: String) {
        viewModelScope.launch {
            repository.addScannedFolder(context, folderUri, displayName)
            scanAuthorizedFolders(context)
        }
    }

    fun removeFolder(folder: com.example.data.model.ScannedFolderEntity) {
        viewModelScope.launch {
            repository.removeScannedFolder(folder)
        }
    }

    fun dismissPdfScanSummary() {
        _pdfScanSummary.value = null
    }

    fun discoverPdfsFromFolder(context: Context, folderUri: Uri, displayName: String) {
        if (_isDiscoveringPdfs.value) return
        pdfDiscoveryJob?.cancel()
        pdfDiscoveryJob = viewModelScope.launch {
            _isDiscoveringPdfs.value = true
            _pdfDiscoveryError.value = null
            _selectedScanFolderName.value = displayName
            _pdfDiscoveryStatusText.value = "Autorizando carpeta \"$displayName\"..."

            try {
                repository.addScannedFolder(context, folderUri, displayName)
                val existingBooks = repository.getAllBooksSync()
                val existingById = existingBooks.associateBy { it.id }

                val found = com.example.data.pdf.PdfFolderScanner.discoverPdfsInFolder(
                    context = context,
                    folderUri = folderUri,
                    folderDisplayName = displayName,
                    existingBooks = existingBooks
                ) { scanned, pdfsCount, currentName ->
                    _pdfDiscoveryStatusText.value = "Explorando ($scanned elementos, $pdfsCount PDF): $currentName"
                }

                // Merge with previously discovered items, avoiding duplicate URIs
                val existingCandidatesByUri = _pdfScanCandidates.value.associateBy { it.document.uri.toString() }.toMutableMap()
                for (doc in found) {
                    val key = doc.uri.toString()
                    val matchedBook = doc.existingBookId?.let { existingById[it] }
                    val prev = existingCandidatesByUri[key]
                    if (prev == null || prev.status != PdfImportItemStatus.IMPORTED) {
                        existingCandidatesByUri[key] = PdfScanCandidate(
                            document = doc,
                            status = if (doc.isAlreadyInLibrary) PdfImportItemStatus.ALREADY_IN_LIBRARY else PdfImportItemStatus.NEW,
                            importedBook = matchedBook
                        )
                    }
                }

                _pdfScanCandidates.value = existingCandidatesByUri.values.toList()
                _pdfDiscoveryStatusText.value = if (found.isEmpty()) {
                    "No se encontraron archivos PDF en \"$displayName\"."
                } else {
                    "${found.size} PDF encontrados en \"$displayName\"."
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _pdfDiscoveryError.value = "No se pudo explorar \"$displayName\": ${e.message ?: "Permiso revocado o carpeta inaccesible"}"
            } finally {
                _isDiscoveringPdfs.value = false
            }
        }
    }

    fun discoverPdfsFromAllAuthorizedFolders(context: Context) {
        if (_isDiscoveringPdfs.value) return
        pdfDiscoveryJob?.cancel()
        pdfDiscoveryJob = viewModelScope.launch {
            _isDiscoveringPdfs.value = true
            _pdfDiscoveryError.value = null
            _pdfDiscoveryStatusText.value = "Consultando carpetas autorizadas..."

            try {
                val folders = repository.getAllFoldersSync()
                if (folders.isEmpty()) {
                    _selectedScanFolderName.value = null
                    _pdfDiscoveryStatusText.value = "Aún no has seleccionado carpetas. Pulsa \"Seleccionar carpeta\" para elegir memoria interna o tarjeta SD."
                    return@launch
                }

                _selectedScanFolderName.value = if (folders.size == 1) folders.first().displayName else "${folders.size} carpetas autorizadas"
                val existingBooks = repository.getAllBooksSync()
                val existingById = existingBooks.associateBy { it.id }
                val seenUris = mutableSetOf<String>()
                val allFound = mutableListOf<com.example.data.pdf.ScannedPdfDocument>()
                var folderErrors = 0

                for (folder in folders) {
                    try {
                        val docs = com.example.data.pdf.PdfFolderScanner.discoverPdfsInFolder(
                            context = context,
                            folderUri = Uri.parse(folder.uriString),
                            folderDisplayName = folder.displayName,
                            existingBooks = existingBooks,
                            alreadyDiscoveredUris = seenUris
                        ) { scanned, _, currentName ->
                            _pdfDiscoveryStatusText.value = "Buscando en ${folder.displayName} ($scanned): $currentName"
                        }
                        docs.forEach { seenUris.add(it.uri.toString()) }
                        allFound.addAll(docs)
                    } catch (_: Exception) {
                        folderErrors++
                    }
                }

                _pdfScanCandidates.value = allFound.map { doc ->
                    val matchedBook = doc.existingBookId?.let { existingById[it] }
                    PdfScanCandidate(
                        document = doc,
                        status = if (doc.isAlreadyInLibrary) PdfImportItemStatus.ALREADY_IN_LIBRARY else PdfImportItemStatus.NEW,
                        importedBook = matchedBook
                    )
                }

                _pdfDiscoveryStatusText.value = buildString {
                    append("${allFound.size} PDF encontrados en ${folders.size} carpeta(s)")
                    if (folderErrors > 0) append(" • $folderErrors inaccesible(s)")
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _pdfDiscoveryError.value = "Error al escanear carpetas: ${e.message ?: "Error desconocido"}"
            } finally {
                _isDiscoveringPdfs.value = false
            }
        }
    }

    fun clearPdfDiscoveryError() {
        _pdfDiscoveryError.value = null
    }

    fun importAllDiscoveredPdfs() {
        if (_batchImportState.value.isImporting || _isImporting.value) {
            _pdfDiscoveryError.value = "Ya hay una importación en progreso. Espera a que termine o cancélala."
            return
        }

        val currentList = _pdfScanCandidates.value
        val toImportUris = currentList
            .filter { it.status == PdfImportItemStatus.NEW || it.status == PdfImportItemStatus.FAILED }
            .map { it.document.uri.toString() }
        val skippedDuplicates = currentList.count {
            it.status == PdfImportItemStatus.ALREADY_IN_LIBRARY || it.status == PdfImportItemStatus.IMPORTED
        }

        if (toImportUris.isEmpty()) {
            _pdfDiscoveryStatusText.value = "No hay nuevos PDF pendientes de importar."
            return
        }

        // Mark queued up-front
        val queuedSet = toImportUris.toHashSet()
        _pdfScanCandidates.value = currentList.map { cand ->
            if (cand.document.uri.toString() in queuedSet) {
                cand.copy(status = PdfImportItemStatus.QUEUED, errorMessage = null)
            } else cand
        }

        batchImportJob = viewModelScope.launch {
            var importedCount = 0
            var failedCount = 0

            _batchImportState.value = BatchPdfImportState(
                isImporting = true,
                currentIndex = 0,
                totalCount = toImportUris.size,
                currentFileName = "",
                currentFileProgress = 0f,
                currentStatusText = "Preparando importación secuencial...",
                importedCount = 0,
                failedCount = 0,
                skippedDuplicatesCount = skippedDuplicates
            )

            try {
                for ((idx, uriKey) in toImportUris.withIndex()) {
                    val candidate = _pdfScanCandidates.value.find { it.document.uri.toString() == uriKey } ?: continue
                    val doc = candidate.document

                    // Update candidate -> IMPORTING
                    updateCandidate(uriKey) {
                        it.copy(status = PdfImportItemStatus.IMPORTING, errorMessage = null)
                    }
                    _batchImportState.value = _batchImportState.value.copy(
                        currentIndex = idx + 1,
                        currentFileName = doc.fileName,
                        currentFileProgress = 0f,
                        currentStatusText = "Iniciando (${idx + 1}/${toImportUris.size})..."
                    )

                    try {
                        val importedBook = importDocumentSequentially(doc) { page, totalPages, statusText ->
                            val pageProgress = if (totalPages > 0) page.toFloat() / totalPages.toFloat() else 0f
                            _batchImportState.value = _batchImportState.value.copy(
                                currentFileProgress = pageProgress,
                                currentStatusText = statusText
                            )
                        }
                        importedCount++
                        updateCandidate(uriKey) {
                            it.copy(
                                status = PdfImportItemStatus.IMPORTED,
                                importedBook = importedBook,
                                errorMessage = null
                            )
                        }
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        failedCount++
                        val errMsg = e.message ?: "Archivo dañado, protegido o inaccesible"
                        updateCandidate(uriKey) {
                            it.copy(
                                status = PdfImportItemStatus.FAILED,
                                errorMessage = errMsg
                            )
                        }
                    }

                    _batchImportState.value = _batchImportState.value.copy(
                        importedCount = importedCount,
                        failedCount = failedCount
                    )
                }

                _batchImportState.value = _batchImportState.value.copy(
                    isImporting = false,
                    currentFileProgress = 1f,
                    currentStatusText = "Completado: $importedCount importados, $failedCount errores, $skippedDuplicates ya existentes."
                )
            } catch (e: kotlinx.coroutines.CancellationException) {
                _pdfScanCandidates.value = _pdfScanCandidates.value.map { cand ->
                    if (cand.status == PdfImportItemStatus.QUEUED || cand.status == PdfImportItemStatus.IMPORTING) {
                        cand.copy(status = PdfImportItemStatus.NEW)
                    } else cand
                }
                _batchImportState.value = _batchImportState.value.copy(
                    isImporting = false,
                    currentStatusText = "Importación cancelada ($importedCount importados antes de cancelar)."
                )
            }
        }
    }

    fun importSingleDiscoveredPdf(candidate: PdfScanCandidate, onSuccess: (Book) -> Unit = {}) {
        if (_batchImportState.value.isImporting || _isImporting.value) {
            _pdfDiscoveryError.value = "Ya hay una importación en progreso. Espera a que termine."
            return
        }

        val uriKey = candidate.document.uri.toString()
        batchImportJob = viewModelScope.launch {
            updateCandidate(uriKey) { it.copy(status = PdfImportItemStatus.IMPORTING, errorMessage = null) }
            _batchImportState.value = BatchPdfImportState(
                isImporting = true,
                currentIndex = 1,
                totalCount = 1,
                currentFileName = candidate.document.fileName,
                currentFileProgress = 0f,
                currentStatusText = "Analizando ${candidate.document.fileName}..."
            )
            try {
                val importedBook = importDocumentSequentially(candidate.document) { page, total, statusText ->
                    val p = if (total > 0) page.toFloat() / total.toFloat() else 0f
                    _batchImportState.value = _batchImportState.value.copy(
                        currentFileProgress = p,
                        currentStatusText = statusText
                    )
                }
                updateCandidate(uriKey) {
                    it.copy(status = PdfImportItemStatus.IMPORTED, importedBook = importedBook, errorMessage = null)
                }
                _batchImportState.value = _batchImportState.value.copy(
                    isImporting = false,
                    currentFileProgress = 1f,
                    importedCount = 1,
                    currentStatusText = "\"${importedBook.title}\" añadido a la biblioteca."
                )
                onSuccess(importedBook)
            } catch (e: kotlinx.coroutines.CancellationException) {
                updateCandidate(uriKey) { it.copy(status = PdfImportItemStatus.NEW) }
                _batchImportState.value = _batchImportState.value.copy(isImporting = false, currentStatusText = "Importación cancelada.")
            } catch (e: Exception) {
                val errMsg = e.message ?: "Archivo dañado, protegido o inaccesible"
                updateCandidate(uriKey) { it.copy(status = PdfImportItemStatus.FAILED, errorMessage = errMsg) }
                _batchImportState.value = _batchImportState.value.copy(
                    isImporting = false,
                    failedCount = 1,
                    currentStatusText = "Error al importar: $errMsg"
                )
            }
        }
    }

    fun cancelBatchImport() {
        batchImportJob?.cancel()
        batchImportJob = null
    }

    private suspend fun importDocumentSequentially(
        doc: com.example.data.pdf.ScannedPdfDocument,
        onProgress: (page: Int, totalPages: Int, statusText: String) -> Unit
    ): Book {
        val result = HybridPdfEngine.processPdf(
            context = getApplication(),
            pdfUri = doc.uri,
            originalFileName = doc.fileName,
            selectedLanguage = _selectedOcrLanguage.value,
            onProgress = onProgress
        )

        val finalPath = result.localFilePath.ifBlank { doc.uri.toString() }

        // Avoid duplicates if the same title/size or URI was added right before
        val existingBooks = repository.getAllBooksSync()
        val existingMatch = existingBooks.find {
            it.filePath == doc.uri.toString() ||
                it.filePath == finalPath ||
                (it.title.trim().equals(result.title.trim(), ignoreCase = true) &&
                    doc.sizeBytes > 0L && it.fileSizeBytes == doc.sizeBytes)
        }

        if (existingMatch != null) {
            // Update paragraphs if quick-scanned book didn't have them yet
            if (repository.getParagraphsForBookSync(existingMatch.id).isEmpty() && result.paragraphs.isNotEmpty()) {
                val updated = existingMatch.copy(
                    filePath = finalPath,
                    totalPages = result.totalPages.coerceAtLeast(existingMatch.totalPages),
                    totalParagraphs = result.paragraphs.size,
                    isOcrProcessed = result.ocrPageCount > 0,
                    hasLowConfidencePages = result.hasLowConfidencePages,
                    ocrPageCount = result.ocrPageCount,
                    digitalPageCount = result.digitalPageCount
                )
                repository.updateBookWithParagraphs(updated, result.paragraphs)
                return updated
            }
            return existingMatch
        }

        val book = Book(
            title = result.title,
            author = result.author,
            filePath = finalPath,
            totalPages = result.totalPages,
            totalParagraphs = result.paragraphs.size,
            currentParagraphIndex = 0,
            currentPage = 1,
            progressPercent = 0f,
            fileSizeBytes = doc.sizeBytes,
            isOcrProcessed = result.ocrPageCount > 0,
            hasLowConfidencePages = result.hasLowConfidencePages,
            ocrPageCount = result.ocrPageCount,
            digitalPageCount = result.digitalPageCount
        )

        val newBookId = repository.insertImportedBook(book, result.paragraphs)
        return repository.getBookByIdSync(newBookId) ?: book.copy(id = newBookId)
    }

    private fun updateCandidate(
        uriKey: String,
        transform: (PdfScanCandidate) -> PdfScanCandidate
    ) {
        _pdfScanCandidates.value = _pdfScanCandidates.value.map { cand ->
            if (cand.document.uri.toString() == uriKey) transform(cand) else cand
        }
    }

    fun cancelFolderScan() {
        folderScanJob?.cancel()
        folderScanJob = null
        _pdfScanProgress.value = com.example.data.pdf.PdfScanProgress(isScanning = false)
    }

    override fun onCleared() {
        super.onCleared()
        folderScanJob?.cancel()
        pdfDiscoveryJob?.cancel()
        batchImportJob?.cancel()
        ttsManager.release()
    }
}

enum class PdfImportItemStatus {
    NEW,
    ALREADY_IN_LIBRARY,
    QUEUED,
    IMPORTING,
    IMPORTED,
    FAILED
}

data class PdfScanCandidate(
    val document: com.example.data.pdf.ScannedPdfDocument,
    val status: PdfImportItemStatus,
    val importedBook: Book? = null,
    val errorMessage: String? = null
)

data class BatchPdfImportState(
    val isImporting: Boolean = false,
    val currentIndex: Int = 0,
    val totalCount: Int = 0,
    val currentFileName: String = "",
    val currentFileProgress: Float = 0f,
    val currentStatusText: String = "",
    val importedCount: Int = 0,
    val failedCount: Int = 0,
    val skippedDuplicatesCount: Int = 0
)
