package com.example.feature.recorder

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.FiberManualRecord
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.common.Formatters
import com.example.core.common.StudioBadgePill
import com.example.core.common.StudioOutlineButton
import com.example.core.common.StudioPrimaryButton
import com.example.core.common.StudioSectionHeader
import com.example.core.common.StudioSurfaceCard
import com.example.core.media.DeviceMediaCapabilities
import com.example.core.media.OrientationOption
import com.example.core.media.ResolutionOption
import com.example.core.media.VideoCodecOption
import com.example.core.permissions.PermissionStatus
import com.example.core.storage.AudioSourceOption
import com.example.core.storage.StudioSettings
import com.example.feature.audio.AudioLevelMonitor
import com.example.ui.theme.StudioTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecordScreen(
    settings: StudioSettings,
    capabilities: DeviceMediaCapabilities,
    permissions: PermissionStatus,
    sessionState: RecordingSessionState,
    onUpdateSettings: ((StudioSettings) -> StudioSettings) -> Unit,
    onStartRecording: () -> Unit,
    onPauseResume: () -> Unit,
    onStopRecording: () -> Unit,
    onTakeScreenshot: () -> Unit,
    onToggleMicMute: () -> Unit,
    onOpenAnnotationStudio: () -> Unit,
    onToggleFloatingToolbar: () -> Unit,
    onRequestMicPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val audioMonitor = remember { AudioLevelMonitor(context) }
    val micLevel by audioMonitor.level.collectAsState()

    val needsMic = settings.audioSource == AudioSourceOption.MICROPHONE ||
        settings.audioSource == AudioSourceOption.INTERNAL_AND_MIC

    DisposableEffect(permissions.hasRecordAudio, needsMic, sessionState.phase) {
        if (permissions.hasRecordAudio && needsMic && sessionState.phase == RecordingPhase.IDLE) {
            audioMonitor.start(scope, settings.audioSampleRate)
        } else {
            audioMonitor.stop()
        }
        onDispose { audioMonitor.stop() }
    }

    val supportedRes = capabilities.supportedResolutions[settings.codec] ?: listOf(ResolutionOption.P720)
    val supportedFps = capabilities.supportedFpsByCodec[settings.codec] ?: listOf(30)
    val dims = capabilities.resolveDimensions(settings.resolution, settings.orientation, false)
    val autoBps = capabilities.recommendedBitrateBps(dims, settings.fps, settings.codec)
    val effectiveBps = if (settings.autoBitrate) autoBps else settings.customBitrateMbps * 1_000_000

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("Record Studio", style = MaterialTheme.typography.headlineLarge)
                    Text(
                        "Native MediaProjection • ${dims.width}×${dims.height} • ${Formatters.formatBitrate(effectiveBps)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                StudioBadgePill(
                    text = when (sessionState.phase) {
                        RecordingPhase.RECORDING -> "REC"
                        RecordingPhase.PAUSED -> "PAUSED"
                        RecordingPhase.COUNTDOWN -> "COUNTDOWN"
                        RecordingPhase.SAVING -> "SAVING"
                        RecordingPhase.ERROR -> "ERROR"
                        RecordingPhase.IDLE -> "STANDBY"
                    },
                    leadingDotColor = when (sessionState.phase) {
                        RecordingPhase.RECORDING -> StudioTheme.colors.recordingActive
                        RecordingPhase.PAUSED -> StudioTheme.colors.warning
                        else -> MaterialTheme.colorScheme.primary
                    },
                )
            }
        }

        // Primary transport console
        item {
            StudioSurfaceCard(contentPadding = PaddingValues(20.dp)) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = when (sessionState.phase) {
                            RecordingPhase.COUNTDOWN -> "00:0${sessionState.countdownRemaining}"
                            else -> Formatters.formatDuration(sessionState.elapsedMs)
                        },
                        style = MaterialTheme.typography.displayLarge.copy(fontWeight = FontWeight.Bold),
                        color = if (sessionState.phase == RecordingPhase.RECORDING) {
                            StudioTheme.colors.recordingActive
                        } else {
                            MaterialTheme.colorScheme.onBackground
                        },
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = when (sessionState.phase) {
                            RecordingPhase.RECORDING -> "Capturing live screen • Controls excluded"
                            RecordingPhase.PAUSED -> "Recording paused • Resume anytime"
                            RecordingPhase.COUNTDOWN -> "Starting capture in ${sessionState.countdownRemaining}s…"
                            RecordingPhase.SAVING -> "Finalizing MP4 and saving locally…"
                            else -> "${settings.resolution.label} • ${settings.fps} FPS • ${settings.codec.shortName}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    sessionState.thermalNotice?.let { note ->
                        Spacer(Modifier.height(8.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = StudioTheme.colors.warning, modifier = Modifier.size(16.dp))
                            Text(note, style = MaterialTheme.typography.bodySmall, color = StudioTheme.colors.warning)
                        }
                    }
                    sessionState.errorMessage?.let { err ->
                        Spacer(Modifier.height(8.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = StudioTheme.colors.recordingActive, modifier = Modifier.size(16.dp))
                            Text(err, style = MaterialTheme.typography.bodySmall, color = StudioTheme.colors.recordingActive)
                        }
                    }
                    Spacer(Modifier.height(18.dp))

                    if (!sessionState.isSessionActive) {
                        StudioPrimaryButton(
                            text = "Start Screen Recording",
                            icon = Icons.Outlined.FiberManualRecord,
                            onClick = onStartRecording,
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "record_start_button",
                        )
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            StudioOutlineButton(
                                text = if (sessionState.phase == RecordingPhase.PAUSED) "Resume" else "Pause",
                                icon = if (sessionState.phase == RecordingPhase.PAUSED) Icons.Outlined.PlayArrow else Icons.Outlined.Pause,
                                onClick = onPauseResume,
                                modifier = Modifier.weight(1f),
                                testTag = "record_pause_button",
                            )
                            StudioPrimaryButton(
                                text = "Stop & Save",
                                icon = Icons.Outlined.Stop,
                                onClick = onStopRecording,
                                containerColor = StudioTheme.colors.recordingActive,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.weight(1f),
                                testTag = "record_stop_button",
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        StudioOutlineButton(
                            text = "Shot",
                            icon = Icons.Outlined.CameraAlt,
                            onClick = onTakeScreenshot,
                            modifier = Modifier.weight(1f),
                        )
                        StudioOutlineButton(
                            text = "Draw",
                            icon = Icons.Outlined.Brush,
                            onClick = onOpenAnnotationStudio,
                            modifier = Modifier.weight(1f),
                        )
                        if (sessionState.isSessionActive) {
                            StudioOutlineButton(
                                text = if (sessionState.isMicMuted) "Muted" else "Mic",
                                icon = if (sessionState.isMicMuted) Icons.Outlined.MicOff else Icons.Outlined.Mic,
                                onClick = onToggleMicMute,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }

        // Permissions Readiness
        if (!permissions.allCoreGranted) {
            item {
                StudioSectionHeader(title = "Permissions Required")
                Spacer(Modifier.height(8.dp))
                StudioSurfaceCard(contentPadding = PaddingValues(12.dp)) {
                    PermissionRow(
                        icon = Icons.Outlined.Mic,
                        label = "Microphone Access",
                        granted = permissions.hasRecordAudio,
                        onGrant = onRequestMicPermission,
                    )
                    HorizontalDivider(color = StudioTheme.colors.borderSubtle)
                    PermissionRow(
                        icon = Icons.Outlined.NotificationsActive,
                        label = "Recording Notification",
                        granted = permissions.hasNotifications,
                        onGrant = onRequestNotificationPermission,
                    )
                    HorizontalDivider(color = StudioTheme.colors.borderSubtle)
                    PermissionRow(
                        icon = Icons.Outlined.Layers,
                        label = "Floating Overlay & Drawing",
                        granted = permissions.hasOverlay,
                        onGrant = onRequestOverlayPermission,
                    )
                }
            }
        }

        // Audio Configuration + Live Level Monitor
        item {
            StudioSectionHeader(title = "Audio Capture")
            Spacer(Modifier.height(8.dp))
            StudioSurfaceCard(contentPadding = PaddingValues(16.dp)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AudioSourceOption.entries.forEach { src ->
                        val isInternal = src == AudioSourceOption.INTERNAL || src == AudioSourceOption.INTERNAL_AND_MIC
                        val supported = !isInternal || capabilities.supportsInternalAudio
                        OptionChip(
                            label = if (supported) src.displayName else "${src.displayName} (API 29+)",
                            selected = settings.audioSource == src,
                            enabled = supported,
                            onClick = { onUpdateSettings { it.copy(audioSource = src) } },
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                Text(
                    text = if (settings.audioSource == AudioSourceOption.INTERNAL || settings.audioSource == AudioSourceOption.INTERNAL_AND_MIC) {
                        "Note: Android blocks internal capture for DRM or protected apps."
                    } else {
                        settings.audioSource.subtitle
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                if (needsMic) {
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            Icons.Outlined.GraphicEq,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text("Mic Level", style = MaterialTheme.typography.labelSmall)
                        LinearProgressIndicator(
                            progress = { micLevel },
                            modifier = Modifier
                                .weight(1f)
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp)),
                            color = if (micLevel > 0.85f) StudioTheme.colors.recordingActive else MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Sample Rate:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    capabilities.supportedSampleRates.forEach { rate ->
                        OptionChip(
                            label = "${rate / 1000.0} kHz".replace(".0", ""),
                            selected = settings.audioSampleRate == rate,
                            enabled = true,
                            onClick = { onUpdateSettings { it.copy(audioSampleRate = rate) } },
                        )
                    }
                }
            }
        }

        // Video Quality Matrix (dynamically detected hardware capabilities)
        item {
            StudioSectionHeader(title = "Video Encoding & Hardware")
            Spacer(Modifier.height(8.dp))
            StudioSurfaceCard(contentPadding = PaddingValues(16.dp)) {
                Text("Codec", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VideoCodecOption.entries.forEach { codec ->
                        val cap = capabilities.codecCapabilities[codec]
                        val ok = cap?.supported == true
                        OptionChip(
                            label = buildString {
                                append(codec.displayName)
                                if (ok && cap?.hardwareAccelerated == true) append(" • HW")
                                if (!ok) append(" (N/A)")
                            },
                            selected = settings.codec == codec,
                            enabled = ok,
                            onClick = {
                                onUpdateSettings { s ->
                                    val validRes = capabilities.supportedResolutions[codec] ?: listOf(ResolutionOption.P720)
                                    val validFps = capabilities.supportedFpsByCodec[codec] ?: listOf(30)
                                    s.copy(
                                        codec = codec,
                                        resolution = if (s.resolution in validRes) s.resolution else validRes.last(),
                                        fps = if (s.fps in validFps) s.fps else validFps.last(),
                                    )
                                }
                            },
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))
                Text("Resolution (Hardware-Verified)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ResolutionOption.entries.forEach { res ->
                        val supported = res in supportedRes
                        OptionChip(
                            label = if (supported) res.shortLabel else "${res.shortLabel} (N/A)",
                            selected = settings.resolution == res,
                            enabled = supported,
                            onClick = { onUpdateSettings { it.copy(resolution = res) } },
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))
                Text("Frame Rate", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(15, 24, 30, 48, 60).forEach { fps ->
                        val supported = fps in supportedFps
                        OptionChip(
                            label = "$fps",
                            selected = settings.fps == fps,
                            enabled = supported,
                            onClick = { onUpdateSettings { it.copy(fps = fps) } },
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text("Automatic Bitrate", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Recommended: ${Formatters.formatBitrate(autoBps)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = settings.autoBitrate,
                        onCheckedChange = { checked -> onUpdateSettings { it.copy(autoBitrate = checked) } },
                    )
                }

                if (!settings.autoBitrate) {
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "${settings.customBitrateMbps} Mbps",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.width(68.dp),
                        )
                        Slider(
                            value = settings.customBitrateMbps.toFloat(),
                            onValueChange = { v -> onUpdateSettings { it.copy(customBitrateMbps = v.toInt()) } },
                            valueRange = 2f..capabilities.maxRecommendedBitrateMbps.toFloat().coerceAtLeast(16f),
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        // Capture Behavior
        item {
            StudioSectionHeader(title = "Capture Behavior")
            Spacer(Modifier.height(8.dp))
            StudioSurfaceCard(contentPadding = PaddingValues(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.Timer, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text("Countdown", style = MaterialTheme.typography.titleSmall)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0, 3, 5, 10).forEach { sec ->
                            OptionChip(
                                label = if (sec == 0) "Off" else "${sec}s",
                                selected = settings.countdownSeconds == sec,
                                enabled = true,
                                onClick = { onUpdateSettings { it.copy(countdownSeconds = sec) } },
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.ScreenRotation, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text("Orientation", style = MaterialTheme.typography.titleSmall)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OrientationOption.entries.forEach { ori ->
                            OptionChip(
                                label = ori.id.replaceFirstChar { it.uppercase() },
                                selected = settings.orientation == ori,
                                enabled = true,
                                onClick = { onUpdateSettings { it.copy(orientation = ori) } },
                            )
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
                HorizontalDivider(color = StudioTheme.colors.borderSubtle)
                ToggleSettingRow(
                    icon = Icons.Outlined.Layers,
                    title = "Floating Control Toolbar",
                    subtitle = "Draggable controls excluded from recording",
                    checked = settings.showFloatingOnRecord,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(showFloatingOnRecord = v) } },
                )
                if (permissions.hasOverlay) {
                    StudioOutlineButton(
                        text = if (sessionState.isFloatingOverlayActive) "Hide Floating Toolbar" else "Preview Floating Toolbar",
                        onClick = onToggleFloatingToolbar,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    )
                }
                HorizontalDivider(color = StudioTheme.colors.borderSubtle)
                ToggleSettingRow(
                    icon = Icons.Outlined.WbSunny,
                    title = "Prevent Screen Dimming",
                    subtitle = "Keep device awake while capturing",
                    checked = settings.keepScreenOn,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(keepScreenOn = v) } },
                )
                HorizontalDivider(color = StudioTheme.colors.borderSubtle)
                ToggleSettingRow(
                    icon = Icons.Outlined.NotificationsActive,
                    title = "Show Status Notification",
                    subtitle = "Live timer & quick Stop/Pause actions",
                    checked = settings.showRecordingNotification,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(showRecordingNotification = v) } },
                )
                HorizontalDivider(color = StudioTheme.colors.borderSubtle)
                ToggleSettingRow(
                    icon = Icons.Outlined.TouchApp,
                    title = "Touch Highlight Reminder",
                    subtitle = "Pairs with Developer Options Show Taps",
                    checked = settings.showTouchVisualizer,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(showTouchVisualizer = v) } },
                )
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun OptionChip(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(9.dp),
        color = when {
            !enabled -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
            selected -> MaterialTheme.colorScheme.primary
            else -> MaterialTheme.colorScheme.surfaceVariant
        },
        border = BorderStroke(
            1.dp,
            when {
                !enabled -> StudioTheme.colors.borderSubtle
                selected -> MaterialTheme.colorScheme.primary
                else -> StudioTheme.colors.border
            },
        ),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            ),
            color = when {
                !enabled -> StudioTheme.colors.textMuted
                selected -> MaterialTheme.colorScheme.onPrimary
                else -> MaterialTheme.colorScheme.onSurface
            },
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 12.dp),
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun PermissionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    granted: Boolean,
    onGrant: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (granted) Icons.Outlined.CheckCircle else icon,
            contentDescription = null,
            tint = if (granted) StudioTheme.colors.success else StudioTheme.colors.warning,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        if (granted) {
            StudioBadgePill(text = "GRANTED", contentColor = StudioTheme.colors.success)
        } else {
            Surface(
                onClick = onGrant,
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.primary,
            ) {
                Text(
                    "Allow",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                )
            }
        }
    }
}

@Composable
private fun ToggleSettingRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
