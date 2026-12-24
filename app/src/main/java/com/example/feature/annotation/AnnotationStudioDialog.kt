package com.example.feature.annotation

import android.graphics.Color as AndroidColor
import android.graphics.PointF
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.core.common.Formatters
import com.example.core.permissions.PermissionManager
import com.example.core.storage.ScreenshotEntity
import com.example.core.storage.StudioRepository
import com.example.ui.theme.StudioTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Composable
fun AnnotationStudioOverlay(
    repository: StudioRepository,
    onClose: () -> Unit,
    onSaved: (String) -> Unit,
) {
    BackHandler(onBack = onClose)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedGroup by remember { mutableStateOf(ToolGroup.FREEHAND) }
    var selectedTool by remember { mutableStateOf(AnnotationTool.PEN) }
    var selectedColor by remember { mutableIntStateOf(AnnotationPalette.colors.first()) }
    var strokeWidth by remember { mutableFloatStateOf(9f) }
    var opacity by remember { mutableFloatStateOf(1.0f) }
    var canUndo by remember { mutableStateOf(false) }
    var canRedo by remember { mutableStateOf(false) }
    var canvasRef by remember { mutableStateOf<AnnotationCanvasView?>(null) }

    var pendingTextPoint by remember { mutableStateOf<PointF?>(null) }
    var textDraft by remember { mutableStateOf("") }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onClose, modifier = Modifier.testTag("annotation_close_btn")) {
                    Icon(Icons.Outlined.Close, contentDescription = "Close Annotation Studio")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Live Annotation Studio", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Freehand, shapes, arrows, spotlight & overlay",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = { canvasRef?.undo() },
                    enabled = canUndo,
                ) {
                    Icon(Icons.AutoMirrored.Outlined.Undo, contentDescription = "Undo")
                }
                IconButton(
                    onClick = { canvasRef?.redo() },
                    enabled = canRedo,
                ) {
                    Icon(Icons.AutoMirrored.Outlined.Redo, contentDescription = "Redo")
                }
                IconButton(
                    onClick = { canvasRef?.clearAll() },
                ) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "Clear all")
                }
            }

            // Canvas area
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, StudioTheme.colors.border, RoundedCornerShape(16.dp)),
            ) {
                AndroidView(
                    factory = { ctx ->
                        AnnotationCanvasView(ctx).apply {
                            onHistoryChanged = { u, r, _ ->
                                canUndo = u
                                canRedo = r
                            }
                            onRequestTextInput = { pt ->
                                textDraft = ""
                                pendingTextPoint = pt
                            }
                            canvasRef = this
                        }
                    },
                    update = { view ->
                        view.activeTool = selectedTool
                        view.activeColor = selectedColor
                        view.strokeWidth = strokeWidth
                        view.opacity = opacity
                    },
                    modifier = Modifier.fillMaxSize(),
                )

                // Top-right quick actions inside canvas
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (PermissionManager.hasOverlayPermission(context)) {
                        Surface(
                            onClick = {
                                AnnotationOverlayService.start(context)
                                onSaved("Live drawing overlay enabled over apps.")
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.9f),
                            border = androidx.compose.foundation.BorderStroke(1.dp, StudioTheme.colors.border),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(Icons.Outlined.Layers, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                Text("Overlay", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                    Surface(
                        onClick = {
                            val view = canvasRef ?: return@Surface
                            scope.launch {
                                val settings = repository.settings.first()
                                val bmp = view.renderToBitmap(AndroidColor.parseColor("#FF101010"))
                                val seq = repository.preferences.nextSequenceNumber()
                                val fileName = Formatters.generateFileName(
                                    settings.filenameTemplate,
                                    "${settings.customPrefix}_Annotation",
                                    seq,
                                    settings.screenshotFormat.ext,
                                )
                                val target = repository.storageManager.saveBitmapScreenshot(
                                    bitmap = bmp,
                                    displayName = fileName,
                                    format = settings.screenshotFormat,
                                    customFolderUri = settings.screenshotsFolderUri,
                                )
                                repository.screenshotDao.insert(
                                    ScreenshotEntity(
                                        title = fileName.substringBeforeLast('.'),
                                        uriString = target.uri.toString(),
                                        filePath = target.file?.absolutePath,
                                        width = bmp.width,
                                        height = bmp.height,
                                        fileSizeBytes = target.file?.length() ?: (bmp.byteCount / 6L),
                                        format = settings.screenshotFormat.id.uppercase(),
                                    )
                                )
                                bmp.recycle()
                                onSaved("Saved annotation snapshot: $fileName")
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.primary,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(Icons.Outlined.SaveAlt, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onPrimary)
                            Text("Save", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimary)
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Controls panel
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, StudioTheme.colors.border)
                    .padding(vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Tool group tabs
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ToolGroup.entries.forEach { group ->
                        val active = selectedGroup == group
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant)
                                .border(
                                    1.dp,
                                    if (active) MaterialTheme.colorScheme.primary else StudioTheme.colors.borderSubtle,
                                    RoundedCornerShape(10.dp),
                                )
                                .clickable {
                                    selectedGroup = group
                                    selectedTool = AnnotationTool.entries.first { it.group == group }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = group.displayName,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }

                // Tools in active group
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(AnnotationTool.entries.filter { it.group == selectedGroup }) { tool ->
                        val active = selectedTool == tool
                        Surface(
                            onClick = { selectedTool = tool },
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                if (active) MaterialTheme.colorScheme.primary else StudioTheme.colors.borderSubtle,
                            ),
                        ) {
                            Text(
                                text = tool.label,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                ),
                                color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }

                // Color swatches
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    AnnotationPalette.colors.forEach { c ->
                        val selected = selectedColor == c
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color(c))
                                .border(
                                    width = if (selected) 3.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.onBackground else StudioTheme.colors.border,
                                    shape = CircleShape,
                                )
                                .clickable { selectedColor = c },
                        )
                    }
                }

                // Brush size & Opacity sliders
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Size", style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(38.dp))
                    Slider(
                        value = strokeWidth,
                        onValueChange = { strokeWidth = it },
                        valueRange = 2f..28f,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(12.dp))
                    Text("Alpha", style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(42.dp))
                    Slider(
                        value = opacity,
                        onValueChange = { opacity = it },
                        valueRange = 0.2f..1.0f,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }

    pendingTextPoint?.let { pt ->
        AlertDialog(
            onDismissRequest = { pendingTextPoint = null },
            title = { Text("Text Annotation") },
            text = {
                OutlinedTextField(
                    value = textDraft,
                    onValueChange = { textDraft = it },
                    label = { Text("Enter text") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    canvasRef?.addTextAnnotation(textDraft, pt)
                    pendingTextPoint = null
                }) { Text("Place") }
            },
            dismissButton = {
                TextButton(onClick = { pendingTextPoint = null }) { Text("Cancel") }
            },
        )
    }
}
