package com.example.ui.screens.music

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.music.LrcDocument
import com.example.data.music.LrcLine
import com.example.data.music.LrcParser
import com.example.data.music.RepeatMode
import com.example.data.music.SongEntity
import com.example.music.SpeechLyricsHelper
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicPlayerScreen(
    song: SongEntity?,
    queue: List<SongEntity>,
    isPlaying: Boolean,
    currentPositionMs: Long,
    durationMs: Long,
    isShuffle: Boolean,
    repeatMode: RepeatMode,
    lrcDocument: LrcDocument?,
    activeLyricIndex: Int,
    manualOffsetMs: Long,
    autoScrollEnabled: Boolean,
    lyricFontSizeSp: Float,
    showLyricsView: Boolean,
    isSpeechListening: Boolean,
    speechStatusMessage: String?,
    onBackClick: () -> Unit,
    onTogglePlay: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSeekRelative: (Long) -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeatMode: () -> Unit,
    onToggleFavorite: (SongEntity) -> Unit,
    onPlayQueueIndex: (Int) -> Unit,
    onToggleLyricsView: () -> Unit,
    onSetLyricsView: (Boolean) -> Unit,
    onToggleAutoScroll: () -> Unit,
    onAdjustOffset: (Long) -> Unit,
    onResetOffset: () -> Unit,
    onFontSizeChange: (Float) -> Unit,
    onImportLrcClick: () -> Unit,
    onSaveLyricsText: (String, Boolean) -> Unit,
    onStartVoiceRecognition: () -> Unit,
    onStopVoiceRecognition: () -> Unit,
    onClearLyrics: () -> Unit
) {
    if (song == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(DarkBackground),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("No hay canción seleccionada", color = TextSecondary)
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = onBackClick,
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan)
                ) {
                    Text("Volver a música", color = Color.Black, fontWeight = FontWeight.Bold)
                }
            }
        }
        return
    }

    var isDraggingSlider by remember { mutableStateOf(false) }
    var sliderPosition by remember { mutableFloatStateOf(0f) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var showLrcEditorDialog by remember { mutableStateOf(false) }
    var showSpeechDialog by remember { mutableStateOf(false) }
    var showLyricsOptionsMenu by remember { mutableStateOf(false) }

    val safeDuration = if (durationMs > 0L) durationMs else 1L
    val effectiveProgress = if (isDraggingSlider) {
        sliderPosition
    } else {
        (currentPositionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    }

    val listState = rememberLazyListState()

    // Auto-scroll effect for synced lyrics
    LaunchedEffect(activeLyricIndex, autoScrollEnabled, showLyricsView) {
        if (showLyricsView && autoScrollEnabled && activeLyricIndex >= 0 && lrcDocument != null && activeLyricIndex < lrcDocument.lines.size) {
            try {
                listState.animateScrollToItem(
                    index = activeLyricIndex,
                    scrollOffset = -180
                )
            } catch (_: Exception) {}
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground)
    ) {
        // 1. Top Bar
        Surface(
            color = DarkSurface,
            modifier = Modifier
                .fillMaxWidth()
                .border(androidx.compose.foundation.BorderStroke(0.5.dp, DarkBorderSubtle))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = onBackClick,
                    modifier = Modifier.testTag("player_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Volver",
                        tint = ElectricCyan
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "REPRODUCIENDO",
                        color = ElectricCyan,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                    Text(
                        text = song.title,
                        color = TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Favorite button
                    IconButton(onClick = { onToggleFavorite(song) }) {
                        Icon(
                            imageVector = if (song.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = "Favorito",
                            tint = if (song.isFavorite) ElectricCyan else TextSecondary,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    // Queue button
                    IconButton(onClick = { showQueueSheet = true }) {
                        Icon(
                            imageVector = Icons.Default.QueueMusic,
                            contentDescription = "Cola de reproducción",
                            tint = TextSecondary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }

        // 2. Mode Selector: [ Reproductor ] | [ Letra Sincronizada ]
        TabRow(
            selectedTabIndex = if (showLyricsView) 1 else 0,
            containerColor = DarkSurface,
            contentColor = ElectricCyan,
            indicator = { tabPositions ->
                val tabIdx = if (showLyricsView) 1 else 0
                if (tabIdx < tabPositions.size) {
                    TabRowDefaults.SecondaryIndicator(
                        modifier = Modifier.tabIndicatorOffset(tabPositions[tabIdx]),
                        color = ElectricCyan,
                        height = 2.5.dp
                    )
                }
            }
        ) {
            Tab(
                selected = !showLyricsView,
                onClick = { onSetLyricsView(false) },
                text = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.MusicNote, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Reproductor", fontWeight = if (!showLyricsView) FontWeight.Bold else FontWeight.Normal)
                    }
                }
            )
            Tab(
                selected = showLyricsView,
                onClick = { onSetLyricsView(true) },
                text = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Subtitles, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (lrcDocument != null) "Letra Sincronizada" else "Letra (Sin sincronizar)",
                            fontWeight = if (showLyricsView) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }
            )
        }

        // 3. Main Center Content
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            if (!showLyricsView) {
                // A. REPRODUCIENDO (COVER & INFO)
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp, vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceEvenly
                ) {
                    // Large Central Album Artwork with futuristic ring
                    Box(
                        modifier = Modifier
                            .size(240.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(DarkSurfaceElevated)
                            .border(1.5.dp, ElectricCyan, RoundedCornerShape(24.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!song.coverPath.isNullOrBlank() && File(song.coverPath).exists()) {
                            AsyncImage(
                                model = File(song.coverPath),
                                contentDescription = "Carátula del álbum",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(
                                    modifier = Modifier
                                        .size(80.dp)
                                        .clip(CircleShape)
                                        .background(ElectricCyanSubtle)
                                        .border(1.dp, ElectricCyan, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.MusicNote,
                                        contentDescription = null,
                                        tint = ElectricCyan,
                                        modifier = Modifier.size(42.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(14.dp))
                                Text(
                                    text = "AUDIOBOOK READER",
                                    color = ElectricCyan,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 2.sp
                                )
                                Text(
                                    text = "HI-FI MOTOR DE AUDIO",
                                    color = TextSecondary,
                                    fontSize = 10.sp
                                )
                            }
                        }
                    }

                    // Song Title & Artist
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = song.title,
                            color = TextPrimary,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "${song.artist} • ${song.album}",
                            color = ElectricCyan,
                            fontSize = 14.sp,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // Quick button to view lyrics
                    TextButton(
                        onClick = { onSetLyricsView(true) },
                        colors = ButtonDefaults.textButtonColors(contentColor = ElectricCyan)
                    ) {
                        Icon(Icons.Default.Subtitles, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (lrcDocument != null) "Ver letra sincronizada" else "Añadir o buscar letra",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            } else {
                // B. LETRA SINCRONIZADA VIEW
                Column(modifier = Modifier.fillMaxSize()) {
                    // Lyrics Control Toolbar
                    Surface(
                        color = DarkSurfaceElevated,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            // Badge & AutoScroll
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                // Status Badge
                                if (lrcDocument != null) {
                                    val isVerified = song.lyricsIsVerified
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (isVerified) ElectricCyanSubtle else Color(0x33F59E0B))
                                            .border(0.5.dp, if (isVerified) ElectricCyan else Color(0xFFF59E0B), RoundedCornerShape(6.dp))
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = if (isVerified) "Verificada" else "Provisional (IA)",
                                            color = if (isVerified) ElectricCyan else Color(0xFFF59E0B),
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(8.dp))

                                // AutoScroll Toggle
                                IconButton(
                                    onClick = onToggleAutoScroll,
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = if (autoScrollEnabled) Icons.Default.Lock else Icons.Default.LockOpen,
                                        contentDescription = if (autoScrollEnabled) "Desplazamiento automático activado" else "Desplazamiento manual",
                                        tint = if (autoScrollEnabled) ElectricCyan else TextTertiary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            // Font size and Offset adjustments
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                // Font Size Small/Large
                                TextButton(
                                    onClick = { onFontSizeChange(lyricFontSizeSp - 2f) },
                                    modifier = Modifier.height(30.dp)
                                ) {
                                    Text("A-", color = TextSecondary, fontSize = 11.sp)
                                }
                                TextButton(
                                    onClick = { onFontSizeChange(lyricFontSizeSp + 2f) },
                                    modifier = Modifier.height(30.dp)
                                ) {
                                    Text("A+", color = ElectricCyan, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                }

                                Spacer(modifier = Modifier.width(4.dp))

                                // Offset Adjuster Button
                                Box {
                                    IconButton(
                                        onClick = { showLyricsOptionsMenu = true },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Edit,
                                            contentDescription = "Opciones de letra",
                                            tint = ElectricCyan,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }

                                    DropdownMenu(
                                        expanded = showLyricsOptionsMenu,
                                        onDismissRequest = { showLyricsOptionsMenu = false },
                                        modifier = Modifier.background(DarkSurfaceElevated)
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("Importar archivo .LRC", color = TextPrimary) },
                                            leadingIcon = { Icon(Icons.Default.FolderOpen, contentDescription = null, tint = ElectricCyan) },
                                            onClick = { onImportLrcClick(); showLyricsOptionsMenu = false }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Editar o pegar letra", color = TextPrimary) },
                                            leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null, tint = ElectricCyan) },
                                            onClick = { showLrcEditorDialog = true; showLyricsOptionsMenu = false }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Reconocimiento de voz (IA)", color = ElectricCyan) },
                                            leadingIcon = { Icon(Icons.Default.Mic, contentDescription = null, tint = ElectricCyan) },
                                            onClick = { showSpeechDialog = true; showLyricsOptionsMenu = false }
                                        )
                                        if (lrcDocument != null) {
                                            DropdownMenuItem(
                                                text = { Text("Eliminar letra", color = Color(0xFFEF4444)) },
                                                onClick = { onClearLyrics(); showLyricsOptionsMenu = false }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Offset adjust bar
                        if (lrcDocument != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = "Desfase: ${manualOffsetMs}ms",
                                    color = TextSecondary,
                                    fontSize = 11.sp
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                TextButton(
                                    onClick = { onAdjustOffset(-500L) },
                                    modifier = Modifier.height(26.dp)
                                ) {
                                    Text("-0.5s", color = TextSecondary, fontSize = 10.sp)
                                }
                                TextButton(
                                    onClick = { onAdjustOffset(500L) },
                                    modifier = Modifier.height(26.dp)
                                ) {
                                    Text("+0.5s", color = TextSecondary, fontSize = 10.sp)
                                }
                                if (manualOffsetMs != 0L) {
                                    TextButton(
                                        onClick = onResetOffset,
                                        modifier = Modifier.height(26.dp)
                                    ) {
                                        Text("Restablecer", color = ElectricCyan, fontSize = 10.sp)
                                    }
                                }
                            }
                        }
                    }

                    // Lyrics content or empty state
                    if (lrcDocument != null && lrcDocument.lines.isNotEmpty()) {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 20.dp, vertical = 12.dp)
                        ) {
                            itemsIndexed(lrcDocument.lines) { index, line ->
                                val isActive = index == activeLyricIndex
                                val textColor by animateColorAsState(
                                    targetValue = if (isActive) ElectricCyan else if (index < activeLyricIndex) TextSecondary else TextTertiary,
                                    label = "lyric_color"
                                )

                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (isActive) ElectricCyanSubtle else Color.Transparent)
                                        .clickable { onSeekTo(line.timestampMs) }
                                        .padding(horizontal = 12.dp, vertical = 10.dp)
                                ) {
                                    Column {
                                        if (isActive) {
                                            Text(
                                                text = LrcParser.formatTimestamp(line.timestampMs),
                                                color = ElectricCyan,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        Text(
                                            text = line.text,
                                            color = textColor,
                                            fontSize = if (isActive) (lyricFontSizeSp + 2f).sp else lyricFontSizeSp.sp,
                                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                                            lineHeight = (lyricFontSizeSp * 1.4f).sp
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        // Empty state: No lyrics available
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(28.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(60.dp)
                                        .clip(CircleShape)
                                        .background(DarkSurfaceVariant)
                                        .border(1.dp, DarkBorder, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Subtitles,
                                        contentDescription = null,
                                        tint = ElectricCyan,
                                        modifier = Modifier.size(30.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.height(14.dp))

                                Text(
                                    text = "Sin letras sincronizadas",
                                    color = TextPrimary,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold
                                )

                                Spacer(modifier = Modifier.height(6.dp))

                                Text(
                                    text = "Esta canción no cuenta con marcas de tiempo LRC. Puedes importar un archivo, escribir la letra o probar el reconocimiento de voz.",
                                    color = TextSecondary,
                                    fontSize = 12.sp,
                                    textAlign = TextAlign.Center
                                )

                                Spacer(modifier = Modifier.height(18.dp))

                                // Button A: Import LRC
                                Button(
                                    onClick = onImportLrcClick,
                                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan),
                                    shape = RoundedCornerShape(20.dp),
                                    modifier = Modifier.fillMaxWidth(0.85f)
                                ) {
                                    Icon(Icons.Default.FolderOpen, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Importar archivo .LRC", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                // Button B: Manual entry
                                Button(
                                    onClick = { showLrcEditorDialog = true },
                                    colors = ButtonDefaults.buttonColors(containerColor = DarkSurfaceElevated),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, DarkBorder),
                                    shape = RoundedCornerShape(20.dp),
                                    modifier = Modifier.fillMaxWidth(0.85f)
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Pegar o escribir letra", color = TextPrimary, fontSize = 12.sp)
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                // Button C: Voice recognition
                                Button(
                                    onClick = { showSpeechDialog = true },
                                    colors = ButtonDefaults.buttonColors(containerColor = DarkSurfaceVariant),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, ElectricCyan),
                                    shape = RoundedCornerShape(20.dp),
                                    modifier = Modifier.fillMaxWidth(0.85f)
                                ) {
                                    Icon(Icons.Default.Mic, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Modo experimental de voz", color = ElectricCyan, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Progress Bar & Time Labels
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
        ) {
            Slider(
                value = effectiveProgress,
                onValueChange = {
                    isDraggingSlider = true
                    sliderPosition = it
                },
                onValueChangeFinished = {
                    isDraggingSlider = false
                    val targetMs = (sliderPosition * safeDuration.toFloat()).toLong()
                    onSeekTo(targetMs)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("player_progress_slider"),
                colors = SliderDefaults.colors(
                    thumbColor = ElectricCyan,
                    activeTrackColor = ElectricCyan,
                    inactiveTrackColor = ElectricCyanTrack
                )
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val displayPosition = if (isDraggingSlider) {
                    (sliderPosition * safeDuration.toFloat()).toLong()
                } else {
                    currentPositionMs
                }
                Text(
                    text = LrcParser.formatDurationMmSs(displayPosition),
                    color = TextSecondary,
                    fontSize = 11.sp
                )
                Text(
                    text = LrcParser.formatDurationMmSs(durationMs),
                    color = TextSecondary,
                    fontSize = 11.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // 5. Main Modern Circular Playback Controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Shuffle
            IconButton(onClick = onToggleShuffle) {
                Icon(
                    imageVector = Icons.Default.Shuffle,
                    contentDescription = "Aleatorio",
                    tint = if (isShuffle) ElectricCyan else TextTertiary,
                    modifier = Modifier.size(22.dp)
                )
            }

            // Skip Previous
            IconButton(
                onClick = onSkipPrevious,
                modifier = Modifier.size(46.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.SkipPrevious,
                    contentDescription = "Anterior",
                    tint = TextPrimary,
                    modifier = Modifier.size(30.dp)
                )
            }

            // Play / Pause (Large Circular Button)
            IconButton(
                onClick = onTogglePlay,
                modifier = Modifier
                    .size(66.dp)
                    .clip(CircleShape)
                    .background(ElectricCyan)
                    .border(2.dp, Color.White.copy(alpha = 0.2f), CircleShape)
                    .testTag("player_play_pause_button")
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (isPlaying) "Pausar" else "Reproducir",
                    tint = Color.Black,
                    modifier = Modifier.size(34.dp)
                )
            }

            // Skip Next
            IconButton(
                onClick = onSkipNext,
                modifier = Modifier.size(46.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.SkipNext,
                    contentDescription = "Siguiente",
                    tint = TextPrimary,
                    modifier = Modifier.size(30.dp)
                )
            }

            // Repeat Mode
            IconButton(onClick = onCycleRepeatMode) {
                val icon = when (repeatMode) {
                    RepeatMode.ONE -> Icons.Default.RepeatOne
                    else -> Icons.Default.Repeat
                }
                val tint = when (repeatMode) {
                    RepeatMode.OFF -> TextTertiary
                    RepeatMode.ALL, RepeatMode.ONE -> ElectricCyan
                }
                Icon(
                    imageVector = icon,
                    contentDescription = "Repetir",
                    tint = tint,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        // Secondary Seek Actions (-10s / +10s)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 14.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(
                onClick = { onSeekRelative(-10000L) },
                modifier = Modifier.padding(horizontal = 8.dp)
            ) {
                Icon(Icons.Default.FastRewind, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("-10s", color = TextSecondary, fontSize = 11.sp)
            }

            TextButton(
                onClick = { onSeekRelative(10000L) },
                modifier = Modifier.padding(horizontal = 8.dp)
            ) {
                Text("+10s", color = TextSecondary, fontSize = 11.sp)
                Spacer(modifier = Modifier.width(4.dp))
                Icon(Icons.Default.FastForward, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(16.dp))
            }
        }
    }

    // Modal BottomSheet: Queue
    if (showQueueSheet) {
        ModalBottomSheet(
            onDismissRequest = { showQueueSheet = false },
            sheetState = rememberModalBottomSheetState(),
            containerColor = DarkSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "Cola de reproducción (${queue.size} temas)",
                    color = TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 12.dp)
                )

                LazyColumn(modifier = Modifier.fillMaxWidth()) {
                    itemsIndexed(queue) { index, item ->
                        val isCurrent = item.id == song.id
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clickable {
                                    onPlayQueueIndex(index)
                                    showQueueSheet = false
                                },
                            colors = CardDefaults.cardColors(
                                containerColor = if (isCurrent) DarkSurfaceElevated else Color.Transparent
                            ),
                            border = if (isCurrent) androidx.compose.foundation.BorderStroke(1.dp, ElectricCyan) else null
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${index + 1}",
                                    color = if (isCurrent) ElectricCyan else TextTertiary,
                                    fontSize = 12.sp,
                                    modifier = Modifier.width(28.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        color = if (isCurrent) ElectricCyan else TextPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = item.artist,
                                        color = TextSecondary,
                                        fontSize = 11.sp,
                                        maxLines = 1
                                    )
                                }
                                if (isCurrent) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Dialog: Edit or Paste LRC Lyrics
    if (showLrcEditorDialog) {
        var editorText by remember { mutableStateOf(song.lyricsLrcContent ?: "") }
        var isVerifiedCheck by remember { mutableStateOf(song.lyricsIsVerified) }

        AlertDialog(
            onDismissRequest = { showLrcEditorDialog = false },
            containerColor = DarkSurface,
            title = { Text("Editor de letra sincronizada", color = TextPrimary, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text(
                        text = "Formato admitido: [mm:ss.xx] Línea de la canción\nPuedes pegar letras LRC descargadas o redactarlas con marcas de tiempo.",
                        color = TextSecondary,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                    OutlinedTextField(
                        value = editorText,
                        onValueChange = { editorText = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp),
                        placeholder = { Text("[00:05.00] Primera estrofa...\n[00:10.50] Segunda estrofa...", color = TextTertiary) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ElectricCyan,
                            unfocusedBorderColor = DarkBorder,
                            focusedContainerColor = DarkSurfaceVariant,
                            unfocusedContainerColor = DarkSurfaceVariant,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        )
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveLyricsText(editorText, isVerifiedCheck)
                        showLrcEditorDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan)
                ) {
                    Text("Guardar", color = Color.Black, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showLrcEditorDialog = false }) {
                    Text("Cancelar", color = TextSecondary)
                }
            }
        )
    }

    // Dialog: Experimental Speech Recognition
    if (showSpeechDialog) {
        AlertDialog(
            onDismissRequest = {
                onStopVoiceRecognition()
                showSpeechDialog = false
            },
            containerColor = DarkSurface,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Mic, contentDescription = null, tint = ElectricCyan)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Reconocimiento de voz (IA)", color = TextPrimary, fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column {
                    // Mandatory disclaimer
                    Card(
                        colors = CardDefaults.cardColors(containerColor = DarkSurfaceVariant),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFF59E0B)),
                        modifier = Modifier.padding(bottom = 12.dp)
                    ) {
                        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.Top) {
                            Icon(Icons.Default.Info, contentDescription = null, tint = Color(0xFFF59E0B), modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = SpeechLyricsHelper.DISCLAIMER,
                                color = TextPrimary,
                                fontSize = 11.sp,
                                lineHeight = 15.sp
                            )
                        }
                    }

                    Text(
                        text = "Tiempo actual de captura: ${LrcParser.formatTimestamp(currentPositionMs)}",
                        color = ElectricCyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )

                    speechStatusMessage?.let { msg ->
                        Text(
                            text = msg,
                            color = if (isSpeechListening) ElectricCyan else TextSecondary,
                            fontSize = 11.sp,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                    }

                    Button(
                        onClick = {
                            if (isSpeechListening) {
                                onStopVoiceRecognition()
                            } else {
                                onStartVoiceRecognition()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isSpeechListening) Color(0xFFEF4444) else ElectricCyan
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = if (isSpeechListening) Icons.Default.Pause else Icons.Default.Mic,
                            contentDescription = null,
                            tint = Color.Black
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isSpeechListening) "Detener captura" else "Capturar fragmento actual",
                            color = Color.Black,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onStopVoiceRecognition()
                        showSpeechDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan)
                ) {
                    Text("Listo", color = Color.Black, fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}
