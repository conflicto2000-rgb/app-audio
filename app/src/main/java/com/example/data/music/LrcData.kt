package com.example.data.music

import java.util.regex.Pattern

data class LrcLine(
    val timestampMs: Long,
    val text: String
)

data class LrcDocument(
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val fileOffsetMs: Long = 0L,
    val lines: List<LrcLine> = emptyList()
)

object LrcParser {

    private val TIME_TAG_PATTERN = Pattern.compile("\\[(\\d{1,2}):(\\d{2})(?:[\\.:](\\d{1,3}))?\\]")
    private val TAG_OFFSET_PATTERN = Pattern.compile("\\[offset:\\s*([+-]?\\d+)\\]", Pattern.CASE_INSENSITIVE)
    private val TAG_TITLE_PATTERN = Pattern.compile("\\[ti:\\s*(.+?)\\]", Pattern.CASE_INSENSITIVE)
    private val TAG_ARTIST_PATTERN = Pattern.compile("\\[ar:\\s*(.+?)\\]", Pattern.CASE_INSENSITIVE)
    private val TAG_ALBUM_PATTERN = Pattern.compile("\\[al:\\s*(.+?)\\]", Pattern.CASE_INSENSITIVE)

    /**
     * Parses a string containing standard LRC lyrics into an LrcDocument.
     * Supports multiple timestamps per line, header tags, and millisecond/hundredth precision.
     */
    fun parse(lrcContent: String): LrcDocument {
        if (lrcContent.isBlank()) {
            return LrcDocument()
        }

        var title: String? = null
        var artist: String? = null
        var album: String? = null
        var fileOffsetMs = 0L
        val parsedLines = mutableListOf<LrcLine>()

        val rawLines = lrcContent.lines()
        for (line in rawLines) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) continue

            // Parse ID tags
            val offsetMatcher = TAG_OFFSET_PATTERN.matcher(trimmed)
            if (offsetMatcher.find()) {
                fileOffsetMs = offsetMatcher.group(1)?.toLongOrNull() ?: 0L
                continue
            }

            val titleMatcher = TAG_TITLE_PATTERN.matcher(trimmed)
            if (titleMatcher.find()) {
                title = titleMatcher.group(1)?.trim()
                continue
            }

            val artistMatcher = TAG_ARTIST_PATTERN.matcher(trimmed)
            if (artistMatcher.find()) {
                artist = artistMatcher.group(1)?.trim()
                continue
            }

            val albumMatcher = TAG_ALBUM_PATTERN.matcher(trimmed)
            if (albumMatcher.find()) {
                album = albumMatcher.group(1)?.trim()
                continue
            }

            // Extract timestamps on this line
            val timeMatcher = TIME_TAG_PATTERN.matcher(trimmed)
            val lineTimestamps = mutableListOf<Long>()
            var lastMatchEnd = 0

            while (timeMatcher.find()) {
                val minutes = timeMatcher.group(1)?.toLongOrNull() ?: 0L
                val seconds = timeMatcher.group(2)?.toLongOrNull() ?: 0L
                val fractionStr = timeMatcher.group(3)

                val fractionMs = when {
                    fractionStr == null -> 0L
                    fractionStr.length == 1 -> (fractionStr.toLongOrNull() ?: 0L) * 100L
                    fractionStr.length == 2 -> (fractionStr.toLongOrNull() ?: 0L) * 10L
                    else -> (fractionStr.take(3).toLongOrNull() ?: 0L)
                }

                val totalMs = (minutes * 60L * 1000L) + (seconds * 1000L) + fractionMs
                lineTimestamps.add(totalMs)
                lastMatchEnd = timeMatcher.end()
            }

            if (lineTimestamps.isNotEmpty()) {
                val lyricText = trimmed.substring(lastMatchEnd).trim()
                for (ts in lineTimestamps) {
                    parsedLines.add(LrcLine(ts, lyricText))
                }
            }
        }

        // Sort lines chronologically
        val sortedLines = parsedLines.sortedBy { it.timestampMs }

        return LrcDocument(
            title = title,
            artist = artist,
            album = album,
            fileOffsetMs = fileOffsetMs,
            lines = sortedLines
        )
    }

    /**
     * Determines which lyric line is currently active for the given playback position.
     * Takes into account file-level offset and interactive user manual offset.
     * Returns -1 if no line is active yet, or the index in `lines`.
     */
    fun findActiveLineIndex(
        lines: List<LrcLine>,
        currentPositionMs: Long,
        userManualOffsetMs: Long = 0L,
        fileOffsetMs: Long = 0L
    ): Int {
        if (lines.isEmpty()) return -1

        val effectiveTime = currentPositionMs + userManualOffsetMs + fileOffsetMs

        if (effectiveTime < lines.first().timestampMs) {
            // Before the very first line starts
            return -1
        }

        var activeIndex = 0
        for (i in lines.indices) {
            if (lines[i].timestampMs <= effectiveTime) {
                activeIndex = i
            } else {
                break
            }
        }

        return activeIndex
    }

    /**
     * Formats milliseconds into [mm:ss.xx] timestamp string.
     */
    fun formatTimestamp(ms: Long): String {
        val safeMs = ms.coerceAtLeast(0L)
        val minutes = safeMs / (60 * 1000)
        val seconds = (safeMs % (60 * 1000)) / 1000
        val hundredths = (safeMs % 1000) / 10
        return String.format(java.util.Locale.US, "[%02d:%02d.%02d]", minutes, seconds, hundredths)
    }

    /**
     * Formats milliseconds into readable mm:ss for player display.
     */
    fun formatDurationMmSs(ms: Long): String {
        val safeMs = ms.coerceAtLeast(0L)
        val minutes = safeMs / (60 * 1000)
        val seconds = (safeMs % (60 * 1000)) / 1000
        return String.format(java.util.Locale.US, "%02d:%02d", minutes, seconds)
    }

    /**
     * Generates a valid LRC string from metadata and a list of LrcLine.
     */
    fun serialize(document: LrcDocument): String {
        val sb = StringBuilder()
        document.title?.let { sb.append("[ti:$it]\n") }
        document.artist?.let { sb.append("[ar:$it]\n") }
        document.album?.let { sb.append("[al:$it]\n") }
        if (document.fileOffsetMs != 0L) {
            sb.append("[offset:${document.fileOffsetMs}]\n")
        }
        for (line in document.lines) {
            sb.append("${formatTimestamp(line.timestampMs)} ${line.text}\n")
        }
        return sb.toString()
    }
}
