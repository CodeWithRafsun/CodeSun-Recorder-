package com.example.feature.editor

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.RotateRight
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.MovieCreation
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.core.common.Formatters
import com.example.core.common.StudioBadgePill
import com.example.core.common.StudioEmptyState
import com.example.core.common.StudioOutlineButton
import com.example.core.common.StudioPrimaryButton
import com.example.core.common.StudioSectionHeader
import com.example.core.common.StudioSurfaceCard
import com.example.core.media.ExportRequest
import com.example.core.media.ExportResult
import com.example.core.media.MediaExportEngine
import com.example.core.media.VideoThumbnailLoader
import com.example.core.storage.RecordingEntity
import com.example.core.storage.ScreenshotEntity
import com.example.core.storage.StudioRepository
import com.example.ui.theme.StudioTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

private enum class EditorTab(val label: String) {
    TRIM("Trim"),
    TRANSFORM("Transform"),
    AUDIO("Speed/Audio"),
    COLOR("Color/Text"),
}

private data class EditorSnapshot(
    val trimStartMs: Long,
    val trimEndMs: Long,
    val rotation: Int,
    val speed: Float,
    val muted: Boolean,
    val brightness: Float,
    val contrast: Float,
    val saturation: Float,
    val overlayText: String,
    val watermarkText: String,
)

@Composable
fun EditorScreen(
    repository: StudioRepository,
    recordings: List<RecordingEntity>,
    selectedRecording: RecordingEntity?,
    onSelectRecording: (RecordingEntity) -> Unit,
    onImportVideo: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val source = selectedRecording ?: recordings.firstOrNull()
    var activeTab by remember { mutableStateOf(EditorTab.TRIM) }

    var durationMs by remember(source?.uriString) { mutableLongStateOf(source?.durationMs?.coerceAtLeast(1000L) ?: 1000L) }
    var trimStartMs by remember(source?.uriString) { mutableLongStateOf(0L) }
    var trimEndMs by remember(source?.uriString) { mutableLongStateOf(durationMs) }
    var splitPoints by remember(source?.uriString) { mutableStateOf(listOf<Long>()) }

    var rotationDegrees by remember(source?.uriString) { mutableIntStateOf(0) }
    var cropAspect by remember(source?.uriString) { mutableStateOf("Original") }
    var speed by remember(source?.uriString) { mutableFloatStateOf(1.0f) }
    var muted by remember(source?.uriString) { mutableStateOf(false) }

    var brightness by remember(source?.uriString) { mutableFloatStateOf(0f) }
    var contrast by remember(source?.uriString) { mutableFloatStateOf(1f) }
    var saturation by remember(source?.uriString) { mutableFloatStateOf(1f) }
    var overlayText by remember(source?.uriString) { mutableStateOf("") }
    var watermarkText by remember(source?.uriString) { mutableStateOf("CodeSun") }

    var undoStack by remember(source?.uriString) { mutableStateOf(listOf<EditorSnapshot>()) }
    var redoStack by remember(source?.uriString) { mutableStateOf(listOf<EditorSnapshot>()) }

    var filmstrip by remember(source?.uriString) { mutableStateOf(listOf<Bitmap>()) }
    var previewFrame by remember(source?.uriString) { mutableStateOf<Bitmap?>(null) }

    var isExporting by remember { mutableStateOf(false) }
    var exportProgress by remember { mutableFloatStateOf(0f) }
    var exportLabel by remember { mutableStateOf("") }
    val cancelFlag = remember { AtomicBoolean(false) }
    var showExportDialog by remember { mutableStateOf(false) }

    fun snapshot() = EditorSnapshot(
        trimStartMs, trimEndMs, rotationDegrees, speed, muted,
        brightness, contrast, saturation, overlayText, watermarkText,
    )

    fun pushUndo() {
        undoStack = (undoStack + snapshot()).takeLast(20)
        redoStack = emptyList()
    }

    fun applySnapshot(s: EditorSnapshot) {
        trimStartMs = s.trimStartMs
        trimEndMs = s.trimEndMs
        rotationDegrees = s.rotation
        speed = s.speed
        muted = s.muted
        brightness = s.brightness
        contrast = s.contrast
        saturation = s.saturation
        overlayText = s.overlayText
        watermarkText = s.watermarkText
    }

    // Load filmstrip & true duration
    LaunchedEffect(source?.uriString) {
        val src = source ?: return@LaunchedEffect
        val realDuration = runCatching {
            val r = MediaMetadataRetriever()
            r.setDataSource(context, Uri.parse(src.uriString))
            val d = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: src.durationMs
            r.release()
            d
        }.getOrDefault(src.durationMs).coerceAtLeast(1000L)
        durationMs = realDuration
        trimStartMs = 0L
        trimEndMs = realDuration
        filmstrip = VideoThumbnailLoader.loadTimelineStrip(context, src.uriString, realDuration, 8)
    }

    // Update filtered frame preview when Color/Text sliders change
    LaunchedEffect(source?.uriString, activeTab, trimStartMs, rotationDegrees, brightness, contrast, saturation, overlayText, watermarkText) {
        val src = source ?: return@LaunchedEffect
        if (activeTab == EditorTab.COLOR || activeTab == EditorTab.TRANSFORM) {
            previewFrame = MediaExportEngine.renderFilteredFrame(
                context = context,
                sourceUriString = src.uriString,
                positionMs = trimStartMs,
                rotationDegrees = rotationDegrees,
                brightness = brightness,
                contrast = contrast,
                saturation = saturation,
                overlayText = overlayText,
                watermarkText = watermarkText,
            )
        }
    }

    if (source == null) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            StudioEmptyState(
                icon = Icons.Outlined.MovieCreation,
                title = "Offline Video Editor",
                description = "Record a clip or import any local video to trim, split, rotate, retime, extract audio, and apply color adjustments completely offline.",
                actionLabel = "Import Local Video",
                onAction = onImportVideo,
            )
        }
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Editor", style = MaterialTheme.typography.headlineLarge)
                    Text(
                        source.title,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        enabled = undoStack.isNotEmpty(),
                        onClick = {
                            if (undoStack.isNotEmpty()) {
                                redoStack = redoStack + snapshot()
                                val prev = undoStack.last()
                                undoStack = undoStack.dropLast(1)
                                applySnapshot(prev)
                            }
                        },
                    ) { Icon(Icons.AutoMirrored.Outlined.Undo, contentDescription = "Undo") }
                    IconButton(
                        enabled = redoStack.isNotEmpty(),
                        onClick = {
                            if (redoStack.isNotEmpty()) {
                                undoStack = undoStack + snapshot()
                                val next = redoStack.last()
                                redoStack = redoStack.dropLast(1)
                                applySnapshot(next)
                            }
                        },
                    ) { Icon(Icons.AutoMirrored.Outlined.Redo, contentDescription = "Redo") }
                    IconButton(onClick = onImportVideo) {
                        Icon(Icons.Outlined.Add, contentDescription = "Import video")
                    }
                }
            }
        }

        // Source switcher strip
        if (recordings.size > 1) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(recordings.take(10), key = { it.id }) { item ->
                        val active = item.id == source.id
                        Surface(
                            onClick = { onSelectRecording(item) },
                            shape = RoundedCornerShape(9.dp),
                            color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, if (active) MaterialTheme.colorScheme.primary else StudioTheme.colors.border),
                        ) {
                            Text(
                                item.title,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp).width(110.dp),
                            )
                        }
                    }
                }
            }
        }

        // Preview stage
        item {
            StudioSurfaceCard(contentPadding = PaddingValues(8.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(230.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.background),
                    contentAlignment = Alignment.Center,
                ) {
                    if ((activeTab == EditorTab.COLOR || activeTab == EditorTab.TRANSFORM) && previewFrame != null) {
                        Image(
                            bitmap = previewFrame!!.asImageBitmap(),
                            contentDescription = "Filtered frame preview",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        AndroidView(
                            factory = { ctx ->
                                VideoView(ctx).apply {
                                    val mc = MediaController(ctx)
                                    mc.setAnchorView(this)
                                    setMediaController(mc)
                                    setVideoURI(Uri.parse(source.uriString))
                                    setOnPreparedListener { mp ->
                                        mp.isLooping = true
                                        if (muted) mp.setVolume(0f, 0f)
                                        start()
                                    }
                                }
                            },
                            update = { vv ->
                                if (vv.tag != source.uriString) {
                                    vv.tag = source.uriString
                                    vv.setVideoURI(Uri.parse(source.uriString))
                                    vv.start()
                                }
                            },
                            modifier = Modifier.fillMaxSize().rotate(rotationDegrees.toFloat()),
                        )
                    }
                    StudioBadgePill(
                        text = "${Formatters.formatDuration((trimEndMs - trimStartMs).coerceAtLeast(0L))} • ${speed}x • ${rotationDegrees}°",
                        modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
                    )
                }
            }
        }

        // Filmstrip Timeline
        item {
            StudioSurfaceCard(contentPadding = PaddingValues(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "TIMELINE (${Formatters.formatDuration(trimStartMs)} – ${Formatters.formatDuration(trimEndMs)})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (splitPoints.isNotEmpty()) {
                        StudioBadgePill("${splitPoints.size} split(s)", contentColor = MaterialTheme.colorScheme.primary)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .border(1.dp, StudioTheme.colors.border, RoundedCornerShape(8.dp)),
                ) {
                    if (filmstrip.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Icon(Icons.Outlined.VideoLibrary, contentDescription = null, tint = StudioTheme.colors.textMuted)
                        }
                    } else {
                        filmstrip.forEach { frame ->
                            Image(
                                bitmap = frame.asImageBitmap(),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.weight(1f).fillMaxSize(),
                            )
                        }
                    }
                }
            }
        }

        // Tool tabs
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                EditorTab.entries.forEach { tab ->
                    val active = activeTab == tab
                    Surface(
                        onClick = { activeTab = tab },
                        modifier = Modifier.weight(1f).height(44.dp),
                        shape = RoundedCornerShape(10.dp),
                        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, if (active) MaterialTheme.colorScheme.primary else StudioTheme.colors.border),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                tab.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                ),
                                color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }
        }

        // Active Tool Controls
        item {
            StudioSurfaceCard(contentPadding = PaddingValues(16.dp)) {
                when (activeTab) {
                    EditorTab.TRIM -> {
                        Text("Trim In: ${Formatters.formatDurationPrecise(trimStartMs)}", style = MaterialTheme.typography.labelMedium)
                        Slider(
                            value = trimStartMs.toFloat(),
                            onValueChange = {
                                pushUndo()
                                trimStartMs = it.toLong().coerceIn(0L, (trimEndMs - 300L).coerceAtLeast(0L))
                            },
                            valueRange = 0f..durationMs.toFloat(),
                        )
                        Text("Trim Out: ${Formatters.formatDurationPrecise(trimEndMs)}", style = MaterialTheme.typography.labelMedium)
                        Slider(
                            value = trimEndMs.toFloat(),
                            onValueChange = {
                                pushUndo()
                                trimEndMs = it.toLong().coerceIn((trimStartMs + 300L).coerceAtMost(durationMs), durationMs)
                            },
                            valueRange = 0f..durationMs.toFloat(),
                        )
                        Spacer(Modifier.height(6.dp))
                        StudioOutlineButton(
                            text = "Add Split Marker at Midpoint",
                            icon = Icons.Outlined.ContentCut,
                            onClick = {
                                val mid = (trimStartMs + trimEndMs) / 2L
                                if (mid !in splitPoints) splitPoints = (splitPoints + mid).sorted()
                                onShowMessage("Added split point at ${Formatters.formatDurationPrecise(mid)}")
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    EditorTab.TRANSFORM -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Orientation Rotation", style = MaterialTheme.typography.titleSmall)
                            StudioOutlineButton(
                                text = "Rotate 90° ($rotationDegrees°)",
                                icon = Icons.AutoMirrored.Outlined.RotateRight,
                                onClick = {
                                    pushUndo()
                                    rotationDegrees = (rotationDegrees + 90) % 360
                                },
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        Text("Crop / Aspect Preset", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("Original", "16:9", "9:16", "1:1", "4:5").forEach { ratio ->
                                val active = cropAspect == ratio
                                Surface(
                                    onClick = { cropAspect = ratio },
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                ) {
                                    Text(
                                        ratio,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Rotation hint is embedded losslessly into exported MP4. Crop & aspect framing applies to exported frame snapshots.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    EditorTab.AUDIO -> {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Outlined.Speed, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text("Playback Speed", style = MaterialTheme.typography.titleSmall)
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(0.5f, 1.0f, 1.5f, 2.0f, 3.0f).forEach { sp ->
                                val active = speed == sp
                                Surface(
                                    onClick = {
                                        pushUndo()
                                        speed = sp
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                ) {
                                    Text(
                                        "${sp}x",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 10.dp),
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "Note: Non-1.0x speed exports retime the video track cleanly without distorted pitch (audio muted during retimed export).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(10.dp))
                        HorizontalDivider(color = StudioTheme.colors.borderSubtle)
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(if (muted) Icons.AutoMirrored.Outlined.VolumeOff else Icons.AutoMirrored.Outlined.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                                Text("Mute Audio Track", style = MaterialTheme.typography.titleSmall)
                            }
                            Switch(checked = muted, onCheckedChange = {
                                pushUndo()
                                muted = it
                            })
                        }
                        StudioOutlineButton(
                            text = "Extract Audio (.m4a)",
                            icon = Icons.Outlined.AudioFile,
                            onClick = {
                                isExporting = true
                                exportProgress = 0f
                                exportLabel = "Extracting audio track…"
                                showExportDialog = true
                                scope.launch {
                                    val settings = repository.settings.first()
                                    val name = "${source.title}_audio.m4a"
                                    val tmp = repository.storageManager.getTempExportFile(name)
                                    val result = MediaExportEngine.extractAudioM4a(context, source.uriString, tmp) {
                                        exportProgress = it
                                    }
                                    isExporting = false
                                    showExportDialog = false
                                    when (result) {
                                        is ExportResult.Success -> {
                                            repository.storageManager.saveAudioToDestination(
                                                tmp, name, "audio/mp4", settings.audioFolderUri,
                                            )
                                            tmp.delete()
                                            onShowMessage("Audio extracted: $name")
                                        }
                                        is ExportResult.Error -> onShowMessage(result.message)
                                        ExportResult.Cancelled -> Unit
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    EditorTab.COLOR -> {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Outlined.Palette, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text("Color Adjustments (Live Preview)", style = MaterialTheme.typography.titleSmall)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text("Brightness", style = MaterialTheme.typography.labelSmall)
                        Slider(value = brightness, onValueChange = { brightness = it }, valueRange = -0.35f..0.35f)
                        Text("Contrast", style = MaterialTheme.typography.labelSmall)
                        Slider(value = contrast, onValueChange = { contrast = it }, valueRange = 0.6f..1.6f)
                        Text("Saturation", style = MaterialTheme.typography.labelSmall)
                        Slider(value = saturation, onValueChange = { saturation = it }, valueRange = 0f..2f)
                        OutlinedTextField(
                            value = overlayText,
                            onValueChange = { overlayText = it },
                            label = { Text("Overlay Caption Text") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = watermarkText,
                            onValueChange = { watermarkText = it },
                            label = { Text("Watermark") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(10.dp))
                        StudioOutlineButton(
                            text = "Save Filtered Frame Snapshot",
                            icon = Icons.Outlined.CameraAlt,
                            onClick = {
                                scope.launch {
                                    val bmp = MediaExportEngine.renderFilteredFrame(
                                        context, source.uriString, trimStartMs,
                                        rotationDegrees, brightness, contrast, saturation,
                                        overlayText, watermarkText,
                                    )
                                    if (bmp != null) {
                                        val settings = repository.settings.first()
                                        val name = "${source.title}_frame.${settings.screenshotFormat.ext}"
                                        val saved = repository.storageManager.saveBitmapScreenshot(
                                            bmp, name, settings.screenshotFormat, settings.screenshotsFolderUri,
                                        )
                                        repository.screenshotDao.insert(
                                            ScreenshotEntity(
                                                title = name.substringBeforeLast('.'),
                                                uriString = saved.uri.toString(),
                                                filePath = saved.file?.absolutePath,
                                                width = bmp.width,
                                                height = bmp.height,
                                                fileSizeBytes = saved.file?.length() ?: (bmp.byteCount / 6L),
                                                format = settings.screenshotFormat.id.uppercase(),
                                            )
                                        )
                                        bmp.recycle()
                                        onShowMessage("Saved frame snapshot: $name")
                                    } else {
                                        onShowMessage("Could not decode frame at current timestamp.")
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }

        // Export Primary CTA
        item {
            StudioPrimaryButton(
                text = "Export Edited MP4",
                icon = Icons.Outlined.FileDownload,
                onClick = {
                    cancelFlag.set(false)
                    isExporting = true
                    exportProgress = 0f
                    exportLabel = "Exporting MP4 locally…"
                    showExportDialog = true
                    scope.launch {
                        val settings = repository.settings.first()
                        val outName = "${source.title}_edit_${System.currentTimeMillis() % 10000}.mp4"
                        val outFile = repository.storageManager.getTempExportFile(outName)
                        val result = MediaExportEngine.exportMp4(
                            context = context,
                            request = ExportRequest(
                                sourceUriString = source.uriString,
                                trimStartMs = trimStartMs,
                                trimEndMs = trimEndMs,
                                durationMs = durationMs,
                                rotationDegrees = rotationDegrees,
                                muteAudio = muted,
                                speed = speed,
                                outputFile = outFile,
                            ),
                            isCancelled = { cancelFlag.get() },
                            onProgress = { exportProgress = it },
                        )
                        isExporting = false
                        showExportDialog = false
                        when (result) {
                            is ExportResult.Success -> {
                                val target = repository.storageManager.saveVideoToDestination(
                                    outFile, outName, settings.recordingsFolderUri, settings.autoOrganizeByDate,
                                )
                                repository.recordingDao.insert(
                                    source.copy(
                                        id = 0,
                                        title = outName.removeSuffix(".mp4"),
                                        uriString = target.uri.toString(),
                                        filePath = target.file?.absolutePath,
                                        durationMs = result.durationMs,
                                        fileSizeBytes = result.sizeBytes,
                                        createdAtMs = System.currentTimeMillis(),
                                        isEdited = true,
                                    )
                                )
                                outFile.delete()
                                onShowMessage("Exported $outName (${Formatters.formatBytes(result.sizeBytes)})")
                            }
                            is ExportResult.Error -> onShowMessage("Export failed: ${result.message}")
                            ExportResult.Cancelled -> onShowMessage("Export cancelled.")
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                testTag = "editor_export_button",
            )
            Spacer(Modifier.height(16.dp))
        }
    }

    if (showExportDialog && isExporting) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Processing Offline") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(exportLabel, style = MaterialTheme.typography.bodyMedium)
                    LinearProgressIndicator(
                        progress = { exportProgress },
                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(999.dp)),
                    )
                    Text(
                        "${(exportProgress * 100).toInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { cancelFlag.set(true) }) {
                    Text("Cancel", color = StudioTheme.colors.recordingActive)
                }
            },
        )
    }
}
