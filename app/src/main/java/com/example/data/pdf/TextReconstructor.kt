package com.example.data.pdf

/**
 * Tipo estructural detectado para cada bloque de una página de libro.
 */
enum class BlockType {
    CHAPTER,
    TITLE,
    SUBTITLE,
    PARAGRAPH,
    FOOTNOTE,
    QUOTE,
    LIST_ITEM,
    PAGE_NUMBER,
    HEADER,
    CAPTION
}

/**
 * Bloque reconstruido con su papel estructural y orden de lectura.
 */
data class StructuredBlock(
    val type: BlockType,
    val text: String,
    val order: Int,
    val columnIndex: Int = 0,
    val isFootnote: Boolean = false
)

/**
 * Página completamente estructurada preservando el orden natural de lectura y separando
 * notas al pie, encabezados y numeración de página del cuerpo principal.
 */
data class ReconstructedPage(
    val blocks: List<StructuredBlock>,
    val bodyParagraphs: List<String>,
    val footnotes: List<String>,
    val detectedChapter: String?,
    val pageNumberLabel: String?,
    val fullText: String,
    val trailingHyphenFragment: String? = null
)

/**
 * Reconstructor de estructura editorial V2 para libros clásicos y documentos complejos.
 */
object TextReconstructor {

    private val CHAPTER_HEADING_REGEX = Regex(
        "^(cap[íi]tulo|cap\\.?|libro|parte|secci[óo]n|t[íi]tulo|chapter|book|part|section)\\s+([IVXLCDM]+|\\d+)\\b.*$",
        RegexOption.IGNORE_CASE
    )
    private val BOOK_SUBSECTION_REGEX = Regex(
        "^(pr[óo]logo|prefacio|ep[íi]logo|introducci[óo]n|conclusi[óo]n|ap[ée]ndice|[íi]ndice)\\b.*$",
        RegexOption.IGNORE_CASE
    )
    private val PAGE_NUMBER_REGEX = Regex(
        "^(?:p[áa]g\\.?\\s*)?[-–—]?\\s*([0-9]{1,5}|[IVXLCDM]{1,7})\\s*[-–—]?$",
        RegexOption.IGNORE_CASE
    )
    private val FOOTNOTE_MARKER_REGEX = Regex(
        "^(\\[\\d+\\]|\\d+[\\.)]\\s+|[*†‡§]+\\s*|nota\\s*[:\\d])",
        RegexOption.IGNORE_CASE
    )
    private val LIST_ITEM_REGEX = Regex(
        "^([-–—•·◦*]\\s+|\\d+[\\.)]\\s+|[a-zA-Z]\\)\\s+|[IVXLCDM]+\\.\\s+)"
    )
    private val CAPTION_REGEX = Regex(
        "^(figura|fig\\.?|tabla|l[áa]mina|ilustraci[óo]n|grabado|anverso|reverso|table|plate)\\b.*$",
        RegexOption.IGNORE_CASE
    )
    private val QUOTE_PREFIX_REGEX = Regex("^[«“\"'>]\\s*")
    private val TRAILING_HYPHEN_REGEX = Regex("([\\p{L}]+)-$")

    /**
     * API compatible con V1: devuelve párrafos listos para narración (con ligaduras normalizadas)
     * y posible fragmento con guion al final de página.
     */
    fun reconstruct(
        rawText: String,
        previousPageTrailingHyphen: String? = null,
        pageNumber: Int = 1
    ): Pair<List<String>, String?> {
        val structured = reconstructStructured(
            rawText = rawText,
            previousPageTrailingHyphen = previousPageTrailingHyphen,
            pageNumber = pageNumber,
            preserveOriginalGlyphs = false
        )
        val merged = buildList {
            addAll(structured.bodyParagraphs)
            addAll(structured.footnotes)
        }
        return merged to structured.trailingHyphenFragment
    }

    /**
     * Reconstruye la estructura completa de la página.
     * Cuando [preserveOriginalGlyphs] es true, mantiene glifos históricos (ſ, ligaduras)
     * intactos en la versión ORIGINAL.
     */
    fun reconstructStructured(
        rawText: String,
        previousPageTrailingHyphen: String? = null,
        pageNumber: Int = 1,
        preserveOriginalGlyphs: Boolean = true
    ): ReconstructedPage {
        if (rawText.isBlank()) {
            return ReconstructedPage(
                blocks = emptyList(),
                bodyParagraphs = emptyList(),
                footnotes = emptyList(),
                detectedChapter = null,
                pageNumberLabel = null,
                fullText = "",
                trailingHyphenFragment = null
            )
        }

        val preprocessedText = if (preserveOriginalGlyphs) {
            rawText.replace("\u00AD", "")
        } else {
            HistoricalOrthographyNormalizer.normalizeGlyphs(rawText)
        }

        val rawLines = preprocessedText
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .split('\n')
            .map { it.trim().replace(Regex("\\s{2,}"), " ") }

        // Agrupar en bloques preliminares separados por líneas vacías o saltos estructurales
        val rawSegments = mutableListOf<List<String>>()
        val currentSegment = mutableListOf<String>()

        fun flushSegment() {
            if (currentSegment.isNotEmpty()) {
                rawSegments.add(currentSegment.toList())
                currentSegment.clear()
            }
        }

        val firstNonBlankIdx = rawLines.indexOfFirst { it.isNotBlank() }
        val lastNonBlankIdx = rawLines.indexOfLast { it.isNotBlank() }

        for ((lineIdx, line) in rawLines.withIndex()) {
            if (line.isBlank()) {
                flushSegment()
                continue
            }
            val isBoundaryPageNumber = (lineIdx == firstNonBlankIdx || lineIdx == lastNonBlankIdx) &&
                line.length <= 12 && PAGE_NUMBER_REGEX.matches(line)
            if (isChapterHeading(line) || CAPTION_REGEX.matches(line) || isBoundaryPageNumber) {
                flushSegment()
                rawSegments.add(listOf(line))
                continue
            }
            currentSegment.add(line)
        }
        flushSegment()

        // Aplicar fragmento con guion heredado de la página anterior
        if (!previousPageTrailingHyphen.isNullOrBlank() && rawSegments.isNotEmpty()) {
            val firstSeg = rawSegments[0].toMutableList()
            val firstLine = firstSeg[0]
            firstSeg[0] = joinHyphenated(previousPageTrailingHyphen, firstLine)
            rawSegments[0] = firstSeg
        }

        val structuredBlocks = mutableListOf<StructuredBlock>()
        val bodyBlocks = mutableListOf<StructuredBlock>()
        val footnoteBlocks = mutableListOf<StructuredBlock>()
        var detectedChapter: String? = null
        var pageNumberLabel: String? = null
        var pendingChapterSubtitle = false
        var order = 0

        for ((segIdx, segLines) in rawSegments.withIndex()) {
            val isFirst = segIdx == 0
            val isLast = segIdx == rawSegments.lastIndex
            val joined = joinSegmentLines(segLines)
            if (joined.isBlank()) continue

            // Número de página aislado al inicio o al final
            if (segLines.size == 1 && (isFirst || isLast) && joined.length <= 12 && PAGE_NUMBER_REGEX.matches(joined)) {
                pageNumberLabel = joined
                structuredBlocks.add(StructuredBlock(BlockType.PAGE_NUMBER, joined, order++))
                continue
            }

            // Encabezado corriente (línea muy corta en mayúsculas al principio que no sea capítulo)
            if (isFirst && segLines.size == 1 && joined.length in 3..55 &&
                !isChapterHeading(joined) && isMostlyUppercase(joined) && rawSegments.size >= 3
            ) {
                structuredBlocks.add(StructuredBlock(BlockType.HEADER, joined, order++))
                continue
            }

            // Capítulo o sección principal
            if (isChapterHeading(joined)) {
                detectedChapter = joined
                pendingChapterSubtitle = true
                val block = StructuredBlock(BlockType.CHAPTER, joined, order++)
                structuredBlocks.add(block)
                bodyBlocks.add(block)
                continue
            }

            // Subtítulo inmediato tras un encabezado de capítulo
            if (pendingChapterSubtitle && joined.length <= 120 && !FOOTNOTE_MARKER_REGEX.containsMatchIn(joined)) {
                pendingChapterSubtitle = false
                val block = StructuredBlock(BlockType.SUBTITLE, joined, order++)
                structuredBlocks.add(block)
                bodyBlocks.add(block)
                continue
            }
            pendingChapterSubtitle = false

            // Pie de figura / tabla / grabado
            if (segLines.size <= 2 && CAPTION_REGEX.matches(joined)) {
                val block = StructuredBlock(BlockType.CAPTION, joined, order++)
                structuredBlocks.add(block)
                bodyBlocks.add(block)
                continue
            }

            // Título independiente corto en mayúsculas
            if (segLines.size <= 2 && joined.length in 4..90 && isMostlyUppercase(joined) && !joined.endsWith(".")) {
                val block = StructuredBlock(BlockType.TITLE, joined, order++)
                structuredBlocks.add(block)
                bodyBlocks.add(block)
                continue
            }

            // Notas al pie en la parte inferior de la página o con marcador explícito (*, †, ‡, §, Nota:, [1])
            val isBottomZone = segIdx >= (rawSegments.size - 2).coerceAtLeast(1)
            val hasExplicitFootnoteMarker = Regex("^(\\[\\d+\\]|[*†‡§]+\\s*|nota\\s*[:\\d])", RegexOption.IGNORE_CASE)
                .containsMatchIn(joined)
            val hasNumericFootnoteAtBottom = isBottomZone &&
                Regex("^\\d+[\\.)]\\s+\\p{L}").containsMatchIn(joined) &&
                joined.length >= 15

            if (hasExplicitFootnoteMarker || hasNumericFootnoteAtBottom) {
                val block = StructuredBlock(
                    type = BlockType.FOOTNOTE,
                    text = joined,
                    order = order++,
                    isFootnote = true
                )
                structuredBlocks.add(block)
                footnoteBlocks.add(block)
                continue
            }

            // Lista con viñetas o numerada (no confundida con nota al pie)
            if (segLines.all { LIST_ITEM_REGEX.containsMatchIn(it) } ||
                (segLines.size == 1 && LIST_ITEM_REGEX.containsMatchIn(joined) && !isBottomZone)
            ) {
                if (segLines.size > 1) {
                    for (item in segLines) {
                        val block = StructuredBlock(BlockType.LIST_ITEM, item, order++)
                        structuredBlocks.add(block)
                        bodyBlocks.add(block)
                    }
                } else {
                    val block = StructuredBlock(BlockType.LIST_ITEM, joined, order++)
                    structuredBlocks.add(block)
                    bodyBlocks.add(block)
                }
                continue
            }

            // Citas o versos introducidos por comillas/corchetes
            if (QUOTE_PREFIX_REGEX.containsMatchIn(joined) &&
                (joined.endsWith("»") || joined.endsWith("”") || joined.endsWith("\"") || joined.startsWith(">"))
            ) {
                val block = StructuredBlock(BlockType.QUOTE, joined, order++)
                structuredBlocks.add(block)
                bodyBlocks.add(block)
                continue
            }

            // Párrafo estándar
            val block = StructuredBlock(BlockType.PARAGRAPH, joined, order++)
            structuredBlocks.add(block)
            bodyBlocks.add(block)
        }

        // Detectar fragmento con guion al final del último párrafo del cuerpo
        var trailingHyphen: String? = null
        val mutableBodyTexts = bodyBlocks.map { it.text }.toMutableList()
        if (mutableBodyTexts.isNotEmpty()) {
            val lastIdx = mutableBodyTexts.lastIndex
            val lastText = mutableBodyTexts[lastIdx]
            val match = TRAILING_HYPHEN_REGEX.find(lastText)
            if (match != null) {
                trailingHyphen = match.groupValues[1]
                mutableBodyTexts[lastIdx] = lastText.removeSuffix("-").trimEnd()
            }
        }

        val footnoteTexts = footnoteBlocks.map { it.text }
        val orderedFullText = buildString {
            append(mutableBodyTexts.joinToString("\n\n"))
            if (footnoteTexts.isNotEmpty()) {
                if (isNotEmpty()) append("\n\n")
                append(footnoteTexts.joinToString("\n\n"))
            }
        }

        return ReconstructedPage(
            blocks = structuredBlocks,
            bodyParagraphs = mutableBodyTexts,
            footnotes = footnoteTexts,
            detectedChapter = detectedChapter,
            pageNumberLabel = pageNumberLabel,
            fullText = orderedFullText,
            trailingHyphenFragment = trailingHyphen
        )
    }

    fun isChapterHeading(line: String): Boolean {
        val trimmed = line.trim()
        if (trimmed.isEmpty() || trimmed.length > 100) return false
        return CHAPTER_HEADING_REGEX.matches(trimmed) || BOOK_SUBSECTION_REGEX.matches(trimmed)
    }

    private fun joinSegmentLines(lines: List<String>): String {
        if (lines.isEmpty()) return ""
        if (lines.size == 1) return lines[0]

        val sb = StringBuilder()
        var pendingWordFragment: String? = null

        for (i in lines.indices) {
            val line = lines[i]
            if (line.isBlank()) continue

            if (pendingWordFragment != null) {
                val merged = joinHyphenated(pendingWordFragment, line)
                sb.append(merged)
                pendingWordFragment = null
            } else {
                if (sb.isNotEmpty()) sb.append(' ')
                sb.append(line)
            }

            if (i < lines.lastIndex) {
                val currentContent = sb.toString()
                val match = TRAILING_HYPHEN_REGEX.find(currentContent)
                if (match != null) {
                    val frag = match.groupValues[1]
                    if (frag.length >= 2) {
                        sb.setLength(match.range.first)
                        pendingWordFragment = frag
                    }
                }
            }
        }

        if (pendingWordFragment != null) {
            sb.append(pendingWordFragment)
        }
        return sb.toString().replace(Regex("\\s{2,}"), " ").trim()
    }

    private fun joinHyphenated(leftFragment: String, rightLine: String): String {
        val cleanLeft = leftFragment.trimEnd('-')
        val trimmedRight = rightLine.trimStart()
        val firstSpace = trimmedRight.indexOf(' ')
        if (firstSpace == -1) {
            return cleanLeft + trimmedRight
        }
        val firstWordPart = trimmedRight.substring(0, firstSpace)
        val remainder = trimmedRight.substring(firstSpace)
        // Mantener guion solo si la segunda parte empieza en mayúscula (nombre compuesto)
        return if (firstWordPart.firstOrNull()?.isUpperCase() == true) {
            "$cleanLeft-$firstWordPart$remainder"
        } else {
            "$cleanLeft$firstWordPart$remainder"
        }
    }

    private fun isMostlyUppercase(text: String): Boolean {
        val letters = text.filter { it.isLetter() }
        if (letters.length < 3) return false
        val upper = letters.count { it.isUpperCase() }
        return upper.toFloat() / letters.length.toFloat() >= 0.72f
    }
}
