package com.example.ui.screens.review

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.Book
import com.example.data.model.BookParagraphEntity
import com.example.data.pdf.HistoricalOrthographyNormalizer
import com.example.data.pdf.ImagePreprocessor
import com.example.data.pdf.OcrCandidate
import com.example.data.pdf.OcrEngineStatus
import com.example.data.pdf.OcrLanguage
import com.example.data.pdf.OcrModelInfo
import com.example.data.pdf.OcrPageMetadata
import com.example.data.pdf.PreprocessingMode
import com.example.data.pdf.TextQualityAnalyzer
import com.example.ui.TextDisplayMode
import com.example.ui.theme.AccentAmber
import com.example.ui.theme.AccentGreen
import com.example.ui.theme.AccentRed
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.DarkBorder
import com.example.ui.theme.DarkBorderSubtle
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.DarkSurfaceElevated
import com.example.ui.theme.DarkSurfaceVariant
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricCyanSubtle
import com.example.ui.theme.LowConfidenceHighlight
import com.example.ui.theme.LowConfidenceWarningBg
import com.example.ui.theme.LowConfidenceWarningBorder
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TextReviewScreen(
    book: Book,
    paragraphs: List<BookParagraphEntity>,
    isReprocessingPage: Boolean,
    selectedOcrLanguage: OcrLanguage,
    selectedPreprocessingMode: PreprocessingMode,
    ocrEngineStatus: OcrEngineStatus?,
    onOcrLanguageChange: (OcrLanguage) -> Unit,
    onPreprocessingModeChange: (PreprocessingMode) -> Unit,
    onNormalizeArchaicClick: () -> Unit,
    onBackClick: () -> Unit,
    onStartListening: (Int) -> Unit,
    onSaveParagraphEdit: (Int, String) -> Unit,
    onRerunOcrForPage: (Int, OcrLanguage, PreprocessingMode) -> Unit,
    pageMetadataMap: Map<Int, OcrPageMetadata> = emptyMap(),
    selectedTextMode: TextDisplayMode = TextDisplayMode.ORIGINAL,
    autosaveStatusText: String? = null,
    onTextDisplayModeChange: (TextDisplayMode) -> Unit = {},
    onSelectCandidate: (Int, String) -> Unit = { _, _ -> }
) {
    BackHandler { onBackClick() }

    val context = LocalContext.current
    var editingParagraph by remember { mutableStateOf<BookParagraphEntity?>(null) }
    var editTextValue by remember { mutableStateOf("") }

    var showImagePreview by remember { mutableStateOf(false) }
    var showProcessedPreview by remember { mutableStateOf(false) }
    var originalPreviewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var processedPreviewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isLoadingPreview by remember { mutableStateOf(false) }

    var langMenuExpanded by remember { mutableStateOf(false) }
    var filterMenuExpanded by remember { mutableStateOf(false) }
    var showModelsDialog by remember { mutableStateOf(false) }
    var showFootnotesExpanded by remember { mutableStateOf(false) }
    var showCandidatesExpanded by remember { mutableStateOf(true) }
    var showNormalizationDiff by remember { mutableStateOf(false) }

    val pages = remember(paragraphs) {
        paragraphs.map { it.pageNumber }.distinct().sorted()
    }
    var selectedPage by remember { mutableStateOf(pages.firstOrNull() ?: 1) }

    LaunchedEffect(pages) {
        if (pages.isNotEmpty() && selectedPage !in pages) {
            selectedPage = pages.first()
        }
    }

    val currentPageIndex = remember(pages, selectedPage) {
        pages.indexOf(selectedPage).coerceAtLeast(0)
    }

    val pageParagraphs = remember(paragraphs, selectedPage) {
        paragraphs.filter { it.pageNumber == selectedPage }
    }

    val pageMetadata = remember(pageMetadataMap, selectedPage) {
        pageMetadataMap[selectedPage]
    }

    // Recycle preview bitmaps when leaving the screen
    DisposableEffect(Unit) {
        onDispose {
            originalPreviewBitmap?.takeIf { !it.isRecycled }?.recycle()
            processedPreviewBitmap?.takeIf { !it.isRecycled }?.recycle()
        }
    }

    // Load original and preprocessed page bitmaps when preview is toggled or page/filter changes
    LaunchedEffect(showImagePreview, showProcessedPreview, selectedPage, selectedPreprocessingMode, book.filePath) {
        if (!showImagePreview) return@LaunchedEffect
        isLoadingPreview = true
        val prevOrig = originalPreviewBitmap
        val prevProc = processedPreviewBitmap
        try {
            val orig = withContext(Dispatchers.IO) {
                renderPdfPageBitmap(book.filePath, selectedPage)
            }
            if (orig != null) {
                originalPreviewBitmap = orig
                if (prevOrig != null && prevOrig !== orig && !prevOrig.isRecycled) {
                    prevOrig.recycle()
                }
                if (showProcessedPreview) {
                    val proc = withContext(Dispatchers.Default) {
                        ImagePreprocessor.preprocess(orig, selectedPreprocessingMode)
                    }
                    processedPreviewBitmap = proc
                    if (prevProc != null && prevProc !== proc && !prevProc.isRecycled) {
                        prevProc.recycle()
                    }
                }
            }
        } finally {
            isLoadingPreview = false
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground)
            .navigationBarsPadding(),
        containerColor = DarkBackground,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                modifier = Modifier.statusBarsPadding(),
                title = {
                    Column {
                        Text(
                            text = "Revisión OCR Histórica",
                            color = TextPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = book.title,
                            color = TextSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBackClick,
                        modifier = Modifier.testTag("review_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Volver",
                            tint = TextPrimary
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showModelsDialog = true },
                        modifier = Modifier.testTag("review_models_info_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = "Información de modelos OCR",
                            tint = ElectricCyan
                        )
                    }
                    IconButton(
                        onClick = { showImagePreview = !showImagePreview },
                        modifier = Modifier.testTag("review_toggle_image_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Image,
                            contentDescription = if (showImagePreview) "Ocultar imagen PDF" else "Ver imagen PDF",
                            tint = if (showImagePreview) ElectricCyan else TextSecondary
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = DarkSurface)
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(DarkBackground)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 760.dp)
                    .align(Alignment.TopCenter)
            ) {
                // Autosave status bar
                AnimatedVisibility(visible = !autosaveStatusText.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(DarkSurfaceElevated)
                            .border(0.5.dp, DarkBorderSubtle)
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .testTag("review_autosave_banner"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = AccentGreen,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = autosaveStatusText.orEmpty(),
                            color = TextSecondary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Page navigation & controls bar
                Surface(
                    color = DarkSurface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        // Page stepper row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            IconButton(
                                onClick = {
                                    if (currentPageIndex > 0) {
                                        selectedPage = pages[currentPageIndex - 1]
                                    }
                                },
                                enabled = currentPageIndex > 0,
                                modifier = Modifier.testTag("review_prev_page_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                    contentDescription = "Página anterior",
                                    tint = if (currentPageIndex > 0) ElectricCyan else TextTertiary
                                )
                            }

                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "Página $selectedPage",
                                    color = TextPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (pages.isNotEmpty()) "${currentPageIndex + 1} de ${pages.size} con texto" else "Sin páginas",
                                    color = TextSecondary,
                                    fontSize = 11.sp
                                )
                            }

                            IconButton(
                                onClick = {
                                    if (currentPageIndex < pages.lastIndex) {
                                        selectedPage = pages[currentPageIndex + 1]
                                    }
                                },
                                enabled = currentPageIndex < pages.lastIndex,
                                modifier = Modifier.testTag("review_next_page_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                    contentDescription = "Página siguiente",
                                    tint = if (currentPageIndex < pages.lastIndex) ElectricCyan else TextTertiary
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        // Mode toggle: ORIGINAL vs LECTURA MODERNA
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ModeSegmentChip(
                                label = "ORIGINAL",
                                selected = selectedTextMode == TextDisplayMode.ORIGINAL,
                                onClick = { onTextDisplayModeChange(TextDisplayMode.ORIGINAL) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("review_mode_original_chip")
                            )
                            ModeSegmentChip(
                                label = "LECTURA MODERNA",
                                selected = selectedTextMode == TextDisplayMode.LECTURA_MODERNA,
                                onClick = {
                                    onTextDisplayModeChange(TextDisplayMode.LECTURA_MODERNA)
                                    onNormalizeArchaicClick()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("review_mode_modern_chip")
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // Language, Preprocessing filter, and Re-run OCR controls
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box {
                                OutlinedButton(
                                    onClick = { langMenuExpanded = true },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("review_language_button"),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = "Idioma: ${selectedOcrLanguage.displayName}",
                                        color = TextPrimary,
                                        fontSize = 12.sp
                                    )
                                }
                                DropdownMenu(
                                    expanded = langMenuExpanded,
                                    onDismissRequest = { langMenuExpanded = false },
                                    modifier = Modifier.background(DarkSurfaceVariant)
                                ) {
                                    OcrLanguage.entries.forEach { lang ->
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = lang.displayName,
                                                    color = if (lang == selectedOcrLanguage) ElectricCyan else TextPrimary
                                                )
                                            },
                                            onClick = {
                                                langMenuExpanded = false
                                                onOcrLanguageChange(lang)
                                            }
                                        )
                                    }
                                }
                            }

                            Box {
                                OutlinedButton(
                                    onClick = { filterMenuExpanded = true },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("review_filter_button"),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = selectedPreprocessingMode.displayName,
                                        color = TextPrimary,
                                        fontSize = 12.sp
                                    )
                                }
                                DropdownMenu(
                                    expanded = filterMenuExpanded,
                                    onDismissRequest = { filterMenuExpanded = false },
                                    modifier = Modifier.background(DarkSurfaceVariant)
                                ) {
                                    PreprocessingMode.entries.forEach { mode ->
                                        DropdownMenuItem(
                                            text = {
                                                Column {
                                                    Text(
                                                        text = mode.displayName,
                                                        color = if (mode == selectedPreprocessingMode) ElectricCyan else TextPrimary,
                                                        fontWeight = FontWeight.Medium,
                                                        fontSize = 13.sp
                                                    )
                                                    Text(
                                                        text = mode.description,
                                                        color = TextSecondary,
                                                        fontSize = 11.sp,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            },
                                            onClick = {
                                                filterMenuExpanded = false
                                                onPreprocessingModeChange(mode)
                                            }
                                        )
                                    }
                                }
                            }

                            Button(
                                onClick = {
                                    onRerunOcrForPage(selectedPage, selectedOcrLanguage, selectedPreprocessingMode)
                                },
                                enabled = !isReprocessingPage,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ElectricCyan,
                                    contentColor = DarkBackground
                                ),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("review_rerun_ocr_button")
                            ) {
                                if (isReprocessingPage) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        color = DarkBackground,
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isReprocessingPage) "Procesando…" else "Rehacer OCR",
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = DarkBorderSubtle, thickness = 1.dp)

                // Scrollable review content
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("review_content_list"),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Original vs Processed image comparison panel
                    if (showImagePreview) {
                        item(key = "image_preview_card") {
                            ImageComparisonCard(
                                pageNumber = selectedPage,
                                showProcessed = showProcessedPreview,
                                isLoading = isLoadingPreview,
                                originalBitmap = originalPreviewBitmap,
                                processedBitmap = processedPreviewBitmap,
                                filterName = selectedPreprocessingMode.displayName,
                                onToggleProcessed = { showProcessedPreview = it }
                            )
                        }
                    }

                    // Page metadata summary card (quality, language, typography, warnings)
                    if (pageMetadata != null) {
                        item(key = "metadata_summary_card") {
                            PageMetadataCard(metadata = pageMetadata)
                        }
                    }

                    // Multi-candidate comparison selector
                    if (pageMetadata != null && pageMetadata.candidates.size > 1) {
                        item(key = "candidates_comparison_card") {
                            CandidateComparisonCard(
                                candidates = pageMetadata.candidates,
                                selectedCandidateId = pageMetadata.selectedCandidateId,
                                expanded = showCandidatesExpanded,
                                onToggleExpand = { showCandidatesExpanded = !showCandidatesExpanded },
                                onSelectCandidate = { candidateId ->
                                    onSelectCandidate(selectedPage, candidateId)
                                }
                            )
                        }
                    }

                    // Normalization diff report when LECTURA_MODERNA is selected
                    if (selectedTextMode == TextDisplayMode.LECTURA_MODERNA && pageParagraphs.isNotEmpty()) {
                        item(key = "normalization_diff_card") {
                            val combined = remember(pageParagraphs, selectedOcrLanguage) {
                                HistoricalOrthographyNormalizer.normalizeWithReport(
                                    text = pageParagraphs.joinToString("\n\n") { it.text },
                                    language = selectedOcrLanguage
                                )
                            }
                            if (combined.changes.isNotEmpty()) {
                                NormalizationSummaryCard(
                                    changesCount = combined.changes.sumOf { it.count },
                                    changes = combined.changes.map { "${it.original} → ${it.normalized} (×${it.count})" },
                                    expanded = showNormalizationDiff,
                                    onToggleExpand = { showNormalizationDiff = !showNormalizationDiff }
                                )
                            }
                        }
                    }

                    // Empty state
                    if (pageParagraphs.isEmpty()) {
                        item(key = "empty_page_state") {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = DarkSurface),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, DarkBorder, RoundedCornerShape(14.dp))
                            ) {
                                Column(
                                    modifier = Modifier.padding(20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = "No hay texto extraído para esta página.",
                                        color = TextPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = "Pulsa «Rehacer OCR» para analizarla con el motor histórico adaptativo.",
                                        color = TextSecondary,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }
                    } else {
                        // Paragraph cards with doubtful-token highlighting
                        itemsIndexed(
                            items = pageParagraphs,
                            key = { _, para -> "para_${para.bookId}_${para.paragraphIndex}" }
                        ) { _, para ->
                            val displayText = remember(para.text, selectedTextMode, selectedOcrLanguage) {
                                if (selectedTextMode == TextDisplayMode.LECTURA_MODERNA) {
                                    HistoricalOrthographyNormalizer.normalizeForNarration(
                                        para.text,
                                        selectedOcrLanguage
                                    )
                                } else {
                                    para.text
                                }
                            }
                            val doubtfulTokens = remember(displayText, selectedOcrLanguage) {
                                TextQualityAnalyzer.findDoubtfulTokens(displayText)
                            }

                            ParagraphReviewCard(
                                paragraph = para,
                                displayText = displayText,
                                isModernView = selectedTextMode == TextDisplayMode.LECTURA_MODERNA,
                                doubtfulCount = doubtfulTokens.size,
                                annotatedText = remember(displayText, doubtfulTokens) {
                                    buildHighlightedText(displayText, doubtfulTokens)
                                },
                                onEditClick = {
                                    editingParagraph = para
                                    editTextValue = para.text
                                },
                                onListenFromHereClick = {
                                    onStartListening(para.paragraphIndex)
                                }
                            )
                        }
                    }

                    // Collapsible footnotes separated by TextReconstructor
                    if (pageMetadata != null && pageMetadata.footnotes.isNotEmpty()) {
                        item(key = "footnotes_card") {
                            FootnotesCard(
                                footnotes = pageMetadata.footnotes,
                                expanded = showFootnotesExpanded,
                                onToggleExpand = { showFootnotesExpanded = !showFootnotesExpanded }
                            )
                        }
                    }

                    item(key = "bottom_spacer") {
                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }
            }
        }
    }

    // Individual paragraph editor dialog
    editingParagraph?.let { para ->
        AlertDialog(
            onDismissRequest = { editingParagraph = null },
            containerColor = DarkSurface,
            title = {
                Text(
                    text = "Editar párrafo (pág. ${para.pageNumber})",
                    color = TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Las correcciones se guardan en el texto ORIGINAL y nunca destruyen la copia base.",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                    OutlinedTextField(
                        value = editTextValue,
                        onValueChange = { editTextValue = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 140.dp, max = 280.dp)
                            .testTag("review_edit_text_field"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ElectricCyan,
                            unfocusedBorderColor = DarkBorder,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            cursorColor = ElectricCyan
                        )
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveParagraphEdit(para.paragraphIndex, editTextValue.trim())
                        editingParagraph = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricCyan,
                        contentColor = DarkBackground
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("review_save_edit_button")
                ) {
                    Text("Guardar", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { editingParagraph = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancelar", color = TextSecondary)
                }
            }
        )
    }

    // Honest OCR models capability dialog
    if (showModelsDialog) {
        OcrModelsInfoDialog(
            status = ocrEngineStatus,
            onDismiss = { showModelsDialog = false }
        )
    }
}

@Composable
private fun ModeSegmentChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = if (selected) ElectricCyanSubtle else DarkSurfaceVariant,
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .heightIn(min = 48.dp)
            .border(
                width = 1.dp,
                color = if (selected) ElectricCyan else DarkBorder,
                shape = RoundedCornerShape(10.dp)
            )
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
        ) {
            Text(
                text = label,
                color = if (selected) ElectricCyan else TextSecondary,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ImageComparisonCard(
    pageNumber: Int,
    showProcessed: Boolean,
    isLoading: Boolean,
    originalBitmap: Bitmap?,
    processedBitmap: Bitmap?,
    filterName: String,
    onToggleProcessed: (Boolean) -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = DarkSurface),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, DarkBorder, RoundedCornerShape(14.dp))
            .testTag("review_image_comparison_card")
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.Compare, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(18.dp))
                    Text(
                        text = "Vista previa · Pág. $pageNumber",
                        color = TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Text(
                    text = if (showProcessed) filterName else "Original",
                    color = ElectricCyan,
                    fontSize = 11.sp
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ModeSegmentChip(
                    label = "Imagen original",
                    selected = !showProcessed,
                    onClick = { onToggleProcessed(false) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("review_preview_original_chip")
                )
                ModeSegmentChip(
                    label = "Preprocesada",
                    selected = showProcessed,
                    onClick = { onToggleProcessed(true) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("review_preview_processed_chip")
                )
            }

            val bitmapToDisplay = if (showProcessed) processedBitmap ?: originalBitmap else originalBitmap
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.White),
                contentAlignment = Alignment.Center
            ) {
                if (isLoading) {
                    CircularProgressIndicator(color = ElectricCyan)
                } else if (bitmapToDisplay != null && !bitmapToDisplay.isRecycled) {
                    Image(
                        bitmap = bitmapToDisplay.asImageBitmap(),
                        contentDescription = if (showProcessed) "Página preprocesada $pageNumber" else "Página original $pageNumber",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Text(
                        text = "No se pudo renderizar la página del PDF.",
                        color = Color.DarkGray,
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun PageMetadataCard(metadata: OcrPageMetadata) {
    val qualityPct = (metadata.qualityScore * 100f).roundToInt().coerceIn(0, 100)
    val badgeColor = when {
        qualityPct >= 80 -> AccentGreen
        qualityPct >= 60 -> AccentAmber
        else -> AccentRed
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = DarkSurface),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = if (metadata.needsManualReview) LowConfidenceWarningBorder else DarkBorder,
                shape = RoundedCornerShape(14.dp)
            )
            .testTag("review_metadata_card")
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Calidad OCR: $qualityPct%",
                    color = badgeColor,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${metadata.detectedLanguage.name} · ${metadata.preprocessingUsed.displayName}",
                    color = TextSecondary,
                    fontSize = 11.sp
                )
            }

            if (metadata.typographySummary.isNotBlank()) {
                Text(
                    text = "Tipografía: ${metadata.typographySummary}",
                    color = TextSecondary,
                    fontSize = 12.sp
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Dudosas: ${metadata.doubtfulCount}",
                    color = if (metadata.doubtfulCount > 0) AccentAmber else AccentGreen,
                    fontSize = 12.sp
                )
                if (metadata.detectedAngle != 0f) {
                    Text(
                        text = "Inclinación: ${"%.1f".format(metadata.detectedAngle)}°",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )
                }
                if (metadata.isMultiColumn) {
                    Text(
                        text = "Multicolumna",
                        color = ElectricCyan,
                        fontSize = 12.sp
                    )
                }
            }

            if (metadata.needsManualReview) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(LowConfidenceWarningBg)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = null,
                        tint = AccentAmber,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Se recomienda revisión manual para esta página.",
                        color = AccentAmber,
                        fontSize = 11.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun CandidateComparisonCard(
    candidates: List<OcrCandidate>,
    selectedCandidateId: String?,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onSelectCandidate: (String) -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = DarkSurface),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, DarkBorder, RoundedCornerShape(14.dp))
            .testTag("review_candidates_card")
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .heightIn(min = 48.dp)
                    .clickable(onClick = onToggleExpand),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Comparar candidatos OCR (${candidates.size})",
                    color = ElectricCyan,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Contraer candidatos" else "Expandir candidatos",
                    tint = ElectricCyan
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    candidates.forEach { cand ->
                        val isSelected = cand.id == selectedCandidateId
                        Surface(
                            color = if (isSelected) ElectricCyanSubtle else DarkSurfaceVariant,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .border(
                                    1.dp,
                                    if (isSelected) ElectricCyan else DarkBorderSubtle,
                                    RoundedCornerShape(10.dp)
                                )
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onSelectCandidate(cand.id) }
                                .testTag("review_candidate_${cand.id}")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = cand.mode.displayName + if (isSelected) " · Activo" else "",
                                        color = if (isSelected) ElectricCyan else TextPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "${(cand.qualityScore * 100f).roundToInt()}% · ${cand.doubtfulCount} dudosas",
                                        color = TextSecondary,
                                        fontSize = 11.sp
                                    )
                                }
                                Text(
                                    text = cand.fullText.take(140).replace('\n', ' '),
                                    color = TextSecondary,
                                    fontSize = 11.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NormalizationSummaryCard(
    changesCount: Int,
    changes: List<String>,
    expanded: Boolean,
    onToggleExpand: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = DarkSurfaceElevated),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, DarkBorder, RoundedCornerShape(12.dp))
            .testTag("review_normalization_card")
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .heightIn(min = 48.dp)
                    .clickable(onClick = onToggleExpand),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.AutoFixHigh, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(18.dp))
                    Text(
                        text = "Normalizaciones aplicadas ($changesCount)",
                        color = TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Ocultar cambios" else "Ver cambios",
                    tint = TextSecondary
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(top = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    changes.take(20).forEach { entry ->
                        Text(text = "• $entry", color = TextSecondary, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun ParagraphReviewCard(
    paragraph: BookParagraphEntity,
    displayText: String,
    isModernView: Boolean,
    doubtfulCount: Int,
    annotatedText: AnnotatedString,
    onEditClick: () -> Unit,
    onListenFromHereClick: () -> Unit
) {
    val borderColor = when {
        paragraph.isUserEdited -> AccentGreen
        doubtfulCount > 0 || paragraph.isLowConfidence -> LowConfidenceWarningBorder
        else -> DarkBorder
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = DarkSurface),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, borderColor, RoundedCornerShape(14.dp))
            .testTag("review_paragraph_card_${paragraph.paragraphIndex}")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Párrafo ${paragraph.paragraphIndex + 1}",
                        color = ElectricCyan,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (paragraph.isUserEdited) {
                        Text(text = "Editado", color = AccentGreen, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    } else if (isModernView) {
                        Text(text = "Modernizado", color = TextSecondary, fontSize = 11.sp)
                    }
                    if (doubtfulCount > 0) {
                        Text(
                            text = "$doubtfulCount dudosa${if (doubtfulCount == 1) "" else "s"}",
                            color = AccentAmber,
                            fontSize = 11.sp
                        )
                    }
                }
            }

            Text(
                text = annotatedText,
                color = TextPrimary,
                fontSize = 14.sp,
                lineHeight = 21.sp
            )

            if (displayText.isNotBlank()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onEditClick,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("review_edit_para_${paragraph.paragraphIndex}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Edit,
                            contentDescription = null,
                            tint = TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Editar", color = TextPrimary, fontSize = 12.sp)
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    TextButton(
                        onClick = onListenFromHereClick,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("review_listen_para_${paragraph.paragraphIndex}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Headphones,
                            contentDescription = null,
                            tint = ElectricCyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Escuchar", color = ElectricCyan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun FootnotesCard(
    footnotes: List<String>,
    expanded: Boolean,
    onToggleExpand: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = DarkSurface),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, DarkBorderSubtle, RoundedCornerShape(14.dp))
            .testTag("review_footnotes_card")
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .heightIn(min = 48.dp)
                    .clickable(onClick = onToggleExpand),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Notas al pie detectadas (${footnotes.size})",
                    color = TextSecondary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Ocultar notas al pie" else "Ver notas al pie",
                    tint = TextSecondary
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(top = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    footnotes.forEachIndexed { idx, note ->
                        Text(
                            text = "${idx + 1}. $note",
                            color = TextSecondary,
                            fontSize = 12.sp,
                            lineHeight = 17.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OcrModelsInfoDialog(
    status: OcrEngineStatus?,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DarkSurface,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Info, contentDescription = null, tint = ElectricCyan)
                Text(
                    text = "Modelos OCR y capacidades reales",
                    color = TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (status == null) {
                    Text(
                        text = "Estado del motor OCR no disponible.",
                        color = TextSecondary,
                        fontSize = 13.sp
                    )
                } else {
                    Text(
                        text = status.historicalTypographySummary,
                        color = TextSecondary,
                        fontSize = 12.sp
                    )

                    Text(
                        text = "Modelos instalados (offline):",
                        color = AccentGreen,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    status.installedModels.forEach { model ->
                        ModelInfoItem(model = model, installed = true)
                    }

                    Text(
                        text = "Modelos externos opcionales (NO instalados):",
                        color = AccentAmber,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    status.optionalExternalModels.forEach { model ->
                        ModelInfoItem(model = model, installed = false)
                    }

                    if (status.notes.isNotBlank()) {
                        Text(
                            text = status.notes,
                            color = TextTertiary,
                            fontSize = 11.sp
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ElectricCyan,
                    contentColor = DarkBackground
                ),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("review_models_dialog_close")
            ) {
                Text("Entendido", fontWeight = FontWeight.SemiBold)
            }
        }
    )
}

@Composable
private fun ModelInfoItem(model: OcrModelInfo, installed: Boolean) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(DarkSurfaceVariant)
            .border(1.dp, if (installed) AccentGreen.copy(alpha = 0.4f) else DarkBorder, RoundedCornerShape(10.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            text = model.name,
            color = TextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = "${model.engine} · ${model.approxSizeMb} MB · ${model.license}",
            color = TextSecondary,
            fontSize = 11.sp
        )
        Text(
            text = "Fraktur: ${if (model.supportsFraktur) "Sí" else "No"} · Manuscrito (HTR): ${if (model.supportsHandwriting) "Sí" else "No"}",
            color = if (model.supportsFraktur || model.supportsHandwriting) ElectricCyan else AccentAmber,
            fontSize = 11.sp
        )
        if (model.compatibilityNote.isNotBlank()) {
            Text(text = model.compatibilityNote, color = TextSecondary, fontSize = 11.sp)
        }
        if (!installed && model.installInstructions.isNotBlank()) {
            Text(text = model.installInstructions, color = TextTertiary, fontSize = 10.sp)
        }
    }
}

private fun buildHighlightedText(
    text: String,
    doubtfulTokens: List<com.example.data.pdf.DoubtfulToken>
): AnnotatedString {
    if (doubtfulTokens.isEmpty()) return AnnotatedString(text)
    val sorted = doubtfulTokens.sortedBy { it.startIndex }
    return buildAnnotatedString {
        var cursor = 0
        for (tok in sorted) {
            val start = tok.startIndex.coerceIn(cursor, text.length)
            val end = tok.endIndex.coerceIn(start, text.length)
            if (start > cursor) {
                append(text.substring(cursor, start))
            }
            if (end > start) {
                withStyle(
                    SpanStyle(
                        background = LowConfidenceHighlight,
                        color = AccentAmber,
                        fontWeight = FontWeight.Medium
                    )
                ) {
                    append(text.substring(start, end))
                }
            }
            cursor = end
        }
        if (cursor < text.length) {
            append(text.substring(cursor))
        }
    }
}

private fun renderPdfPageBitmap(filePath: String, pageNumber: Int): Bitmap? {
    return try {
        val file = File(filePath)
        if (!file.exists() || !file.canRead()) return null
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
            PdfRenderer(fd).use { renderer ->
                val pageIdx = (pageNumber - 1).coerceIn(0, (renderer.pageCount - 1).coerceAtLeast(0))
                if (renderer.pageCount <= 0) return null
                renderer.openPage(pageIdx).use { page ->
                    val maxDim = 1280f
                    val scale = (maxDim / maxOf(page.width, page.height).toFloat()).coerceIn(1f, 2f)
                    val w = (page.width * scale).roundToInt().coerceAtLeast(1)
                    val h = (page.height * scale).roundToInt().coerceAtLeast(1)
                    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    val canvas = Canvas(bmp)
                    canvas.drawColor(AndroidColor.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bmp
                }
            }
        }
    } catch (_: Exception) {
        null
    }
}
