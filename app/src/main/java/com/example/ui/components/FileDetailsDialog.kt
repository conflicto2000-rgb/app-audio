package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.DarkBorder
import com.example.ui.theme.DarkBorderSubtle
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.DarkSurfaceElevated
import com.example.ui.theme.DarkSurfaceVariant
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricCyanSubtle
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ContentDetailItem(
    val title: String,
    val authorOrArtist: String,
    val album: String? = null,
    val contentType: String, // "PDF", "AUDIOBOOK", "MUSIC"
    val durationMs: Long? = null,
    val totalPages: Int? = null,
    val fileSizeBytes: Long = 0L,
    val pathOrUri: String,
    val dateAdded: Long = 0L,
    val isAccessible: Boolean = true
)

@Composable
fun FileDetailsDialog(
    item: ContentDetailItem,
    onReclassifyClick: (() -> Unit)? = null,
    onDeleteFromCatalogClick: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val dateFormat = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())

    val sizeFormatted = when {
        item.fileSizeBytes >= 1024 * 1024 * 1024 -> String.format(Locale.getDefault(), "%.2f GB", item.fileSizeBytes / (1024.0 * 1024.0 * 1024.0))
        item.fileSizeBytes >= 1024 * 1024 -> String.format(Locale.getDefault(), "%.2f MB", item.fileSizeBytes / (1024.0 * 1024.0))
        item.fileSizeBytes >= 1024 -> String.format(Locale.getDefault(), "%.1f KB", item.fileSizeBytes / 1024.0)
        item.fileSizeBytes > 0 -> "${item.fileSizeBytes} B"
        else -> "Tamaño desconocido"
    }

    val typeLabel = when (item.contentType) {
        "PDF" -> "Libro Digital (PDF)"
        "AUDIOBOOK" -> "Audiolibro Local"
        else -> "Canción (Música Local)"
    }

    val typeColor = when (item.contentType) {
        "PDF" -> ElectricCyan
        "AUDIOBOOK" -> Color(0xFFF59E0B) // Amber
        else -> Color(0xFF38BDF8) // Sky
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DarkSurface,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(typeColor.copy(alpha = 0.15f))
                        .border(1.dp, typeColor, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    val icon = when (item.contentType) {
                        "PDF" -> Icons.Default.PictureAsPdf
                        "AUDIOBOOK" -> Icons.Default.Headphones
                        else -> Icons.Default.Audiotrack
                    }
                    Icon(imageVector = icon, contentDescription = null, tint = typeColor, modifier = Modifier.size(20.dp))
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "Detalles del Contenido",
                        color = TextPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = typeLabel,
                        color = typeColor,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Card with metadata details
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = DarkSurfaceElevated),
                    border = androidx.compose.foundation.BorderStroke(1.dp, DarkBorder)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = item.title,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = item.authorOrArtist,
                            color = ElectricCyan,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!item.album.isNullOrBlank()) {
                            Text(
                                text = "Álbum: ${item.album}",
                                color = TextSecondary,
                                fontSize = 12.sp
                            )
                        }

                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 10.dp),
                            color = DarkBorderSubtle,
                            thickness = 0.5.dp
                        )

                        // Specs Grid
                        if (item.durationMs != null && item.durationMs > 0) {
                            val totalSec = item.durationMs / 1000
                            val hrs = totalSec / 3600
                            val mins = (totalSec % 3600) / 60
                            val secs = totalSec % 60
                            val durationFormatted = if (hrs > 0) {
                                String.format(Locale.getDefault(), "%dh %02dm %02ds", hrs, mins, secs)
                            } else {
                                String.format(Locale.getDefault(), "%02d:%02d", mins, secs)
                            }
                            DetailRow(label = "Duración", value = durationFormatted)
                        }

                        if (item.totalPages != null && item.totalPages > 0) {
                            DetailRow(label = "Páginas", value = "${item.totalPages} páginas")
                        }

                        DetailRow(label = "Tamaño", value = sizeFormatted)

                        if (item.dateAdded > 0) {
                            DetailRow(label = "Descubierto", value = dateFormat.format(Date(item.dateAdded)))
                        }

                        DetailRow(label = "Ruta", value = item.pathOrUri, isMonospace = true)

                        // Availability indicator
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (item.isAccessible) Icons.Default.CheckCircle else Icons.Default.Warning,
                                contentDescription = null,
                                tint = if (item.isAccessible) Color(0xFF10B981) else Color(0xFFEF4444),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (item.isAccessible) "Archivo disponible en dispositivo" else "No accesible (archivo movido o SD extraída)",
                                color = if (item.isAccessible) Color(0xFF10B981) else Color(0xFFEF4444),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Actions row
                if (onReclassifyClick != null && item.contentType != "PDF") {
                    val targetType = if (item.contentType == "AUDIOBOOK") "Música" else "Audiolibro"
                    OutlinedButton(
                        onClick = onReclassifyClick,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = ElectricCyan),
                        border = androidx.compose.foundation.BorderStroke(1.dp, ElectricCyan)
                    ) {
                        Icon(imageVector = Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Reclasificar como $targetType", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }

                if (onDeleteFromCatalogClick != null) {
                    TextButton(
                        onClick = onDeleteFromCatalogClick,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(imageVector = Icons.Default.Delete, contentDescription = null, tint = Color(0xFFEF4444), modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            "Eliminar del catálogo (conserva el archivo original)",
                            color = Color(0xFFEF4444),
                            fontSize = 12.sp
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cerrar", color = ElectricCyan, fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
private fun DetailRow(label: String, value: String, isMonospace: Boolean = false) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            color = TextSecondary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.width(80.dp)
        )
        Text(
            text = value,
            color = TextPrimary,
            fontSize = if (isMonospace) 11.sp else 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = if (isMonospace) 2 else 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
            textAlign = androidx.compose.ui.text.style.TextAlign.End
        )
    }
}
