package com.example.data.pdf

import kotlin.math.min

/**
 * Idioma predominante detectado en una página OCR.
 */
enum class DetectedLanguage(val code: String, val displayName: String) {
    SPANISH("es", "Español"),
    ENGLISH("en", "Inglés"),
    LATIN("la", "Latín"),
    FRENCH("fr", "Francés"),
    GERMAN("de", "Alemán"),
    MIXED("mix", "Mixto"),
    UNKNOWN("und", "Desconocido")
}

/**
 * Token sospechoso detectado durante el análisis de calidad para revisión manual.
 */
data class DoubtfulToken(
    val token: String,
    val startIndex: Int,
    val endIndex: Int,
    val reason: String,
    val severity: Float,
    val suggestion: String? = null
)

/**
 * Rasgos tipográficos e históricos detectados en el texto reconocido.
 */
data class TypographyTraits(
    val hasArchaicOrthography: Boolean,
    val hasLongS: Boolean,
    val hasLigatures: Boolean,
    val hasHistoricalAbbreviations: Boolean,
    val hasRomanNumerals: Boolean,
    val hasMathSymbols: Boolean,
    val hasGreekOrHebrewMix: Boolean,
    val hasSuspectedNoise: Boolean,
    val summary: String
)

/**
 * Métricas exactas de error de reconocimiento respecto a un texto de referencia.
 */
data class ErrorMetrics(
    val cer: Float,
    val wer: Float,
    val charEdits: Int,
    val referenceChars: Int,
    val wordEdits: Int,
    val referenceWords: Int
)

/**
 * Reporte integral de calidad textual con conciencia histórica y multilingüe.
 */
data class QualityReport(
    val score: Float,
    val isCorrupted: Boolean,
    val issues: List<String>,
    val legitimateWordRatio: Float,
    val totalWords: Int,
    val totalChars: Int,
    val doubtfulTokens: List<DoubtfulToken> = emptyList(),
    val detectedLanguage: DetectedLanguage = DetectedLanguage.UNKNOWN,
    val typographyTraits: TypographyTraits? = null,
    val needsManualReview: Boolean = false
)

/**
 * Analizador de calidad de texto extraído/OCR adaptado a ediciones antiguas y multilingües.
 *
 * Evita penalizar injustamente ortografía histórica (p. ej. "dixo", "dexar", "vno", "ſecreto"),
 * numeración romana o símbolos matemáticos legítimos, y señala únicamente artefactos reales
 * de reconocimiento para su revisión manual.
 */
object TextQualityAnalyzer {

    private val ARCHAIC_LEXICON = setOf(
        "dixo", "dixeron", "dixe", "dixiste", "diximos", "dixere", "dixose",
        "dexar", "dexa", "dexan", "dexo", "dexó", "dexado", "dexasen", "dexando",
        "traxo", "traxeron", "traxe", "traxiste",
        "fazer", "faze", "fazen", "fizo", "fizieron", "fecho", "fechos",
        "fablar", "fabla", "fablan", "fabló",
        "fallar", "falla", "fallan", "falló",
        "fermoso", "fermosa", "fambre", "farta",
        "agora", "assi", "assí", "ansí", "mesmo", "mesma", "mesmos", "mesmas",
        "vno", "vna", "vnos", "vnas", "vnidad", "vniuerso", "vniverso", "vniuersal",
        "vniversal", "vniversidad", "vnico", "vnica", "vnión", "vnido", "vnidos",
        "deuemos", "auia", "auía", "dende", "desta", "deste", "desto",
        "della", "dello", "dellos", "dellas", "execución", "exemplo", "exemplos",
        "exército", "exercito", "exercicio", "exercicios", "mexor", "lexos",
        "baxo", "baxa", "debaxo", "abaxo", "caxa", "muxer", "oxalá",
        "quexa", "quexas", "rexa", "tixera", "questión", "quándo", "quánto", "quál",
        "prædicta", "æther", "œconomia", "ſecreto", "aſtillero", "dios", "magia"
    )

    private val SPANISH_STOPWORDS = setOf(
        "el", "la", "los", "las", "de", "del", "en", "y", "que", "es", "un", "una",
        "por", "para", "con", "su", "sus", "al", "se", "no", "lo", "como", "más",
        "pero", "este", "esta", "estos", "estas", "todo", "todos", "porque", "sobre",
        "entre", "cuando", "según", "también", "sino", "muy", "cada", "sin", "hasta",
        "puede", "son", "fue", "han", "hay", "ser", "está", "están", "quien", "donde"
    )

    private val ENGLISH_STOPWORDS = setOf(
        "the", "and", "of", "to", "in", "is", "that", "for", "it", "with", "as", "was",
        "are", "be", "this", "by", "or", "from", "at", "which", "not", "but", "have",
        "all", "one", "they", "their", "there", "were", "would", "can", "into", "when"
    )

    private val LATIN_STOPWORDS = setOf(
        "et", "in", "est", "non", "ad", "ut", "cum", "de", "ex", "per", "sed", "vel",
        "aut", "quod", "qui", "quae", "quam", "si", "ne", "nec", "atque", "ab", "hoc",
        "hic", "haec", "sunt", "esse", "erat", "enim", "autem", "tamen", "quoque",
        "ergo", "super", "inter", "sine", "ante", "post", "sub", "pro", "omnibus",
        "omnium", "deus", "spiritus", "anima", "mundi", "coelum", "ignis", "aqua",
        "terra", "aer", "lux", "verum", "quo", "vis", "tramite", "recto", "lumine"
    )

    private val FRENCH_STOPWORDS = setOf(
        "le", "la", "les", "de", "du", "des", "au", "aux", "une", "dans", "pour", "avec",
        "sur", "pas", "plus", "qui", "que", "est", "sont", "ont", "mais", "comme", "cette",
        "ces", "leur", "leurs", "nous", "vous", "être", "par", "son", "ses", "tout", "aussi",
        "très", "où", "donc"
    )

    private val GERMAN_STOPWORDS = setOf(
        "der", "die", "das", "und", "ist", "ein", "eine", "nicht", "mit", "von", "zu",
        "auf", "für", "im", "dem", "den", "des", "sich", "als", "auch", "es", "er",
        "sie", "wir", "wie", "aber", "oder", "nach", "bei", "aus", "noch", "nur", "über"
    )

    private val VALID_SINGLE_LETTER_WORDS = setOf(
        "a", "y", "o", "u", "e", "i", "á", "é", "ó", "ú", "s", "d", "n", "l", "v"
    )

    private val ROMAN_NUMERAL_REGEX = Regex(
        "^(?=[MDCLXVI]+$)M{0,4}(CM|CD|D?C{0,3})(XC|XL|L?X{0,3})(IX|IV|V?I{0,3})$"
    )

    private val SYMBOLIC_ALLOWED_CHARS = ".,/%$-+:°±×÷√∞∑∫≈≠≤≥()[]*†‡§«»\"'¡!¿?;:"

    private val SUSPICIOUS_IN_WORD_SYMBOLS = setOf(
        '*', '^', '†', '‡', '+', '|', '~', '`', '#', '@', '=', '<', '>', '_', '\\', '{', '}', '□', '■', '\uFFFD'
    )

    private val WORD_TOKEN_REGEX = Regex("\\S+")
    private val EXCESSIVE_CONSONANT_REGEX = Regex("[bcdfghjklmnpqrstvwxyz]{6,}", RegexOption.IGNORE_CASE)
    private val REPEATED_CHAR_NOISE_REGEX = Regex("(.)\\1{3,}")
    private val LETTER_REGEX = Regex("\\p{L}")
    private val LATIN_LETTER_REGEX = Regex("[A-Za-zÀ-ÿſẛﬀ-ﬆ]")
    private val GREEK_CHAR_REGEX = Regex("[\\u0370-\\u03FF]")
    private val HEBREW_CHAR_REGEX = Regex("[\\u0590-\\u05FF]")
    private val MATH_SYMBOL_REGEX = Regex("[±×÷√∞∑∫≈≠≤≥]")
    private val LIGATURE_REGEX = Regex("[æÆœŒﬀﬁﬂﬃﬄﬅﬆ]")
    private val LONG_S_REGEX = Regex("[ſẛ]")
    private val ABBREV_TILDE_REGEX = Regex("[qpdQPD]\\u0303|q̃|p̃|d̃")

    private val LOOKALIKE_GREEK_TO_LATIN = mapOf(
        'α' to 'a', 'Α' to 'A',
        'β' to 'b', 'Β' to 'B',
        'ε' to 'e', 'Ε' to 'E',
        'ι' to 'i', 'Ι' to 'I',
        'κ' to 'k', 'Κ' to 'K',
        'μ' to 'u', 'Μ' to 'M',
        'ν' to 'v', 'Ν' to 'N',
        'ο' to 'o', 'Ο' to 'O',
        'ρ' to 'p', 'Ρ' to 'P',
        'τ' to 't', 'Τ' to 'T',
        'υ' to 'u', 'Υ' to 'Y',
        'χ' to 'x', 'Χ' to 'X'
    )

    fun evaluate(text: String): QualityReport = analyze(text)

    fun analyze(text: String): QualityReport {
        val trimmed = text.trim()
        val totalChars = trimmed.length
        if (totalChars == 0) {
            return QualityReport(
                score = 0.0f,
                isCorrupted = true,
                issues = listOf("Texto vacío o ilegible"),
                legitimateWordRatio = 0.0f,
                totalWords = 0,
                totalChars = 0,
                doubtfulTokens = emptyList(),
                detectedLanguage = DetectedLanguage.UNKNOWN,
                typographyTraits = TypographyTraits(
                    hasArchaicOrthography = false,
                    hasLongS = false,
                    hasLigatures = false,
                    hasHistoricalAbbreviations = false,
                    hasRomanNumerals = false,
                    hasMathSymbols = false,
                    hasGreekOrHebrewMix = false,
                    hasSuspectedNoise = false,
                    summary = "Sin texto"
                ),
                needsManualReview = true
            )
        }

        val tokens = trimmed.split(Regex("\\s+")).filter { it.isNotEmpty() }
        val totalWords = tokens.size
        val detectedLang = detectLanguage(trimmed)
        val traits = detectTypographyTraits(trimmed)

        // Preserva compatibilidad para fragmentos cortos legítimos (p. ej. títulos o encabezados)
        if (totalChars < 20 || totalWords < 3) {
            val doubtfulShort = findDoubtfulTokens(trimmed)
            return QualityReport(
                score = 0.35f,
                isCorrupted = false,
                issues = listOf("Texto muy breve para evaluación exhaustiva"),
                legitimateWordRatio = 0.5f,
                totalWords = totalWords,
                totalChars = totalChars,
                doubtfulTokens = doubtfulShort,
                detectedLanguage = detectedLang,
                typographyTraits = traits,
                needsManualReview = doubtfulShort.isNotEmpty()
            )
        }

        val doubtfulTokens = findDoubtfulTokens(trimmed)
        val issues = mutableListOf<String>()

        var legitimateCount = 0
        var replacementCharCount = 0
        var nonPrintableCount = 0

        for (ch in trimmed) {
            when {
                ch == '\uFFFD' || ch == '□' || ch == '■' -> replacementCharCount++
                ch.code in 0..8 || ch.code in 11..12 || ch.code in 14..31 -> nonPrintableCount++
            }
        }

        for (rawToken in tokens) {
            val cleaned = cleanEdgePunctuation(rawToken)
            if (cleaned.isEmpty()) {
                legitimateCount++
                continue
            }
            if (isLegitimateWord(cleaned) || isLegitimateNumericOrSymbolic(cleaned)) {
                legitimateCount++
            }
        }

        val legitimateRatio = (legitimateCount.toFloat() / totalWords.toFloat()).coerceIn(0f, 1f)
        val doubtfulRatio = (doubtfulTokens.size.toFloat() / totalWords.toFloat()).coerceIn(0f, 1f)
        val severeDoubtfulCount = doubtfulTokens.count { it.severity >= 0.7f }

        var score = 0.58f * legitimateRatio + 0.42f * (1f - doubtfulRatio * 1.4f).coerceIn(0f, 1f)

        val replacementRatio = replacementCharCount.toFloat() / totalChars.toFloat()
        if (replacementRatio > 0.005f) {
            score -= (replacementRatio * 8f).coerceAtMost(0.45f)
            issues.add("Contiene caracteres no reconocidos (\uFFFD/□)")
        }
        if (nonPrintableCount > 2) {
            score -= 0.15f
            issues.add("Caracteres de control no imprimibles detectados")
        }
        if (legitimateRatio < 0.65f) {
            issues.add("Baja proporción de palabras legítimas (${(legitimateRatio * 100).toInt()}%)")
        }
        if (doubtfulTokens.isNotEmpty()) {
            issues.add("${doubtfulTokens.size} palabra(s) dudosa(s) detectada(s)")
        }
        if (traits.hasArchaicOrthography || traits.hasLongS || traits.hasLigatures) {
            issues.add("Se detectó ortografía/tipografía histórica (preservada en modo ORIGINAL)")
        }

        // Leve bonificación de coherencia lingüística cuando se identifica claramente un idioma
        if (detectedLang != DetectedLanguage.UNKNOWN && legitimateRatio >= 0.7f) {
            score += 0.06f
        }

        // Recompensar la presencia de símbolos matemáticos/romanos sin castigarlos
        if (traits.hasRomanNumerals && legitimateRatio >= 0.6f) {
            score = score.coerceAtLeast(0.62f)
        }

        score = score.coerceIn(0f, 1f)

        val isCorrupted = replacementRatio > 0.03f ||
            legitimateRatio < 0.42f ||
            (score < 0.35f && totalWords >= 5)

        val needsManualReview = isCorrupted || score < 0.68f || severeDoubtfulCount >= 2 || doubtfulTokens.size >= 4

        return QualityReport(
            score = score,
            isCorrupted = isCorrupted,
            issues = issues,
            legitimateWordRatio = legitimateRatio,
            totalWords = totalWords,
            totalChars = totalChars,
            doubtfulTokens = doubtfulTokens,
            detectedLanguage = detectedLang,
            typographyTraits = traits,
            needsManualReview = needsManualReview
        )
    }

    /**
     * Identifica tokens individuales sospechosos (glífos mezclados, griego espurio,
     * dígitos infiltrados, símbolos extraños dentro de una palabra) para resaltarlos en UI.
     */
    fun findDoubtfulTokens(text: String): List<DoubtfulToken> {
        val results = mutableListOf<DoubtfulToken>()
        for (match in WORD_TOKEN_REGEX.findAll(text)) {
            val raw = match.value
            val leadingTrim = raw.indexOfFirst { !isEdgePunctuation(it) }
            if (leadingTrim == -1) continue
            val trailingTrim = raw.indexOfLast { !isEdgePunctuation(it) }
            val start = match.range.first + leadingTrim
            val end = match.range.first + trailingTrim + 1
            val token = raw.substring(leadingTrim, trailingTrim + 1)

            if (token.isEmpty()) continue
            if (isLegitimateNumericOrSymbolic(token)) continue
            if (isRomanNumeral(token)) continue

            val lower = token.lowercase()
            if (lower in ARCHAIC_LEXICON) continue

            // 1. Caracteres de reemplazo explícitos
            if (token.any { it == '\uFFFD' || it == '□' || it == '■' }) {
                results.add(
                    DoubtfulToken(
                        token = token,
                        startIndex = start,
                        endIndex = end,
                        reason = "Carácter ilegible o de reemplazo",
                        severity = 0.95f
                    )
                )
                continue
            }

            // 2. Letras griegas mezcladas dentro de una palabra latina (p. ej. "horα", "cánαa", "lα")
            val hasLatin = LATIN_LETTER_REGEX.containsMatchIn(token)
            val hasGreek = GREEK_CHAR_REGEX.containsMatchIn(token)
            if (hasLatin && hasGreek) {
                val suggested = token.map { LOOKALIKE_GREEK_TO_LATIN[it] ?: it }.joinToString("")
                results.add(
                    DoubtfulToken(
                        token = token,
                        startIndex = start,
                        endIndex = end,
                        reason = "Glifo griego mezclado en palabra latina",
                        severity = 0.85f,
                        suggestion = suggested
                    )
                )
                continue
            }

            // 3. Símbolos extraños infiltrados en medio de letras (p. ej. "a†ortunada", "m*is", "pod^")
            val hasUnexpectedSymbol = token.any { it in SUSPICIOUS_IN_WORD_SYMBOLS }
            if (hasLatin && hasUnexpectedSymbol) {
                results.add(
                    DoubtfulToken(
                        token = token,
                        startIndex = start,
                        endIndex = end,
                        reason = "Símbolo inesperado dentro de la palabra",
                        severity = 0.88f
                    )
                )
                continue
            }

            // 4. Dígitos mezclados con letras (p. ej. "mo3alidades", "1a", "e1", "m3")
            val hasDigits = token.any { it.isDigit() }
            if (hasLatin && hasDigits && !isValidAlphanumericToken(token)) {
                val suggested = token
                    .replace('1', 'l')
                    .replace('0', 'o')
                    .replace('3', 'e')
                    .takeIf { it != token }
                results.add(
                    DoubtfulToken(
                        token = token,
                        startIndex = start,
                        endIndex = end,
                        reason = "Dígitos mezclados con letras",
                        severity = 0.82f,
                        suggestion = suggested
                    )
                )
                continue
            }

            // 5. Dotless-i turca u otros artefactos comunes de escaneos antiguos
            if (token.contains('ı') || token.contains('ſ') && token.any { it.isDigit() }) {
                results.add(
                    DoubtfulToken(
                        token = token,
                        startIndex = start,
                        endIndex = end,
                        reason = "Posible artefacto tipográfico en glifo fino",
                        severity = 0.7f,
                        suggestion = token.replace('ı', 'i')
                    )
                )
                continue
            }

            // 6. Racha excesiva de consonantes o repetición anormal de caracteres
            if (EXCESSIVE_CONSONANT_REGEX.containsMatchIn(token)) {
                results.add(
                    DoubtfulToken(
                        token = token,
                        startIndex = start,
                        endIndex = end,
                        reason = "Secuencia de consonantes improbable",
                        severity = 0.72f
                    )
                )
                continue
            }
            if (REPEATED_CHAR_NOISE_REGEX.containsMatchIn(token) && !token.all { it == '.' || it == '-' }) {
                results.add(
                    DoubtfulToken(
                        token = token,
                        startIndex = start,
                        endIndex = end,
                        reason = "Repetición anómala de caracteres",
                        severity = 0.75f
                    )
                )
                continue
            }

            // 7. Palabra de un solo carácter que no sea válida ni numeral/símbolo
            if (token.length == 1 && hasLatin && lower !in VALID_SINGLE_LETTER_WORDS && !isRomanNumeral(token)) {
                // Permitir iniciales seguidas de punto fuera de este recorte
                val isInitial = end < text.length && text[end] == '.'
                if (!isInitial && token[0].isLowerCase()) {
                    results.add(
                        DoubtfulToken(
                            token = token,
                            startIndex = start,
                            endIndex = end,
                            reason = "Letra suelta posiblemente fragmentada",
                            severity = 0.55f
                        )
                    )
                }
            }
        }
        return results
    }

    /**
     * Detecta el idioma predominante usando palabras funcionales y rasgos ortográficos.
     */
    fun detectLanguage(text: String): DetectedLanguage {
        val words = text.lowercase()
            .split(Regex("[^\\p{L}]+"))
            .filter { it.isNotEmpty() }
        if (words.isEmpty()) return DetectedLanguage.UNKNOWN

        val scores = mutableMapOf(
            DetectedLanguage.SPANISH to 0f,
            DetectedLanguage.ENGLISH to 0f,
            DetectedLanguage.LATIN to 0f,
            DetectedLanguage.FRENCH to 0f,
            DetectedLanguage.GERMAN to 0f
        )

        for (w in words) {
            val matches = buildList {
                if (w in SPANISH_STOPWORDS || w in ARCHAIC_LEXICON) add(DetectedLanguage.SPANISH)
                if (w in ENGLISH_STOPWORDS) add(DetectedLanguage.ENGLISH)
                if (w in LATIN_STOPWORDS) add(DetectedLanguage.LATIN)
                if (w in FRENCH_STOPWORDS) add(DetectedLanguage.FRENCH)
                if (w in GERMAN_STOPWORDS) add(DetectedLanguage.GERMAN)
            }
            if (matches.isEmpty()) continue
            val weight = if (matches.size == 1) 1f else 0.35f
            for (lang in matches) {
                scores[lang] = scores.getValue(lang) + weight
            }
        }

        // Bonificaciones por diacríticos específicos de idioma
        val esChars = text.count { it in "ñÑáíóúÁÍÓÚ¿¡" }
        val frChars = text.count { it in "çÇêîôûàèùëï" }
        val deChars = text.count { it in "äöüßÄÖÜ" }
        scores[DetectedLanguage.SPANISH] = scores.getValue(DetectedLanguage.SPANISH) + esChars * 0.6f
        scores[DetectedLanguage.FRENCH] = scores.getValue(DetectedLanguage.FRENCH) + frChars * 0.6f
        scores[DetectedLanguage.GERMAN] = scores.getValue(DetectedLanguage.GERMAN) + deChars * 0.8f

        val sorted = scores.entries.sortedByDescending { it.value }
        val best = sorted.first()
        val second = sorted.getOrNull(1)

        if (best.value < 1.5f) return DetectedLanguage.UNKNOWN
        if (second != null && second.value >= 2f && second.value >= best.value * 0.45f) {
            // Común en obras históricas en español con versos o citas en latín
            return DetectedLanguage.MIXED
        }
        return best.key
    }

    /**
     * Detecta características tipográficas relevantes para seleccionar estrategia OCR y revisión.
     */
    fun detectTypographyTraits(text: String): TypographyTraits {
        val lowerTokens = text.lowercase().split(Regex("[^\\p{L}ſẛ]+")).filter { it.isNotEmpty() }
        val hasArchaic = lowerTokens.any { it in ARCHAIC_LEXICON } ||
            Regex("\\b(dixo|dexar|dexasen|fazer|faze|fazen|fecho|fablar|fallar|vno|vna|vniuerso)\\b", RegexOption.IGNORE_CASE)
                .containsMatchIn(text)
        val hasLongS = LONG_S_REGEX.containsMatchIn(text)
        val hasLigatures = LIGATURE_REGEX.containsMatchIn(text)
        val hasAbbrev = ABBREV_TILDE_REGEX.containsMatchIn(text)
        val hasRoman = text.split(Regex("\\s+")).any {
            val c = cleanEdgePunctuation(it)
            c.length in 1..10 && isRomanNumeral(c) && (c.length >= 2 || c in setOf("I", "V", "X"))
        }
        val hasMath = MATH_SYMBOL_REGEX.containsMatchIn(text)
        val hasGreekOrHebrew = GREEK_CHAR_REGEX.containsMatchIn(text) || HEBREW_CHAR_REGEX.containsMatchIn(text)
        val hasNoise = text.contains('\uFFFD') || text.contains('□') ||
            text.any { it in setOf('†', '‡', '^', '*') } && findDoubtfulTokens(text).isNotEmpty()

        val tags = mutableListOf<String>()
        if (hasArchaic) tags.add("Ortografía arcaica")
        if (hasLongS) tags.add("S larga (ſ)")
        if (hasLigatures) tags.add("Ligaduras tipográficas")
        if (hasAbbrev) tags.add("Abreviaturas históricas")
        if (hasRoman) tags.add("Numeración romana")
        if (hasMath) tags.add("Símbolos matemáticos")
        if (hasGreekOrHebrew) tags.add("Glifos griegos/hebreos")
        if (hasNoise) tags.add("Ruido/artefactos OCR")

        return TypographyTraits(
            hasArchaicOrthography = hasArchaic,
            hasLongS = hasLongS,
            hasLigatures = hasLigatures,
            hasHistoricalAbbreviations = hasAbbrev,
            hasRomanNumerals = hasRoman,
            hasMathSymbols = hasMath,
            hasGreekOrHebrewMix = hasGreekOrHebrew,
            hasSuspectedNoise = hasNoise,
            summary = if (tags.isEmpty()) "Tipografía latina estándar" else tags.joinToString(" · ")
        )
    }

    /**
     * Calcula CER (Character Error Rate) exacto mediante distancia de Levenshtein.
     */
    fun computeCer(reference: String, hypothesis: String): Float {
        return computeErrorMetrics(reference, hypothesis).cer
    }

    /**
     * Calcula WER (Word Error Rate) exacto mediante distancia de Levenshtein por tokens.
     */
    fun computeWer(reference: String, hypothesis: String): Float {
        return computeErrorMetrics(reference, hypothesis).wer
    }

    /**
     * Calcula CER y WER exactos normalizando únicamente espacios en blanco consecutivos.
     */
    fun computeErrorMetrics(reference: String, hypothesis: String): ErrorMetrics {
        val normRef = normalizeWhitespace(reference)
        val normHyp = normalizeWhitespace(hypothesis)

        val charEdits = levenshteinChars(normRef, normHyp)
        val refCharCount = normRef.length
        val cer = if (refCharCount == 0) {
            if (normHyp.isEmpty()) 0f else 1f
        } else {
            charEdits.toFloat() / refCharCount.toFloat()
        }

        val refWords = if (normRef.isEmpty()) emptyList() else normRef.split(" ")
        val hypWords = if (normHyp.isEmpty()) emptyList() else normHyp.split(" ")
        val wordEdits = levenshteinTokens(refWords, hypWords)
        val refWordCount = refWords.size
        val wer = if (refWordCount == 0) {
            if (hypWords.isEmpty()) 0f else 1f
        } else {
            wordEdits.toFloat() / refWordCount.toFloat()
        }

        return ErrorMetrics(
            cer = cer,
            wer = wer,
            charEdits = charEdits,
            referenceChars = refCharCount,
            wordEdits = wordEdits,
            referenceWords = refWordCount
        )
    }

    private fun normalizeWhitespace(text: String): String {
        return text.trim().replace(Regex("\\s+"), " ")
    }

    private fun levenshteinChars(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length

        var prev = IntArray(b.length + 1) { it }
        var curr = IntArray(b.length + 1)

        for (i in 1..a.length) {
            curr[0] = i
            val ca = a[i - 1]
            for (j in 1..b.length) {
                val cost = if (ca == b[j - 1]) 0 else 1
                curr[j] = min(
                    min(curr[j - 1] + 1, prev[j] + 1),
                    prev[j - 1] + cost
                )
            }
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[b.length]
    }

    private fun levenshteinTokens(a: List<String>, b: List<String>): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.size
        if (b.isEmpty()) return a.size

        var prev = IntArray(b.size + 1) { it }
        var curr = IntArray(b.size + 1)

        for (i in 1..a.size) {
            curr[0] = i
            val ta = a[i - 1]
            for (j in 1..b.size) {
                val cost = if (ta == b[j - 1]) 0 else 1
                curr[j] = min(
                    min(curr[j - 1] + 1, prev[j] + 1),
                    prev[j - 1] + cost
                )
            }
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[b.size]
    }

    private fun isLegitimateWord(token: String): Boolean {
        val lower = token.lowercase()
        if (lower in ARCHAIC_LEXICON) return true
        if (isRomanNumeral(token)) return true

        val letterCount = LETTER_REGEX.findAll(token).count()
        if (letterCount == 0) return false
        if (GREEK_CHAR_REGEX.containsMatchIn(token) && LATIN_LETTER_REGEX.containsMatchIn(token)) return false
        if (token.any { it in SUSPICIOUS_IN_WORD_SYMBOLS }) return false
        if (token.any { it.isDigit() } && !isValidAlphanumericToken(token)) return false
        if (EXCESSIVE_CONSONANT_REGEX.containsMatchIn(token)) return false
        if (REPEATED_CHAR_NOISE_REGEX.containsMatchIn(token)) return false
        if (token.length == 1 && token[0].isLowerCase() && lower !in VALID_SINGLE_LETTER_WORDS) return false

        // Aceptar palabras latinas/históricas (incluyendo ſ, ligaduras, diacríticos y guion interno)
        val validChars = token.all {
            it.isLetter() || it == '-' || it == '\'' || it == '’' || it == '\u0303' || it == 'ſ' || it == 'ẛ'
        }
        return validChars
    }

    private fun isLegitimateNumericOrSymbolic(token: String): Boolean {
        if (token.isEmpty()) return false
        return token.all { it.isDigit() || it in SYMBOLIC_ALLOWED_CHARS }
    }

    private fun isRomanNumeral(token: String): Boolean {
        if (token.isEmpty()) return false
        return token == token.uppercase() && ROMAN_NUMERAL_REGEX.matches(token)
    }

    private fun isValidAlphanumericToken(token: String): Boolean {
        // Permite ordinales (1º, 2ª, 3rd, 1st, 2nd, 4th) y códigos cortos de capítulo/sección (p. ej. §2)
        return Regex("^\\d+(º|ª|st|nd|rd|th|°)$", RegexOption.IGNORE_CASE).matches(token) ||
            Regex("^[§#]\\d+$").matches(token) ||
            Regex("^\\d+[a-z]?[).]$", RegexOption.IGNORE_CASE).matches(token)
    }

    private fun isEdgePunctuation(ch: Char): Boolean {
        return ch in ".,;:!?¿¡\"'“”‘’«»()[]{}—–-"
    }

    private fun cleanEdgePunctuation(token: String): String {
        var start = 0
        var end = token.length
        while (start < end && isEdgePunctuation(token[start])) start++
        while (end > start && isEdgePunctuation(token[end - 1])) end--
        return if (start >= end) "" else token.substring(start, end)
    }
}
