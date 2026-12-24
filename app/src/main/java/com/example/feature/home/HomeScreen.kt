package com.example.feature.home

import android.graphics.Bitmap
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FiberManualRecord
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.common.Formatters
import com.example.core.common.StudioBadgePill
import com.example.core.common.StudioBrandMark
import com.example.core.common.StudioEmptyState
import com.example.core.common.StudioOutlineButton
import com.example.core.common.StudioPrimaryButton
import com.example.core.common.StudioSectionHeader
import com.example.core.common.StudioSurfaceCard
import com.example.core.media.DeviceMediaCapabilities
import com.example.core.media.VideoCodecOption
import com.example.core.media.VideoThumbnailLoader
import com.example.core.storage.AudioSourceOption
import com.example.core.storage.RecordingEntity
import com.example.core.storage.StorageOverview
import com.example.core.storage.StudioSettings
import com.example.feature.recorder.RecordingSessionState
import com.example.ui.theme.StudioTheme

@Composable
fun HomeScreen(
    settings: StudioSettings,
    capabilities: DeviceMediaCapabilities,
    recordings: List<RecordingEntity>,
    screenshotsCount: Int,
    storageOverview: StorageOverview,
    sessionState: RecordingSessionState,
    onQuickRecord: () -> Unit,
    onInstantScreenshot: () -> Unit,
    onOpenAnnotationStudio: () -> Unit,
    onOpenRecordConfig: () -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenEditor: (RecordingEntity) -> Unit,
    onShareRecording: (RecordingEntity) -> Unit,
    onCycleAudioSource: () -> Unit,
    onToggleFloatingControls: () -> Unit,
    onCycleCountdown: () -> Unit,
    onToggleCodec: () -> Unit,
    onOpenStorageSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val totalDurationMs = remember(recordings) { recordings.sumOf { it.durationMs } }
    val lastRecording = recordings.firstOrNull()
    val hasHw = capabilities.codecCapabilities[settings.codec]?.hardwareAccelerated == true

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Editorial header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    StudioBrandMark(size = 30.dp)
                    Column {
                        Text(
                            text = "CodeSun",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = "SCREEN STUDIO",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                StudioBadgePill(
                    text = "OFFLINE",
                    leadingDotColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                )
            }
        }

        // Hero quick capture card
        item {
            StudioSurfaceCard(
                contentPadding = PaddingValues(20.dp),
                containerColor = MaterialTheme.colorScheme.surface,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "READY TO CAPTURE",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    StudioBadgePill(
                        text = if (hasHw) "HW ${settings.codec.shortName}" else settings.codec.shortName,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Spacer(Modifier.height(10.dp))
                Text(
                    text = "${settings.resolution.shortLabel} • ${settings.fps} FPS",
                    style = MaterialTheme.typography.displayMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "${settings.audioSource.displayName} • ${
                        if (settings.autoBitrate) "Auto bitrate" else "${settings.customBitrateMbps} Mbps"
                    } • ${settings.countdownSeconds}s countdown",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(Modifier.height(18.dp))
                StudioPrimaryButton(
                    text = if (sessionState.isSessionActive) "Open Active Session" else "Start Recording",
                    icon = Icons.Outlined.FiberManualRecord,
                    onClick = onQuickRecord,
                    modifier = Modifier.fillMaxWidth(),
                    testTag = "home_quick_record_button",
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    StudioOutlineButton(
                        text = "Screenshot",
                        icon = Icons.Outlined.CameraAlt,
                        onClick = onInstantScreenshot,
                        modifier = Modifier.weight(1f),
                        testTag = "home_screenshot_button",
                    )
                    StudioOutlineButton(
                        text = "Annotate",
                        icon = Icons.Outlined.Brush,
                        onClick = onOpenAnnotationStudio,
                        modifier = Modifier.weight(1f),
                        testTag = "home_annotate_button",
                    )
                }
            }
        }

        // Recording statistics
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                StatCard(
                    label = "RECORDINGS",
                    value = recordings.size.toString(),
                    sub = "$screenshotsCount shots",
                    modifier = Modifier.weight(1f),
                )
                StatCard(
                    label = "CAPTURED",
                    value = Formatters.formatDuration(totalDurationMs),
                    sub = "total time",
                    modifier = Modifier.weight(1f),
                )
                StatCard(
                    label = "STUDIO SIZE",
                    value = Formatters.formatBytes(storageOverview.usedByStudioBytes),
                    sub = "local only",
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // Quick Settings Strip
        item {
            StudioSectionHeader(
                title = "Quick Settings",
                actionLabel = "Configure",
                onActionClick = onOpenRecordConfig,
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                QuickSettingTile(
                    icon = when (settings.audioSource) {
                        AudioSourceOption.SILENT -> Icons.Outlined.MicOff
                        AudioSourceOption.MICROPHONE -> Icons.Outlined.Mic
                        AudioSourceOption.INTERNAL -> Icons.Outlined.VolumeUp
                        AudioSourceOption.INTERNAL_AND_MIC -> Icons.Outlined.GraphicEq
                    },
                    label = "Audio",
                    value = when (settings.audioSource) {
                        AudioSourceOption.SILENT -> "Silent"
                        AudioSourceOption.MICROPHONE -> "Mic"
                        AudioSourceOption.INTERNAL -> "Int."
                        AudioSourceOption.INTERNAL_AND_MIC -> "Both"
                    },
                    active = settings.audioSource != AudioSourceOption.SILENT,
                    onClick = onCycleAudioSource,
                    modifier = Modifier.weight(1f),
                )
                QuickSettingTile(
                    icon = Icons.Outlined.Layers,
                    label = "Toolbar",
                    value = if (settings.showFloatingOnRecord) "On" else "Off",
                    active = settings.showFloatingOnRecord,
                    onClick = onToggleFloatingControls,
                    modifier = Modifier.weight(1f),
                )
                QuickSettingTile(
                    icon = Icons.Outlined.Timer,
                    label = "Timer",
                    value = "${settings.countdownSeconds}s",
                    active = settings.countdownSeconds > 0,
                    onClick = onCycleCountdown,
                    modifier = Modifier.weight(1f),
                )
                QuickSettingTile(
                    icon = Icons.Outlined.Tune,
                    label = "Codec",
                    value = settings.codec.shortName,
                    active = settings.codec == VideoCodecOption.H265,
                    onClick = onToggleCodec,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // Storage usage card
        item {
            StudioSurfaceCard(
                onClick = onOpenStorageSettings,
                contentPadding = PaddingValues(16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = if (storageOverview.isLowSpace) Icons.Outlined.WarningAmber else Icons.Outlined.Storage,
                            contentDescription = null,
                            tint = if (storageOverview.isLowSpace) StudioTheme.colors.warning else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text("Device Storage", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        text = "${Formatters.formatBytes(storageOverview.availableBytes)} free",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (storageOverview.isLowSpace) StudioTheme.colors.warning else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { storageOverview.usedFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(999.dp)),
                    color = if (storageOverview.isLowSpace) StudioTheme.colors.warning else MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Template: ${settings.filenameTemplate.displayName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.primary)
                        Text("Manage", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }

        // Last Recording / Empty State
        item {
            StudioSectionHeader(
                title = "Last Recording",
                actionLabel = if (recordings.isNotEmpty()) "All (${recordings.size})" else null,
                onActionClick = onOpenLibrary,
            )
            Spacer(Modifier.height(8.dp))
            if (lastRecording == null) {
                StudioSurfaceCard(contentPadding = PaddingValues(8.dp)) {
                    StudioEmptyState(
                        icon = Icons.Outlined.Videocam,
                        title = "No recordings yet",
                        description = "Capture your screen in full local quality with live annotations, internal audio, and zero watermarks.",
                        actionLabel = "Configure & Record",
                        onAction = onOpenRecordConfig,
                    )
                }
            } else {
                LastRecordingCard(
                    recording = lastRecording,
                    onEdit = { onOpenEditor(lastRecording) },
                    onShare = { onShareRecording(lastRecording) },
                    onClick = onOpenLibrary,
                )
            }
        }

        // Recent strip
        if (recordings.size > 1) {
            item {
                StudioSectionHeader(title = "Recent Captures")
                Spacer(Modifier.height(8.dp))
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(recordings.drop(1).take(6), key = { it.id }) { item ->
                        RecentRecordingTile(
                            recording = item,
                            onClick = { onOpenEditor(item) },
                        )
                    }
                }
            }
        }

        // Subtle brand footer
        item {
            Spacer(Modifier.height(4.dp))
            HorizontalDivider(color = StudioTheme.colors.borderSubtle)
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "CodeSun • Excellence in Every Line",
                    style = MaterialTheme.typography.labelSmall,
                    color = StudioTheme.colors.textMuted,
                )
                Text(
                    text = "100% On-Device",
                    style = MaterialTheme.typography.labelSmall,
                    color = StudioTheme.colors.textMuted,
                )
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun StatCard(
    label: String,
    value: String,
    sub: String,
    modifier: Modifier = Modifier,
) {
    StudioSurfaceCard(
        modifier = modifier,
        contentPadding = PaddingValues(12.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = sub,
            style = MaterialTheme.typography.bodySmall,
            color = StudioTheme.colors.textMuted,
            maxLines = 1,
        )
    }
}

@Composable
private fun QuickSettingTile(
    icon: ImageVector,
    label: String,
    value: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(74.dp),
        shape = RoundedCornerShape(12.dp),
        color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f) else StudioTheme.colors.border,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun LastRecordingCard(
    recording: RecordingEntity,
    onEdit: () -> Unit,
    onShare: () -> Unit,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    var thumb by remember(recording.uriString) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(recording.uriString) {
        thumb = VideoThumbnailLoader.loadVideoFrame(context, recording.uriString, 500_000L, 420)
    }

    StudioSurfaceCard(onClick = onClick, contentPadding = PaddingValues(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(width = 96.dp, height = 66.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .border(1.dp, StudioTheme.colors.borderSubtle, RoundedCornerShape(10.dp)),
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
                    Icon(
                        Icons.Outlined.VideoLibrary,
                        contentDescription = null,
                        tint = StudioTheme.colors.textMuted,
                    )
                }
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.background.copy(alpha = 0.72f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Outlined.PlayArrow, contentDescription = null, tint = MaterialTheme.colorScheme.onBackground, modifier = Modifier.size(16.dp))
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = recording.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = "${Formatters.formatDuration(recording.durationMs)} • ${Formatters.formatBytes(recording.fileSizeBytes)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${recording.width}×${recording.height} • ${recording.codec} • ${Formatters.formatRelativeDate(recording.createdAtMs)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        HorizontalDivider(color = StudioTheme.colors.borderSubtle)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onEdit) {
                Icon(Icons.Outlined.Edit, contentDescription = "Open in Editor", tint = MaterialTheme.colorScheme.onSurface)
            }
            IconButton(onClick = onShare) {
                Icon(Icons.Outlined.Share, contentDescription = "Share recording", tint = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

@Composable
private fun RecentRecordingTile(
    recording: RecordingEntity,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    var thumb by remember(recording.uriString) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(recording.uriString) {
        thumb = VideoThumbnailLoader.loadVideoFrame(context, recording.uriString, 500_000L, 280)
    }

    StudioSurfaceCard(
        onClick = onClick,
        modifier = Modifier.width(156.dp),
        contentPadding = PaddingValues(8.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(86.dp)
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
                Icon(Icons.Outlined.Videocam, contentDescription = null, tint = StudioTheme.colors.textMuted)
            }
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(MaterialTheme.colorScheme.background.copy(alpha = 0.82f))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                Text(
                    text = Formatters.formatDuration(recording.durationMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = recording.title,
            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
