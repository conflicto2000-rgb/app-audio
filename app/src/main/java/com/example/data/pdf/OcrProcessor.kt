package com.example.data.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.coroutineContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs
import kotlin.math.max

/**
 * Idioma guía para análisis, normalización y revisión del OCR.
 * El motor instalado en dispositivo es ML Kit Latin (común para idiomas latinos).
 */
enum class OcrLanguage(val code: String, val displayName: String) {
    AUTO("auto", "Automático"),
    SPANISH("es", "Español"),
    ENGLISH("en", "Inglés"),
    LATIN("la", "Latín"),
    FRENCH("fr", "Francés"),
    GERMAN("de", "Alemán")
}

/**
 * Descriptor transparente de modelos OCR instalados u opcionales externos.
 */
data class OcrModelInfo(
    val id: String,
    val name: String,
    val engine: String,
    val isInstalled: Boolean,
    val isOfflineCapable: Boolean,
    val supportsFraktur: Boolean,
    val supportsHandwriting: Boolean,
    val approxSizeMb: Int,
    val license: String,
    val languages: String,
    val compatibilityNote: String,
    val installInstructions: String
)

/**
 * Candidato OCR obtenido con una estrategia de preprocesamiento específica.
 */
data class OcrCandidate(
    val id: String,
    val mode: PreprocessingMode,
    val fullText: String,
    val modernText: String,
    val qualityScore: Float,
    val legitimateWordRatio: Float,
    val doubtfulCount: Int,
    val blockCount: Int,
    val rankScore: Float,
    val summary: String
)

/**
 * Estado honesto del motor OCR y sus capacidades reales.
 */
data class OcrEngineStatus(
    val isAvailable: Boolean,
    val engineName: String,
    val supportedLanguagesSummary: String,
    val historicalTypographySummary: String,
    val isOfflineCapable: Boolean,
    val installedModels: List<OcrModelInfo> = emptyList(),
    val optionalExternalModels: List<OcrModelInfo> = emptyList(),
    val notes: String = ""
)

/**
 * Resultado completo del reconocimiento OCR V2 con preservación dual y trazabilidad multicandidato.
 */
data class OcrPageResult(
    val fullText: String,
    val paragraphs: List<String>,
    val nativeConfidence: Float? = null,
    val qualityScore: Float = 1.0f,
    val isMultiColumn: Boolean = false,
    val blockCount: Int = 0,
    val preprocessingUsed: PreprocessingMode = PreprocessingMode.STANDARD,
    val detectedAngle: Float = 0f,
    val modernText: String = fullText,
    val candidates: List<OcrCandidate> = emptyList(),
    val doubtfulTokens: List<DoubtfulToken> = emptyList(),
    val detectedLanguage: DetectedLanguage = DetectedLanguage.UNKNOWN,
    val typographyTraits: TypographyTraits? = null,
    val imageProfile: PageImageProfile? = null,
    val selectedModelId: String = OcrProcessor.MLKIT_LATIN_MODEL_ID,
    val needsManualReview: Boolean = false,
    val footnotes: List<String> = emptyList(),
    val selectedCandidateId: String? = null
)

/**
 * Compact per-page OCR V2 metadata persisted in SharedPreferences/UI state
 * without changing the Room database schema version.
 */
data class OcrPageMetadata(
    val pageNumber: Int,
    val preprocessingUsed: PreprocessingMode,
    val detectedLanguage: DetectedLanguage,
    val qualityScore: Float,
    val legitimateWordRatio: Float,
    val doubtfulCount: Int,
    val doubtfulTokensSummary: String,
    val typographySummary: String,
    val selectedModelId: String,
    val selectedCandidateId: String? = null,
    val candidates: List<OcrCandidate> = emptyList(),
    val footnotes: List<String> = emptyList(),
    val needsManualReview: Boolean = false,
    val detectedAngle: Float = 0f,
    val isMultiColumn: Boolean = false
)

fun OcrPageResult.toMetadata(pageNumber: Int): OcrPageMetadata {
    val summary = if (doubtfulTokens.isEmpty()) {
        ""
    } else {
        doubtfulTokens.take(12).joinToString(", ") { it.token }
    }
    val derivedLegitimateRatio = candidates.firstOrNull { it.id == selectedCandidateId }?.legitimateWordRatio
        ?: candidates.firstOrNull()?.legitimateWordRatio
        ?: if (fullText.isBlank()) 0f else TextQualityAnalyzer.analyze(fullText).legitimateWordRatio
    return OcrPageMetadata(
        pageNumber = pageNumber,
        preprocessingUsed = preprocessingUsed,
        detectedLanguage = detectedLanguage,
        qualityScore = qualityScore,
        legitimateWordRatio = derivedLegitimateRatio,
        doubtfulCount = doubtfulTokens.size,
        doubtfulTokensSummary = summary,
        typographySummary = typographyTraits?.summary ?: "Estándar",
        selectedModelId = selectedModelId,
        selectedCandidateId = selectedCandidateId,
        candidates = candidates,
        footnotes = footnotes,
        needsManualReview = needsManualReview,
        detectedAngle = detectedAngle,
        isMultiColumn = isMultiColumn
    )
}

/**
 * Procesador OCR multicandidato V2 sobre ML Kit Latin Offline.
 *
 * No simula soporte para escritura manuscrita ni tipografía Fraktur: expone con total
 * transparencia qué modelos están instalados realmente y cuáles pueden integrarse de forma
 * externa mediante Tesseract 5 / Tess4Android.
 */
class OcrProcessor {

    companion object {
        private val sharedProcessor by lazy { OcrProcessor() }

        suspend fun recognizePage(
            page: PdfRenderer.Page,
            pageNumber: Int = 1,
            language: OcrLanguage = OcrLanguage.SPANISH,
            forcedPreprocessing: PreprocessingMode? = null
        ): OcrPageResult {
            val baseW = page.width.coerceAtLeast(1)
            val baseH = page.height.coerceAtLeast(1)
            val maxSide = maxOf(baseW, baseH)
            val scale = 2.0f.coerceAtMost(2400f / maxSide.toFloat()).coerceAtLeast(0.5f)
            val targetW = (baseW * scale).toInt().coerceAtLeast(1)
            val targetH = (baseH * scale).toInt().coerceAtLeast(1)
            val bitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
            return try {
                val canvas = Canvas(bitmap)
                canvas.drawColor(Color.WHITE)
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                sharedProcessor.recognizeBitmapAdaptive(
                    rawBitmap = bitmap,
                    language = language,
                    forcedPreprocessing = forcedPreprocessing,
                    pageNumber = pageNumber
                )
            } finally {
                bitmap.recycle()
            }
        }
        const val MLKIT_LATIN_MODEL_ID = "mlkit_latin_v16"
        const val TESS_SPA_OLD_MODEL_ID = "tess_spa_old"
        const val TESS_FRK_MODEL_ID = "tess_frk"
        const val TESS_DEU_LATF_MODEL_ID = "tess_deu_latf"

        private const val MAX_CACHE_ENTRIES = 24
        private const val TARGET_GOOD_QUALITY = 0.80f
        private const val MAX_EXTRA_CANDIDATE_PASSES = 3

        private val cache = object : LinkedHashMap<String, OcrPageResult>(MAX_CACHE_ENTRIES, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, OcrPageResult>?): Boolean {
                return size > MAX_CACHE_ENTRIES
            }
        }

        fun getInstalledModels(): List<OcrModelInfo> = listOf(
            OcrModelInfo(
                id = MLKIT_LATIN_MODEL_ID,
                name = "ML Kit Reconocimiento de Texto Latino",
                engine = "Google ML Kit 16.0.1",
                isInstalled = true,
                isOfflineCapable = true,
                supportsFraktur = false,
                supportsHandwriting = false,
                approxSizeMb = 5,
                license = "Apache 2.0 / ML Kit Terms",
                languages = "Español, Inglés, Latín, Francés, Alemán y alfabetos latinos",
                compatibilityNote = "Excelente para libros impresos modernos y clásicos con serifa legible. Limitado en Fraktur/gótica cerrada y no soporta manuscritos (HTR).",
                installInstructions = "Ya incluido en la aplicación. Funciona 100% sin conexión."
            )
        )

        fun getOptionalExternalModels(): List<OcrModelInfo> = listOf(
            OcrModelInfo(
                id = TESS_SPA_OLD_MODEL_ID,
                name = "Español antiguo (spa_old)",
                engine = "Tesseract 5 / Tess4Android (no instalado)",
                isInstalled = false,
                isOfflineCapable = true,
                supportsFraktur = false,
                supportsHandwriting = false,
                approxSizeMb = 15,
                license = "Apache 2.0",
                languages = "Español histórico (siglos XVI–XIX)",
                compatibilityNote = "Entrenado específicamente para s larga (ſ), ligaduras antiguas y tipografía clásica castellana.",
                installInstructions = "Requiere integrar Tess4Android (o Tesseract 5) y copiar spa_old.traineddata en app/src/main/assets/tessdata/."
            ),
            OcrModelInfo(
                id = TESS_FRK_MODEL_ID,
                name = "Fraktur / Gótica (frk)",
                engine = "Tesseract 5 / Tess4Android (no instalado)",
                isInstalled = false,
                isOfflineCapable = true,
                supportsFraktur = true,
                supportsHandwriting = false,
                approxSizeMb = 10,
                license = "Apache 2.0",
                languages = "Impresos en tipografía gótica y Fraktur",
                compatibilityNote = "Necesario para libros en letra gótica/Fraktur donde ML Kit Latin suele confundir caracteres.",
                installInstructions = "Integrar Tess4Android y añadir frk.traineddata desde tessdata_best/tessdata_fast a tessdata/."
            ),
            OcrModelInfo(
                id = TESS_DEU_LATF_MODEL_ID,
                name = "Alemán Fraktur histórico (deu_latf)",
                engine = "Tesseract 5 / Tess4Android (no instalado)",
                isInstalled = false,
                isOfflineCapable = true,
                supportsFraktur = true,
                supportsHandwriting = false,
                approxSizeMb = 12,
                license = "Apache 2.0",
                languages = "Alemán antiguo en alfabeto Fraktur (Latf)",
                compatibilityNote = "Especializado en obras históricas alemanas con grafía Fraktur y diéresis arcaicas.",
                installInstructions = "Integrar Tess4Android y añadir deu_latf.traineddata en tessdata/."
            )
        )

        fun clearCache() {
            synchronized(cache) {
                cache.clear()
            }
        }

        fun checkEngineStatus(context: Context): OcrEngineStatus {
            val installed = getInstalledModels()
            val optional = getOptionalExternalModels()
            return OcrEngineStatus(
                isAvailable = true,
                engineName = "ML Kit Latin Offline V2 (Multicandidato)",
                supportedLanguagesSummary = "Español, Inglés, Latín, Francés y Alemán (alfabeto latino).",
                historicalTypographySummary = "Optimizado con preprocesamiento Sauvola/Niblack y corrección de sombras para libros antiguos en serifa. No incluye modelos Fraktur ni escritura manuscrita (HTR) instalados.",
                isOfflineCapable = true,
                installedModels = installed,
                optionalExternalModels = optional,
                notes = "Para Fraktur o español antiguo nativo se recomienda integrar opcionalmente Tesseract 5 (spa_old.traineddata, frk.traineddata, deu_latf.traineddata)."
            )
        }

        /**
         * Calcula la puntuación de selección multicandidato preservando ortografía histórica.
         */
        fun rankCandidateScore(
            qualityReport: QualityReport,
            blockCount: Int,
            textLength: Int
        ): Float {
            if (textLength == 0) return 0f
            val doubtfulRatio = if (qualityReport.totalWords > 0) {
                qualityReport.doubtfulTokens.size.toFloat() / qualityReport.totalWords.toFloat()
            } else {
                1f
            }
            val blockBonus = (blockCount.coerceAtMost(6) / 6f) * 0.04f
            val lengthFactor = when {
                textLength >= 120 -> 0.05f
                textLength >= 40 -> 0.03f
                else -> 0.01f
            }
            val raw = (qualityReport.score * 0.62f) +
                (qualityReport.legitimateWordRatio * 0.28f) +
                blockBonus +
                lengthFactor -
                (doubtfulRatio * 0.30f)
            return raw.coerceIn(0f, 1f)
        }
    }

    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    /**
     * Alias compatible para reconocer una página desde un bitmap con pipeline adaptativo.
     */
    suspend fun recognizePage(
        bitmap: Bitmap,
        language: OcrLanguage = OcrLanguage.SPANISH,
        forcedPreprocessing: PreprocessingMode? = null,
        pageNumber: Int = 1
    ): OcrPageResult = recognizeBitmapAdaptive(
        rawBitmap = bitmap,
        language = language,
        forcedPreprocessing = forcedPreprocessing,
        pageNumber = pageNumber
    )

    /**
     * Ejecuta el flujo OCR multicandidato completo:
     * 1. Caché LRU por huella de imagen, idioma y filtro.
     * 2. Recorte de bordes oscuros (reciclando correctamente el bitmap temporal).
     * 3. Perfilado visual de la página + orientación + inclinación.
     * 4. Reconocimiento inicial y evaluación de calidad histórica.
     * 5. Passes adicionales con filtros recomendados si la calidad es insuficiente.
     * 6. Selección del mejor candidato preservando grafías originales y generando versión moderna.
     */
    suspend fun recognizeBitmapAdaptive(
        rawBitmap: Bitmap,
        language: OcrLanguage = OcrLanguage.SPANISH,
        forcedPreprocessing: PreprocessingMode? = null,
        pageNumber: Int = 1
    ): OcrPageResult {
        coroutineContext.ensureActive()

        val cacheKey = buildCacheKey(rawBitmap, language, forcedPreprocessing, pageNumber)
        synchronized(cache) {
            cache[cacheKey]?.let { return it }
        }

        val trimmedBitmap = ImagePreprocessor.trimScannerBorders(rawBitmap)
        var orientedBitmap: Bitmap = trimmedBitmap
        var deskewedBitmap: Bitmap = trimmedBitmap
        try {
            val profile = ImagePreprocessor.analyzePageProfile(trimmedBitmap)
            coroutineContext.ensureActive()

            if (profile.orientationHintDegrees != 0) {
                orientedBitmap = ImagePreprocessor.rotateBitmap(
                    trimmedBitmap,
                    profile.orientationHintDegrees.toFloat()
                )
            }

            val skewResult = ImagePreprocessor.deskew(orientedBitmap)
            deskewedBitmap = skewResult.bitmap
            val workingBitmap = deskewedBitmap
            val detectedAngle = skewResult.angleDegrees

            val candidateModes = if (forcedPreprocessing != null) {
                listOf(forcedPreprocessing)
            } else {
                profile.recommendedModes.ifEmpty { listOf(PreprocessingMode.STANDARD) }
            }

            val candidates = mutableListOf<OcrCandidate>()
            var bestResult: OcrPageResult? = null
            var bestRank = -1f

            for ((index, mode) in candidateModes.withIndex()) {
                coroutineContext.ensureActive()
                if (forcedPreprocessing == null && index > MAX_EXTRA_CANDIDATE_PASSES) break

                val pass = runSinglePass(
                    source = workingBitmap,
                    mode = mode,
                    language = language,
                    pageNumber = pageNumber,
                    detectedAngle = detectedAngle,
                    imageProfile = profile
                )

                val candidateId = "cand_${index}_${mode.id}"
                val candidateRank = rankCandidateScore(
                    qualityReport = pass.qualityReport,
                    blockCount = pass.result.blockCount,
                    textLength = pass.result.fullText.length
                )
                val summary = "${mode.displayName} · ${(pass.result.qualityScore * 100).toInt()}% calidad · ${pass.result.doubtfulTokens.size} dudosa(s)"

                candidates.add(
                    OcrCandidate(
                        id = candidateId,
                        mode = mode,
                        fullText = pass.result.fullText,
                        modernText = pass.result.modernText,
                        qualityScore = pass.result.qualityScore,
                        legitimateWordRatio = pass.qualityReport.legitimateWordRatio,
                        doubtfulCount = pass.result.doubtfulTokens.size,
                        blockCount = pass.result.blockCount,
                        rankScore = candidateRank,
                        summary = summary
                    )
                )

                if (candidateRank > bestRank) {
                    bestRank = candidateRank
                    bestResult = pass.result.copy(selectedCandidateId = candidateId)
                }

                // Detener temprano si el primer intento ya alcanza calidad sobresaliente
                val doubtfulRatio = if (pass.qualityReport.totalWords > 0) {
                    pass.result.doubtfulTokens.size.toFloat() / pass.qualityReport.totalWords.toFloat()
                } else {
                    1f
                }
                if (forcedPreprocessing == null &&
                    pass.result.qualityScore >= TARGET_GOOD_QUALITY &&
                    doubtfulRatio <= 0.05f &&
                    !pass.qualityReport.isCorrupted
                ) {
                    break
                }
            }

            val finalCandidates = candidates.sortedByDescending { it.rankScore }
            val chosen = (bestResult ?: OcrPageResult(
                fullText = "",
                paragraphs = emptyList(),
                qualityScore = 0f,
                preprocessingUsed = candidateModes.first(),
                detectedAngle = detectedAngle,
                imageProfile = profile,
                needsManualReview = true
            )).copy(
                candidates = finalCandidates,
                selectedCandidateId = bestResult?.selectedCandidateId ?: finalCandidates.firstOrNull()?.id
            )

            synchronized(cache) {
                cache[cacheKey] = chosen
            }
            return chosen
        } finally {
            if (deskewedBitmap !== orientedBitmap && deskewedBitmap !== trimmedBitmap && deskewedBitmap !== rawBitmap) {
                deskewedBitmap.recycle()
            }
            if (orientedBitmap !== trimmedBitmap && orientedBitmap !== rawBitmap) {
                orientedBitmap.recycle()
            }
            if (trimmedBitmap !== rawBitmap) {
                trimmedBitmap.recycle()
            }
        }
    }

    /**
     * Reconocimiento directo sin búsqueda multicandidato (útil para capturas rápidas de Lens Reader).
     */
    suspend fun recognizeBitmapDirect(
        bitmap: Bitmap,
        language: OcrLanguage = OcrLanguage.SPANISH,
        preprocessingMode: PreprocessingMode = PreprocessingMode.STANDARD,
        pageNumber: Int = 1
    ): OcrPageResult {
        coroutineContext.ensureActive()
        val pass = runSinglePass(
            source = bitmap,
            mode = preprocessingMode,
            language = language,
            pageNumber = pageNumber,
            detectedAngle = 0f,
            imageProfile = null
        )
        val cand = OcrCandidate(
            id = "direct_${preprocessingMode.id}",
            mode = preprocessingMode,
            fullText = pass.result.fullText,
            modernText = pass.result.modernText,
            qualityScore = pass.result.qualityScore,
            legitimateWordRatio = pass.qualityReport.legitimateWordRatio,
            doubtfulCount = pass.result.doubtfulTokens.size,
            blockCount = pass.result.blockCount,
            rankScore = rankCandidateScore(
                pass.qualityReport,
                pass.result.blockCount,
                pass.result.fullText.length
            ),
            summary = "${preprocessingMode.displayName} · Directo"
        )
        return pass.result.copy(
            candidates = listOf(cand),
            selectedCandidateId = cand.id
        )
    }

    /**
     * Método heredado mantenido por compatibilidad.
     */
    suspend fun recognizeBitmap(bitmap: Bitmap): String {
        return recognizeBitmapDirect(bitmap).fullText
    }

    fun close() {
        try {
            recognizer.close()
        } catch (_: Exception) {
            // Ignorar cierre repetido
        }
    }

    private data class SinglePassOutput(
        val result: OcrPageResult,
        val qualityReport: QualityReport
    )

    private suspend fun runSinglePass(
        source: Bitmap,
        mode: PreprocessingMode,
        language: OcrLanguage,
        pageNumber: Int,
        detectedAngle: Float,
        imageProfile: PageImageProfile?
    ): SinglePassOutput {
        val processed = ImagePreprocessor.preprocess(source, mode)
        val visionText = try {
            val inputImage = InputImage.fromBitmap(processed, 0)
            recognizeInputImage(inputImage)
        } finally {
            if (processed !== source) {
                processed.recycle()
            }
        }

        val ordered = orderBlocksPreservingColumns(visionText, source.width)
        val reconstructed = TextReconstructor.reconstructStructured(
            rawText = ordered.orderedText,
            previousPageTrailingHyphen = null,
            pageNumber = pageNumber,
            preserveOriginalGlyphs = true
        )

        val originalFullText = reconstructed.fullText.ifBlank { ordered.orderedText.trim() }
        val quality = TextQualityAnalyzer.analyze(originalFullText)
        val effectiveLang = when (language) {
            OcrLanguage.AUTO -> when (quality.detectedLanguage) {
                DetectedLanguage.LATIN -> OcrLanguage.LATIN
                DetectedLanguage.ENGLISH -> OcrLanguage.ENGLISH
                DetectedLanguage.FRENCH -> OcrLanguage.FRENCH
                DetectedLanguage.GERMAN -> OcrLanguage.GERMAN
                else -> OcrLanguage.SPANISH
            }
            else -> language
        }
        val modernText = HistoricalOrthographyNormalizer.normalizeForNarration(originalFullText, effectiveLang)

        val result = OcrPageResult(
            fullText = originalFullText,
            paragraphs = reconstructed.bodyParagraphs.ifEmpty {
                if (originalFullText.isBlank()) emptyList() else listOf(originalFullText)
            },
            nativeConfidence = ordered.nativeConfidence,
            qualityScore = quality.score,
            isMultiColumn = ordered.isMultiColumn,
            blockCount = visionText.textBlocks.size,
            preprocessingUsed = mode,
            detectedAngle = detectedAngle,
            modernText = modernText,
            doubtfulTokens = quality.doubtfulTokens,
            detectedLanguage = quality.detectedLanguage,
            typographyTraits = quality.typographyTraits,
            imageProfile = imageProfile,
            selectedModelId = MLKIT_LATIN_MODEL_ID,
            needsManualReview = quality.needsManualReview,
            footnotes = reconstructed.footnotes
        )
        return SinglePassOutput(result, quality)
    }

    private suspend fun recognizeInputImage(inputImage: InputImage): Text =
        suspendCancellableCoroutine { continuation ->
            recognizer.process(inputImage)
                .addOnSuccessListener { visionText ->
                    if (continuation.isActive) {
                        continuation.resume(visionText)
                    }
                }
                .addOnFailureListener { exception ->
                    if (continuation.isActive) {
                        continuation.resumeWithException(exception)
                    }
                }
        }

    private data class OrderedTextResult(
        val orderedText: String,
        val isMultiColumn: Boolean,
        val nativeConfidence: Float?
    )

    /**
     * Ordena bloques ML Kit separando encabezados/pies que cruzan toda la página
     * de columnas izquierda/derecha para evitar intercalar texto entre columnas.
     */
    private fun orderBlocksPreservingColumns(visionText: Text, pageWidth: Int): OrderedTextResult {
        val blocks = visionText.textBlocks
        if (blocks.isEmpty()) {
            return OrderedTextResult("", false, null)
        }

        val validBlocks = blocks.filter { it.text.isNotBlank() }
        if (validBlocks.isEmpty()) {
            return OrderedTextResult("", false, null)
        }

        val width = pageWidth.coerceAtLeast(1)
        val spanning = mutableListOf<Text.TextBlock>()
        val leftCol = mutableListOf<Text.TextBlock>()
        val rightCol = mutableListOf<Text.TextBlock>()

        for (block in validBlocks) {
            val box = block.boundingBox
            if (box == null) {
                spanning.add(block)
                continue
            }
            val blockWidthRatio = box.width().toFloat() / width.toFloat()
            val centerRatio = box.exactCenterX() / width.toFloat()
            when {
                blockWidthRatio >= 0.56f -> spanning.add(block)
                centerRatio < 0.48f -> leftCol.add(block)
                else -> rightCol.add(block)
            }
        }

        val hasTrueTwoColumns = leftCol.size >= 2 && rightCol.size >= 2
        val orderedBlocks = if (hasTrueTwoColumns) {
            val midTop = minOf(
                leftCol.minOfOrNull { it.boundingBox?.top ?: 0 } ?: 0,
                rightCol.minOfOrNull { it.boundingBox?.top ?: 0 } ?: 0
            )
            val midBottom = maxOf(
                leftCol.maxOfOrNull { it.boundingBox?.bottom ?: 0 } ?: Int.MAX_VALUE,
                rightCol.maxOfOrNull { it.boundingBox?.bottom ?: 0 } ?: Int.MAX_VALUE
            )
            val topSpan = spanning.filter { (it.boundingBox?.bottom ?: 0) <= midTop + 16 }
                .sortedBy { it.boundingBox?.top ?: 0 }
            val bottomSpan = spanning.filter { (it.boundingBox?.top ?: 0) >= midBottom - 16 }
                .sortedBy { it.boundingBox?.top ?: 0 }
            val middleSpan = spanning.filter { it !in topSpan && it !in bottomSpan }
                .sortedBy { it.boundingBox?.top ?: 0 }

            buildList {
                addAll(topSpan)
                addAll(leftCol.sortedBy { it.boundingBox?.top ?: 0 })
                addAll(rightCol.sortedBy { it.boundingBox?.top ?: 0 })
                addAll(middleSpan)
                addAll(bottomSpan)
            }
        } else {
            validBlocks.sortedWith(
                compareBy(
                    { (it.boundingBox?.top ?: 0) / 24 },
                    { it.boundingBox?.left ?: 0 }
                )
            )
        }

        val text = orderedBlocks.joinToString("\n\n") { it.text.trim() }

        // ML Kit Latin puede exponer confianza a nivel de línea/elemento en algunas versiones
        val confidences = mutableListOf<Float>()
        for (block in orderedBlocks) {
            for (line in block.lines) {
                line.confidence?.let { confidences.add(it) }
            }
        }
        val avgConf = if (confidences.isNotEmpty()) confidences.average().toFloat() else null

        return OrderedTextResult(
            orderedText = text,
            isMultiColumn = hasTrueTwoColumns,
            nativeConfidence = avgConf
        )
    }

    private fun buildCacheKey(
        bitmap: Bitmap,
        language: OcrLanguage,
        forcedPreprocessing: PreprocessingMode?,
        pageNumber: Int
    ): String {
        val w = bitmap.width
        val h = bitmap.height
        val stepX = max(1, w / 8)
        val stepY = max(1, h / 8)
        var hash = 17L
        hash = 31L * hash + w
        hash = 31L * hash + h
        var y = stepY / 2
        while (y < h) {
            var x = stepX / 2
            while (x < w) {
                val p = bitmap.getPixel(x, y)
                val l = (Color.red(p) * 3 + Color.green(p) * 6 + Color.blue(p)) / 10
                hash = 31L * hash + l
                x += stepX
            }
            y += stepY
        }
        return "${hash}_${language.code}_${forcedPreprocessing?.id ?: "auto"}_$pageNumber"
    }
}
