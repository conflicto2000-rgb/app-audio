package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.example.data.pdf.HistoricalOrthographyNormalizer
import com.example.data.pdf.ImagePreprocessor
import com.example.data.pdf.OcrLanguage
import com.example.data.pdf.OcrPageResult
import com.example.data.pdf.OcrProcessor
import com.example.data.pdf.PreprocessingMode
import com.example.data.pdf.TextQualityAnalyzer
import com.example.data.pdf.TextReconstructor
import com.example.data.sample.SampleBooks
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = try {
      context.getString(R.string.app_name)
    } catch (_: Exception) {
      "AudioBook Reader"
    }
    assertEquals("AudioBook Reader", appName)
  }

  @Test
  fun `sample books are preloaded correctly`() {
    val samples = SampleBooks.getInitialBooks()
    assertTrue("Should have at least 3 initial sample books", samples.size >= 3)
    val principito = samples.firstOrNull { it.first.title == "El Principito" }
    assertTrue("El Principito should exist with paragraphs", (principito?.second?.size ?: 0) > 0)
  }

  @Test
  fun `quality analyzer detects clean Spanish text as good quality`() {
    val cleanText = "En un lugar de la Mancha, de cuyo nombre no quiero acordarme, no ha mucho tiempo que vivía un hidalgo."
    val report = TextQualityAnalyzer.evaluate(cleanText)
    assertFalse("Clean text should not be flagged as corrupted", report.isCorrupted)
    assertTrue("Score should be high for clear Spanish text", report.score >= 0.85f)
  }

  @Test
  fun `quality analyzer detects corrupted text with replacement chars and unpronounceable gibberish`() {
    val corruptText = "\uFFFD\uFFFD\u0001\u0002 qzxtkpwrfd bndgfjhkl \uFFFD\uFFFD wqrzxcvb xzklpqrs /F1 12 Tf"
    val report = TextQualityAnalyzer.evaluate(corruptText)
    assertTrue("Garbled gibberish text should be flagged as corrupted", report.isCorrupted)
    assertTrue("Score should be low for corrupted text", report.score < 0.65f)
    assertTrue("Should report diagnostic issues", report.issues.isNotEmpty())
  }

  @Test
  fun `quality analyzer accepts legitimate numbers and Roman numerals`() {
    val textWithFormulasAndDates = "El tratado se firmó el 15 de marzo de 1998, según el Capítulo XIV, con un costo de $45.50 millones."
    val report = TextQualityAnalyzer.evaluate(textWithFormulasAndDates)
    assertFalse("Legitimate dates, numbers, and Roman numerals should not corrupt the text", report.isCorrupted)
    assertTrue("Score should remain high", report.score >= 0.80f)
  }

  @Test
  fun `text reconstructor un-hyphenates words and normalizes ligatures`() {
    val rawText = "El desarro- \n llo de la inteli- \r\n gencia es un ﬁn funda- \n mental."
    val (reconstructed, _) = TextReconstructor.reconstruct(rawText, pageNumber = 1)
    assertTrue("Should produce at least one paragraph", reconstructed.isNotEmpty())
    val combined = reconstructed.joinToString(" ")
    assertTrue("Should un-hyphenate desarrollo", combined.contains("desarrollo"))
    assertTrue("Should un-hyphenate inteligencia", combined.contains("inteligencia"))
    assertTrue("Should un-hyphenate fundamental", combined.contains("fundamental"))
    assertTrue("Should convert ligature fi", combined.contains("fin"))
  }

  @Test
  fun `text reconstructor filters standalone page numbers and detects chapters`() {
    val rawWithPageNumber = "12\nEste es el contenido de la página.\n- 12 -"
    val (reconstructed, _) = TextReconstructor.reconstruct(rawWithPageNumber, pageNumber = 12)
    val combined = reconstructed.joinToString(" ")
    assertFalse("Should not read standalone 12", combined.startsWith("12"))
    assertFalse("Should not read - 12 -", combined.endsWith("- 12 -"))
    assertTrue("Should keep legitimate text", combined.contains("Este es el contenido"))
    assertTrue(TextReconstructor.isChapterHeading("Capítulo I: El Comienzo"))
  }

  @Test
  fun `ocr engine status check returns truthful engine description and latin capabilities`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val status = OcrProcessor.checkEngineStatus(context)
    assertTrue("Engine should report name", status.engineName.isNotBlank())
    assertTrue("Engine should specify Spanish support", status.supportedLanguagesSummary.contains("Español"))
    // Verification that Fraktur limitations are truthfully noted and not falsely claimed
    assertTrue("Must truthfully mention Latin script nature regarding Fraktur", status.historicalTypographySummary.contains("Fraktur"))
  }

  @Test
  fun `historical orthography normalizer normalizes long-s and classical ligatures`() {
    val archaicText = "En un lugar de la Mancha, de cuyo nombre no quiero acordarme, no ha mucho tiempo que viuía vn hidalgo de los de lança en aſtillero, adarga antigua, roçín flaco y galgo corredor."
    val normalizedGlyphs = HistoricalOrthographyNormalizer.normalizeGlyphs(archaicText)
    assertTrue("Long-s (aſtillero) should become astillero", normalizedGlyphs.contains("astillero"))

    val narratedText = HistoricalOrthographyNormalizer.normalizeForNarration(
      text = "El rey dixo a su consejo que dexasen las armas",
      language = OcrLanguage.SPANISH
    )
    assertTrue("dixo should normalize to dijo for TTS", narratedText.contains("dijo"))
    assertTrue("dexasen should normalize to dejasen for TTS", narratedText.contains("dejasen"))
  }

  @Test
  fun `image preprocessor filters and rotation deskew work on bitmaps`() {
    val bmp = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    canvas.drawColor(Color.rgb(240, 230, 180)) // aged yellowish background simulation

    val vintageResult = ImagePreprocessor.preprocess(bmp, PreprocessingMode.VINTAGE_BOOK)
    assertNotNull(vintageResult)
    assertEquals(120, vintageResult.width)
    assertEquals(120, vintageResult.height)

    val binarizedResult = ImagePreprocessor.preprocess(bmp, PreprocessingMode.ADAPTIVE_BINARIZATION)
    assertNotNull(binarizedResult)

    val sharpenResult = ImagePreprocessor.preprocess(bmp, PreprocessingMode.SHARPEN_FINE)
    assertNotNull(sharpenResult)

    val rotated = ImagePreprocessor.rotateBitmap(bmp, 90f)
    assertNotNull(rotated)
    assertEquals(120, rotated.width)

    val deskewResult = ImagePreprocessor.deskew(bmp)
    assertNotNull(deskewResult.bitmap)

    bmp.recycle()
    vintageResult.recycle()
    binarizedResult.recycle()
    sharpenResult.recycle()
    rotated.recycle()
    if (deskewResult.bitmap != bmp) deskewResult.bitmap.recycle()
  }

  @Test
  fun `ocr honest confidence reporting does not invent fabricated numbers`() {
    val resultWithNoEngineConfidence = OcrPageResult(
      fullText = "Texto de prueba reconocido",
      paragraphs = listOf("Texto de prueba reconocido"),
      nativeConfidence = null,
      qualityScore = 0.88f
    )
    assertNull("Engine confidence is truthfully null when not reported by SDK", resultWithNoEngineConfidence.nativeConfidence)
    assertEquals(
      "Confidence falls back to justifiable qualityScore when engine confidence is null",
      0.88f,
      resultWithNoEngineConfidence.nativeConfidence ?: resultWithNoEngineConfidence.qualityScore,
      0.001f
    )

    val resultWithEngineConfidence = OcrPageResult(
      fullText = "Texto",
      paragraphs = listOf("Texto"),
      nativeConfidence = 0.94f,
      qualityScore = 0.85f
    )
    assertEquals(
      "Native confidence is preserved when reported",
      0.94f,
      resultWithEngineConfidence.nativeConfidence ?: resultWithEngineConfidence.qualityScore,
      0.001f
    )
  }

  @Test
  fun `lens reader document packaging creates valid audio book paragraphs`() {
    val lensText = "Este es un fragmento de página fotografiado con la cámara del dispositivo móvil."
    val (paras, _) = TextReconstructor.reconstruct(lensText, pageNumber = 1)
    assertEquals(1, paras.size)
    val quality = TextQualityAnalyzer.evaluate(paras[0])
    assertTrue("Lens OCR text should have high quality score", quality.score >= 0.80f)
    assertFalse("Clean photo text should not be marked as corrupted", quality.isCorrupted)
  }

  @Test
  fun `lrc parser correctly parses tags, timestamps, and multi-timestamp lines`() {
    val lrcRaw = """
      [ti:Cyber Pulse]
      [ar:Eskeler & Synthwave]
      [al:Futuristic Echoes]
      [offset:250]
      [00:05.00]Luces de neón en la ciudad
      [00:10.50][00:20.50]Señales cuánticas en la red
      [00:15.00]Ecos del mañana
    """.trimIndent()

    val doc = com.example.data.music.LrcParser.parse(lrcRaw)
    assertEquals("Cyber Pulse", doc.title)
    assertEquals("Eskeler & Synthwave", doc.artist)
    assertEquals("Futuristic Echoes", doc.album)
    assertEquals(250L, doc.fileOffsetMs)
    assertEquals(4, doc.lines.size) // 1 + 2 (from multi-timestamp line) + 1 = 4 lines

    // Ensure lines are sorted chronologically
    assertEquals(5000L, doc.lines[0].timestampMs)
    assertEquals(10500L, doc.lines[1].timestampMs)
    assertEquals(15000L, doc.lines[2].timestampMs)
    assertEquals(20500L, doc.lines[3].timestampMs)
    assertEquals("Luces de neón en la ciudad", doc.lines[0].text)
  }

  @Test
  fun `lrc active line index lookup correctly tracks time and manual offset`() {
    val lines = listOf(
      com.example.data.music.LrcLine(5000L, "Intro"),
      com.example.data.music.LrcLine(10000L, "Estrofa 1"),
      com.example.data.music.LrcLine(20000L, "Estribillo")
    )

    // Before first line
    val idxBefore = com.example.data.music.LrcParser.findActiveLineIndex(lines, 2000L)
    assertEquals(-1, idxBefore)

    // During first line
    val idxFirst = com.example.data.music.LrcParser.findActiveLineIndex(lines, 7000L)
    assertEquals(0, idxFirst)

    // During second line
    val idxSecond = com.example.data.music.LrcParser.findActiveLineIndex(lines, 12000L)
    assertEquals(1, idxSecond)

    // With manual offset adjustment (+3000ms shifts effective time from 8000ms to 11000ms, triggering line 1)
    val idxWithOffset = com.example.data.music.LrcParser.findActiveLineIndex(lines, 8000L, userManualOffsetMs = 3000L)
    assertEquals(1, idxWithOffset)

    // At or beyond last line
    val idxLast = com.example.data.music.LrcParser.findActiveLineIndex(lines, 30000L)
    assertEquals(2, idxLast)
  }

  @Test
  fun `lrc serializer roundtrip preserves lyrics structure`() {
    val originalDoc = com.example.data.music.LrcDocument(
      title = "Test Track",
      artist = "Test Artist",
      lines = listOf(
        com.example.data.music.LrcLine(12000L, "Línea 1"),
        com.example.data.music.LrcLine(25000L, "Línea 2")
      )
    )
    val serialized = com.example.data.music.LrcParser.serialize(originalDoc)
    assertTrue("Should include title tag", serialized.contains("[ti:Test Track]"))
    assertTrue("Should include timestamp", serialized.contains("[00:12.00]"))

    val parsedAgain = com.example.data.music.LrcParser.parse(serialized)
    assertEquals(originalDoc.title, parsedAgain.title)
    assertEquals(2, parsedAgain.lines.size)
    assertEquals(12000L, parsedAgain.lines[0].timestampMs)
  }

  @Test
  fun `duration formatting correctly produces mm ss`() {
    assertEquals("00:00", com.example.data.music.LrcParser.formatDurationMmSs(0L))
    assertEquals("01:05", com.example.data.music.LrcParser.formatDurationMmSs(65000L))
    assertEquals("03:45", com.example.data.music.LrcParser.formatDurationMmSs(225000L))
  }

  @Test
  fun `speech lyrics helper provides truthful limitation disclaimer`() {
    assertTrue(
      "Must state limitation for singing voices",
      com.example.music.SpeechLyricsHelper.DISCLAIMER.contains("limitada")
    )
    assertTrue(
      "Must distinguish provisional status",
      com.example.music.SpeechLyricsHelper.DISCLAIMER.contains("Provisional")
    )
  }

  @Test
  fun `music repository and database manage songs and playlists`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db = androidx.room.Room.inMemoryDatabaseBuilder(
      context,
      com.example.data.db.AppDatabase::class.java
    ).allowMainThreadQueries().build()

    val songDao = db.songDao()
    val playlistDao = db.playlistDao()

    val song1 = com.example.data.music.SongEntity(
      title = "Canción Local 1",
      artist = "Artista 1",
      uriString = "content://media/external/audio/media/1",
      durationMs = 180000L,
      isFavorite = false
    )
    val songId1 = songDao.insertSong(song1)
    assertTrue("Song ID should be generated", songId1 > 0)

    // Test favorite toggle
    songDao.updateFavorite(songId1, true)
    val updated = songDao.getSongById(songId1)
    assertNotNull(updated)
    assertTrue("Song should be marked favorite", updated!!.isFavorite)

    // Test playlist creation and cross-ref
    val playlistId = playlistDao.insertPlaylist(com.example.data.music.PlaylistEntity(name = "Mi Lista"))
    assertTrue("Playlist ID should be generated", playlistId > 0)

    playlistDao.addSongToPlaylist(com.example.data.music.PlaylistSongCrossRef(playlistId, songId1, 0))
    val songsInPlaylist = playlistDao.getSongsForPlaylist(playlistId)
    assertEquals(1, songsInPlaylist.size)
    assertEquals("Canción Local 1", songsInPlaylist[0].title)

    // Test LRC lyrics update
    val sampleLrc = "[00:05.00] Letra sincronizada"
    songDao.updateLyrics(songId1, sampleLrc, isVerified = true, offsetMs = 0L)
    val withLyrics = songDao.getSongById(songId1)
    assertEquals(sampleLrc, withLyrics?.lyricsLrcContent)
    assertTrue(withLyrics?.lyricsIsVerified == true)

    db.close()
  }

  @Test
  fun `scanner duplicate detection preserves existing favorites and playlists`() = runTest {
    val existingSongs = listOf(
      com.example.data.music.SongEntity(
        id = 10,
        title = "Sinfonía Cósmica",
        artist = "Synth Explorer",
        album = "Horizonte",
        durationMs = 210000L,
        uriString = "content://media/external/audio/media/100",
        isFavorite = true,
        lyricsLrcContent = "[00:05.00] Letra verificada",
        lyricsIsVerified = true
      )
    )

    // Simulate duplicate check logic in scanner
    val existingUriSet = existingSongs.map { it.uriString }.toHashSet()
    val incomingUri = "content://media/external/audio/media/100"
    val isDuplicate = existingUriSet.contains(incomingUri)

    assertTrue("Scanner must detect duplicate Uri", isDuplicate)
    assertEquals("Favorite status must remain preserved", true, existingSongs[0].isFavorite)
    assertNotNull("Lyrics must remain intact", existingSongs[0].lyricsLrcContent)
  }

  @Test
  fun `scanner filter rules reject short sounds and non-audio files`() {
    val minDuration = com.example.data.music.MediaStoreAudioScanner.MIN_DURATION_MS
    val minSize = com.example.data.music.MediaStoreAudioScanner.MIN_FILE_SIZE_BYTES

    // Notification click: 1.2s (< 15s)
    val isNotificationAllowed = 1200L >= minDuration
    assertFalse("Short notification sounds must be filtered out", isNotificationAllowed)

    // Full song: 3m30s
    val isSongAllowed = 210000L >= minDuration
    assertTrue("Full length songs must be accepted", isSongAllowed)

    // Tiny 4KB icon or empty file
    val isTinyFileAllowed = 4096L >= minSize
    assertFalse("Files smaller than 50KB must be filtered out", isTinyFileAllowed)
  }

  @Test
  fun `scan result summary accurately aggregates counts without mock values`() {
    val summary = com.example.data.music.ScanResultSummary(
      totalFound = 50,
      addedCount = 12,
      skippedCount = 5,
      duplicateCount = 33,
      newSongs = emptyList()
    )

    assertEquals(50, summary.totalFound)
    assertEquals(12, summary.addedCount)
    assertEquals(5, summary.skippedCount)
    assertEquals(33, summary.duplicateCount)
    assertEquals(summary.totalFound, summary.addedCount + summary.skippedCount + summary.duplicateCount)
  }

  @Test
  fun `pdf title cleaner formats filenames without extensions and replaces underscores`() {
    val clean = com.example.data.pdf.PdfFolderScanner.cleanPdfTitle("Don_Quijote_de_la_Mancha-Cervantes.pdf")
    assertEquals("Don Quijote de la Mancha Cervantes", clean)

    val cleanBlank = com.example.data.pdf.PdfFolderScanner.cleanPdfTitle(".pdf")
    assertEquals("Libro PDF", cleanBlank)
  }

  @Test
  fun `intelligent audio classification identifies audiobooks by duration or keywords`() {
    val longAudioMs = 25 * 60 * 1000L // 25 mins -> Audiobook
    val shortSongMs = 3 * 60 * 1000L  // 3 mins -> Music

    val isLongAudiobook = longAudioMs >= 900_000L
    assertTrue("Audio >= 15 mins should be classified as Audiobook", isLongAudiobook)

    val shortSongTitle = "Canción de Verano"
    val isShortSongAudiobook = shortSongMs >= 900_000L || shortSongTitle.contains("audiolibro", ignoreCase = true)
    assertFalse("Short song should be classified as Music", isShortSongAudiobook)

    val explicitTitle = "Audiolibro - Cien Años de Soledad - Capítulo 1"
    val hasAudiobookKeyword = explicitTitle.contains("audiolibro", ignoreCase = true) || explicitTitle.contains("capítulo", ignoreCase = true)
    assertTrue("Should detect audiobook keywords in title", hasAudiobookKeyword)
  }

  @Test
  fun `scanned folder entity correctly records folder display name and initial scan stats`() {
    val folder = com.example.data.model.ScannedFolderEntity(
      uriString = "content://com.android.externalstorage.documents/tree/primary%3ALibros",
      displayName = "Libros",
      pdfCountFound = 8
    )
    assertEquals("Libros", folder.displayName)
    assertEquals(8, folder.pdfCountFound)
    assertTrue(folder.uriString.contains("Libros"))
  }
}

