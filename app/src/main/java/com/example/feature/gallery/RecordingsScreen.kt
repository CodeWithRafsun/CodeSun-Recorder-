package com.example.feature.gallery

import android.graphics.Bitmap
import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import com.example.core.common.Formatters
import com.example.core.common.StudioBadgePill
import com.example.core.common.StudioEmptyState
import com.example.core.common.StudioSurfaceCard
import com.example.core.media.VideoThumbnailLoader
import com.example.core.storage.RecordingEntity
import com.example.core.storage.ScreenshotEntity
import com.example.ui.theme.StudioTheme

private enum class SortOrder(val label: String) {
    DATE_DESC("Newest"),
    SIZE_DESC("Largest"),
    DURATION_DESC("Longest"),
}

@Composable
fun RecordingsScreen(
    recordings: List<RecordingEntity>,
    screenshots: List<ScreenshotEntity>,
    onImportVideo: () -> Unit,
    onOpenEditor: (RecordingEntity) -> Unit,
    onRenameRecording: (Long, String) -> Unit,
    onDeleteRecording: (RecordingEntity) -> Unit,
    onDeleteMultipleRecordings: (List<RecordingEntity>) -> Unit,
    onShareRecording: (RecordingEntity) -> Unit,
    onRenameScreenshot: (Long, String) -> Unit,
    onDeleteScreenshot: (ScreenshotEntity) -> Unit,
    onShareScreenshot: (ScreenshotEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    var activeTab by remember { mutableIntStateOf(0) } // 0 = Videos, 1 = Screenshots
    var query by remember { mutableStateOf("") }
    var isGrid by remember { mutableStateOf(false) }
    var sortOrder by remember { mutableStateOf(SortOrder.DATE_DESC) }
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var resolutionFilter by remember { mutableStateOf("All") }

    var selectedIds by remember { mutableStateOf(setOf<Long>()) }
    var previewVideo by remember { mutableStateOf<RecordingEntity?>(null) }
    var infoVideo by remember { mutableStateOf<RecordingEntity?>(null) }
    var renameTarget by remember { mutableStateOf<RecordingEntity?>(null) }
    var previewScreenshot by remember { mutableStateOf<ScreenshotEntity?>(null) }
    var renameShotTarget by remember { mutableStateOf<ScreenshotEntity?>(null) }
    var draftName by remember { mutableStateOf("") }

    val filteredVideos = remember(recordings, query, sortOrder, resolutionFilter) {
        recordings
            .filter { r ->
                val matchesQuery = query.isBlank() || r.title.contains(query, ignoreCase = true)
                val shortSide = minOf(r.width, r.height)
                val matchesRes = when (resolutionFilter) {
                    "480p" -> shortSide in 400..560
                    "720p" -> shortSide in 640..840
                    "1080p" -> shortSide in 960..1200
                    "1440p+" -> shortSide >= 1280
                    else -> true
                }
                matchesQuery && matchesRes
            }
            .let { list ->
                when (sortOrder) {
                    SortOrder.DATE_DESC -> list.sortedByDescending { it.createdAtMs }
                    SortOrder.SIZE_DESC -> list.sortedByDescending { it.fileSizeBytes }
                    SortOrder.DURATION_DESC -> list.sortedByDescending { it.durationMs }
                }
            }
    }

    val filteredShots = remember(screenshots, query) {
        screenshots.filter { query.isBlank() || it.title.contains(query, ignoreCase = true) }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text("Library", style = MaterialTheme.typography.headlineLarge)
                Text(
                    if (activeTab == 0) "${recordings.size} local recordings" else "${screenshots.size} local screenshots",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onImportVideo) {
                    Icon(Icons.Outlined.Add, contentDescription = "Import video from device")
                }
                if (activeTab == 0) {
                    Box {
                        IconButton(onClick = { sortMenuExpanded = true }) {
                            Icon(Icons.AutoMirrored.Outlined.Sort, contentDescription = "Sort recordings")
                        }
                        DropdownMenu(expanded = sortMenuExpanded, onDismissRequest = { sortMenuExpanded = false }) {
                            SortOrder.entries.forEach { order ->
                                DropdownMenuItem(
                                    text = { Text(order.label) },
                                    onClick = {
                                        sortOrder = order
                                        sortMenuExpanded = false
                                    },
                                )
                            }
                        }
                    }
                    IconButton(onClick = { isGrid = !isGrid }) {
                        Icon(
                            if (isGrid) Icons.AutoMirrored.Outlined.ViewList else Icons.Outlined.GridView,
                            contentDescription = "Toggle grid/list view",
                        )
                    }
                }
            }
        }

        // Tabs
        TabRow(selectedTabIndex = activeTab) {
            Tab(
                selected = activeTab == 0,
                onClick = {
                    activeTab = 0
                    selectedIds = emptySet()
                },
                text = { Text("Videos (${recordings.size})") },
            )
            Tab(
                selected = activeTab == 1,
                onClick = {
                    activeTab = 1
                    selectedIds = emptySet()
                },
                text = { Text("Screenshots (${screenshots.size})") },
            )
        }

        // Multi-select action bar
        if (selectedIds.isNotEmpty() && activeTab == 0) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "${selectedIds.size} selected",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = {
                        val targets = recordings.filter { it.id in selectedIds }
                        onDeleteMultipleRecordings(targets)
                        selectedIds = emptySet()
                    }) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete selected", tint = StudioTheme.colors.recordingActive)
                    }
                    IconButton(onClick = { selectedIds = emptySet() }) {
                        Icon(Icons.Outlined.Close, contentDescription = "Clear selection")
                    }
                }
            }
        }

        // Search
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(if (activeTab == 0) "Search recordings…" else "Search screenshots…") },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) {
                        Icon(Icons.Outlined.Close, contentDescription = "Clear search")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
        )

        if (activeTab == 0) {
            // Resolution filters
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(listOf("All", "480p", "720p", "1080p", "1440p+")) { filter ->
                    FilterChip(
                        selected = resolutionFilter == filter,
                        onClick = { resolutionFilter = filter },
                        label = { Text(filter, maxLines = 1, softWrap = false) },
                    )
                }
            }
            Spacer(Modifier.height(8.dp))

            if (filteredVideos.isEmpty()) {
                StudioEmptyState(
                    icon = Icons.Outlined.VideoLibrary,
                    title = if (recordings.isEmpty()) "Library is empty" else "No matching recordings",
                    description = if (recordings.isEmpty()) {
                        "Record your screen or import an MP4 from your device to preview, manage, and edit offline."
                    } else {
                        "Try adjusting your search or resolution filter."
                    },
                    actionLabel = if (recordings.isEmpty()) "Import Video" else null,
                    onAction = if (recordings.isEmpty()) onImportVideo else null,
                )
            } else if (isGrid) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    items(filteredVideos, key = { it.id }) { rec ->
                        RecordingGridItem(
                            recording = rec,
                            selected = rec.id in selectedIds,
                            onClick = {
                                if (selectedIds.isNotEmpty()) {
                                    selectedIds = if (rec.id in selectedIds) selectedIds - rec.id else selectedIds + rec.id
                                } else {
                                    previewVideo = rec
                                }
                            },
                            onLongToggleSelect = {
                                selectedIds = if (rec.id in selectedIds) selectedIds - rec.id else selectedIds + rec.id
                            },
                        )
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    items(filteredVideos, key = { it.id }) { rec ->
                        RecordingListItem(
                            recording = rec,
                            selected = rec.id in selectedIds,
                            onClick = {
                                if (selectedIds.isNotEmpty()) {
                                    selectedIds = if (rec.id in selectedIds) selectedIds - rec.id else selectedIds + rec.id
                                } else {
                                    previewVideo = rec
                                }
                            },
                            onToggleSelect = {
                                selectedIds = if (rec.id in selectedIds) selectedIds - rec.id else selectedIds + rec.id
                            },
                            onEdit = { onOpenEditor(rec) },
                            onShare = { onShareRecording(rec) },
                            onInfo = { infoVideo = rec },
                            onRename = {
                                draftName = rec.title
                                renameTarget = rec
                            },
                            onDelete = { onDeleteRecording(rec) },
                        )
                    }
                }
            }
        } else {
            if (filteredShots.isEmpty()) {
                StudioEmptyState(
                    icon = Icons.Outlined.Image,
                    title = "No screenshots yet",
                    description = "Take instant screenshots, snap frames during recording, or export from the Annotation Studio.",
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    items(filteredShots, key = { it.id }) { shot ->
                        ScreenshotGridItem(
                            screenshot = shot,
                            onClick = { previewScreenshot = shot },
                        )
                    }
                }
            }
        }
    }

    // Video preview dialog
    previewVideo?.let { rec ->
        Dialog(onDismissRequest = { previewVideo = null }) {
            StudioSurfaceCard(contentPadding = PaddingValues(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(rec.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    IconButton(onClick = { previewVideo = null }) {
                        Icon(Icons.Outlined.Close, contentDescription = "Close preview")
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.background),
                ) {
                    AndroidView(
                        factory = { ctx ->
                            VideoView(ctx).apply {
                                val controller = MediaController(ctx)
                                controller.setAnchorView(this)
                                setMediaController(controller)
                                setVideoURI(Uri.parse(rec.uriString))
                                setOnPreparedListener { mp ->
                                    mp.isLooping = true
                                    start()
                                }
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TextButton(onClick = {
                        previewVideo = null
                        onOpenEditor(rec)
                    }) { Text("Open in Editor") }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { onShareRecording(rec) }) { Text("Share") }
                }
            }
        }
    }

    // Screenshot preview dialog
    previewScreenshot?.let { shot ->
        val context = LocalContext.current
        var bmp by remember(shot.uriString) { mutableStateOf<Bitmap?>(null) }
        LaunchedEffect(shot.uriString) {
            bmp = VideoThumbnailLoader.loadImageThumbnail(context, shot.uriString, 1080)
        }
        Dialog(onDismissRequest = { previewScreenshot = null }) {
            StudioSurfaceCard(contentPadding = PaddingValues(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(shot.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    IconButton(onClick = { previewScreenshot = null }) {
                        Icon(Icons.Outlined.Close, contentDescription = "Close")
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.background),
                    contentAlignment = Alignment.Center,
                ) {
                    if (bmp != null) {
                        Image(
                            bitmap = bmp!!.asImageBitmap(),
                            contentDescription = shot.title,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    TextButton(onClick = {
                        draftName = shot.title
                        renameShotTarget = shot
                    }) { Text("Rename") }
                    TextButton(onClick = { onShareScreenshot(shot) }) { Text("Share") }
                    TextButton(onClick = {
                        onDeleteScreenshot(shot)
                        previewScreenshot = null
                    }) { Text("Delete", color = StudioTheme.colors.recordingActive) }
                }
            }
        }
    }

    // File Info dialog
    infoVideo?.let { rec ->
        AlertDialog(
            onDismissRequest = { infoVideo = null },
            title = { Text("File Information") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    InfoLine("Name", rec.title)
                    InfoLine("Resolution", "${rec.width} × ${rec.height}")
                    InfoLine("Duration", Formatters.formatDuration(rec.durationMs))
                    InfoLine("Size", Formatters.formatBytes(rec.fileSizeBytes))
                    InfoLine("Frame Rate", "${rec.fps} FPS")
                    InfoLine("Codec", rec.codec)
                    InfoLine("Audio", rec.audioSource)
                    if (rec.bitrateBps > 0) InfoLine("Bitrate", Formatters.formatBitrate(rec.bitrateBps))
                    InfoLine("Created", Formatters.formatFullDateTime(rec.createdAtMs))
                    InfoLine("Edited", if (rec.isEdited) "Yes" else "Original")
                }
            },
            confirmButton = {
                TextButton(onClick = { infoVideo = null }) { Text("Close") }
            },
        )
    }

    // Rename dialogs
    renameTarget?.let { rec ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename Recording") },
            text = {
                OutlinedTextField(
                    value = draftName,
                    onValueChange = { draftName = it },
                    singleLine = true,
                    label = { Text("Title") },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onRenameRecording(rec.id, draftName)
                    renameTarget = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            },
        )
    }

    renameShotTarget?.let { shot ->
        AlertDialog(
            onDismissRequest = { renameShotTarget = null },
            title = { Text("Rename Screenshot") },
            text = {
                OutlinedTextField(
                    value = draftName,
                    onValueChange = { draftName = it },
                    singleLine = true,
                    label = { Text("Title") },
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onRenameScreenshot(shot.id, draftName)
                    previewScreenshot = shot.copy(title = draftName)
                    renameShotTarget = null
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renameShotTarget = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        Text(value, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun RecordingListItem(
    recording: RecordingEntity,
    selected: Boolean,
    onClick: () -> Unit,
    onToggleSelect: () -> Unit,
    onEdit: () -> Unit,
    onShare: () -> Unit,
    onInfo: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    var thumb by remember(recording.uriString) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(recording.uriString) {
        thumb = VideoThumbnailLoader.loadVideoFrame(context, recording.uriString, 500_000L, 300)
    }

    StudioSurfaceCard(
        onClick = onClick,
        borderColor = if (selected) MaterialTheme.colorScheme.primary else StudioTheme.colors.border,
        contentPadding = PaddingValues(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(width = 88.dp, height = 62.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                if (thumb != null) {
                    Image(
                        bitmap = thumb!!.asImageBitmap(),
                        contentDescription = recording.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(Icons.Outlined.VideoLibrary, contentDescription = null, tint = StudioTheme.colors.textMuted)
                }
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.background.copy(alpha = 0.72f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(14.dp))
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        recording.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (recording.isEdited) {
                        StudioBadgePill("EDITED", contentColor = MaterialTheme.colorScheme.primary)
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    "${Formatters.formatDuration(recording.durationMs)} • ${Formatters.formatBytes(recording.fileSizeBytes)} • ${recording.width}×${recording.height}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    "${recording.codec} • ${recording.audioSource} • ${Formatters.formatRelativeDate(recording.createdAtMs)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = StudioTheme.colors.textMuted,
                    maxLines = 1,
                )
            }
            IconButton(onClick = onToggleSelect) {
                Icon(
                    Icons.Outlined.CheckCircle,
                    contentDescription = "Select item",
                    tint = if (selected) MaterialTheme.colorScheme.primary else StudioTheme.colors.textMuted,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        HorizontalDivider(color = StudioTheme.colors.borderSubtle)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            IconButton(onClick = onEdit) {
                Icon(Icons.Outlined.Edit, contentDescription = "Edit video", modifier = Modifier.size(19.dp))
            }
            IconButton(onClick = onShare) {
                Icon(Icons.Outlined.Share, contentDescription = "Share video", modifier = Modifier.size(19.dp))
            }
            TextButton(onClick = onRename) {
                Text("Rename", style = MaterialTheme.typography.labelSmall)
            }
            IconButton(onClick = onInfo) {
                Icon(Icons.Outlined.Info, contentDescription = "File info", modifier = Modifier.size(19.dp))
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete video", tint = StudioTheme.colors.recordingActive, modifier = Modifier.size(19.dp))
            }
        }
    }
}

@Composable
private fun RecordingGridItem(
    recording: RecordingEntity,
    selected: Boolean,
    onClick: () -> Unit,
    onLongToggleSelect: () -> Unit,
) {
    val context = LocalContext.current
    var thumb by remember(recording.uriString) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(recording.uriString) {
        thumb = VideoThumbnailLoader.loadVideoFrame(context, recording.uriString, 500_000L, 320)
    }

    StudioSurfaceCard(
        onClick = onClick,
        borderColor = if (selected) MaterialTheme.colorScheme.primary else StudioTheme.colors.border,
        contentPadding = PaddingValues(8.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 10f)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            if (thumb != null) {
                Image(
                    bitmap = thumb!!.asImageBitmap(),
                    contentDescription = recording.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(Icons.Outlined.VideoLibrary, contentDescription = null, tint = StudioTheme.colors.textMuted)
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(MaterialTheme.colorScheme.background.copy(alpha = 0.8f))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                Text(Formatters.formatDuration(recording.durationMs), style = MaterialTheme.typography.labelSmall)
            }
            IconButton(
                onClick = onLongToggleSelect,
                modifier = Modifier.align(Alignment.TopEnd),
            ) {
                Icon(
                    Icons.Outlined.CheckCircle,
                    contentDescription = "Select",
                    tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(recording.title, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("${Formatters.formatBytes(recording.fileSizeBytes)} • ${recording.codec}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

@Composable
private fun ScreenshotGridItem(
    screenshot: ScreenshotEntity,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    var bmp by remember(screenshot.uriString) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(screenshot.uriString) {
        bmp = VideoThumbnailLoader.loadImageThumbnail(context, screenshot.uriString, 360)
    }

    StudioSurfaceCard(onClick = onClick, contentPadding = PaddingValues(8.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            if (bmp != null) {
                Image(
                    bitmap = bmp!!.asImageBitmap(),
                    contentDescription = screenshot.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(Icons.Outlined.Image, contentDescription = null, tint = StudioTheme.colors.textMuted)
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(MaterialTheme.colorScheme.background.copy(alpha = 0.78f))
                    .padding(horizontal = 5.dp, vertical = 2.dp),
            ) {
                Text(screenshot.format, style = MaterialTheme.typography.labelSmall)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(screenshot.title, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("${screenshot.width}×${screenshot.height}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
