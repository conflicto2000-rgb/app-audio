package com.example.ui.screens.lens

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Settings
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.data.pdf.HistoricalOrthographyNormalizer
import com.example.data.pdf.ImagePreprocessor
import com.example.data.pdf.OcrLanguage
import com.example.data.pdf.OcrPageResult
import com.example.data.pdf.OcrProcessor
import com.example.data.pdf.PreprocessingMode
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.DarkBorder
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

private const val CAMERA_CACHE_DIR = "camera_captures"
private const val STALE_CAPTURE_AGE_MS = 60L * 60L * 1000L
private const val MAX_IMAGE_DIMENSION_PX = 2048

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LensReaderScreen(
    selectedLanguage: OcrLanguage,
    selectedMode: PreprocessingMode,
    onLanguageChange: (OcrLanguage) -> Unit,
    onModeChange: (PreprocessingMode) -> Unit,
    onBackClick: () -> Unit,
    onSendToPlayer: (title: String, paragraphs: List<String>, imagePath: String?) -> Unit,
    onSamplePlayText: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var pendingCameraFilePath by rememberSaveable { mutableStateOf<String?>(null) }
    var isCameraLaunching by remember { mutableStateOf(false) }
    var isProcessing by remember { mutableStateOf(false) }

    var pendingPreviewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var pendingPreviewSource by remember { mutableStateOf<String?>(null) }

    var currentBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var currentImagePath by remember { mutableStateOf<String?>(null) }
    var ocrResult by remember { mutableStateOf<OcrPageResult?>(null) }
    var originalRecognizedParagraphs by remember { mutableStateOf<List<String>>(emptyList()) }
    var recognizedParagraphs by remember { mutableStateOf<List<String>>(emptyList()) }
    var documentTitle by remember { mutableStateOf("Captura Lens") }

    var editingIndex by remember { mutableStateOf<Int?>(null) }
    var editParagraphText by remember { mutableStateOf("") }
    var isArchaicNormalized by remember { mutableStateOf(false) }
    var langMenuExpanded by remember { mutableStateOf(false) }

    var statusMessage by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showPermissionDeniedCard by remember { mutableStateOf(false) }

    // Clean up stale temporary camera capture files left over from interrupted sessions
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            cleanupStaleCameraCaptures(
                cacheDir = context.cacheDir,
                activeFilePath = pendingCameraFilePath
            )
        }
    }

    fun copyTextToClipboard(label: String, text: String) {
        if (text.isBlank()) {
            statusMessage = "No hay texto para copiar."
            return
        }
        try {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            if (clipboard == null) {
                errorMessage = "No se pudo acceder al portapapeles."
                return
            }
            clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
            errorMessage = null
            statusMessage = "Texto copiado al portapapeles."
        } catch (e: Exception) {
            errorMessage = "Error al copiar el texto: ${e.localizedMessage ?: "error desconocido"}."
        }
    }

    fun runOcrOnBitmap(
        bitmap: Bitmap,
        sourceLabel: String,
        clearPendingPreview: Boolean = true
    ) {
        if (isProcessing) return
        scope.launch {
            isProcessing = true
            errorMessage = null
            statusMessage = null
            if (clearPendingPreview) {
                pendingPreviewBitmap = null
                pendingPreviewSource = null
            }
            currentBitmap = bitmap
            try {
                val savedPath = withContext(Dispatchers.IO) {
                    saveBitmapLocally(context, bitmap)
                }
                if (savedPath != null) {
                    currentImagePath = savedPath
                }

                val result = withContext(Dispatchers.Default) {
                    OcrProcessor().recognizeBitmapAdaptive(
                        rawBitmap = bitmap,
                        language = selectedLanguage,
                        forcedPreprocessing = selectedMode,
                        pageNumber = 1
                    )
                }
                ocrResult = result
                originalRecognizedParagraphs = result.paragraphs
                recognizedParagraphs = result.paragraphs
                isArchaicNormalized = false
                documentTitle = "Captura Lens (${selectedLanguage.displayName})"

                if (result.paragraphs.isEmpty()) {
                    statusMessage = "No se detectó texto legible en la imagen ($sourceLabel). Prueba a mejorar la iluminación o cambiar el filtro."
                } else {
                    statusMessage = "Texto reconocido correctamente (${result.paragraphs.size} bloques)."
                }
            } catch (e: OutOfMemoryError) {
                errorMessage = "Memoria insuficiente para procesar la imagen. Intenta con una foto más pequeña."
            } catch (e: Exception) {
                errorMessage = "No se pudo reconocer el texto: ${e.localizedMessage ?: "error inesperado"}."
            } finally {
                isProcessing = false
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        isCameraLaunching = false
        val capturedPath = pendingCameraFilePath
        pendingCameraFilePath = null

        if (!success || capturedPath.isNullOrBlank()) {
            deleteTempFileSafely(capturedPath)
            statusMessage = "Captura cancelada."
            return@rememberLauncherForActivityResult
        }

        scope.launch {
            isProcessing = true
            errorMessage = null
            statusMessage = null
            try {
                val bitmap = withContext(Dispatchers.IO) {
                    try {
                        loadAndScaleBitmapFromFile(capturedPath)
                    } finally {
                        deleteTempFileSafely(capturedPath)
                    }
                }
                if (bitmap != null) {
                    pendingPreviewBitmap = bitmap
                    pendingPreviewSource = "Cámara"
                    statusMessage = "Revisa la foto y pulsa «Confirmar y escanear»."
                } else {
                    errorMessage = "No se pudo leer la fotografía capturada. Inténtalo de nuevo."
                }
            } catch (e: OutOfMemoryError) {
                deleteTempFileSafely(capturedPath)
                errorMessage = "Memoria insuficiente para abrir la fotografía."
            } catch (e: Exception) {
                deleteTempFileSafely(capturedPath)
                errorMessage = "Error al cargar la fotografía: ${e.localizedMessage ?: "error inesperado"}."
            } finally {
                isProcessing = false
            }
        }
    }

    fun launchSystemCamera() {
        if (isCameraLaunching || isProcessing) return
        var tempFile: File? = null
        try {
            errorMessage = null
            statusMessage = null
            showPermissionDeniedCard = false

            val capturesDir = File(context.cacheDir, CAMERA_CACHE_DIR).apply {
                if (!exists()) mkdirs()
            }
            tempFile = File.createTempFile("lens_capture_", ".jpg", capturesDir)
            val photoUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                tempFile
            )
            pendingCameraFilePath = tempFile.absolutePath
            isCameraLaunching = true
            cameraLauncher.launch(photoUri)
        } catch (e: ActivityNotFoundException) {
            isCameraLaunching = false
            pendingCameraFilePath = null
            deleteTempFileSafely(tempFile?.absolutePath)
            errorMessage = "No se encontró una aplicación de cámara en el dispositivo. Puedes elegir una imagen de la galería."
        } catch (e: SecurityException) {
            isCameraLaunching = false
            pendingCameraFilePath = null
            deleteTempFileSafely(tempFile?.absolutePath)
            showPermissionDeniedCard = true
            errorMessage = "Permiso de cámara denegado por el sistema."
        } catch (e: IllegalArgumentException) {
            isCameraLaunching = false
            pendingCameraFilePath = null
            deleteTempFileSafely(tempFile?.absolutePath)
            errorMessage = "No se pudo preparar el archivo temporal de la foto."
        } catch (e: Exception) {
            isCameraLaunching = false
            pendingCameraFilePath = null
            deleteTempFileSafely(tempFile?.absolutePath)
            errorMessage = "No se pudo iniciar la cámara: ${e.localizedMessage ?: "error inesperado"}."
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            showPermissionDeniedCard = false
            errorMessage = null
            launchSystemCamera()
        } else {
            showPermissionDeniedCard = true
            errorMessage = null
            statusMessage = null
        }
    }

    fun requestCameraAndCapture() {
        if (isCameraLaunching || isProcessing) return
        val hasPermission = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED

        if (hasPermission) {
            launchSystemCamera()
        } else {
            try {
                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
            } catch (e: Exception) {
                showPermissionDeniedCard = true
                errorMessage = "No se pudo solicitar el permiso de cámara: ${e.localizedMessage ?: "error inesperado"}."
            }
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri == null) {
            statusMessage = "Selección cancelada."
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            isProcessing = true
            errorMessage = null
            statusMessage = null
            try {
                val bitmap = withContext(Dispatchers.IO) {
                    loadAndScaleBitmapFromUri(context, uri)
                }
                if (bitmap != null) {
                    pendingPreviewBitmap = bitmap
                    pendingPreviewSource = "Galería"
                    statusMessage = "Revisa la imagen y pulsa «Confirmar y escanear»."
                } else {
                    errorMessage = "No se pudo cargar la imagen seleccionada. Prueba con otro archivo."
                }
            } catch (e: OutOfMemoryError) {
                errorMessage = "Memoria insuficiente para abrir la imagen seleccionada."
            } catch (e: Exception) {
                errorMessage = "Error al leer la imagen: ${e.localizedMessage ?: "error inesperado"}."
            } finally {
                isProcessing = false
            }
        }
    }

    val controlsEnabled = !isProcessing && !isCameraLaunching

    Scaffold(
        containerColor = DarkBackground,
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Lens Reader",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            color = ElectricCyan.copy(alpha = 0.15f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "OCR",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = ElectricCyan,
                                    fontWeight = FontWeight.Bold
                                ),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Volver",
                            tint = TextPrimary
                        )
                    }
                },
                actions = {
                    Box {
                        TextButton(
                            onClick = { langMenuExpanded = true },
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(
                                text = selectedLanguage.displayName.take(10),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = ElectricCyan,
                                    fontWeight = FontWeight.Bold
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        DropdownMenu(
                            expanded = langMenuExpanded,
                            onDismissRequest = { langMenuExpanded = false },
                            modifier = Modifier.background(DarkSurface)
                        ) {
                            OcrLanguage.values().forEach { lang ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = lang.displayName,
                                            color = if (lang == selectedLanguage) ElectricCyan else TextPrimary
                                        )
                                    },
                                    onClick = {
                                        onLanguageChange(lang)
                                        langMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = DarkBackground)
            )
        },
        bottomBar = {
            if (recognizedParagraphs.isNotEmpty() && pendingPreviewBitmap == null) {
                Surface(
                    color = DarkSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, DarkBorder)
                        .navigationBarsPadding()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${recognizedParagraphs.size} párrafos listos",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = TextPrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            )
                            Text(
                                text = "Escuchar con voz IA o editar",
                                style = MaterialTheme.typography.labelSmall.copy(color = TextSecondary)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                onSendToPlayer(documentTitle, recognizedParagraphs, currentImagePath)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ElectricCyan,
                                contentColor = Color.Black
                            ),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("lens_send_to_player_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Headphones,
                                contentDescription = "Enviar al reproductor de audiolibro",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Escuchar",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(DarkBackground),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Capture Buttons (Camera & Gallery)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { requestCameraAndCapture() },
                        enabled = controlsEnabled,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ElectricCyan,
                            contentColor = Color.Black
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("lens_take_photo_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.CameraAlt,
                            contentDescription = "Tomar foto",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = "Tomar Foto", fontWeight = FontWeight.Bold)
                    }

                    OutlinedButton(
                        onClick = {
                            if (!controlsEnabled) return@OutlinedButton
                            try {
                                errorMessage = null
                                statusMessage = null
                                galleryLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            } catch (e: ActivityNotFoundException) {
                                errorMessage = "No se encontró una galería o selector de imágenes disponible."
                            } catch (e: Exception) {
                                errorMessage = "No se pudo abrir la galería: ${e.localizedMessage ?: "error inesperado"}."
                            }
                        },
                        enabled = controlsEnabled,
                        shape = RoundedCornerShape(12.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, DarkBorder),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("lens_pick_gallery_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.PhotoLibrary,
                            contentDescription = "Elegir de galería",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = "Galería", fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            // 2. Runtime Permission Denied Card
            if (showPermissionDeniedCard) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF2B2111)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, Color(0xFFF59E0B).copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Warning,
                                        contentDescription = "Permiso de cámara requerido",
                                        tint = Color(0xFFF59E0B),
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Permiso de cámara necesario",
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            color = Color(0xFFFCD34D),
                                            fontWeight = FontWeight.Bold
                                        )
                                    )
                                }
                                IconButton(
                                    onClick = { showPermissionDeniedCard = false }
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Cerrar aviso de permiso",
                                        tint = TextSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Text(
                                text = "Para fotografiar páginas y reconocer texto en español necesitas conceder acceso a la cámara. Puedes volver a intentarlo, abrir los ajustes de la app o seleccionar una imagen desde la galería.",
                                style = MaterialTheme.typography.bodySmall.copy(color = TextPrimary)
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        showPermissionDeniedCard = false
                                        requestCameraAndCapture()
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = ElectricCyan,
                                        contentColor = Color.Black
                                    ),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("lens_retry_permission_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Refresh,
                                        contentDescription = "Reintentar permiso",
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(text = "Reintentar", fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = {
                                        try {
                                            val settingsIntent = Intent(
                                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                                Uri.fromParts("package", context.packageName, null)
                                            )
                                            context.startActivity(settingsIntent)
                                        } catch (e: Exception) {
                                            errorMessage = "No se pudieron abrir los ajustes de la aplicación."
                                        }
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, DarkBorder),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("lens_open_settings_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Settings,
                                        contentDescription = "Abrir ajustes",
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(text = "Ajustes", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
            }

            // 3. Error / Status Banners
            errorMessage?.let { message ->
                item {
                    Surface(
                        color = Color(0xFF33181A),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, Color(0xFFEF4444).copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = "Error",
                                tint = Color(0xFFEF4444),
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = message,
                                style = MaterialTheme.typography.bodySmall.copy(color = Color(0xFFFCA5A5)),
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { errorMessage = null }) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Cerrar error",
                                    tint = Color(0xFFFCA5A5),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            statusMessage?.let { message ->
                item {
                    Surface(
                        color = ElectricCyan.copy(alpha = 0.1f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, ElectricCyan.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Check,
                                contentDescription = "Información",
                                tint = ElectricCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = message,
                                style = MaterialTheme.typography.bodySmall.copy(color = TextPrimary),
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { statusMessage = null }) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Cerrar mensaje",
                                    tint = TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            // 4. Preprocessing Filter Selector
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Filtro de imagen para OCR:",
                        style = MaterialTheme.typography.labelSmall.copy(color = TextSecondary)
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(PreprocessingMode.values().toList()) { mode ->
                            FilterChip(
                                selected = mode == selectedMode,
                                onClick = { onModeChange(mode) },
                                enabled = controlsEnabled,
                                label = {
                                    Text(
                                        text = mode.displayName,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = ElectricCyan.copy(alpha = 0.2f),
                                    selectedLabelColor = ElectricCyan,
                                    containerColor = DarkSurface,
                                    labelColor = TextSecondary
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = controlsEnabled,
                                    selected = mode == selectedMode,
                                    borderColor = DarkBorder,
                                    selectedBorderColor = ElectricCyan
                                )
                            )
                        }
                    }
                }
            }

            // 5. Pending Capture / Selection Preview Card (Confirm or Cancel before OCR)
            val previewBmp = pendingPreviewBitmap
            if (previewBmp != null && !isProcessing) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = DarkSurface),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, ElectricCyan.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Vista previa (${pendingPreviewSource ?: "Imagen"})",
                                    style = MaterialTheme.typography.titleSmall.copy(
                                        color = TextPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                                Text(
                                    text = selectedLanguage.displayName,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = ElectricCyan,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(220.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color.Black)
                            ) {
                                Image(
                                    bitmap = previewBmp.asImageBitmap(),
                                    contentDescription = "Vista previa de la imagen capturada",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize()
                                )

                                IconButton(
                                    onClick = {
                                        try {
                                            pendingPreviewBitmap = ImagePreprocessor.rotateBitmap(previewBmp, 90f)
                                        } catch (e: Exception) {
                                            errorMessage = "No se pudo rotar la imagen."
                                        }
                                    },
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(6.dp)
                                        .background(Color.Black.copy(alpha = 0.65f), CircleShape)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.RotateRight,
                                        contentDescription = "Rotar imagen 90 grados",
                                        tint = ElectricCyan,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        pendingPreviewBitmap = null
                                        pendingPreviewSource = null
                                        statusMessage = "Imagen descartada."
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, DarkBorder),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("lens_cancel_preview_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Cancelar",
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(text = "Cancelar", fontWeight = FontWeight.SemiBold)
                                }

                                Button(
                                    onClick = {
                                        val source = pendingPreviewSource ?: "Imagen"
                                        runOcrOnBitmap(
                                            bitmap = previewBmp,
                                            sourceLabel = source,
                                            clearPendingPreview = true
                                        )
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = ElectricCyan,
                                        contentColor = Color.Black
                                    ),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1.3f)
                                        .heightIn(min = 48.dp)
                                        .testTag("lens_confirm_ocr_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Confirmar y escanear",
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(text = "Confirmar y escanear", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            // 6. Active Processed Image Preview & Reprocess Bar
            val activeBmp = currentBitmap
            if (activeBmp != null && pendingPreviewBitmap == null) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = DarkSurface),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, DarkBorder, RoundedCornerShape(14.dp))
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(190.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color.Black)
                            ) {
                                Image(
                                    bitmap = activeBmp.asImageBitmap(),
                                    contentDescription = "Imagen capturada para OCR",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize()
                                )

                                IconButton(
                                    onClick = {
                                        if (!controlsEnabled) return@IconButton
                                        try {
                                            val rotated = ImagePreprocessor.rotateBitmap(activeBmp, 90f)
                                            currentBitmap = rotated
                                        } catch (e: Exception) {
                                            errorMessage = "No se pudo rotar la imagen."
                                        }
                                    },
                                    enabled = controlsEnabled,
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(6.dp)
                                        .background(Color.Black.copy(alpha = 0.65f), CircleShape)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.RotateRight,
                                        contentDescription = "Rotar 90 grados",
                                        tint = ElectricCyan,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        runOcrOnBitmap(
                                            bitmap = activeBmp,
                                            sourceLabel = "Re-proceso",
                                            clearPendingPreview = false
                                        )
                                    },
                                    enabled = controlsEnabled,
                                    shape = RoundedCornerShape(10.dp),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, ElectricCyan),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = ElectricCyan),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("lens_reprocess_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Refresh,
                                        contentDescription = "Re-procesar",
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(text = "Re-procesar con este filtro")
                                }
                            }
                        }
                    }
                }
            }

            // 7. Loading Indicator
            if (isProcessing) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = DarkSurface),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            CircularProgressIndicator(
                                color = ElectricCyan,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = "Analizando texto en ${selectedLanguage.displayName}...",
                                style = MaterialTheme.typography.bodyMedium.copy(color = TextPrimary)
                            )
                        }
                    }
                }
            }

            // 8. OCR Quality Banner, Normalize Toggle & Copy All
            ocrResult?.let { result ->
                if (!isProcessing) {
                    val qualityPct = (result.qualityScore * 100).toInt()
                    val isLowQuality = result.qualityScore < 0.50f
                    item {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = if (isLowQuality) Color(0xFF332611) else DarkSurface
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    1.dp,
                                    if (isLowQuality) Color(0xFFF59E0B) else ElectricCyan.copy(alpha = 0.4f),
                                    RoundedCornerShape(12.dp)
                                )
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (isLowQuality) {
                                            Icon(
                                                imageVector = Icons.Default.Warning,
                                                contentDescription = "Calidad baja",
                                                tint = Color(0xFFF59E0B),
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                        }
                                        Text(
                                            text = "Calidad OCR: $qualityPct% • ${result.preprocessingUsed.displayName}",
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                color = if (isLowQuality) Color(0xFFF59E0B) else ElectricCyan,
                                                fontWeight = FontWeight.Bold
                                            )
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    FilterChip(
                                        selected = isArchaicNormalized,
                                        onClick = {
                                            val newState = !isArchaicNormalized
                                            isArchaicNormalized = newState
                                            recognizedParagraphs = if (newState) {
                                                originalRecognizedParagraphs.map { p ->
                                                    HistoricalOrthographyNormalizer.normalizeForNarration(p, selectedLanguage)
                                                }
                                            } else {
                                                originalRecognizedParagraphs
                                            }
                                        },
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Default.AutoFixHigh,
                                                contentDescription = null,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = "Normalizar clásica",
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = ElectricCyan.copy(alpha = 0.25f),
                                            selectedLabelColor = ElectricCyan,
                                            containerColor = DarkBackground,
                                            labelColor = TextSecondary
                                        ),
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    )

                                    if (recognizedParagraphs.isNotEmpty()) {
                                        OutlinedButton(
                                            onClick = {
                                                copyTextToClipboard(
                                                    label = documentTitle,
                                                    text = recognizedParagraphs.joinToString("\n\n")
                                                )
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            border = androidx.compose.foundation.BorderStroke(1.dp, DarkBorder),
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("lens_copy_all_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.ContentCopy,
                                                contentDescription = "Copiar todo el texto",
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "Copiar todo",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 9. Extracted Editable Paragraphs
            if (recognizedParagraphs.isNotEmpty() && !isProcessing) {
                itemsIndexed(recognizedParagraphs) { index, paragraph ->
                    val annotatedText = remember(paragraph) {
                        buildAnnotatedString {
                            val words = paragraph.split(" ")
                            words.forEachIndexed { wIdx, word ->
                                val clean = word.filter { it.isLetter() }
                                val isSuspicious = clean.length > 3 && !clean.any { it in "aeiouáéíóúAEIOUÁÉÍÓÚ" }
                                if (isSuspicious) {
                                    withStyle(
                                        SpanStyle(
                                            color = Color(0xFFF59E0B),
                                            fontWeight = FontWeight.Medium
                                        )
                                    ) {
                                        append(word)
                                    }
                                } else {
                                    append(word)
                                }
                                if (wIdx < words.lastIndex) append(" ")
                            }
                        }
                    }

                    Card(
                        colors = CardDefaults.cardColors(containerColor = DarkSurface),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, DarkBorder, RoundedCornerShape(12.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Bloque #${index + 1}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = ElectricCyan,
                                        fontWeight = FontWeight.Bold
                                    )
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = {
                                            copyTextToClipboard(
                                                label = "Bloque ${index + 1}",
                                                text = paragraph
                                            )
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ContentCopy,
                                            contentDescription = "Copiar párrafo ${index + 1}",
                                            tint = TextSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onSamplePlayText(paragraph) }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Headphones,
                                            contentDescription = "Escuchar párrafo ${index + 1}",
                                            tint = ElectricCyan,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            editingIndex = index
                                            editParagraphText = paragraph
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Edit,
                                            contentDescription = "Editar párrafo ${index + 1}",
                                            tint = TextSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                            Text(
                                text = annotatedText,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    color = TextPrimary,
                                    lineHeight = 22.sp
                                )
                            )
                        }
                    }
                }
            } else if (currentBitmap == null && pendingPreviewBitmap == null && !isProcessing && !showPermissionDeniedCard) {
                // Empty state prompt
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CameraAlt,
                                contentDescription = "Escanear página",
                                tint = ElectricCyan.copy(alpha = 0.7f),
                                modifier = Modifier.size(56.dp)
                            )
                            Text(
                                text = "Escanea cualquier página física",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            )
                            Text(
                                text = "Toma una foto o elige una imagen de tu galería. Revisa la vista previa, reconoce texto en español y escúchalo con voz o cópialo al instante.",
                                style = MaterialTheme.typography.bodySmall.copy(color = TextSecondary),
                                modifier = Modifier.padding(horizontal = 24.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    // Edit Paragraph Dialog
    val editIdx = editingIndex
    if (editIdx != null) {
        AlertDialog(
            onDismissRequest = { editingIndex = null },
            containerColor = DarkSurface,
            title = {
                Text(
                    text = "Corregir párrafo #${editIdx + 1}",
                    style = MaterialTheme.typography.titleMedium.copy(
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                )
            },
            text = {
                OutlinedTextField(
                    value = editParagraphText,
                    onValueChange = { editParagraphText = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp),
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
                        val updated = recognizedParagraphs.toMutableList()
                        if (editIdx in updated.indices) {
                            updated[editIdx] = editParagraphText
                            recognizedParagraphs = updated
                        }
                        val updatedOriginal = originalRecognizedParagraphs.toMutableList()
                        if (editIdx in updatedOriginal.indices) {
                            updatedOriginal[editIdx] = editParagraphText
                            originalRecognizedParagraphs = updatedOriginal
                        }
                        editingIndex = null
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricCyan,
                        contentColor = Color.Black
                    ),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Guardar cambios",
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Guardar")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { editingIndex = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancelar", color = TextSecondary)
                }
            }
        )
    }
}

private fun cleanupStaleCameraCaptures(cacheDir: File, activeFilePath: String?) {
    try {
        val dir = File(cacheDir, CAMERA_CACHE_DIR)
        if (!dir.exists() || !dir.isDirectory) return
        val now = System.currentTimeMillis()
        dir.listFiles()?.forEach { file ->
            val isStale = (now - file.lastModified()) > STALE_CAPTURE_AGE_MS
            val isNotActive = file.absolutePath != activeFilePath
            if (isStale && isNotActive) {
                runCatching { file.delete() }
            }
        }
    } catch (_: Exception) {
        // Non-fatal cache cleanup error
    }
}

private fun deleteTempFileSafely(path: String?) {
    if (path.isNullOrBlank()) return
    runCatching {
        val file = File(path)
        if (file.exists()) {
            file.delete()
        }
    }
}

private fun calculateInSampleSize(rawWidth: Int, rawHeight: Int, maxDim: Int): Int {
    var sampleSize = 1
    while (rawWidth / sampleSize > maxDim || rawHeight / sampleSize > maxDim) {
        sampleSize *= 2
    }
    return sampleSize
}

private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
    val matrix = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
        ExifInterface.ORIENTATION_TRANSPOSE -> {
            matrix.postRotate(90f)
            matrix.postScale(-1f, 1f)
        }
        ExifInterface.ORIENTATION_TRANSVERSE -> {
            matrix.postRotate(270f)
            matrix.postScale(-1f, 1f)
        }
        else -> return bitmap
    }
    return try {
        val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (rotated != bitmap) {
            bitmap.recycle()
        }
        rotated
    } catch (_: OutOfMemoryError) {
        bitmap
    }
}

private fun loadAndScaleBitmapFromFile(filePath: String): Bitmap? {
    return try {
        val file = File(filePath)
        if (!file.exists() || file.length() == 0L) return null

        val orientation = try {
            ExifInterface(filePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(filePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val opts = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, MAX_IMAGE_DIMENSION_PX)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeFile(filePath, opts) ?: return null
        applyExifOrientation(decoded, orientation)
    } catch (_: OutOfMemoryError) {
        null
    } catch (_: Exception) {
        null
    }
}

private fun loadAndScaleBitmapFromUri(context: Context, uri: Uri): Bitmap? {
    return try {
        val orientation = try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val opts = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, MAX_IMAGE_DIMENSION_PX)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, opts)
        } ?: return null
        applyExifOrientation(decoded, orientation)
    } catch (_: OutOfMemoryError) {
        null
    } catch (_: Exception) {
        null
    }
}

private fun saveBitmapLocally(context: Context, bitmap: Bitmap): String? {
    return try {
        val file = File(context.filesDir, "lens_ocr_${System.currentTimeMillis()}.jpg")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
        }
        file.absolutePath
    } catch (_: Exception) {
        null
    }
}
