package com.example.ui.screens.music

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.data.music.LrcParser
import com.example.data.music.MusicFilterOption
import com.example.data.music.MusicSortOption
import com.example.data.music.PlaylistEntity
import com.example.data.music.ScanProgress
import com.example.data.music.ScanResultSummary
import com.example.data.music.SongEntity
import com.example.ui.theme.DarkBackground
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
import java.io.File
import kotlin.math.roundToInt

@Composable
fun MusicScreen(
    songs: List<SongEntity>,
    favoriteSongs: List<SongEntity>,
    recentSongs: List<SongEntity>,
    playlists: List<PlaylistEntity>,
    selectedPlaylist: PlaylistEntity?,
    playlistSongs: List<SongEntity>,
    currentSong: SongEntity?,
    isPlaying: Boolean,
    searchQuery: String,
    currentFilter: MusicFilterOption,
    currentSort: MusicSortOption,
    scanProgress: ScanProgress = ScanProgress(),
    scanSummary: ScanResultSummary? = null,
    onSearchChange: (String) -> Unit,
    onFilterChange: (MusicFilterOption) -> Unit,
    onSortChange: (MusicSortOption) -> Unit,
    onPlaySong: (SongEntity) -> Unit,
    onPlayQueue: (List<SongEntity>, Int) -> Unit,
    onToggleFavorite: (SongEntity) -> Unit,
    onDeleteSong: (SongEntity) -> Unit,
    onStartDeviceScan: () -> Unit = {},
    onCancelDeviceScan: () -> Unit = {},
    onDismissScanSummary: () -> Unit = {},
    onImportAudioClick: () -> Unit,
    onOpenPlayer: () -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onDeletePlaylist: (PlaylistEntity) -> Unit,
    onSelectPlaylist: (PlaylistEntity?) -> Unit,
    onAddSongToPlaylist: (Long, Long) -> Unit,
    onRemoveSongFromPlaylist: (Long, Long) -> Unit
) {
    val context = LocalContext.current
    var selectedTabIndex by remember { mutableIntStateOf(0) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var playlistToAddTo by remember { mutableStateOf<SongEntity?>(null) }
    var showSortMenu by remember { mutableStateOf(false) }

    // Permission dialog states
    var showPermissionRationaleDialog by remember { mutableStateOf(false) }
    var showPermissionDeniedDialog by remember { mutableStateOf(false) }

    val audioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            onStartDeviceScan()
        } else {
            showPermissionDeniedDialog = true
        }
    }

    fun requestDeviceScan() {
        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            audioPermission
        ) == PackageManager.PERMISSION_GRANTED

        if (hasPermission) {
            onStartDeviceScan()
        } else {
            showPermissionRationaleDialog = true
        }
    }

    val tabTitles = listOf("Canciones", "Listas", "Favoritos", "Recientes")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground)
    ) {
        // 1. Top Header with 2 Distinct Independent Buttons (Scan vs Manual Import)
        Surface(
            color = DarkSurface,
            modifier = Modifier
                .fillMaxWidth()
                .border(androidx.compose.foundation.BorderStroke(0.5.dp, DarkBorderSubtle))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                // Title and Icon
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(ElectricCyanSubtle)
                                .border(1.dp, ElectricCyan, RoundedCornerShape(8.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.MusicNote,
                                contentDescription = "Música",
                                tint = ElectricCyan,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Música Local",
                                color = TextPrimary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Almacenamiento interno & Tarjeta SD",
                                color = TextSecondary,
                                fontSize = 11.sp
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // TWO DISTINCT INDEPENDENT BUTTONS (Requirement 1)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Button A: Escanear música del dispositivo
                    Button(
                        onClick = { requestDeviceScan() },
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("scan_device_music_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Sync,
                            contentDescription = "Escanear dispositivo",
                            tint = Color.Black,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Escanear dispositivo",
                            color = Color.Black,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Button B: Importar archivos manualmente
                    Button(
                        onClick = onImportAudioClick,
                        colors = ButtonDefaults.buttonColors(containerColor = DarkSurfaceElevated),
                        border = androidx.compose.foundation.BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("import_manual_saf_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.FolderOpen,
                            contentDescription = "Importar archivos",
                            tint = ElectricCyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Importar manual",
                            color = TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Search Bar
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("music_search_input"),
                    placeholder = { Text("Buscar por título, artista o álbum...", color = TextTertiary, fontSize = 13.sp) },
                    leadingIcon = {
                        Icon(Icons.Default.Search, contentDescription = "Buscar", tint = TextSecondary, modifier = Modifier.size(18.dp))
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchChange("") }) {
                                Icon(Icons.Default.Clear, contentDescription = "Limpiar", tint = TextSecondary, modifier = Modifier.size(16.dp))
                            }
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ElectricCyan,
                        unfocusedBorderColor = DarkBorder,
                        focusedContainerColor = DarkSurfaceVariant,
                        unfocusedContainerColor = DarkSurfaceVariant,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    shape = RoundedCornerShape(12.dp),
                    singleLine = true
                )
            }
        }

        // Secondary Tab Row
        ScrollableTabRow(
            selectedTabIndex = selectedTabIndex,
            containerColor = DarkSurface,
            contentColor = ElectricCyan,
            edgePadding = 16.dp,
            indicator = { tabPositions ->
                if (selectedTabIndex < tabPositions.size) {
                    TabRowDefaults.SecondaryIndicator(
                        modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTabIndex]),
                        color = ElectricCyan,
                        height = 2.5.dp
                    )
                }
            }
        ) {
            tabTitles.forEachIndexed { index, title ->
                val badgeCount = when (index) {
                    0 -> songs.size
                    1 -> playlists.size
                    2 -> favoriteSongs.size
                    3 -> recentSongs.size
                    else -> 0
                }
                Tab(
                    selected = selectedTabIndex == index,
                    onClick = { selectedTabIndex = index },
                    text = {
                        Text(
                            text = "$title ($badgeCount)",
                            fontSize = 13.sp,
                            fontWeight = if (selectedTabIndex == index) FontWeight.Bold else FontWeight.Normal,
                            color = if (selectedTabIndex == index) ElectricCyan else TextSecondary
                        )
                    }
                )
            }
        }

        // Action Toolbar (Play All, Shuffle, Sort)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Play all
                TextButton(
                    onClick = {
                        val activeList = when (selectedTabIndex) {
                            1 -> if (selectedPlaylist != null) playlistSongs else songs
                            2 -> favoriteSongs
                            3 -> recentSongs
                            else -> songs
                        }
                        if (activeList.isNotEmpty()) {
                            onPlayQueue(activeList, 0)
                            onOpenPlayer()
                        }
                    },
                    enabled = songs.isNotEmpty()
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = "Reproducir todo", tint = ElectricCyan, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Reproducir", color = ElectricCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }

                Spacer(modifier = Modifier.width(6.dp))

                // Shuffle
                TextButton(
                    onClick = {
                        val activeList = when (selectedTabIndex) {
                            1 -> if (selectedPlaylist != null) playlistSongs else songs
                            2 -> favoriteSongs
                            3 -> recentSongs
                            else -> songs
                        }
                        if (activeList.isNotEmpty()) {
                            onPlayQueue(activeList.shuffled(), 0)
                            onOpenPlayer()
                        }
                    },
                    enabled = songs.isNotEmpty()
                ) {
                    Icon(Icons.Default.Shuffle, contentDescription = "Aleatorio", tint = TextSecondary, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Aleatorio", color = TextSecondary, fontSize = 12.sp)
                }
            }

            // Sort Menu
            Box {
                IconButton(onClick = { showSortMenu = true }) {
                    Icon(Icons.Default.Sort, contentDescription = "Ordenar", tint = TextSecondary)
                }
                DropdownMenu(
                    expanded = showSortMenu,
                    onDismissRequest = { showSortMenu = false },
                    modifier = Modifier.background(DarkSurfaceElevated)
                ) {
                    DropdownMenuItem(
                        text = { Text("Recientes primero", color = if (currentSort == MusicSortOption.RECENT) ElectricCyan else TextPrimary) },
                        onClick = { onSortChange(MusicSortOption.RECENT); showSortMenu = false }
                    )
                    DropdownMenuItem(
                        text = { Text("Por título (A-Z)", color = if (currentSort == MusicSortOption.TITLE) ElectricCyan else TextPrimary) },
                        onClick = { onSortChange(MusicSortOption.TITLE); showSortMenu = false }
                    )
                    DropdownMenuItem(
                        text = { Text("Por artista", color = if (currentSort == MusicSortOption.ARTIST) ElectricCyan else TextPrimary) },
                        onClick = { onSortChange(MusicSortOption.ARTIST); showSortMenu = false }
                    )
                    DropdownMenuItem(
                        text = { Text("Por duración", color = if (currentSort == MusicSortOption.DURATION) ElectricCyan else TextPrimary) },
                        onClick = { onSortChange(MusicSortOption.DURATION); showSortMenu = false }
                    )
                }
            }
        }

        // Tab Content
        Box(modifier = Modifier.fillMaxSize().weight(1f)) {
            when (selectedTabIndex) {
                0 -> {
                    // All songs
                    SongListView(
                        songs = songs,
                        currentSong = currentSong,
                        isPlaying = isPlaying,
                        onSongClick = { song, index ->
                            onPlayQueue(songs, index)
                            onOpenPlayer()
                        },
                        onToggleFavorite = onToggleFavorite,
                        onAddToPlaylist = { playlistToAddTo = it },
                        onDeleteSong = onDeleteSong,
                        onScanClick = { requestDeviceScan() },
                        onImportAudioClick = onImportAudioClick,
                        emptyMessage = "No se encontraron canciones locales en la biblioteca. Puedes escanear tu dispositivo o importar archivos manualmente."
                    )
                }

                1 -> {
                    // Playlists tab
                    if (selectedPlaylist != null) {
                        // Inside specific playlist
                        Column(modifier = Modifier.fillMaxSize()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(onClick = { onSelectPlaylist(null) }) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver", tint = ElectricCyan)
                                }
                                Text(
                                    text = selectedPlaylist.name,
                                    color = TextPrimary,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${playlistSongs.size} temas",
                                    color = TextSecondary,
                                    fontSize = 12.sp
                                )
                            }

                            SongListView(
                                songs = playlistSongs,
                                currentSong = currentSong,
                                isPlaying = isPlaying,
                                onSongClick = { song, index ->
                                    onPlayQueue(playlistSongs, index)
                                    onOpenPlayer()
                                },
                                onToggleFavorite = onToggleFavorite,
                                onAddToPlaylist = { playlistToAddTo = it },
                                onDeleteSong = { song -> onRemoveSongFromPlaylist(selectedPlaylist.id, song.id) },
                                onScanClick = { requestDeviceScan() },
                                onImportAudioClick = onImportAudioClick,
                                emptyMessage = "Esta lista de reproducción está vacía."
                            )
                        }
                    } else {
                        // Playlists overview
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        ) {
                            item {
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 12.dp)
                                        .clickable { showCreatePlaylistDialog = true }
                                        .testTag("create_playlist_button"),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(containerColor = DarkSurfaceElevated),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, ElectricCyan)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(16.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(CircleShape)
                                                .background(ElectricCyanSubtle),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Default.Add, contentDescription = "Nueva lista", tint = ElectricCyan)
                                        }
                                        Spacer(modifier = Modifier.width(14.dp))
                                        Column {
                                            Text("Crear nueva lista de reproducción", color = ElectricCyan, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                            Text("Organiza tus pistas para estudio, lectura o relax", color = TextSecondary, fontSize = 11.sp)
                                        }
                                    }
                                }
                            }

                            items(playlists, key = { it.id }) { pl ->
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp)
                                        .clickable { onSelectPlaylist(pl) },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(containerColor = DarkSurface),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, DarkBorder)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.QueueMusic, contentDescription = "Lista", tint = ElectricCyan, modifier = Modifier.size(24.dp))
                                        Spacer(modifier = Modifier.width(14.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(pl.name, color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                            Text("Toca para abrir", color = TextSecondary, fontSize = 11.sp)
                                        }
                                        IconButton(onClick = { onDeletePlaylist(pl) }) {
                                            Icon(Icons.Default.Delete, contentDescription = "Eliminar", tint = TextTertiary, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    // Favorites tab
                    SongListView(
                        songs = favoriteSongs,
                        currentSong = currentSong,
                        isPlaying = isPlaying,
                        onSongClick = { song, index ->
                            onPlayQueue(favoriteSongs, index)
                            onOpenPlayer()
                        },
                        onToggleFavorite = onToggleFavorite,
                        onAddToPlaylist = { playlistToAddTo = it },
                        onDeleteSong = onDeleteSong,
                        onScanClick = { requestDeviceScan() },
                        onImportAudioClick = onImportAudioClick,
                        emptyMessage = "No tienes canciones marcadas como favoritas aún."
                    )
                }

                3 -> {
                    // Recents tab
                    SongListView(
                        songs = recentSongs,
                        currentSong = currentSong,
                        isPlaying = isPlaying,
                        onSongClick = { song, index ->
                            onPlayQueue(recentSongs, index)
                            onOpenPlayer()
                        },
                        onToggleFavorite = onToggleFavorite,
                        onAddToPlaylist = { playlistToAddTo = it },
                        onDeleteSong = onDeleteSong,
                        onScanClick = { requestDeviceScan() },
                        onImportAudioClick = onImportAudioClick,
                        emptyMessage = "No hay canciones reproducidas recientemente."
                    )
                }
            }
        }
    }

    // Modal: Permission Rationale Explanation (Requirement 2)
    if (showPermissionRationaleDialog) {
        AlertDialog(
            onDismissRequest = { showPermissionRationaleDialog = false },
            containerColor = DarkSurface,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.MusicNote, contentDescription = null, tint = ElectricCyan)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Búsqueda de música", color = TextPrimary, fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Text(
                    text = "AudioBook Reader necesita permiso para buscar archivos de audio en tu dispositivo y crear tu biblioteca musical. Tus archivos originales no se modificarán.",
                    color = TextSecondary,
                    fontSize = 13.sp,
                    lineHeight = 18.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showPermissionRationaleDialog = false
                        permissionLauncher.launch(audioPermission)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan)
                ) {
                    Text("Continuar", color = Color.Black, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showPermissionRationaleDialog = false }) {
                    Text("Cancelar", color = TextSecondary)
                }
            }
        )
    }

    // Modal: Permission Denied Explanation & Fallback (Requirement 2)
    if (showPermissionDeniedDialog) {
        AlertDialog(
            onDismissRequest = { showPermissionDeniedDialog = false },
            containerColor = DarkSurface,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Info, contentDescription = null, tint = Color(0xFFF59E0B))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Permiso no concedido", color = TextPrimary, fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column {
                    Text(
                        text = "Sin el permiso de audio, la búsqueda automática no puede consultar la memoria del dispositivo. Puedes habilitarlo en Ajustes.",
                        color = TextSecondary,
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "También puedes seguir utilizando 'Importar archivos manualmente' con el selector de documentos sin necesidad de este permiso.",
                        color = ElectricCyan,
                        fontSize = 12.sp,
                        lineHeight = 16.sp
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showPermissionDeniedDialog = false
                        val intent = Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", context.packageName, null)
                        )
                        context.startActivity(intent)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan)
                ) {
                    Text("Abrir Ajustes", color = Color.Black, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showPermissionDeniedDialog = false
                        onImportAudioClick()
                    }
                ) {
                    Text("Importar manual", color = ElectricCyan)
                }
            }
        )
    }

    // Modal: Scan in Progress (Requirement 4)
    if (scanProgress.isScanning) {
        AlertDialog(
            onDismissRequest = { /* Modal during scan */ },
            containerColor = DarkSurface,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = ElectricCyan,
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Escaneando dispositivo...", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
            },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Consultando MediaStore en almacenamiento interno y tarjeta SD...",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    if (scanProgress.progressPercent > 0f) {
                        LinearProgressIndicator(
                            progress = { scanProgress.progressPercent },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = ElectricCyan,
                            trackColor = ElectricCyanTrack
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = ElectricCyan,
                            trackColor = ElectricCyanTrack
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    scanProgress.currentFileName?.let { fname ->
                        Text(
                            text = "Analizando: $fname",
                            color = TextTertiary,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }

                    // Live stats pill
                    Card(
                        colors = CardDefaults.cardColors(containerColor = DarkSurfaceVariant),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceAround
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("${scanProgress.totalFound}", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text("Encontrados", color = TextSecondary, fontSize = 10.sp)
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("${scanProgress.addedCount}", color = ElectricCyan, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text("Nuevos", color = TextSecondary, fontSize = 10.sp)
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("${scanProgress.skippedCount}", color = TextTertiary, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text("Omitidos", color = TextSecondary, fontSize = 10.sp)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = onCancelDeviceScan,
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
                ) {
                    Text("Cancelar", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    // Modal: Scan Completed Summary (Requirement 4)
    scanSummary?.let { summary ->
        AlertDialog(
            onDismissRequest = onDismissScanSummary,
            containerColor = DarkSurface,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = ElectricCyan)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Escaneo completado", color = TextPrimary, fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = DarkSurfaceElevated),
                        shape = RoundedCornerShape(10.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, DarkBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            StatRow(label = "Archivos encontrados:", value = "${summary.totalFound}")
                            Spacer(modifier = Modifier.height(6.dp))
                            StatRow(label = "Canciones nuevas añadidas:", value = "${summary.addedCount}", valueColor = ElectricCyan)
                            Spacer(modifier = Modifier.height(6.dp))
                            StatRow(label = "Archivos no compatibles u omitidos:", value = "${summary.skippedCount}", valueColor = TextSecondary)
                            Spacer(modifier = Modifier.height(6.dp))
                            StatRow(label = "Ya en biblioteca (omitidos duplicados):", value = "${summary.duplicateCount}", valueColor = TextTertiary)
                        }
                    }

                    if (summary.addedCount == 0 && summary.totalFound > 0) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Todas las canciones encontradas ya estaban registradas en tu biblioteca sin duplicados.",
                            color = TextSecondary,
                            fontSize = 11.sp
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = onDismissScanSummary,
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan)
                ) {
                    Text("Aceptar", color = Color.Black, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    // Dialog: Create Playlist
    if (showCreatePlaylistDialog) {
        var playlistName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreatePlaylistDialog = false },
            containerColor = DarkSurface,
            title = { Text("Nueva lista de reproducción", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = playlistName,
                    onValueChange = { playlistName = it },
                    placeholder = { Text("Nombre de la lista...", color = TextTertiary) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ElectricCyan,
                        unfocusedBorderColor = DarkBorder,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (playlistName.isNotBlank()) {
                            onCreatePlaylist(playlistName.trim())
                            showCreatePlaylistDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan)
                ) {
                    Text("Crear", color = Color.Black, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreatePlaylistDialog = false }) {
                    Text("Cancelar", color = TextSecondary)
                }
            }
        )
    }

    // Dialog: Add to Playlist
    playlistToAddTo?.let { song ->
        AlertDialog(
            onDismissRequest = { playlistToAddTo = null },
            containerColor = DarkSurface,
            title = { Text("Añadir a lista", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                if (playlists.isEmpty()) {
                    Text("No tienes listas de reproducción. Crea una primero en la pestaña 'Listas'.", color = TextSecondary)
                } else {
                    LazyColumn {
                        items(playlists) { pl ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                                    .clickable {
                                        onAddSongToPlaylist(pl.id, song.id)
                                        playlistToAddTo = null
                                    },
                                colors = CardDefaults.cardColors(containerColor = DarkSurfaceElevated)
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = null, tint = ElectricCyan)
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(pl.name, color = TextPrimary, fontSize = 14.sp)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { playlistToAddTo = null }) {
                    Text("Cerrar", color = ElectricCyan)
                }
            }
        )
    }
}

@Composable
fun StatRow(label: String, value: String, valueColor: Color = TextPrimary) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = TextSecondary, fontSize = 12.sp)
        Text(value, color = valueColor, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun SongListView(
    songs: List<SongEntity>,
    currentSong: SongEntity?,
    isPlaying: Boolean,
    onSongClick: (SongEntity, Int) -> Unit,
    onToggleFavorite: (SongEntity) -> Unit,
    onAddToPlaylist: (SongEntity) -> Unit,
    onDeleteSong: (SongEntity) -> Unit,
    onScanClick: () -> Unit,
    onImportAudioClick: () -> Unit,
    emptyMessage: String
) {
    if (songs.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(DarkSurfaceVariant)
                        .border(1.dp, DarkBorder, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.MusicNote,
                        contentDescription = "Música",
                        tint = ElectricCyan,
                        modifier = Modifier.size(32.dp)
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = emptyMessage,
                    color = TextSecondary,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(20.dp))

                // Action 1: Scan device
                Button(
                    onClick = onScanClick,
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth(0.85f)
                ) {
                    Icon(Icons.Default.Sync, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Escanear música del dispositivo", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Action 2: Import manually
                Button(
                    onClick = onImportAudioClick,
                    colors = ButtonDefaults.buttonColors(containerColor = DarkSurfaceElevated),
                    border = androidx.compose.foundation.BorderStroke(1.dp, DarkBorder),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier.fillMaxWidth(0.85f)
                ) {
                    Icon(Icons.Default.FolderOpen, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Importar archivos manualmente", color = TextPrimary, fontSize = 12.sp)
                }
            }
        }
    } else {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
        ) {
            items(songs.size, key = { songs[it].id }) { index ->
                val song = songs[index]
                val isCurrent = currentSong?.id == song.id

                SongItemRow(
                    song = song,
                    isCurrent = isCurrent,
                    isPlaying = isPlaying && isCurrent,
                    onClick = { onSongClick(song, index) },
                    onToggleFavorite = { onToggleFavorite(song) },
                    onAddToPlaylist = { onAddToPlaylist(song) },
                    onDelete = { onDeleteSong(song) }
                )
            }
        }
    }
}

@Composable
fun SongItemRow(
    song: SongEntity,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onDelete: () -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clickable { onClick() }
            .testTag("song_row_${song.id}"),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isCurrent) DarkSurfaceElevated else DarkSurface
        ),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (isCurrent) ElectricCyan else DarkBorder
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Artwork or music note
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(DarkSurfaceVariant)
                    .border(1.dp, if (isCurrent) ElectricCyan else DarkBorder, RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (!song.coverPath.isNullOrBlank() && File(song.coverPath).exists()) {
                    AsyncImage(
                        model = File(song.coverPath),
                        contentDescription = "Carátula",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.PlaylistPlay else Icons.Default.MusicNote,
                        contentDescription = null,
                        tint = if (isCurrent) ElectricCyan else TextSecondary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            // Title, Artist, Tags
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = song.title,
                        color = if (isCurrent) ElectricCyan else TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (!song.lyricsLrcContent.isNullOrBlank()) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(ElectricCyanSubtle)
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = "LRC",
                                color = ElectricCyan,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                Text(
                    text = "${song.artist} • ${LrcParser.formatDurationMmSs(song.durationMs)}",
                    color = TextSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Favorite Button
            IconButton(
                onClick = onToggleFavorite,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = if (song.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    contentDescription = "Favorito",
                    tint = if (song.isFavorite) ElectricCyan else TextTertiary,
                    modifier = Modifier.size(18.dp)
                )
            }

            // More Options
            Box {
                IconButton(
                    onClick = { showMenu = true },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "Opciones",
                        tint = TextTertiary,
                        modifier = Modifier.size(18.dp)
                    )
                }

                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false },
                    modifier = Modifier.background(DarkSurfaceElevated)
                ) {
                    DropdownMenuItem(
                        text = { Text("Añadir a lista...", color = TextPrimary) },
                        leadingIcon = { Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = null, tint = ElectricCyan) },
                        onClick = { onAddToPlaylist(); showMenu = false }
                    )
                    DropdownMenuItem(
                        text = { Text("Eliminar de biblioteca", color = Color(0xFFEF4444)) },
                        leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = Color(0xFFEF4444)) },
                        onClick = { onDelete(); showMenu = false }
                    )
                }
            }
        }
    }
}
