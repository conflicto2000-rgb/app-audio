package com.example.ui.screens.pdf.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ReadingSyncMode
import com.example.ui.theme.DarkBackground
import com.example.ui.theme.DarkBorderSubtle
import com.example.ui.theme.DarkSurface
import com.example.ui.theme.DarkSurfaceVariant
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ElectricCyanSubtle
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import kotlin.math.roundToInt

@Composable
fun VerticalPageSidebar(
    currentPage: Int,
    totalPages: Int,
    syncMode: ReadingSyncMode,
    isVisible: Boolean,
    onPageSelected: (Int) -> Unit,
    onOpenSyncDialog: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = isVisible,
        enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
        exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut(),
        modifier = modifier
    ) {
        var isDragging by remember { mutableStateOf(false) }
        var scrubbedPage by remember { mutableIntStateOf(currentPage) }
        var trackHeightPx by remember { mutableFloatStateOf(1f) }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(end = 6.dp)
        ) {
            // Drag Preview Tooltip Bubble (floating left of the bar)
            if (isDragging) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = DarkSurface,
                    border = androidx.compose.foundation.BorderStroke(1.5.dp, ElectricCyan),
                    shadowElevation = 8.dp,
                    modifier = Modifier.padding(end = 8.dp)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "Ir a Pág. $scrubbedPage",
                            color = ElectricCyan,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "de $totalPages",
                            color = TextSecondary,
                            fontSize = 10.sp
                        )
                    }
                }
            }

            // Elegant Futuristic Capsule Bar
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = DarkSurface.copy(alpha = 0.90f),
                border = androidx.compose.foundation.BorderStroke(1.dp, DarkBorderSubtle),
                shadowElevation = 10.dp,
                modifier = Modifier
                    .width(48.dp)
                    .clip(RoundedCornerShape(26.dp))
                    .testTag("vertical_page_sidebar")
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.padding(vertical = 6.dp)
                ) {
                    // Previous Page Button
                    IconButton(
                        onClick = {
                            if (currentPage > 1) {
                                onPageSelected(currentPage - 1)
                            }
                        },
                        enabled = currentPage > 1,
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("vertical_prev_page_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.KeyboardArrowUp,
                            contentDescription = "Página anterior",
                            tint = if (currentPage > 1) ElectricCyan else TextTertiary,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    // Page Indicator Text
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(vertical = 4.dp)
                    ) {
                        Text(
                            text = "$currentPage",
                            color = ElectricCyan,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            textAlign = TextAlign.Center
                        )
                        Box(
                            modifier = Modifier
                                .width(16.dp)
                                .height(1.dp)
                                .background(DarkBorderSubtle)
                                .padding(vertical = 2.dp)
                        )
                        Text(
                            text = "$totalPages",
                            color = TextTertiary,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center
                        )
                    }

                    // Vertical Draggable Scrubber Track
                    Box(
                        modifier = Modifier
                            .width(28.dp)
                            .height(180.dp)
                            .onGloballyPositioned { coordinates ->
                                trackHeightPx = coordinates.size.height.toFloat().coerceAtLeast(1f)
                            }
                            .pointerInput(totalPages) {
                                detectTapGestures { offset ->
                                    val fraction = (offset.y / trackHeightPx).coerceIn(0f, 1f)
                                    val target = (1 + fraction * (totalPages - 1)).roundToInt()
                                    onPageSelected(target)
                                }
                            }
                            .pointerInput(totalPages) {
                                detectDragGestures(
                                    onDragStart = { offset ->
                                        isDragging = true
                                        val fraction = (offset.y / trackHeightPx).coerceIn(0f, 1f)
                                        scrubbedPage = (1 + fraction * (totalPages - 1)).roundToInt().coerceIn(1, totalPages)
                                    },
                                    onDragEnd = {
                                        isDragging = false
                                        onPageSelected(scrubbedPage)
                                    },
                                    onDragCancel = {
                                        isDragging = false
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        val fraction = (change.position.y / trackHeightPx).coerceIn(0f, 1f)
                                        scrubbedPage = (1 + fraction * (totalPages - 1)).roundToInt().coerceIn(1, totalPages)
                                    }
                                )
                            },
                        contentAlignment = Alignment.TopCenter
                    ) {
                        // Background track line
                        Box(
                            modifier = Modifier
                                .width(4.dp)
                                .height(180.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(DarkSurfaceVariant)
                        )

                        // Filled active indicator
                        val activeFraction = if (totalPages > 1) {
                            (currentPage - 1).toFloat() / (totalPages - 1).toFloat()
                        } else 0f

                        Box(
                            modifier = Modifier
                                .width(4.dp)
                                .height((180 * activeFraction).dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(ElectricCyan)
                                .align(Alignment.TopCenter)
                        )

                        // Draggable Thumb knob
                        val displayPage = if (isDragging) scrubbedPage else currentPage
                        val thumbFraction = if (totalPages > 1) {
                            (displayPage - 1).toFloat() / (totalPages - 1).toFloat()
                        } else 0f
                        val thumbOffsetY = (180 - 18) * thumbFraction

                        Box(
                            modifier = Modifier
                                .offset { IntOffset(0, (thumbOffsetY * density).roundToInt()) }
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(if (isDragging) ElectricCyan else Color.White)
                                .border(2.dp, ElectricCyan, CircleShape)
                                .shadow(4.dp, CircleShape)
                        )
                    }

                    // Next Page Button
                    IconButton(
                        onClick = {
                            if (currentPage < totalPages) {
                                onPageSelected(currentPage + 1)
                            }
                        },
                        enabled = currentPage < totalPages,
                        modifier = Modifier
                            .size(44.dp)
                            .testTag("vertical_next_page_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.KeyboardArrowDown,
                            contentDescription = "Página siguiente",
                            tint = if (currentPage < totalPages) ElectricCyan else TextTertiary,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    // Sync Mode quick button
                    IconButton(
                        onClick = onOpenSyncDialog,
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("vertical_sync_mode_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Sync,
                            contentDescription = "Modo de sincronización: ${syncMode.displayName}",
                            tint = if (syncMode == ReadingSyncMode.AUTOMATICA) ElectricCyan else TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}
