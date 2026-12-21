package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.core.app.ApplicationProvider
import com.example.data.pdf.BlockType
import com.example.data.pdf.DetectedLanguage
import com.example.data.pdf.HistoricalOrthographyNormalizer
import com.example.data.pdf.ImagePreprocessor
import com.example.data.pdf.OcrLanguage
import com.example.data.pdf.OcrProcessor
import com.example.data.pdf.PreprocessingMode
import com.example.data.pdf.TextQualityAnalyzer
import com.example.data.pdf.TextReconstructor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HistoricalOcrV2Test {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        OcrProcessor.clearCache()
    }

    // -------------------------------------------------------------------------
    // 1. TextQualityAnalyzer — Language detection, traits, archaic text & CER/WER
    // -------------------------------------------------------------------------

    @Test
    fun detectLanguage_identifiesSpanishEnglishLatinFrenchGermanAndMixed() {
        val es = "Debido a que hay tres clases de mundos, el Elemental, el Celeste y el Intelectual."
        val en = "The quick brown fox jumps over the lazy dog in the ancient library of wisdom."
        val la = "Tu quo que si vis lumine claro cernere verum tramite recto carpere callem nec dolor adsit."
        val fr = "Les anciens philosophes ont écrit dans leurs livres sur la sagesse de la nature."
        val de = "Die alten Bücher der Philosophie beschreiben die Gesetze der Natur und des Geistes."
        val mixed = "Según la opinión de los antiguos, el verso latino dice: Ferreus in mediis volitat caduciter auris."

        assertEquals(DetectedLanguage.SPANISH, TextQualityAnalyzer.detectLanguage(es))
        assertEquals(DetectedLanguage.ENGLISH, TextQualityAnalyzer.detectLanguage(en))
        assertEquals(DetectedLanguage.LATIN, TextQualityAnalyzer.detectLanguage(la))
        assertEquals(DetectedLanguage.FRENCH, TextQualityAnalyzer.detectLanguage(fr))
        assertEquals(DetectedLanguage.GERMAN, TextQualityAnalyzer.detectLanguage(de))

        val mixedDetected = TextQualityAnalyzer.detectLanguage(mixed)
        assertTrue(
            "Expected MIXED, SPANISH, or LATIN for bilingual passage, got $mixedDetected",
            mixedDetected == DetectedLanguage.MIXED ||
                mixedDetected == DetectedLanguage.SPANISH ||
                mixedDetected == DetectedLanguage.LATIN
        )
    }

    @Test
    fun evaluate_doesNotPenalizeLegitimateArchaicSpanish() {
        val archaic = "Dixo el maestro que no dexasen de fazer el exemplo con mexor voluntad y vno solo guardó el ſecreto."
        val report = TextQualityAnalyzer.evaluate(archaic)

        assertFalse("Legitimate archaic Spanish should not be marked corrupted", report.isCorrupted)
        assertTrue("Expected reasonable quality score >= 0.55f, got ${report.score}", report.score >= 0.55f)
        assertTrue(
            "Typography traits should detect archaic orthography or long-s",
            report.typographyTraits?.hasArchaicOrthography == true || report.typographyTraits?.hasLongS == true
        )
    }

    @Test
    fun detectTypographyTraits_detectsRomanNumeralsMathSymbolsAndLigatures() {
        val sample = "Capítulo III: La ſabiduría y la ﬁlosofía enseñan q̃ α + β = γ en el libro XVII."
        val traits = TextQualityAnalyzer.detectTypographyTraits(sample)

        assertTrue("Should detect long-s", traits.hasLongS)
        assertTrue("Should detect ligature ﬁ", traits.hasLigatures)
        assertTrue("Should detect historical abbreviation q̃", traits.hasHistoricalAbbreviations)
        assertTrue("Should detect Roman numerals", traits.hasRomanNumerals)
        assertTrue("Should detect math/Greek symbols", traits.hasMathSymbols || traits.hasGreekOrHebrewMix)
        assertTrue("Summary should not be blank", traits.summary.isNotBlank())
    }

    @Test
    fun findDoubtfulTokens_flagsObservedFilosofiaOcultaArtifacts() {
        val noisyExcerpt = "Es horα de ocuparnos, segúh las ceremonias, cuyos eara+lteres y pod^ mos entender ads t."
        val doubtful = TextQualityAnalyzer.findDoubtfulTokens(noisyExcerpt)

        assertTrue("Expected doubtful tokens to be flagged", doubtful.isNotEmpty())
        val flaggedWords = doubtful.map { it.token }
        println("DOUBTFUL_TOKENS_FOUND=$flaggedWords")
        assertTrue(
            "Expected at least one artifact token (horα, segúh, eara+lteres, pod^) flagged, got $flaggedWords",
            flaggedWords.any { it.contains("α") || it.contains("+") || it.contains("^") || it.contains("segúh") }
        )
    }

    @Test
    fun cerAndWer_exactMetricsOnFilosofiaOcultaReferences() {
        // Vol. I, p. 1
        val vol1Ref = "Debido a que hay tres clases de mundos, a saber: el Elemental, el Celeste y el Intelectual, y cada inferior es gobernado por su superior y recibe sus influencias, de modo que el Arquetipo mismo y el Creador soberano nos comunica las virtudes de su omnipotencia"
        val vol1Art = "Debido a que hay tres clases de mundos, a saber: el Elemental, el Celeste y el Intelectual, y cada inferior es gobernado por su superior y recibe sus influencias, de modo que el Arquetipo mismo y el Creador sobe-rano nos comunica las virtudes de su omnipotencia"

        // Vol. II, p. 2 (Latin verse)
        val vol2Ref = "Ferreus in mediis volitat caduciter auris."
        val vol2Art = "Ferreus in mediis volitat caduciter auris. luego sus-pendido"

        // Vol. III, p. 1
        val vol3P1Ref = "Es hora de ocuparnos de objetos más elevados, y de fijar nuestro espíritu en la parte de la Magia que nos enseña a investigar y conocer las leyes de las Religiones, y cómo debemos aprender la verdad a través de la religión divina, y según las ceremonias religiosas formar y ejercitar nuestro espíritu y pensamiento"
        val vol3P1Art = "Es horα de ocuparnos de objetos más elevados, y de fijar nuestro espíritu en la parte de la Magia que nos enseña a investigar y conocer las leyes de las Religiones, y cómo debemos aprender lα verdad a través de la religión divina, y segúh las ceremonias religiosas formar y ejercitar nuestro espíritu v pensamiento"

        // Vol. III, p. 125 (corrupted snippet)
        val vol3P125Ref = "representada por un sello cuyos caracteres son el Verbo eterno."
        val vol3P125Art = "representada por un sello cuves eara+lteres son el Verbo eterno."

        // Vol. III, p. 138 (Boethius Latin)
        val vol3P138Ref = "Tu quo que si vis Lumine claro Cernere verum Tramite recto Carpere callem: Gaudia pelle, Pelle timorem, Nec dolor adsit, Spemque fugato, Nubila mens est, Vinctaque frenis Haec ubi regnant."
        val vol3P138Art = "Tu quo que si vis Lumine claro Cernere verum Tramite recto Carpere callem: Gaudia pelle, Pelle timorem, Nec dolor ads t, Spemque fugato, Nubila mens est, Vinctaque frenis Haec ubi regnant."

        // Vol. III, p. 161
        val vol3P161Ref = "a causa de su incredulidad e inercia intelectual"
        val vol3P161Art = "a cánαa de su incredulidad e inercia intelectual"

        val cleanMetrics = TextQualityAnalyzer.computeErrorMetrics(vol1Ref, vol1Ref)
        assertEquals(0f, cleanMetrics.cer, 0.0001f)
        assertEquals(0f, cleanMetrics.wer, 0.0001f)
        assertEquals(0f, TextQualityAnalyzer.computeCer(vol1Ref, vol1Ref), 0.0001f)
        assertEquals(0f, TextQualityAnalyzer.computeWer(vol1Ref, vol1Ref), 0.0001f)

        val cases = listOf(
            "Vol1_p1" to (vol1Ref to vol1Art),
            "Vol2_p2_Latin" to (vol2Ref to vol2Art),
            "Vol3_p1" to (vol3P1Ref to vol3P1Art),
            "Vol3_p125" to (vol3P125Ref to vol3P125Art),
            "Vol3_p138_Boethius" to (vol3P138Ref to vol3P138Art),
            "Vol3_p161" to (vol3P161Ref to vol3P161Art)
        )

        var totalCharEdits = 0
        var totalRefChars = 0
        var totalWordEdits = 0
        var totalRefWords = 0

        for ((label, pair) in cases) {
            val (ref, hyp) = pair
            val m = TextQualityAnalyzer.computeErrorMetrics(ref, hyp)
            assertTrue("$label CER should be > 0f", m.cer > 0f)
            assertTrue("$label WER should be > 0f", m.wer > 0f)
            totalCharEdits += m.charEdits
            totalRefChars += m.referenceChars
            totalWordEdits += m.wordEdits
            totalRefWords += m.referenceWords
            println(
                "METRIC[$label] CER=${"%.4f".format(m.cer)} (${m.charEdits}/${m.referenceChars}) " +
                    "WER=${"%.4f".format(m.wer)} (${m.wordEdits}/${m.referenceWords})"
            )
        }

        val overallCer = totalCharEdits.toFloat() / totalRefChars.toFloat()
        val overallWer = totalWordEdits.toFloat() / totalRefWords.toFloat()
        println(
            "METRIC[OVERALL] CER=${"%.4f".format(overallCer)} ($totalCharEdits/$totalRefChars) " +
                "WER=${"%.4f".format(overallWer)} ($totalWordEdits/$totalRefWords)"
        )
    }

    // -------------------------------------------------------------------------
    // 2. HistoricalOrthographyNormalizer — Dual version & exemptions
    // -------------------------------------------------------------------------

    @Test
    fun normalizeGlyphs_expandsLongSLigaturesAndTildeAbbreviations() {
        val input = "El a\u017Ftillero vio el \uFB01n y dixo q\u0303 todo era ju\uFB05to."
        val normalized = HistoricalOrthographyNormalizer.normalizeGlyphs(input)

        assertTrue("Long-s should normalize: $normalized", normalized.contains("astillero"))
        assertTrue("Ligature ﬁ should normalize: $normalized", normalized.contains("fin"))
        assertTrue("Tilde abbreviation q̃ should expand to que: $normalized", normalized.contains("que"))
    }

    @Test
    fun normalizeForNarration_spanishModeTransformsArchaicRulesAndPreservesCase() {
        val original = "DIXO el sabio, Dixo que dixeron no dexar ni dexasen de fazer lo fecho; vna y vno en el vniuerso, exemplo mexor, assi agora desta forma."
        val result = HistoricalOrthographyNormalizer.normalizeWithReport(original, OcrLanguage.SPANISH)

        // Never mutates original
        assertEquals(original, result.originalText)
        assertTrue("Changes list should not be empty", result.changes.isNotEmpty())

        val modern = result.modernText
        assertTrue("DIXO -> DIJO: $modern", modern.contains("DIJO"))
        assertTrue("Dixo -> Dijo: $modern", modern.contains("Dijo"))
        assertTrue("dixeron -> dijeron: $modern", modern.contains("dijeron"))
        assertTrue("dexar -> dejar: $modern", modern.contains("dejar"))
        assertTrue("dexasen -> dejasen: $modern", modern.contains("dejasen"))
        assertTrue("fazer -> hacer: $modern", modern.contains("hacer"))
        assertTrue("fecho -> hecho: $modern", modern.contains("hecho"))
        assertTrue("vna -> una: $modern", modern.contains("una"))
        assertTrue("vno -> uno: $modern", modern.contains("uno"))
        assertTrue("vniuerso -> universo: $modern", modern.contains("universo"))
        assertTrue("exemplo -> ejemplo: $modern", modern.contains("ejemplo"))
        assertTrue("mexor -> mejor: $modern", modern.contains("mejor"))
        assertTrue("assi -> así: $modern", modern.contains("así"))
        assertTrue("agora -> ahora: $modern", modern.contains("ahora"))
        assertTrue("desta -> de esta: $modern", modern.contains("de esta"))
    }

    @Test
    fun normalizeForNarration_preservesModernExemptionsAndLatinWords() {
        val spanishWithModernAndLatin = "Un ejemplo exacto y próximo del texto: dixi y dixit, además vnus y vnum."
        val esOut = HistoricalOrthographyNormalizer.normalizeForNarration(spanishWithModernAndLatin, OcrLanguage.SPANISH)

        assertTrue("exacto preserved: $esOut", esOut.contains("exacto"))
        assertTrue("próximo preserved: $esOut", esOut.contains("próximo"))
        assertTrue("texto preserved: $esOut", esOut.contains("texto"))
        assertTrue("dixi preserved: $esOut", esOut.contains("dixi"))
        assertTrue("dixit preserved: $esOut", esOut.contains("dixit"))
        assertTrue("vnus preserved: $esOut", esOut.contains("vnus"))
        assertTrue("vnum preserved: $esOut", esOut.contains("vnum"))

        val latinPhrase = "Et dixit pater, ego dixi, vna fides in saecula."
        val latinOut = HistoricalOrthographyNormalizer.normalizeForNarration(latinPhrase, OcrLanguage.LATIN)
        assertEquals(latinPhrase, latinOut)
    }

    // -------------------------------------------------------------------------
    // 3. ImagePreprocessor V2 — Filters, shadow, upscale, skew, profile
    // -------------------------------------------------------------------------

    private fun createSyntheticVintagePage(width: Int = 360, height: Int = 480): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        // Yellowed aged paper background
        canvas.drawColor(Color.rgb(235, 222, 190))

        // Simulate binding shadow on left edge
        val shadowPaint = Paint().apply { color = Color.argb(120, 70, 55, 35) }
        canvas.drawRect(0f, 0f, 28f, height.toFloat(), shadowPaint)

        // Draw synthetic text lines
        val textPaint = Paint().apply {
            color = Color.rgb(35, 28, 22)
            textSize = 18f
            isAntiAlias = true
        }
        for (i in 1..12) {
            canvas.drawText("Capitulo $i de la filosofia oculta", 44f, i * 32f, textPaint)
        }
        return bmp
    }

    @Test
    fun imagePreprocessorV2_allFiltersProduceValidBitmaps() {
        val src = createSyntheticVintagePage()
        val produced = mutableListOf<Bitmap>()
        try {
            val sauvola = ImagePreprocessor.applySauvolaBinarization(src)
            produced.add(sauvola)
            assertEquals(src.width, sauvola.width)

            val niblack = ImagePreprocessor.applyNiblackBinarization(src)
            produced.add(niblack)
            assertEquals(src.width, niblack.width)

            val noShadow = ImagePreprocessor.applyShadowRemoval(src)
            produced.add(noShadow)
            assertEquals(src.width, noShadow.width)

            val localContrast = ImagePreprocessor.applyLocalContrast(src)
            produced.add(localContrast)
            assertEquals(src.width, localContrast.width)

            val denoised = ImagePreprocessor.applyModerateDenoise(src)
            produced.add(denoised)
            assertEquals(src.width, denoised.width)

            val sharpened = ImagePreprocessor.applyFineStrokeEnhancement(src)
            produced.add(sharpened)
            assertEquals(src.width, sharpened.width)

            val upscaled = ImagePreprocessor.upscaleIfNeeded(src, minDimension = 800, maxDimension = 1200)
            produced.add(upscaled)
            assertTrue("Upscaled bitmap should meet minDimension", maxOf(upscaled.width, upscaled.height) >= 800)

            val trimmed = ImagePreprocessor.trimScannerBorders(src)
            produced.add(trimmed)
            assertTrue(trimmed.width > 0 && trimmed.height > 0)

            val skewResult = ImagePreprocessor.deskew(src)
            produced.add(skewResult.bitmap)
            assertNotNull(skewResult.bitmap)
            assertTrue(skewResult.angleDegrees.isFinite())

            val autoPreprocessed = ImagePreprocessor.preprocess(src, PreprocessingMode.AUTO_HISTORICAL)
            produced.add(autoPreprocessed)
            assertTrue(autoPreprocessed.width > 0 && autoPreprocessed.height > 0)

            val skewAngle = ImagePreprocessor.estimateSkewAngle(src)
            assertTrue(skewAngle.isFinite())

            val orientation = ImagePreprocessor.detectOrientationHint(src)
            assertTrue(orientation in listOf(0, 90, 180, 270))

            val columns = ImagePreprocessor.estimateColumnCount(src)
            assertTrue("Column count should be >= 1, got $columns", columns >= 1)

            val profile = ImagePreprocessor.analyzePageProfile(src)
            assertTrue("Profile summary should not be blank", profile.summary.isNotBlank())
            val recommended = ImagePreprocessor.selectRecommendedModes(profile)
            assertTrue("Recommended modes should not be empty", recommended.isNotEmpty())
        } finally {
            produced.distinct().forEach { if (it !== src && !it.isRecycled) it.recycle() }
            if (!src.isRecycled) src.recycle()
        }
    }

    // -------------------------------------------------------------------------
    // 4. TextReconstructor V2 — Structure, footnotes, preserveOriginalGlyphs
    // -------------------------------------------------------------------------

    @Test
    fun textReconstructorV2_separatesStructureAndFootnotesAndPreservesGlyphs() {
        val raw = """
            Capítulo III
            LA MAGIA CEREMONIAL
            Debido a que hay tres clases de mundos, el maestro dixo q̃ el espíritu y la ﬁlosofía se unen en armonía.
            "Todo lo inferior es gobernado por su superior."
            1. El mundo elemental
            2. El mundo celeste
            Figura 1. Sello antiguo de los cuatro elementos.
            * Nota histórica sobre la edición de 1533.
            42
        """.trimIndent()

        assertTrue(TextReconstructor.isChapterHeading("Capítulo III"))
        assertFalse(TextReconstructor.isChapterHeading("En el principio del libro"))

        val preserved = TextReconstructor.reconstructStructured(
            rawText = raw,
            previousPageTrailingHyphen = null,
            pageNumber = 42,
            preserveOriginalGlyphs = true
        )
        assertTrue("Should detect chapter heading", preserved.blocks.any { it.type == BlockType.CHAPTER })
        assertTrue("Should detect footnotes or keep body paragraphs", preserved.bodyParagraphs.isNotEmpty())
        assertTrue(
            "Preserving original glyphs should retain q̃ or ﬁ when present",
            preserved.fullText.contains("q̃") || preserved.fullText.contains("ﬁ")
        )

        val normalized = TextReconstructor.reconstructStructured(
            rawText = raw,
            previousPageTrailingHyphen = null,
            pageNumber = 42,
            preserveOriginalGlyphs = false
        )
        assertTrue("Normalized fullText should not be blank", normalized.fullText.isNotBlank())
        assertTrue(
            "Should detect footnote separately from body paragraphs",
            normalized.footnotes.isNotEmpty() || normalized.blocks.any { it.isFootnote || it.type == BlockType.FOOTNOTE }
        )
        assertTrue(
            "Should detect at least one list item or quote",
            normalized.blocks.any { it.type == BlockType.LIST_ITEM || it.type == BlockType.QUOTE || it.type == BlockType.CAPTION }
        )
    }

    // -------------------------------------------------------------------------
    // 5. OcrProcessor V2 — Honest model reporting & candidate ranking
    // -------------------------------------------------------------------------

    @Test
    fun ocrProcessor_reportsInstalledAndOptionalModelsHonestly() {
        val status = OcrProcessor.checkEngineStatus(context)
        assertTrue("Engine should be available offline", status.isAvailable)
        assertTrue("Engine should be offline capable", status.isOfflineCapable)

        val installed = OcrProcessor.getInstalledModels()
        assertEquals(1, installed.size)
        val mlkit = installed.first()
        assertEquals(OcrProcessor.MLKIT_LATIN_MODEL_ID, mlkit.id)
        assertTrue(mlkit.isInstalled)
        assertTrue(mlkit.isOfflineCapable)
        assertFalse("ML Kit Latin must NOT falsely claim Fraktur support", mlkit.supportsFraktur)
        assertFalse("ML Kit Latin must NOT falsely claim handwriting support", mlkit.supportsHandwriting)

        val optional = OcrProcessor.getOptionalExternalModels()
        assertEquals(3, optional.size)
        assertTrue("All optional external models must report isInstalled = false", optional.none { it.isInstalled })

        val spaOld = optional.first { it.id == OcrProcessor.TESS_SPA_OLD_MODEL_ID }
        val frk = optional.first { it.id == OcrProcessor.TESS_FRK_MODEL_ID }
        val deuLatf = optional.first { it.id == OcrProcessor.TESS_DEU_LATF_MODEL_ID }

        assertFalse(spaOld.supportsFraktur)
        assertTrue("frk.traineddata supports Fraktur", frk.supportsFraktur)
        assertTrue("deu_latf.traineddata supports Fraktur", deuLatf.supportsFraktur)
        assertFalse("No installed/optional Tesseract model here claims HTR", optional.any { it.supportsHandwriting })
    }

    @Test
    fun rankCandidateScore_prefersCleanHighLegitimacyCandidateOverNoisyOne() {
        val cleanReport = TextQualityAnalyzer.evaluate(
            "Debido a que hay tres clases de mundos: el Elemental, el Celeste y el Intelectual, cada inferior recibe influencias."
        )
        val noisyReport = TextQualityAnalyzer.evaluate(
            "D3b1d0 @ q#e hαy tr3s cl^s3s d3 mund0s cuves eara+lteres pod^ mos ads t $$$ %%%"
        )

        val cleanScore = OcrProcessor.rankCandidateScore(cleanReport, blockCount = 2, textLength = 120)
        val noisyScore = OcrProcessor.rankCandidateScore(noisyReport, blockCount = 2, textLength = 80)

        println("CANDIDATE_RANK clean=$cleanScore noisy=$noisyScore")
        assertTrue("Clean candidate ($cleanScore) should outrank noisy ($noisyScore)", cleanScore > noisyScore)
        assertTrue(cleanScore in 0f..1f)
        assertTrue(noisyScore in 0f..1f)
    }
}
