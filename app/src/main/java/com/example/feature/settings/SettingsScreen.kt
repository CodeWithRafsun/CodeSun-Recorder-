package com.example.feature.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Policy
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.core.common.FilenameTemplate
import com.example.core.common.Formatters
import com.example.core.common.StudioActionRow
import com.example.core.common.StudioBadgePill
import com.example.core.common.StudioBrandMark
import com.example.core.common.StudioSectionHeader
import com.example.core.common.StudioSurfaceCard
import com.example.core.storage.ScreenshotFormat
import com.example.core.storage.StorageManager
import com.example.core.storage.StorageOverview
import com.example.core.storage.StudioSettings
import com.example.core.storage.ToolbarEdgePosition
import com.example.ui.theme.AccentPreset
import com.example.ui.theme.StudioTheme
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.UiDensity

@Composable
fun SettingsScreen(
    settings: StudioSettings,
    storageManager: StorageManager,
    storageOverview: StorageOverview,
    onUpdateSettings: ((StudioSettings) -> StudioSettings) -> Unit,
    onPickRecordingsFolder: () -> Unit,
    onPickScreenshotsFolder: () -> Unit,
    onPickAudioFolder: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showPrefixDialog by remember { mutableStateOf(false) }
    var prefixDraft by remember(settings.customPrefix) { mutableStateOf(settings.customPrefix) }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showLicensesDialog by remember { mutableStateOf(false) }
    var showReleaseDialog by remember { mutableStateOf(false) }

    val recFolder = remember(settings.recordingsFolderUri) {
        storageManager.getFolderDisplayName(settings.recordingsFolderUri, "Movies/CodeSun Screen Studio")
    }
    val shotFolder = remember(settings.screenshotsFolderUri) {
        storageManager.getFolderDisplayName(settings.screenshotsFolderUri, "Pictures/CodeSun Screenshots")
    }
    val audioFolder = remember(settings.audioFolderUri) {
        storageManager.getFolderDisplayName(settings.audioFolderUri, "Music/CodeSun Audio")
    }

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Column {
                Text("Settings", style = MaterialTheme.typography.headlineLarge)
                Text(
                    "Preferences, storage folders, appearance & privacy",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Appearance
        item {
            StudioSectionHeader("Appearance")
            Spacer(Modifier.height(8.dp))
            StudioSurfaceCard(contentPadding = PaddingValues(16.dp)) {
                Text("Theme Mode", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        val active = settings.themeMode == mode
                        Surface(
                            onClick = { onUpdateSettings { it.copy(themeMode = mode) } },
                            modifier = Modifier.weight(1f).height(44.dp),
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, if (active) MaterialTheme.colorScheme.primary else StudioTheme.colors.border),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    mode.displayName,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                Text("Accent Color", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AccentPreset.entries.forEach { preset ->
                        val selected = settings.accentPreset == preset
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(preset.primary)
                                .border(
                                    width = if (selected) 3.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.onBackground else StudioTheme.colors.border,
                                    shape = CircleShape,
                                )
                                .clickable { onUpdateSettings { it.copy(accentPreset = preset) } },
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = StudioTheme.colors.borderSubtle)
                Spacer(Modifier.height(10.dp))
                Text("UI Density", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    UiDensity.entries.forEach { density ->
                        val active = settings.uiDensity == density
                        Surface(
                            onClick = { onUpdateSettings { it.copy(uiDensity = density) } },
                            modifier = Modifier.weight(1f).height(42.dp),
                            shape = RoundedCornerShape(9.dp),
                            color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, if (active) MaterialTheme.colorScheme.primary else StudioTheme.colors.borderSubtle),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    density.displayName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Reduce Animations", style = MaterialTheme.typography.titleSmall)
                    Switch(
                        checked = settings.reduceMotion,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(reduceMotion = v) } },
                    )
                }
            }
        }

        // Floating Controls
        item {
            StudioSectionHeader("Floating Controls")
            Spacer(Modifier.height(8.dp))
            StudioSurfaceCard(contentPadding = PaddingValues(16.dp)) {
                Text("Default Edge Position", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ToolbarEdgePosition.entries.forEach { pos ->
                        val active = settings.floatingPosition == pos
                        Surface(
                            onClick = { onUpdateSettings { it.copy(floatingPosition = pos) } },
                            modifier = Modifier.weight(1f).height(40.dp),
                            shape = RoundedCornerShape(8.dp),
                            color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    pos.id.replaceFirstChar { it.uppercase() },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Opacity", style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(64.dp))
                    Slider(
                        value = settings.floatingOpacity,
                        onValueChange = { v -> onUpdateSettings { it.copy(floatingOpacity = v) } },
                        valueRange = 0.45f..1.0f,
                        modifier = Modifier.weight(1f),
                    )
                    Text("${(settings.floatingOpacity * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Compact Mode Default", style = MaterialTheme.typography.titleSmall)
                    Switch(
                        checked = settings.floatingCompactMode,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(floatingCompactMode = v) } },
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Auto-Show Drawing Bar", style = MaterialTheme.typography.titleSmall)
                    Switch(
                        checked = settings.showDrawingToolbarDefault,
                        onCheckedChange = { v -> onUpdateSettings { it.copy(showDrawingToolbarDefault = v) } },
                    )
                }
            }
        }

        // Storage & File Naming
        item {
            StudioSectionHeader("Storage & Naming")
            Spacer(Modifier.height(8.dp))
            StudioSurfaceCard(contentPadding = PaddingValues(vertical = 4.dp)) {
                StudioActionRow(
                    icon = Icons.Outlined.FolderOpen,
                    title = "Recordings Folder",
                    subtitle = "$recFolder • ${Formatters.formatBytes(storageOverview.availableBytes)} free",
                    onClick = onPickRecordingsFolder,
                )
                HorizontalDivider(color = StudioTheme.colors.borderSubtle)
                StudioActionRow(
                    icon = Icons.Outlined.Image,
                    title = "Screenshots Folder",
                    subtitle = shotFolder,
                    onClick = onPickScreenshotsFolder,
                )
                HorizontalDivider(color = StudioTheme.colors.borderSubtle)
                StudioActionRow(
                    icon = Icons.Outlined.AudioFile,
                    title = "Extracted Audio Folder",
                    subtitle = audioFolder,
                    onClick = onPickAudioFolder,
                )
                HorizontalDivider(color = StudioTheme.colors.borderSubtle)
                StudioActionRow(
                    icon = Icons.Outlined.TextFields,
                    title = "Custom File Prefix",
                    subtitle = settings.customPrefix,
                    trailingText = "Edit",
                    onClick = { showPrefixDialog = true },
                )
                HorizontalDivider(color = StudioTheme.colors.borderSubtle)
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text("Filename Template", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilenameTemplate.entries.forEach { tpl ->
                            val active = settings.filenameTemplate == tpl
                            Surface(
                                onClick = { onUpdateSettings { it.copy(filenameTemplate = tpl) } },
                                modifier = Modifier.weight(1f).height(42.dp),
                                shape = RoundedCornerShape(8.dp),
                                color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                                border = BorderStroke(1.dp, if (active) MaterialTheme.colorScheme.primary else StudioTheme.colors.borderSubtle),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        tpl.displayName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Screenshot Format", style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ScreenshotFormat.entries.forEach { fmt ->
                                val active = settings.screenshotFormat == fmt
                                Surface(
                                    onClick = { onUpdateSettings { it.copy(screenshotFormat = fmt) } },
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                ) {
                                    Text(
                                        fmt.id.uppercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    )
                                }
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Organize Videos by Month", style = MaterialTheme.typography.titleSmall)
                        Switch(
                            checked = settings.autoOrganizeByDate,
                            onCheckedChange = { v -> onUpdateSettings { it.copy(autoOrganizeByDate = v) } },
                        )
                    }
                }
            }
        }

        // Privacy Guarantee
        item {
            StudioSectionHeader("Privacy & Offline Guarantee")
            Spacer(Modifier.height(8.dp))
            StudioSurfaceCard(contentPadding = PaddingValues(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Outlined.VerifiedUser, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Zero Network Permission", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "No INTERNET permission declared. All recording, annotation, editing, and storage remain strictly on-device.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StudioBadgePill("NO ADS")
                    StudioBadgePill("NO TRACKING")
                    StudioBadgePill("NO ACCOUNT")
                }
            }
        }

        // About
        item {
            StudioSectionHeader("About")
            Spacer(Modifier.height(8.dp))
            StudioSurfaceCard(contentPadding = PaddingValues(vertical = 4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    StudioBrandMark(size = 34.dp)
                    Column {
                        Text("CodeSun Screen Studio", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "v${BuildConfig.VERSION_NAME} • By CodeSun • Excellence in Every Line",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                HorizontalDivider(color = StudioTheme.colors.borderSubtle)
                StudioActionRow(
                    icon = Icons.Outlined.Code,
                    title = "GitHub Releases Build",
                    subtitle = "Reproducible offline APK distribution",
                    onClick = { showReleaseDialog = true },
                )
                HorizontalDivider(color = StudioTheme.colors.borderSubtle)
                StudioActionRow(
                    icon = Icons.Outlined.Info,
                    title = "Open-Source Licenses",
                    subtitle = "AndroidX, Jetpack Compose, Room, DataStore",
                    onClick = { showLicensesDialog = true },
                )
                HorizontalDivider(color = StudioTheme.colors.borderSubtle)
                StudioActionRow(
                    icon = Icons.Outlined.Policy,
                    title = "Privacy Policy",
                    subtitle = "100% local media processing",
                    onClick = { showPrivacyDialog = true },
                )
            }
            Spacer(Modifier.height(16.dp))
        }
    }

    if (showPrefixDialog) {
        AlertDialog(
            onDismissRequest = { showPrefixDialog = false },
            title = { Text("Custom Filename Prefix") },
            text = {
                OutlinedTextField(
                    value = prefixDraft,
                    onValueChange = { prefixDraft = it },
                    label = { Text("Prefix (letters, numbers, _ -)") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onUpdateSettings { it.copy(customPrefix = prefixDraft.trim().ifBlank { "CodeSun" }) }
                    showPrefixDialog = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showPrefixDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            title = { Text("Privacy Policy") },
            text = {
                Text(
                    "CodeSun Screen Studio collects zero personal data, runs zero analytics or advertising SDKs, and does not even request the Android INTERNET permission. All videos, screenshots, and extracted audio stay solely on your device in storage locations you choose.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = { TextButton(onClick = { showPrivacyDialog = false }) { Text("Close") } },
        )
    }

    if (showLicensesDialog) {
        AlertDialog(
            onDismissRequest = { showLicensesDialog = false },
            title = { Text("Open-Source Licenses") },
            text = {
                Text(
                    "Built with Kotlin, Jetpack Compose, Material 3, AndroidX Room, DataStore Preferences, DocumentFile, and Google Fonts (Space Grotesk, Inter, JetBrains Mono) bundled locally under Apache 2.0 / SIL OFL licenses.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = { TextButton(onClick = { showLicensesDialog = false }) { Text("Close") } },
        )
    }

    if (showReleaseDialog) {
        AlertDialog(
            onDismissRequest = { showReleaseDialog = false },
            title = { Text("GitHub Releases") },
            text = {
                Text(
                    "This project includes a GitHub Actions workflow (.github/workflows/android-release.yml) for automated debug/release APK builds and GitHub Release uploads using secret-backed keystore signing.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            },
            confirmButton = { TextButton(onClick = { showReleaseDialog = false }) { Text("Close") } },
        )
    }
}
