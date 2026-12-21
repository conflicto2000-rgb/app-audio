package com.example

import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocalLibrary
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.AudioBookViewModel
import com.example.ui.MusicViewModel
import com.example.ui.components.ImportProgressDialog
import com.example.ui.components.MiniPlayer
import com.example.ui.components.MusicMiniPlayer
import com.example.ui.screens.home.HomeScreen
import com.example.ui.screens.lens.LensReaderScreen
import com.example.ui.screens.library.LibraryScreen
import com.example.ui.screens.music.MusicPlayerScreen
import com.example.ui.screens.music.MusicScreen
import com.example.ui.screens.pdf.PdfReaderScreen
import com.example.ui.screens.pdf.PdfScanScreen
import com.example.ui.screens.player.PlayerScreen
import com.example.ui.screens.review.TextReviewScreen
import com.example.ui.screens.settings.SettingsScreen
import com.example.ui.theme.AudioBookReaderTheme
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

enum class AppScreen {
    HOME, MUSIC, MUSIC_PLAYER, LIBRARY, SETTINGS, PLAYER, REVIEW, LENS, PDF_READER, PDF_SCAN
}

class MainActivity : ComponentActivity() {

    private val audioBookViewModel: AudioBookViewModel by viewModels()
    private val musicViewModel: MusicViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            AudioBookReaderTheme {
                MainApp(
                    viewModel = audioBookViewModel,
                    musicViewModel = musicViewModel
                )
            }
        }
    }
}

@Composable
fun MainApp(
    viewModel: AudioBookViewModel,
    musicViewModel: MusicViewModel
) {
    val context = LocalContext.current
    var currentScreen by remember { mutableStateOf(AppScreen.HOME) }

    // AudioBook states
    val allBooks by viewModel.allBooks.collectAsStateWithLifecycle()
    val filteredBooks by viewModel.filteredBooks.collectAsStateWithLifecycle()
    val bundledBooks by viewModel.bundledBooks.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val currentFilter by viewModel.currentFilter.collectAsStateWithLifecycle()
    val currentSort by viewModel.currentSort.collectAsStateWithLifecycle()

    val currentBook by viewModel.currentBook.collectAsStateWithLifecycle()
    val currentParagraphs by viewModel.currentParagraphs.collectAsStateWithLifecycle()
    val currentParagraphIndex by viewModel.currentParagraphIndex.collectAsStateWithLifecycle()
    val isPlaying by viewModel.isPlaying.collectAsStateWithLifecycle()
    val speechRate by viewModel.speechRate.collectAsStateWithLifecycle()
    val speechPitch by viewModel.speechPitch.collectAsStateWithLifecycle()
    val availableVoices by viewModel.availableVoices.collectAsStateWithLifecycle()
    val selectedVoice by viewModel.selectedVoice.collectAsStateWithLifecycle()
    val sleepTimerMinutesLeft by viewModel.sleepTimerMinutesLeft.collectAsStateWithLifecycle()
    val fontSize by viewModel.readerFontSize.collectAsStateWithLifecycle()
    val readerTheme by viewModel.readerTheme.collectAsStateWithLifecycle()

    val readingStats by viewModel.readingStats.collectAsStateWithLifecycle()
    val bookmarkedPages by viewModel.bookmarkedPages.collectAsStateWithLifecycle()
    val readingSyncMode by viewModel.readingSyncMode.collectAsStateWithLifecycle()
    val isBookFinished by viewModel.isBookFinished.collectAsStateWithLifecycle()
    val currentNarratedPage by viewModel.currentNarratedPage.collectAsStateWithLifecycle()

    val isImporting by viewModel.isImporting.collectAsStateWithLifecycle()
    val importProgress by viewModel.importProgress.collectAsStateWithLifecycle()
    val importStatusText by viewModel.importStatusText.collectAsStateWithLifecycle()
    val importErrorMessage by viewModel.importErrorMessage.collectAsStateWithLifecycle()
    val isReprocessingPage by viewModel.isReprocessingPage.collectAsStateWithLifecycle()
    val selectedOcrLanguage by viewModel.selectedOcrLanguage.collectAsStateWithLifecycle()
    val selectedPreprocessingMode by viewModel.selectedPreprocessingMode.collectAsStateWithLifecycle()
    val ocrEngineStatus by viewModel.ocrEngineStatus.collectAsStateWithLifecycle()
    val ocrPageMetadataMap by viewModel.ocrPageMetadataMap.collectAsStateWithLifecycle()
    val selectedTextMode by viewModel.selectedTextMode.collectAsStateWithLifecycle()
    val autosaveStatusText by viewModel.autosaveStatusText.collectAsStateWithLifecycle()

    // Music states
    val musicFilteredSongs by musicViewModel.filteredSongs.collectAsStateWithLifecycle()
    val musicFavoriteSongs by musicViewModel.favoriteSongs.collectAsStateWithLifecycle()
    val musicRecentSongs by musicViewModel.recentSongs.collectAsStateWithLifecycle()
    val musicPlaylists by musicViewModel.allPlaylists.collectAsStateWithLifecycle()
    val selectedPlaylist by musicViewModel.selectedPlaylist.collectAsStateWithLifecycle()
    val playlistSongs by musicViewModel.playlistSongs.collectAsStateWithLifecycle()
    val musicSearchQuery by musicViewModel.searchQuery.collectAsStateWithLifecycle()
    val musicFilter by musicViewModel.currentFilter.collectAsStateWithLifecycle()
    val musicSort by musicViewModel.currentSort.collectAsStateWithLifecycle()

    val currentMusicSong by musicViewModel.currentSong.collectAsStateWithLifecycle()
    val isMusicPlaying by musicViewModel.isPlaying.collectAsStateWithLifecycle()
    val musicPositionMs by musicViewModel.currentPositionMs.collectAsStateWithLifecycle()
    val musicDurationMs by musicViewModel.durationMs.collectAsStateWithLifecycle()
    val musicQueue by musicViewModel.queue.collectAsStateWithLifecycle()
    val isMusicShuffle by musicViewModel.isShuffle.collectAsStateWithLifecycle()
    val musicRepeatMode by musicViewModel.repeatMode.collectAsStateWithLifecycle()

    val currentLrcDocument by musicViewModel.currentLrcDocument.collectAsStateWithLifecycle()
    val activeLyricIndex by musicViewModel.activeLyricIndex.collectAsStateWithLifecycle()
    val manualLyricOffsetMs by musicViewModel.manualLyricOffsetMs.collectAsStateWithLifecycle()
    val autoScrollEnabled by musicViewModel.autoScrollEnabled.collectAsStateWithLifecycle()
    val lyricFontSizeSp by musicViewModel.lyricFontSizeSp.collectAsStateWithLifecycle()
    val showLyricsView by musicViewModel.showLyricsView.collectAsStateWithLifecycle()
    val isSpeechListening by musicViewModel.speechHelper.isListening.collectAsStateWithLifecycle()
    val speechStatusMessage by musicViewModel.speechHelper.statusMessage.collectAsStateWithLifecycle()
    val musicStatusNotification by musicViewModel.statusNotification.collectAsStateWithLifecycle()
    val musicScanProgress by musicViewModel.scanProgress.collectAsStateWithLifecycle()
    val musicScanSummary by musicViewModel.scanSummary.collectAsStateWithLifecycle()

    val scannedFolders by viewModel.scannedFolders.collectAsStateWithLifecycle()
    val pdfScanProgress by viewModel.pdfScanProgress.collectAsStateWithLifecycle()
    val pdfScanSummary by viewModel.pdfScanSummary.collectAsStateWithLifecycle()
    val pdfScanCandidates by viewModel.pdfScanCandidates.collectAsStateWithLifecycle()
    val isDiscoveringPdfs by viewModel.isDiscoveringPdfs.collectAsStateWithLifecycle()
    val pdfDiscoveryStatusText by viewModel.pdfDiscoveryStatusText.collectAsStateWithLifecycle()
    val pdfDiscoveryError by viewModel.pdfDiscoveryError.collectAsStateWithLifecycle()
    val selectedScanFolderName by viewModel.selectedScanFolderName.collectAsStateWithLifecycle()
    val batchImportState by viewModel.batchImportState.collectAsStateWithLifecycle()
    val audiobooks by musicViewModel.audiobooks.collectAsStateWithLifecycle()
    val musicSongsOnly by musicViewModel.musicSongs.collectAsStateWithLifecycle()
    var showFolderManagerDialog by remember { mutableStateOf(false) }

    // Status notification toast
    LaunchedEffect(musicStatusNotification) {
        musicStatusNotification?.let { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            musicViewModel.clearStatusNotification()
        }
    }

    // PDF picker launcher
    val pdfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            var fileName = "documento.pdf"
            context.contentResolver.query(it, null, null, null, null)?.use { cursor ->
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIndex != -1 && cursor.moveToFirst()) {
                    fileName = cursor.getString(nameIndex) ?: "documento.pdf"
                }
            }
            viewModel.importPdf(
                uri = it,
                fileName = fileName,
                onSuccess = { importedBook ->
                    viewModel.openBookForPdf(importedBook)
                    currentScreen = AppScreen.PDF_READER
                }
            )
        }
    }

    // SAF Folder Picker launcher for PDF folders (FolderManagerDialog)
    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri: Uri? ->
        treeUri?.let { uri ->
            var displayName = "Carpeta de Libros"
            try {
                val doc = androidx.documentfile.provider.DocumentFile.fromTreeUri(context, uri)
                if (doc != null && !doc.name.isNullOrBlank()) {
                    displayName = doc.name!!
                }
            } catch (_: Exception) {}
            viewModel.addFolderAndScan(context, uri, displayName)
        }
    }

    // SAF Folder Picker launcher for interactive PdfScanScreen (internal storage & SD card)
    val scanFolderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri: Uri? ->
        treeUri?.let { uri ->
            var displayName = "Carpeta seleccionada"
            try {
                val doc = androidx.documentfile.provider.DocumentFile.fromTreeUri(context, uri)
                if (doc != null && !doc.name.isNullOrBlank()) {
                    displayName = doc.name!!
                }
            } catch (_: Exception) {}
            viewModel.discoverPdfsFromFolder(context, uri, displayName)
        }
    }

    // SAF Audio files multi-picker (internal storage & SD Card)
    val musicPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            musicViewModel.importAudioFiles(context, uris)
        }
    }

    // SAF LRC lyrics single picker
    val lrcPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let {
            musicViewModel.importLrcFromUri(context, it)
        }
    }

    // Automatic scan on startup (Requirement 1 & 2)
    LaunchedEffect(Unit) {
        val hasAudioPerm = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            androidx.core.content.ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.READ_MEDIA_AUDIO
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        } else {
            androidx.core.content.ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.READ_EXTERNAL_STORAGE
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        }
        if (hasAudioPerm) {
            musicViewModel.startDeviceScan(context)
        }
        viewModel.scanAuthorizedFolders(context)
    }

    BackHandler(enabled = currentScreen != AppScreen.HOME) {
        currentScreen = when (currentScreen) {
            AppScreen.MUSIC_PLAYER -> AppScreen.MUSIC
            AppScreen.PDF_SCAN -> AppScreen.LIBRARY
            else -> AppScreen.HOME
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(DarkBackground)) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = DarkBackground,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                val hideBottomBar = currentScreen == AppScreen.PLAYER ||
                    currentScreen == AppScreen.REVIEW ||
                    currentScreen == AppScreen.PDF_READER ||
                    currentScreen == AppScreen.PDF_SCAN ||
                    currentScreen == AppScreen.MUSIC_PLAYER

                if (!hideBottomBar) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        // Audiobook Mini Player
                        AnimatedVisibility(
                            visible = currentBook != null && isPlaying && currentScreen != AppScreen.LENS,
                            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
                        ) {
                            currentBook?.let { book ->
                                MiniPlayer(
                                    book = book,
                                    isPlaying = isPlaying,
                                    onTogglePlay = { viewModel.togglePlayPause() },
                                    onNextParagraph = { viewModel.nextParagraph() },
                                    onClick = { currentScreen = AppScreen.PLAYER }
                                )
                            }
                        }

                        // Music Mini Player (shows when music is active and book is not playing)
                        AnimatedVisibility(
                            visible = currentMusicSong != null && (!isPlaying || currentBook == null) && currentScreen != AppScreen.LENS,
                            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
                        ) {
                            currentMusicSong?.let { song ->
                                MusicMiniPlayer(
                                    song = song,
                                    isPlaying = isMusicPlaying,
                                    currentPositionMs = musicPositionMs,
                                    durationMs = musicDurationMs,
                                    onTogglePlay = { musicViewModel.togglePlayPause() },
                                    onNext = { musicViewModel.skipNext() },
                                    onClick = { currentScreen = AppScreen.MUSIC_PLAYER }
                                )
                            }
                        }

                        NavigationBar(
                            containerColor = DarkSurface,
                            contentColor = TextPrimary,
                            tonalElevation = 8.dp
                        ) {
                            // 1. Inicio
                            NavigationBarItem(
                                selected = currentScreen == AppScreen.HOME,
                                onClick = { currentScreen = AppScreen.HOME },
                                icon = { Icon(imageVector = Icons.Default.Home, contentDescription = "Inicio") },
                                label = { Text("Inicio") },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = Color.Black,
                                    selectedTextColor = ElectricCyan,
                                    indicatorColor = ElectricCyan,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                )
                            )

                            // 2. Música (NUEVA SECCIÓN)
                            NavigationBarItem(
                                selected = currentScreen == AppScreen.MUSIC || currentScreen == AppScreen.MUSIC_PLAYER,
                                onClick = { currentScreen = AppScreen.MUSIC },
                                icon = { Icon(imageVector = Icons.Default.MusicNote, contentDescription = "Música") },
                                label = { Text("Música") },
                                modifier = Modifier.testTag("nav_item_music"),
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = Color.Black,
                                    selectedTextColor = ElectricCyan,
                                    indicatorColor = ElectricCyan,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                )
                            )

                            // 3. Lens
                            NavigationBarItem(
                                selected = currentScreen == AppScreen.LENS,
                                onClick = { currentScreen = AppScreen.LENS },
                                icon = { Icon(imageVector = Icons.Default.CameraAlt, contentDescription = "Lens Reader") },
                                label = { Text("Lens") },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = Color.Black,
                                    selectedTextColor = ElectricCyan,
                                    indicatorColor = ElectricCyan,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                )
                            )

                            // 4. Biblioteca
                            NavigationBarItem(
                                selected = currentScreen == AppScreen.LIBRARY,
                                onClick = { currentScreen = AppScreen.LIBRARY },
                                icon = { Icon(imageVector = Icons.Default.LocalLibrary, contentDescription = "Biblioteca") },
                                label = { Text("Biblioteca") },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = Color.Black,
                                    selectedTextColor = ElectricCyan,
                                    indicatorColor = ElectricCyan,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                )
                            )

                            // 5. Ajustes
                            NavigationBarItem(
                                selected = currentScreen == AppScreen.SETTINGS,
                                onClick = { currentScreen = AppScreen.SETTINGS },
                                icon = { Icon(imageVector = Icons.Default.Settings, contentDescription = "Ajustes") },
                                label = { Text("Ajustes") },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = Color.Black,
                                    selectedTextColor = ElectricCyan,
                                    indicatorColor = ElectricCyan,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                )
                            )
                        }
                    }
                }
            }
        ) { paddingValues ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(paddingValues)
            ) {
                when (currentScreen) {
                    AppScreen.HOME -> {
                        HomeScreen(
                            books = allBooks,
                            currentBook = currentBook,
                            isPlaying = isPlaying,
                            readingStats = readingStats,
                            currentMusicSong = currentMusicSong,
                            isMusicPlaying = isMusicPlaying,
                            musicPositionMs = musicPositionMs,
                            audiobooks = audiobooks,
                            pdfScanProgress = pdfScanProgress,
                            audioScanProgress = musicScanProgress,
                            pdfScanSummary = pdfScanSummary,
                            audioScanSummary = musicScanSummary,
                            configuredFoldersCount = scannedFolders.size,
                            onBookClick = { book ->
                                viewModel.ensureBookTextExtractedAndPlay(book) {
                                    currentScreen = AppScreen.PLAYER
                                }
                            },
                            onOpenPdfReader = { book ->
                                viewModel.openBookForPdf(book)
                                currentScreen = AppScreen.PDF_READER
                            },
                            onAudiobooksClick = {
                                if (audiobooks.isNotEmpty()) {
                                    musicViewModel.playSong(audiobooks.first())
                                    currentScreen = AppScreen.MUSIC_PLAYER
                                } else if (currentBook != null) {
                                    currentScreen = AppScreen.PLAYER
                                } else if (allBooks.isNotEmpty()) {
                                    viewModel.openBook(allBooks.first(), autoPlay = false)
                                    currentScreen = AppScreen.PLAYER
                                } else {
                                    currentScreen = AppScreen.LIBRARY
                                }
                            },
                            onPlayAudiobook = { ab ->
                                musicViewModel.playSong(ab)
                                currentScreen = AppScreen.MUSIC_PLAYER
                            },
                            onImportPdfClick = { pdfPickerLauncher.launch("application/pdf") },
                            onLensReaderClick = { currentScreen = AppScreen.LENS },
                            onReviewBook = { book ->
                                viewModel.openBookForReview(book)
                                currentScreen = AppScreen.REVIEW
                            },
                            onToggleFavorite = { viewModel.toggleFavorite(it) },
                            onMusicClick = { currentScreen = AppScreen.MUSIC_PLAYER },
                            onToggleMusicPlay = { musicViewModel.togglePlayPause() },
                            onNavigateToMusic = { currentScreen = AppScreen.MUSIC },
                            onStartScanNow = {
                                viewModel.scanAuthorizedFolders(context)
                                musicViewModel.startDeviceScan(context)
                            },
                            onOpenFolderManager = { showFolderManagerDialog = true },
                            onScanAudioClick = { musicViewModel.startDeviceScan(context) },
                            onDismissPdfSummary = { viewModel.dismissPdfScanSummary() },
                            onDismissAudioSummary = { musicViewModel.dismissScanSummary() },
                            onCancelScan = {
                                viewModel.cancelFolderScan()
                                musicViewModel.cancelDeviceScan()
                            }
                        )
                    }

                    AppScreen.MUSIC -> {
                        MusicScreen(
                            songs = musicFilteredSongs,
                            favoriteSongs = musicFavoriteSongs,
                            recentSongs = musicRecentSongs,
                            playlists = musicPlaylists,
                            selectedPlaylist = selectedPlaylist,
                            playlistSongs = playlistSongs,
                            currentSong = currentMusicSong,
                            isPlaying = isMusicPlaying,
                            searchQuery = musicSearchQuery,
                            currentFilter = musicFilter,
                            currentSort = musicSort,
                            onSearchChange = { musicViewModel.setSearchQuery(it) },
                            onFilterChange = { musicViewModel.setFilter(it) },
                            onSortChange = { musicViewModel.setSort(it) },
                            onPlaySong = { song ->
                                musicViewModel.playSong(song)
                                currentScreen = AppScreen.MUSIC_PLAYER
                            },
                            onPlayQueue = { list, idx ->
                                musicViewModel.playQueue(list, idx)
                                currentScreen = AppScreen.MUSIC_PLAYER
                            },
                            onToggleFavorite = { musicViewModel.toggleFavorite(it) },
                            onDeleteSong = { musicViewModel.deleteSong(it) },
                            scanProgress = musicScanProgress,
                            scanSummary = musicScanSummary,
                            onStartDeviceScan = { musicViewModel.startDeviceScan(context) },
                            onCancelDeviceScan = { musicViewModel.cancelDeviceScan() },
                            onDismissScanSummary = { musicViewModel.dismissScanSummary() },
                            onImportAudioClick = {
                                musicPickerLauncher.launch(arrayOf("audio/*", "application/ogg"))
                            },
                            onOpenPlayer = { currentScreen = AppScreen.MUSIC_PLAYER },
                            onCreatePlaylist = { musicViewModel.createPlaylist(it) },
                            onDeletePlaylist = { musicViewModel.deletePlaylist(it) },
                            onSelectPlaylist = { musicViewModel.selectPlaylist(it) },
                            onAddSongToPlaylist = { plId, sId -> musicViewModel.addSongToPlaylist(plId, sId) },
                            onRemoveSongFromPlaylist = { plId, sId -> musicViewModel.removeSongFromPlaylist(plId, sId) }
                        )
                    }

                    AppScreen.MUSIC_PLAYER -> {
                        MusicPlayerScreen(
                            song = currentMusicSong,
                            queue = musicQueue,
                            isPlaying = isMusicPlaying,
                            currentPositionMs = musicPositionMs,
                            durationMs = musicDurationMs,
                            isShuffle = isMusicShuffle,
                            repeatMode = musicRepeatMode,
                            lrcDocument = currentLrcDocument,
                            activeLyricIndex = activeLyricIndex,
                            manualOffsetMs = manualLyricOffsetMs,
                            autoScrollEnabled = autoScrollEnabled,
                            lyricFontSizeSp = lyricFontSizeSp,
                            showLyricsView = showLyricsView,
                            isSpeechListening = isSpeechListening,
                            speechStatusMessage = speechStatusMessage,
                            onBackClick = { currentScreen = AppScreen.MUSIC },
                            onTogglePlay = { musicViewModel.togglePlayPause() },
                            onSeekTo = { musicViewModel.seekTo(it) },
                            onSeekRelative = { musicViewModel.seekRelative(it) },
                            onSkipNext = { musicViewModel.skipNext() },
                            onSkipPrevious = { musicViewModel.skipPrevious() },
                            onToggleShuffle = { musicViewModel.toggleShuffle() },
                            onCycleRepeatMode = { musicViewModel.cycleRepeatMode() },
                            onToggleFavorite = { musicViewModel.toggleFavorite(it) },
                            onPlayQueueIndex = { idx -> musicViewModel.playQueue(musicQueue, idx) },
                            onToggleLyricsView = { musicViewModel.toggleLyricsView() },
                            onSetLyricsView = { musicViewModel.setLyricsView(it) },
                            onToggleAutoScroll = { musicViewModel.setAutoScrollEnabled(!autoScrollEnabled) },
                            onAdjustOffset = { delta -> musicViewModel.adjustManualLyricOffset(delta) },
                            onResetOffset = { musicViewModel.resetManualLyricOffset() },
                            onFontSizeChange = { musicViewModel.setLyricFontSize(it) },
                            onImportLrcClick = {
                                lrcPickerLauncher.launch(arrayOf("*/*", "text/*"))
                            },
                            onSaveLyricsText = { txt, verified -> musicViewModel.saveLyricsContent(txt, verified) },
                            onStartVoiceRecognition = { musicViewModel.startVoiceRecognitionAtCurrentTimestamp() },
                            onStopVoiceRecognition = { musicViewModel.speechHelper.stopListening() },
                            onClearLyrics = { musicViewModel.clearLyricsForCurrentSong() }
                        )
                    }

                    AppScreen.PDF_READER -> {
                        currentBook?.let { book ->
                            PdfReaderScreen(
                                book = book,
                                paragraphs = currentParagraphs,
                                currentParagraphIndex = currentParagraphIndex,
                                currentNarratedPage = currentNarratedPage,
                                readingSyncMode = readingSyncMode,
                                isBookFinished = isBookFinished,
                                isPlaying = isPlaying,
                                speechRate = speechRate,
                                speechPitch = speechPitch,
                                availableVoices = availableVoices,
                                selectedVoice = selectedVoice,
                                bookmarkedPages = bookmarkedPages,
                                selectedOcrLanguage = selectedOcrLanguage,
                                selectedPreprocessingMode = selectedPreprocessingMode,
                                isReprocessingPage = isReprocessingPage,
                                onBackClick = { currentScreen = AppScreen.HOME },
                                onPageChanged = { page -> viewModel.saveCurrentPage(page) },
                                onUserSelectedPage = { page -> viewModel.onUserChangedPage(page) },
                                onToggleBookmark = { page -> viewModel.toggleBookmark(page) },
                                onPlayPageText = { page -> viewModel.playPageTextWithTts(page) },
                                onTogglePlay = { viewModel.togglePlayPause() },
                                onNextParagraph = { viewModel.nextParagraph() },
                                onPreviousParagraph = { viewModel.previousParagraph() },
                                onSelectSpeed = { viewModel.setSpeechRate(it) },
                                onSelectVoice = { viewModel.setVoice(it) },
                                onSyncModeChange = { viewModel.setReadingSyncMode(it) },
                                onDismissBookFinished = { viewModel.dismissBookFinished() },
                                onOpenPlayer = { currentScreen = AppScreen.PLAYER },
                                onReviewClick = { currentScreen = AppScreen.REVIEW },
                                onOcrLanguageChange = { viewModel.setOcrLanguage(it) },
                                onPreprocessingModeChange = { viewModel.setPreprocessingMode(it) },
                                onReprocessPageWithOcr = { page, lang, mode ->
                                    viewModel.reprocessPageWithOcr(page, lang, mode)
                                }
                            )
                        } ?: run {
                            currentScreen = AppScreen.HOME
                        }
                    }

                    AppScreen.LENS -> {
                        LensReaderScreen(
                            selectedLanguage = selectedOcrLanguage,
                            selectedMode = selectedPreprocessingMode,
                            onLanguageChange = { viewModel.setOcrLanguage(it) },
                            onModeChange = { viewModel.setPreprocessingMode(it) },
                            onBackClick = { currentScreen = AppScreen.HOME },
                            onSendToPlayer = { title, paragraphs, imagePath ->
                                viewModel.saveLensReaderDocument(title, paragraphs, imagePath) { book ->
                                    viewModel.openBook(book, autoPlay = true)
                                    currentScreen = AppScreen.PLAYER
                                }
                            },
                            onSamplePlayText = { sampleTxt ->
                                viewModel.ttsManager.speak(sampleTxt)
                            }
                        )
                    }

                    AppScreen.LIBRARY -> {
                        LibraryScreen(
                            books = filteredBooks,
                            bundledBooks = bundledBooks,
                            audiobooks = audiobooks,
                            musicSongs = musicSongsOnly,
                            currentBook = currentBook,
                            isPlaying = isPlaying,
                            searchQuery = searchQuery,
                            currentFilter = currentFilter,
                            currentSort = currentSort,
                            onSearchChange = { viewModel.setSearchQuery(it) },
                            onFilterChange = { viewModel.setFilter(it) },
                            onSortChange = { viewModel.setSort(it) },
                            onBookClick = { book ->
                                viewModel.ensureBookTextExtractedAndPlay(book) {
                                    currentScreen = AppScreen.PLAYER
                                }
                            },
                            onOpenPdfReader = { book ->
                                viewModel.openBookForPdf(book)
                                currentScreen = AppScreen.PDF_READER
                            },
                            onToggleFavorite = { viewModel.toggleFavorite(it) },
                            onDeleteBook = { viewModel.deleteBook(it) },
                            onPlayAudiobook = { ab ->
                                musicViewModel.playSong(ab)
                                currentScreen = AppScreen.MUSIC_PLAYER
                            },
                            onToggleFavoriteAudio = { musicViewModel.toggleFavorite(it) },
                            onDeleteAudio = { musicViewModel.deleteSong(it) },
                            onReclassifyAudio = { s, type -> musicViewModel.reclassifySong(s, type) },
                            onImportPdfClick = { pdfPickerLauncher.launch("application/pdf") },
                            onLensReaderClick = { currentScreen = AppScreen.LENS },
                            onReviewBook = { book ->
                                viewModel.openBookForReview(book)
                                currentScreen = AppScreen.REVIEW
                            },
                            onOpenFolderManager = { showFolderManagerDialog = true },
                            onScanNow = {
                                viewModel.scanAuthorizedFolders(context)
                                musicViewModel.startDeviceScan(context)
                            },
                            onScanPdfsClick = {
                                viewModel.discoverPdfsFromAllAuthorizedFolders(context)
                                currentScreen = AppScreen.PDF_SCAN
                            }
                        )
                    }

                    AppScreen.PDF_SCAN -> {
                        PdfScanScreen(
                            candidates = pdfScanCandidates,
                            authorizedFolders = scannedFolders,
                            selectedFolderName = selectedScanFolderName,
                            isDiscovering = isDiscoveringPdfs,
                            discoveryStatusText = pdfDiscoveryStatusText,
                            discoveryError = pdfDiscoveryError,
                            batchImportState = batchImportState,
                            onBackClick = { currentScreen = AppScreen.LIBRARY },
                            onSelectFolderClick = { scanFolderPickerLauncher.launch(null) },
                            onScanSavedFoldersClick = { viewModel.discoverPdfsFromAllAuthorizedFolders(context) },
                            onManageFoldersClick = { showFolderManagerDialog = true },
                            onImportAllClick = { viewModel.importAllDiscoveredPdfs() },
                            onImportSingleClick = { candidate -> viewModel.importSingleDiscoveredPdf(candidate) },
                            onCancelBatchImport = { viewModel.cancelBatchImport() },
                            onDismissError = { viewModel.clearPdfDiscoveryError() },
                            onOpenPdfReader = { book ->
                                viewModel.openBookForPdf(book)
                                currentScreen = AppScreen.PDF_READER
                            },
                            onListenBook = { book ->
                                viewModel.ensureBookTextExtractedAndPlay(book) {
                                    currentScreen = AppScreen.PLAYER
                                }
                            }
                        )
                    }

                    AppScreen.SETTINGS -> {
                        SettingsScreen(
                            speechRate = speechRate,
                            speechPitch = speechPitch,
                            availableVoices = availableVoices,
                            selectedVoice = selectedVoice,
                            fontSize = fontSize,
                            readerTheme = readerTheme,
                            configuredFoldersCount = scannedFolders.size,
                            onSpeechRateChange = { viewModel.setSpeechRate(it) },
                            onSpeechPitchChange = { viewModel.setSpeechPitch(it) },
                            onSelectVoice = { viewModel.setVoice(it) },
                            onSamplePlay = { viewModel.playSampleVoice(it) },
                            onFontSizeChange = { viewModel.setReaderFontSize(it) },
                            onReaderThemeChange = { viewModel.setReaderTheme(it) },
                            onOpenFolderManager = { showFolderManagerDialog = true },
                            onScanAllNow = {
                                viewModel.scanAuthorizedFolders(context)
                                musicViewModel.startDeviceScan(context)
                            }
                        )
                    }

                    AppScreen.PLAYER -> {
                        PlayerScreen(
                            book = currentBook,
                            paragraphs = currentParagraphs,
                            currentParagraphIndex = currentParagraphIndex,
                            isPlaying = isPlaying,
                            speechRate = speechRate,
                            availableVoices = availableVoices,
                            selectedVoice = selectedVoice,
                            sleepTimerMinutesLeft = sleepTimerMinutesLeft,
                            fontSize = fontSize,
                            readerTheme = readerTheme,
                            onBackClick = { currentScreen = AppScreen.HOME },
                            onTogglePlay = { viewModel.togglePlayPause() },
                            onParagraphClick = { viewModel.playParagraph(it) },
                            onNextParagraph = { viewModel.nextParagraph() },
                            onPreviousParagraph = { viewModel.previousParagraph() },
                            onSkipForward15 = { viewModel.skipForward15Sec() },
                            onSkipBackward15 = { viewModel.skipBackward15Sec() },
                            onNextChapter = { viewModel.nextChapter() },
                            onPreviousChapter = { viewModel.previousChapter() },
                            onSelectSpeed = { viewModel.setSpeechRate(it) },
                            onSelectVoice = { viewModel.setVoice(it) },
                            onSamplePlay = { viewModel.playSampleVoice(it) },
                            onStartSleepTimer = { viewModel.startSleepTimer(it) },
                            onCancelSleepTimer = { viewModel.cancelSleepTimer() },
                            onFontSizeChange = { viewModel.setReaderFontSize(it) },
                            onReaderThemeChange = { viewModel.setReaderTheme(it) },
                            onToggleFavorite = { viewModel.toggleFavorite(it) },
                            onReviewClick = { currentScreen = AppScreen.REVIEW },
                            onOpenPdfReader = {
                                currentBook?.let {
                                    viewModel.openBookForPdf(it)
                                    currentScreen = AppScreen.PDF_READER
                                }
                            }
                        )
                    }

                    AppScreen.REVIEW -> {
                        currentBook?.let { book ->
                            TextReviewScreen(
                                book = book,
                                paragraphs = currentParagraphs,
                                isReprocessingPage = isReprocessingPage,
                                selectedOcrLanguage = selectedOcrLanguage,
                                selectedPreprocessingMode = selectedPreprocessingMode,
                                ocrEngineStatus = ocrEngineStatus,
                                onOcrLanguageChange = { viewModel.setOcrLanguage(it) },
                                onPreprocessingModeChange = { viewModel.setPreprocessingMode(it) },
                                onNormalizeArchaicClick = { viewModel.normalizeBookForNarration() },
                                onBackClick = { currentScreen = AppScreen.HOME },
                                onStartListening = { startIdx ->
                                    viewModel.openBook(book, autoPlay = true, startParagraphIndex = startIdx)
                                    currentScreen = AppScreen.PLAYER
                                },
                                onSaveParagraphEdit = { pIdx, newTxt ->
                                    viewModel.saveParagraphEdit(pIdx, newTxt)
                                },
                                onRerunOcrForPage = { pageNum, lang, mode ->
                                    viewModel.reprocessPageWithOcr(pageNum, lang, mode)
                                },
                                pageMetadataMap = ocrPageMetadataMap
                                    .filterKeys { it.first == book.id }
                                    .mapKeys { it.key.second },
                                selectedTextMode = selectedTextMode,
                                autosaveStatusText = autosaveStatusText,
                                onTextDisplayModeChange = { viewModel.setTextDisplayMode(it) },
                                onSelectCandidate = { pageNum, candId ->
                                    viewModel.selectCandidateForPage(pageNum, candId)
                                }
                            )
                        } ?: run {
                            currentScreen = AppScreen.HOME
                        }
                    }
                }
            }
        }

        if (isImporting) {
            ImportProgressDialog(
                statusText = importStatusText,
                progress = importProgress,
                onCancel = { viewModel.cancelImport() }
            )
        }

        importErrorMessage?.let { errorMsg ->
            AlertDialog(
                onDismissRequest = { viewModel.clearImportError() },
                containerColor = DarkSurface,
                title = {
                    Text("Error al importar PDF", color = Color(0xFFEF4444), fontWeight = FontWeight.Bold)
                },
                text = {
                    Text(errorMsg, color = TextPrimary)
                },
                confirmButton = {
                    Button(
                        onClick = { viewModel.clearImportError() },
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan)
                    ) {
                        Text("Aceptar", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                }
            )
        }

        if (showFolderManagerDialog) {
            com.example.ui.components.FolderManagerDialog(
                folders = scannedFolders,
                isScanning = pdfScanProgress.isScanning,
                onAddFolderClick = { folderPickerLauncher.launch(null) },
                onRescanClick = { viewModel.scanAuthorizedFolders(context) },
                onRemoveFolder = { viewModel.removeFolder(it) },
                onDismiss = { showFolderManagerDialog = false }
            )
        }
    }
}
