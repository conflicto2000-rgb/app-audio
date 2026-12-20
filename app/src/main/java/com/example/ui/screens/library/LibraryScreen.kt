package com.example.ui.screens.library

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.bundled.BundledBooks
import com.example.data.model.Book
import com.example.data.music.SongEntity
import com.example.ui.BookFilter
import com.example.ui.BookSort
import com.example.ui.components.ContentDetailItem
import com.example.ui.components.FileDetailsDialog
import com.example.ui.theme.DarkBorder
import com.example.ui.theme.DarkBorderSubtle
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.DarkSurfaceElevated
import com.example.ui.theme.DarkSurfaceVariant
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricCyanSubtle
import com.example.ui.theme.ElectricCyanTrack
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import java.util.Locale

enum class LibraryCategoryFilter {
    ALL, PDF_BOOKS, AUDIOBOOKS, MUSIC, FAVORITES
}

@Composable
fun LibraryScreen(
    books: List<Book>,
    bundledBooks: List<Book> = emptyList(),
    audiobooks: List<SongEntity> = emptyList(),
    musicSongs: List<SongEntity> = emptyList(),
    currentBook: Book?,
    isPlaying: Boolean,
    searchQuery: String,
    currentFilter: BookFilter,
    currentSort: BookSort,
    onSearchChange: (String) -> Unit,
    onFilterChange: (BookFilter) -> Unit,
    onSortChange: (BookSort) -> Unit,
    onBookClick: (Book) -> Unit,
    onOpenPdfReader: (Book) -> Unit = {},
    onToggleFavorite: (Book) -> Unit,
    onDeleteBook: (Book) -> Unit,
    onPlayAudiobook: (SongEntity) -> Unit = {},
    onToggleFavoriteAudio: (SongEntity) -> Unit = {},
    onDeleteAudio: (SongEntity) -> Unit = {},
    onReclassifyAudio: (SongEntity, String) -> Unit = { _, _ -> },
    onImportPdfClick: () -> Unit,
    onLensReaderClick: () -> Unit,
    onReviewBook: (Book) -> Unit,
    onOpenFolderManager: () -> Unit = {},
    onScanNow: () -> Unit = {},
    onScanPdfsClick: () -> Unit = {}
) {
    var categoryFilter by remember { mutableStateOf(LibraryCategoryFilter.ALL) }
    var selectedDetailItem by remember { mutableStateOf<ContentDetailItem?>(null) }
    var itemToDeleteBook by remember { mutableStateOf<Book?>(null) }
    var itemToDeleteAudio by remember { mutableStateOf<SongEntity?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .padding(bottom = 90.dp)
    ) {
        Spacer(modifier = Modifier.height(16.dp))

        // Top Header and Action Buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Biblioteca",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary
                )
                Text(
                    text = "Catálogo de contenidos locales",
                    fontSize = 11.sp,
                    color = ElectricCyan
                )
            }

            // Quick Actions: Folders, Scan, Lens, Import
            IconButton(
                onClick = onOpenFolderManager,
                modifier = Modifier.testTag("lib_btn_folders")
            ) {
                Icon(
                    imageVector = Icons.Default.FolderOpen,
                    contentDescription = "Escanear carpetas de libros",
                    tint = ElectricCyan
                )
            }

            IconButton(onClick = onScanNow) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "Escanear dispositivo",
                    tint = ElectricCyan
                )
            }

            IconButton(onClick = onLensReaderClick) {
                Icon(
                    imageVector = Icons.Default.CameraAlt,
                    contentDescription = "Lens Reader",
                    tint = ElectricCyan
                )
            }

            IconButton(onClick = onImportPdfClick) {
                Icon(
                    imageVector = Icons.Default.UploadFile,
                    contentDescription = "Importar PDF",
                    tint = ElectricCyan
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Search bar
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("search_text_field"),
            placeholder = { Text("Buscar por título, autor o álbum...", color = TextSecondary) },
            leadingIcon = {
                Icon(imageVector = Icons.Default.Search, contentDescription = null, tint = TextSecondary)
            },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = DarkSurface,
                unfocusedContainerColor = DarkSurface,
                focusedBorderColor = ElectricCyan,
                unfocusedBorderColor = DarkBorder,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary
            ),
            shape = RoundedCornerShape(12.dp)
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Prominent "Escanear PDF" action button navigating to PdfScanScreen
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            androidx.compose.material3.Button(
                onClick = onScanPdfsClick,
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = ElectricCyan),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("lib_btn_scan_pdfs")
            ) {
                Icon(
                    imageVector = Icons.Default.PictureAsPdf,
                    contentDescription = null,
                    tint = Color.Black,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Escanear PDF",
                    color = Color.Black,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            androidx.compose.material3.OutlinedButton(
                onClick = onOpenFolderManager,
                shape = RoundedCornerShape(10.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, DarkBorder),
                colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(contentColor = ElectricCyan),
                modifier = Modifier.testTag("lib_btn_manage_folders")
            ) {
                Icon(
                    imageVector = Icons.Default.FolderOpen,
                    contentDescription = null,
                    tint = ElectricCyan,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Carpetas",
                    color = ElectricCyan,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Category Filter Chips: Todos, Libros PDF, Audiolibros, Música, Favoritos
        LazyRow {
            items(LibraryCategoryFilter.values()) { filter ->
                val label = when (filter) {
                    LibraryCategoryFilter.ALL -> "Todos (${bundledBooks.size + books.size + audiobooks.size + musicSongs.size})"
                    LibraryCategoryFilter.PDF_BOOKS -> "Libros PDF (${bundledBooks.size + books.size})"
                    LibraryCategoryFilter.AUDIOBOOKS -> "Audiolibros (${audiobooks.size})"
                    LibraryCategoryFilter.MUSIC -> "Música (${musicSongs.size})"
                    LibraryCategoryFilter.FAVORITES -> "Favoritos (${bundledBooks.count { it.isFavorite } + books.count { it.isFavorite } + audiobooks.count { it.isFavorite } + musicSongs.count { it.isFavorite }})"
                }
                FilterChip(
                    selected = categoryFilter == filter,
                    onClick = { categoryFilter = filter },
                    label = { Text(label, fontSize = 12.sp, fontWeight = if (categoryFilter == filter) FontWeight.Bold else FontWeight.Normal) },
                    modifier = Modifier.padding(end = 8.dp),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = ElectricCyan,
                        selectedLabelColor = Color.Black,
                        containerColor = DarkSurface,
                        labelColor = TextSecondary
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Content Lists
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            // Bundled Books ("BIBLIOTECA INCLUIDA")
            val shouldShowBundled = categoryFilter == LibraryCategoryFilter.ALL ||
                categoryFilter == LibraryCategoryFilter.PDF_BOOKS ||
                (categoryFilter == LibraryCategoryFilter.FAVORITES && bundledBooks.any { it.isFavorite })
            val filteredBundled = if (shouldShowBundled) {
                bundledBooks.filter { book ->
                    val matchesFav = categoryFilter != LibraryCategoryFilter.FAVORITES || book.isFavorite
                    val matchesQuery = searchQuery.isBlank() ||
                        book.title.contains(searchQuery, ignoreCase = true) ||
                        book.author.contains(searchQuery, ignoreCase = true) ||
                        BundledBooks.subtitleFor(book)?.contains(searchQuery, ignoreCase = true) == true
                    matchesFav && matchesQuery
                }
            } else emptyList()

            if (filteredBundled.isNotEmpty()) {
                item(key = "header_bundled_library") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "BIBLIOTECA INCLUIDA",
                                color = ElectricCyan,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 1.2.sp
                            )
                            Surface(
                                color = ElectricCyan.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(6.dp),
                                border = BorderStroke(0.5.dp, ElectricCyan.copy(alpha = 0.45f))
                            ) {
                                Text(
                                    text = "SIN CONEXIÓN",
                                    color = ElectricCyan,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = "${filteredBundled.size} vol.",
                            color = TextTertiary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                items(filteredBundled, key = { "bundled_${it.id}" }) { book ->
                    BundledBookCard(
                        book = book,
                        onOpenReader = { onOpenPdfReader(book) },
                        onListenClick = { onBookClick(book) },
                        onToggleFavorite = { onToggleFavorite(book) },
                        onShowDetails = {
                            selectedDetailItem = ContentDetailItem(
                                title = book.title,
                                authorOrArtist = book.author,
                                contentType = "PDF",
                                totalPages = book.totalPages,
                                fileSizeBytes = book.fileSizeBytes,
                                pathOrUri = book.filePath,
                                dateAdded = book.createdAt
                            )
                        }
                    )
                }
            }

            // PDF Books
            val showPdfs = categoryFilter == LibraryCategoryFilter.ALL ||
                categoryFilter == LibraryCategoryFilter.PDF_BOOKS ||
                (categoryFilter == LibraryCategoryFilter.FAVORITES && books.any { it.isFavorite })

            if (showPdfs) {
                val filteredPdfList = books.filter {
                    val matchesQuery = searchQuery.isBlank() ||
                        it.title.contains(searchQuery, ignoreCase = true) ||
                        it.author.contains(searchQuery, ignoreCase = true)
                    val matchesFav = categoryFilter != LibraryCategoryFilter.FAVORITES || it.isFavorite
                    matchesQuery && matchesFav
                }

                if (filteredPdfList.isNotEmpty() && categoryFilter == LibraryCategoryFilter.ALL) {
                    item {
                        SectionHeader(title = "Libros PDF", count = filteredPdfList.size)
                    }
                }

                items(filteredPdfList, key = { "book_${it.id}" }) { book ->
                    PdfBookItemCard(
                        book = book,
                        onClick = { onBookClick(book) },
                        onOpenReader = { onOpenPdfReader(book) },
                        onReview = { onReviewBook(book) },
                        onToggleFavorite = { onToggleFavorite(book) },
                        onDeleteClick = { itemToDeleteBook = book },
                        onDetailsClick = {
                            selectedDetailItem = ContentDetailItem(
                                title = book.title,
                                authorOrArtist = book.author,
                                contentType = "PDF",
                                totalPages = book.totalPages,
                                fileSizeBytes = book.fileSizeBytes,
                                pathOrUri = book.filePath,
                                dateAdded = book.createdAt
                            )
                        }
                    )
                }
            }

            // Audiobooks
            val showAudiobooks = categoryFilter == LibraryCategoryFilter.ALL ||
                categoryFilter == LibraryCategoryFilter.AUDIOBOOKS ||
                (categoryFilter == LibraryCategoryFilter.FAVORITES && audiobooks.any { it.isFavorite })

            if (showAudiobooks) {
                val filteredAbList = audiobooks.filter {
                    val matchesQuery = searchQuery.isBlank() ||
                        it.title.contains(searchQuery, ignoreCase = true) ||
                        it.artist.contains(searchQuery, ignoreCase = true) ||
                        it.album.contains(searchQuery, ignoreCase = true)
                    val matchesFav = categoryFilter != LibraryCategoryFilter.FAVORITES || it.isFavorite
                    matchesQuery && matchesFav
                }

                if (filteredAbList.isNotEmpty() && categoryFilter == LibraryCategoryFilter.ALL) {
                    item {
                        SectionHeader(title = "Audiolibros locales", count = filteredAbList.size)
                    }
                }

                items(filteredAbList, key = { "audiobook_${it.id}" }) { ab ->
                    AudiobookItemCard(
                        song = ab,
                        onClick = { onPlayAudiobook(ab) },
                        onToggleFavorite = { onToggleFavoriteAudio(ab) },
                        onReclassifyToMusic = { onReclassifyAudio(ab, "MUSIC") },
                        onDeleteClick = { itemToDeleteAudio = ab },
                        onDetailsClick = {
                            selectedDetailItem = ContentDetailItem(
                                title = ab.title,
                                authorOrArtist = ab.artist,
                                album = ab.album,
                                contentType = "AUDIOBOOK",
                                durationMs = ab.durationMs,
                                fileSizeBytes = ab.fileSizeBytes,
                                pathOrUri = ab.uriString,
                                dateAdded = ab.dateAdded
                            )
                        }
                    )
                }
            }

            // Music Tracks
            val showMusic = categoryFilter == LibraryCategoryFilter.ALL ||
                categoryFilter == LibraryCategoryFilter.MUSIC ||
                (categoryFilter == LibraryCategoryFilter.FAVORITES && musicSongs.any { it.isFavorite })

            if (showMusic) {
                val filteredMusicList = musicSongs.filter {
                    val matchesQuery = searchQuery.isBlank() ||
                        it.title.contains(searchQuery, ignoreCase = true) ||
                        it.artist.contains(searchQuery, ignoreCase = true) ||
                        it.album.contains(searchQuery, ignoreCase = true)
                    val matchesFav = categoryFilter != LibraryCategoryFilter.FAVORITES || it.isFavorite
                    matchesQuery && matchesFav
                }

                if (filteredMusicList.isNotEmpty() && categoryFilter == LibraryCategoryFilter.ALL) {
                    item {
                        SectionHeader(title = "Música local", count = filteredMusicList.size)
                    }
                }

                items(filteredMusicList, key = { "music_${it.id}" }) { track ->
                    MusicItemCard(
                        song = track,
                        onClick = { onPlayAudiobook(track) },
                        onToggleFavorite = { onToggleFavoriteAudio(track) },
                        onReclassifyToAudiobook = { onReclassifyAudio(track, "AUDIOBOOK") },
                        onDeleteClick = { itemToDeleteAudio = track },
                        onDetailsClick = {
                            selectedDetailItem = ContentDetailItem(
                                title = track.title,
                                authorOrArtist = track.artist,
                                album = track.album,
                                contentType = "MUSIC",
                                durationMs = track.durationMs,
                                fileSizeBytes = track.fileSizeBytes,
                                pathOrUri = track.uriString,
                                dateAdded = track.dateAdded
                            )
                        }
                    )
                }
            }
        }
    }

    // Details Modal Dialog
    selectedDetailItem?.let { item ->
        FileDetailsDialog(
            item = item,
            onReclassifyClick = if (item.contentType != "PDF") {
                {
                    val target = if (item.contentType == "AUDIOBOOK") "MUSIC" else "AUDIOBOOK"
                    val foundSong = (audiobooks + musicSongs).find { it.uriString == item.pathOrUri }
                    if (foundSong != null) {
                        onReclassifyAudio(foundSong, target)
                        selectedDetailItem = null
                    }
                }
            } else null,
            onDeleteFromCatalogClick = {
                val isBundledPdf = item.contentType == "PDF" && bundledBooks.any { it.filePath == item.pathOrUri }
                if (!isBundledPdf) {
                    if (item.contentType == "PDF") {
                        val b = books.find { it.filePath == item.pathOrUri }
                        if (b != null) onDeleteBook(b)
                    } else {
                        val s = (audiobooks + musicSongs).find { it.uriString == item.pathOrUri }
                        if (s != null) onDeleteAudio(s)
                    }
                }
                selectedDetailItem = null
            },
            onDismiss = { selectedDetailItem = null }
        )
    }

    // Delete Book Confirmation Dialog
    itemToDeleteBook?.let { book ->
        AlertDialog(
            onDismissRequest = { itemToDeleteBook = null },
            containerColor = DarkSurface,
            title = {
                Text("Eliminar del catálogo", color = TextPrimary, fontWeight = FontWeight.Bold)
            },
            text = {
                Text(
                    "¿Deseas retirar \"${book.title}\" del catálogo de la aplicación?\n\nTu archivo original no será borrado de tu dispositivo ni de la tarjeta SD.",
                    color = TextSecondary,
                    fontSize = 13.sp,
                    lineHeight = 18.sp
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteBook(book)
                    itemToDeleteBook = null
                }) {
                    Text("Eliminar", color = Color(0xFFEF4444), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { itemToDeleteBook = null }) {
                    Text("Cancelar", color = TextSecondary)
                }
            }
        )
    }

    // Delete Audio Confirmation Dialog
    itemToDeleteAudio?.let { audio ->
        AlertDialog(
            onDismissRequest = { itemToDeleteAudio = null },
            containerColor = DarkSurface,
            title = {
                Text("Eliminar del catálogo", color = TextPrimary, fontWeight = FontWeight.Bold)
            },
            text = {
                Text(
                    "¿Deseas retirar \"${audio.title}\" del catálogo de la aplicación?\n\nTu archivo original no será modificado ni borrado del almacenamiento.",
                    color = TextSecondary,
                    fontSize = 13.sp,
                    lineHeight = 18.sp
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteAudio(audio)
                    itemToDeleteAudio = null
                }) {
                    Text("Eliminar", color = Color(0xFFEF4444), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { itemToDeleteAudio = null }) {
                    Text("Cancelar", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun SectionHeader(title: String, count: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "$title ($count)",
            color = ElectricCyan,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun BundledBookCard(
    book: Book,
    onOpenReader: () -> Unit,
    onListenClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onShowDetails: () -> Unit
) {
    val coverRes = remember(book.assetFileName) {
        BundledBooks.specForAsset(book.assetFileName)?.coverDrawableRes
            ?: R.drawable.ic_audiobook_logo
    }
    val subtitle = remember(book) { BundledBooks.subtitleFor(book) }
    val progressFraction = book.progressPercent.coerceIn(0f, 1f)
    val progressPercentInt = (progressFraction * 100f).toInt()
    val statusText = when {
        progressFraction >= 0.99f -> "Completado"
        book.currentPage > 1 || progressFraction > 0f -> "Página ${book.currentPage} de ${book.totalPages}"
        else -> "No iniciado"
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clickable(onClick = onOpenReader)
            .testTag("bundled_book_card_${book.volumeNumber}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = DarkSurface),
        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.4f))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top
            ) {
                Image(
                    painter = painterResource(id = coverRes),
                    contentDescription = book.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .width(84.dp)
                        .height(122.dp)
                        .clip(RoundedCornerShape(10.dp))
                )

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Surface(
                                color = ElectricCyan.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "VOLUMEN ${book.volumeNumber}",
                                    color = ElectricCyan,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            Surface(
                                color = DarkSurfaceVariant,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "SIN CONEXIÓN",
                                    color = TextSecondary,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = book.title,
                        color = TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (!subtitle.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = subtitle,
                            color = ElectricCyan,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = "${book.author} · ${book.totalPages} págs",
                        color = TextTertiary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onToggleFavorite,
                            modifier = Modifier.testTag("bundled_fav_${book.volumeNumber}")
                        ) {
                            Icon(
                                imageVector = if (book.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = if (book.isFavorite) "Quitar de favoritos" else "Agregar a favoritos",
                                tint = if (book.isFavorite) Color(0xFFEF4444) else TextTertiary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = onShowDetails,
                            modifier = Modifier.testTag("bundled_info_${book.volumeNumber}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = "Detalles del libro",
                                tint = TextTertiary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = statusText,
                    color = TextSecondary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "$progressPercentInt%",
                    color = ElectricCyan,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            LinearProgressIndicator(
                progress = { progressFraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = ElectricCyan,
                trackColor = DarkSurfaceVariant
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenReader,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("bundled_open_${book.volumeNumber}"),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, ElectricCyan),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = ElectricCyan)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.MenuBook,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "ABRIR LIBRO",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }

                Button(
                    onClick = onListenClick,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("bundled_listen_${book.volumeNumber}"),
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricCyan,
                        contentColor = Color.Black
                    )
                ) {
                    Icon(
                        imageVector = Icons.Default.Headphones,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "ESCUCHAR",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun PdfBookItemCard(
    book: Book,
    onClick: () -> Unit,
    onOpenReader: () -> Unit,
    onReview: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDeleteClick: () -> Unit,
    onDetailsClick: () -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp)
            .clickable { onClick() }
            .testTag("library_book_${book.id}"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = DarkSurface),
        border = androidx.compose.foundation.BorderStroke(1.dp, DarkBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(DarkSurfaceVariant)
                    .border(1.dp, ElectricCyan.copy(alpha = 0.3f), RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = book.title.take(1).uppercase(),
                    color = ElectricCyan,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = book.title,
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(3.dp))
                            .background(ElectricCyanSubtle)
                            .padding(horizontal = 4.dp, vertical = 1.dp)
                    ) {
                        Text("PDF", color = ElectricCyan, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Text(
                    text = "${book.author} • ${book.totalPages} págs",
                    color = TextSecondary,
                    fontSize = 11.sp
                )

                Spacer(modifier = Modifier.height(3.dp))
                LinearProgressIndicator(
                    progress = { book.progressPercent.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(2.5.dp).clip(RoundedCornerShape(1.dp)),
                    color = ElectricCyan,
                    trackColor = DarkSurfaceVariant
                )
            }

            IconButton(onClick = onOpenReader) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.MenuBook,
                    contentDescription = "Leer PDF",
                    tint = ElectricCyan,
                    modifier = Modifier.size(18.dp)
                )
            }

            IconButton(onClick = onToggleFavorite) {
                Icon(
                    imageVector = if (book.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    contentDescription = "Favorito",
                    tint = if (book.isFavorite) Color(0xFFEF4444) else TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }

            Box {
                IconButton(onClick = { showMenu = true }) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "Opciones",
                        tint = TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }

                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false },
                    modifier = Modifier.background(DarkSurfaceElevated)
                ) {
                    DropdownMenuItem(
                        text = { Text("Ver detalles", color = TextPrimary) },
                        leadingIcon = { Icon(Icons.Default.Info, contentDescription = null, tint = ElectricCyan) },
                        onClick = {
                            showMenu = false
                            onDetailsClick()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Revisar texto OCR", color = TextPrimary) },
                        leadingIcon = { Icon(Icons.Default.DocumentScanner, contentDescription = null, tint = ElectricCyan) },
                        onClick = {
                            showMenu = false
                            onReview()
                        }
                    )
                    if (!book.isBundled) {
                        DropdownMenuItem(
                            text = { Text("Eliminar del catálogo", color = Color(0xFFEF4444)) },
                            leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = Color(0xFFEF4444)) },
                            onClick = {
                                showMenu = false
                                onDeleteClick()
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AudiobookItemCard(
    song: SongEntity,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onReclassifyToMusic: () -> Unit,
    onDeleteClick: () -> Unit,
    onDetailsClick: () -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }
    val amber = Color(0xFFF59E0B)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp)
            .clickable { onClick() }
            .testTag("library_audiobook_${song.id}"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = DarkSurface),
        border = androidx.compose.foundation.BorderStroke(1.dp, amber.copy(alpha = 0.3f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(amber.copy(alpha = 0.15f))
                    .border(1.dp, amber, RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(imageVector = Icons.Default.Headphones, contentDescription = null, tint = amber, modifier = Modifier.size(22.dp))
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = song.title,
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(3.dp))
                            .background(amber.copy(alpha = 0.2f))
                            .padding(horizontal = 4.dp, vertical = 1.dp)
                    ) {
                        Text("AUDIOLIBRO", color = amber, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                    }
                }

                val dur = if (song.durationMs > 0) song.durationMs else 1L
                val pos = song.lastPositionMs
                val pct = (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                val totalMins = dur / 60000

                Text(
                    text = "${song.artist} • ${totalMins} min",
                    color = TextSecondary,
                    fontSize = 11.sp
                )

                Spacer(modifier = Modifier.height(3.dp))
                LinearProgressIndicator(
                    progress = { pct },
                    modifier = Modifier.fillMaxWidth().height(2.5.dp).clip(RoundedCornerShape(1.dp)),
                    color = amber,
                    trackColor = DarkSurfaceVariant
                )
            }

            IconButton(onClick = onClick) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = "Reproducir audiolibro",
                    tint = ElectricCyan,
                    modifier = Modifier.size(22.dp)
                )
            }

            IconButton(onClick = onToggleFavorite) {
                Icon(
                    imageVector = if (song.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    contentDescription = "Favorito",
                    tint = if (song.isFavorite) Color(0xFFEF4444) else TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }

            Box {
                IconButton(onClick = { showMenu = true }) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "Opciones",
                        tint = TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }

                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false },
                    modifier = Modifier.background(DarkSurfaceElevated)
                ) {
                    DropdownMenuItem(
                        text = { Text("Ver detalles", color = TextPrimary) },
                        leadingIcon = { Icon(Icons.Default.Info, contentDescription = null, tint = ElectricCyan) },
                        onClick = {
                            showMenu = false
                            onDetailsClick()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Mover a Música", color = TextPrimary) },
                        leadingIcon = { Icon(Icons.Default.SwapHoriz, contentDescription = null, tint = ElectricCyan) },
                        onClick = {
                            showMenu = false
                            onReclassifyToMusic()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Eliminar del catálogo", color = Color(0xFFEF4444)) },
                        leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = Color(0xFFEF4444)) },
                        onClick = {
                            showMenu = false
                            onDeleteClick()
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun MusicItemCard(
    song: SongEntity,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onReclassifyToAudiobook: () -> Unit,
    onDeleteClick: () -> Unit,
    onDetailsClick: () -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp)
            .clickable { onClick() }
            .testTag("library_music_${song.id}"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = DarkSurface),
        border = androidx.compose.foundation.BorderStroke(1.dp, DarkBorderSubtle)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(DarkSurfaceVariant)
                    .border(1.dp, DarkBorderSubtle, RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(imageVector = Icons.Default.MusicNote, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(22.dp))
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = song.title,
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(3.dp))
                            .background(Color(0xFF38BDF8).copy(alpha = 0.2f))
                            .padding(horizontal = 4.dp, vertical = 1.dp)
                    ) {
                        Text("MÚSICA", color = Color(0xFF38BDF8), fontSize = 8.sp, fontWeight = FontWeight.Bold)
                    }
                }

                val mins = (song.durationMs / 1000) / 60
                val secs = (song.durationMs / 1000) % 60
                Text(
                    text = "${song.artist} • ${String.format(Locale.getDefault(), "%02d:%02d", mins, secs)}",
                    color = TextSecondary,
                    fontSize = 11.sp
                )
            }

            IconButton(onClick = onClick) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = "Reproducir",
                    tint = ElectricCyan,
                    modifier = Modifier.size(22.dp)
                )
            }

            IconButton(onClick = onToggleFavorite) {
                Icon(
                    imageVector = if (song.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    contentDescription = "Favorito",
                    tint = if (song.isFavorite) Color(0xFFEF4444) else TextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }

            Box {
                IconButton(onClick = { showMenu = true }) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "Opciones",
                        tint = TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }

                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false },
                    modifier = Modifier.background(DarkSurfaceElevated)
                ) {
                    DropdownMenuItem(
                        text = { Text("Ver detalles", color = TextPrimary) },
                        leadingIcon = { Icon(Icons.Default.Info, contentDescription = null, tint = ElectricCyan) },
                        onClick = {
                            showMenu = false
                            onDetailsClick()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Mover a Audiolibros", color = TextPrimary) },
                        leadingIcon = { Icon(Icons.Default.SwapHoriz, contentDescription = null, tint = ElectricCyan) },
                        onClick = {
                            showMenu = false
                            onReclassifyToAudiobook()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Eliminar del catálogo", color = Color(0xFFEF4444)) },
                        leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = Color(0xFFEF4444)) },
                        onClick = {
                            showMenu = false
                            onDeleteClick()
                        }
                    )
                }
            }
        }
    }
}
