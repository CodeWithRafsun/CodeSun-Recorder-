package com.example

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MovieCreation
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.FiberManualRecord
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MovieCreation
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.common.Formatters
import com.example.core.common.StudioBrandMark
import com.example.core.permissions.PermissionManager
import com.example.core.storage.AudioSourceOption
import com.example.core.storage.RecordingEntity
import com.example.core.storage.StudioSettings
import com.example.feature.annotation.AnnotationStudioOverlay
import com.example.feature.editor.EditorScreen
import com.example.feature.gallery.RecordingsScreen
import com.example.feature.home.HomeScreen
import com.example.feature.overlay.FloatingControlService
import com.example.feature.recorder.RecordScreen
import com.example.feature.recorder.RecordingPhase
import com.example.feature.recorder.RecordingStateHolder
import com.example.feature.recorder.ScreenRecordingService
import com.example.feature.settings.SettingsScreen
import com.example.ui.theme.CodeSunScreenStudioTheme
import com.example.ui.theme.StudioTheme
import kotlinx.coroutines.launch

enum class StudioDestination(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    HOME("Home", Icons.Filled.Home, Icons.Outlined.Home),
    RECORD("Record", Icons.Filled.FiberManualRecord, Icons.Outlined.FiberManualRecord),
    LIBRARY("Library", Icons.Filled.VideoLibrary, Icons.Outlined.VideoLibrary),
    EDITOR("Editor", Icons.Filled.MovieCreation, Icons.Outlined.MovieCreation),
    SETTINGS("Settings", Icons.Filled.Settings, Icons.Outlined.Settings),
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val repository = (application as CodeSunApp).repository

        setContent {
            val settings by repository.settings.collectAsStateWithLifecycle(initialValue = StudioSettings())
            CodeSunScreenStudioTheme(
                themeMode = settings.themeMode,
                accentPreset = settings.accentPreset,
                uiDensity = settings.uiDensity,
                reduceMotion = settings.reduceMotion,
            ) {
                CodeSunStudioAppRoot(repository = repository, settings = settings)
            }
        }
    }
}

@Composable
private fun CodeSunStudioAppRoot(
    repository: com.example.core.storage.StudioRepository,
    settings: StudioSettings,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val recordings by repository.recordings.collectAsStateWithLifecycle(initialValue = emptyList())
    val screenshots by repository.screenshots.collectAsStateWithLifecycle(initialValue = emptyList())
    val totalBytes by repository.totalStudioBytes.collectAsStateWithLifecycle(initialValue = 0L)
    val sessionState by RecordingStateHolder.state.collectAsState()

    val capabilities = remember { repository.capabilities }
    val storageOverview = remember(totalBytes) { repository.storageManager.getStorageOverview(totalBytes) }

    var currentDestination by remember { mutableStateOf(StudioDestination.HOME) }
    var editorTarget by remember { mutableStateOf<RecordingEntity?>(null) }
    var showAnnotationStudio by remember { mutableStateOf(false) }
    var pendingInstantScreenshot by remember { mutableStateOf(false) }
    var permissions by remember { mutableStateOf(PermissionManager.getStatus(context)) }

    // Attempt recovery of interrupted recordings once on launch
    LaunchedEffect(Unit) {
        val recovered = repository.recoverInterruptedRecordings()
        if (recovered > 0) {
            snackbarHostState.showSnackbar("Recovered $recovered interrupted recording(s).")
        }
    }

    // Surface service status messages
    LaunchedEffect(sessionState.lastMessage) {
        sessionState.lastMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            RecordingStateHolder.clearMessages()
        }
    }

    // Permission & Projection launchers
    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        permissions = PermissionManager.getStatus(context)
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        permissions = PermissionManager.getStatus(context)
    }

    val overlaySettingsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        permissions = PermissionManager.getStatus(context)
    }

    val projectionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            if (pendingInstantScreenshot) {
                pendingInstantScreenshot = false
                ScreenRecordingService.takeInstantScreenshot(context, result.resultCode, result.data!!)
            } else {
                ScreenRecordingService.startRecording(context, result.resultCode, result.data!!)
            }
        } else {
            pendingInstantScreenshot = false
            scope.launch { snackbarHostState.showSnackbar("Screen capture permission cancelled.") }
        }
    }

    val importVideoLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            scope.launch {
                val imported = repository.importVideoUri(uri)
                if (imported != null) {
                    editorTarget = imported
                    currentDestination = StudioDestination.EDITOR
                    snackbarHostState.showSnackbar("Imported ${imported.title}")
                } else {
                    snackbarHostState.showSnackbar("Could not read selected video file.")
                }
            }
        }
    }

    val recFolderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            repository.storageManager.persistTreePermission(uri)
            scope.launch { repository.preferences.update { it.copy(recordingsFolderUri = uri.toString()) } }
        }
    }
    val shotFolderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            repository.storageManager.persistTreePermission(uri)
            scope.launch { repository.preferences.update { it.copy(screenshotsFolderUri = uri.toString()) } }
        }
    }
    val audioFolderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            repository.storageManager.persistTreePermission(uri)
            scope.launch { repository.preferences.update { it.copy(audioFolderUri = uri.toString()) } }
        }
    }

    fun launchScreenCapture(instantScreenshot: Boolean) {
        if (!instantScreenshot) {
            val needsMic = settings.audioSource == AudioSourceOption.MICROPHONE ||
                settings.audioSource == AudioSourceOption.INTERNAL_AND_MIC
            if (needsMic && !PermissionManager.hasRecordAudio(context)) {
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                return
            }
        }
        pendingInstantScreenshot = instantScreenshot
        val mpm = context.getSystemService(MediaProjectionManager::class.java)
        val intent = mpm?.createScreenCaptureIntent()
        if (intent != null) projectionLauncher.launch(intent)
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        val isWide = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!isWide) {
                    Column {
                        HorizontalDivider(color = StudioTheme.colors.border)
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            windowInsets = WindowInsets.navigationBars,
                        ) {
                            StudioDestination.entries.forEach { dest ->
                                val selected = currentDestination == dest
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { currentDestination = dest },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = dest.label,
                                            tint = if (selected && dest == StudioDestination.RECORD && sessionState.phase == RecordingPhase.RECORDING) {
                                                StudioTheme.colors.recordingActive
                                            } else if (selected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = dest.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    ),
                                )
                            }
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (isWide) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        header = {
                            Box(modifier = Modifier.padding(vertical = 12.dp)) {
                                StudioBrandMark(size = 28.dp)
                            }
                        },
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        StudioDestination.entries.forEach { dest ->
                            val selected = currentDestination == dest
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentDestination = dest },
                                icon = {
                                    Icon(
                                        if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label,
                                    )
                                },
                                label = { Text(dest.label, style = MaterialTheme.typography.labelSmall) },
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // Live recording status strip when navigating away from Record
                    if (sessionState.isSessionActive && currentDestination != StudioDestination.RECORD) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = androidx.compose.foundation.BorderStroke(1.dp, StudioTheme.colors.border),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 720.dp)
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (sessionState.phase == RecordingPhase.PAUSED) StudioTheme.colors.warning
                                            else StudioTheme.colors.recordingActive
                                        ),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (sessionState.phase == RecordingPhase.PAUSED) "PAUSED • ${Formatters.formatDuration(sessionState.elapsedMs)}"
                                    else "REC • ${Formatters.formatDuration(sessionState.elapsedMs)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.weight(1f),
                                )
                                IconButton(onClick = { ScreenRecordingService.sendAction(context, ScreenRecordingService.ACTION_PAUSE_RESUME) }) {
                                    Icon(
                                        if (sessionState.phase == RecordingPhase.PAUSED) Icons.Outlined.PlayArrow else Icons.Outlined.Pause,
                                        contentDescription = "Pause or resume",
                                    )
                                }
                                IconButton(onClick = { ScreenRecordingService.sendAction(context, ScreenRecordingService.ACTION_STOP) }) {
                                    Icon(Icons.Outlined.Stop, contentDescription = "Stop recording", tint = StudioTheme.colors.recordingActive)
                                }
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .widthIn(max = 780.dp),
                    ) {
                        when (currentDestination) {
                            StudioDestination.HOME -> HomeScreen(
                                settings = settings,
                                capabilities = capabilities,
                                recordings = recordings,
                                screenshotsCount = screenshots.size,
                                storageOverview = storageOverview,
                                sessionState = sessionState,
                                onQuickRecord = {
                                    if (sessionState.isSessionActive) {
                                        currentDestination = StudioDestination.RECORD
                                    } else {
                                        launchScreenCapture(false)
                                    }
                                },
                                onInstantScreenshot = { launchScreenCapture(true) },
                                onOpenAnnotationStudio = { showAnnotationStudio = true },
                                onOpenRecordConfig = { currentDestination = StudioDestination.RECORD },
                                onOpenLibrary = { currentDestination = StudioDestination.LIBRARY },
                                onOpenEditor = { rec ->
                                    editorTarget = rec
                                    currentDestination = StudioDestination.EDITOR
                                },
                                onShareRecording = { rec ->
                                    repository.storageManager.shareMedia(rec.uriString, rec.mimeType, rec.title)
                                },
                                onCycleAudioSource = {
                                    val available = AudioSourceOption.entries.filter {
                                        capabilities.supportsInternalAudio ||
                                            (it != AudioSourceOption.INTERNAL && it != AudioSourceOption.INTERNAL_AND_MIC)
                                    }
                                    val idx = available.indexOf(settings.audioSource).coerceAtLeast(0)
                                    val next = available[(idx + 1) % available.size]
                                    scope.launch { repository.preferences.update { it.copy(audioSource = next) } }
                                },
                                onToggleFloatingControls = {
                                    scope.launch { repository.preferences.update { it.copy(showFloatingOnRecord = !it.showFloatingOnRecord) } }
                                },
                                onCycleCountdown = {
                                    val choices = listOf(0, 3, 5, 10)
                                    val idx = choices.indexOf(settings.countdownSeconds).coerceAtLeast(0)
                                    scope.launch { repository.preferences.update { it.copy(countdownSeconds = choices[(idx + 1) % choices.size]) } }
                                },
                                onToggleCodec = {
                                    val hasHevc = capabilities.codecCapabilities[com.example.core.media.VideoCodecOption.H265]?.supported == true
                                    if (hasHevc) {
                                        scope.launch {
                                            repository.preferences.update {
                                                val next = if (it.codec == com.example.core.media.VideoCodecOption.H264) {
                                                    com.example.core.media.VideoCodecOption.H265
                                                } else {
                                                    com.example.core.media.VideoCodecOption.H264
                                                }
                                                it.copy(codec = next)
                                            }
                                        }
                                    } else {
                                        scope.launch { snackbarHostState.showSnackbar("HEVC encoder is not supported on this device.") }
                                    }
                                },
                                onOpenStorageSettings = { currentDestination = StudioDestination.SETTINGS },
                            )

                            StudioDestination.RECORD -> RecordScreen(
                                settings = settings,
                                capabilities = capabilities,
                                permissions = permissions,
                                sessionState = sessionState,
                                onUpdateSettings = { transform -> scope.launch { repository.preferences.update(transform) } },
                                onStartRecording = { launchScreenCapture(false) },
                                onPauseResume = { ScreenRecordingService.sendAction(context, ScreenRecordingService.ACTION_PAUSE_RESUME) },
                                onStopRecording = { ScreenRecordingService.sendAction(context, ScreenRecordingService.ACTION_STOP) },
                                onTakeScreenshot = {
                                    if (sessionState.phase == RecordingPhase.RECORDING || sessionState.phase == RecordingPhase.PAUSED) {
                                        ScreenRecordingService.sendAction(context, ScreenRecordingService.ACTION_SCREENSHOT)
                                    } else {
                                        launchScreenCapture(true)
                                    }
                                },
                                onToggleMicMute = { ScreenRecordingService.sendAction(context, ScreenRecordingService.ACTION_TOGGLE_MIC) },
                                onOpenAnnotationStudio = { showAnnotationStudio = true },
                                onToggleFloatingToolbar = {
                                    if (sessionState.isFloatingOverlayActive) {
                                        FloatingControlService.stop(context)
                                    } else {
                                        FloatingControlService.start(context)
                                    }
                                },
                                onRequestMicPermission = { micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                                onRequestNotificationPermission = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                },
                                onRequestOverlayPermission = { overlaySettingsLauncher.launch(PermissionManager.overlaySettingsIntent(context)) },
                            )

                            StudioDestination.LIBRARY -> RecordingsScreen(
                                recordings = recordings,
                                screenshots = screenshots,
                                onImportVideo = { importVideoLauncher.launch(arrayOf("video/*")) },
                                onOpenEditor = { rec ->
                                    editorTarget = rec
                                    currentDestination = StudioDestination.EDITOR
                                },
                                onRenameRecording = { id, name -> scope.launch { repository.renameRecording(id, name) } },
                                onDeleteRecording = { rec -> scope.launch { repository.deleteRecording(rec) } },
                                onDeleteMultipleRecordings = { list -> scope.launch { repository.deleteRecordings(list) } },
                                onShareRecording = { rec -> repository.storageManager.shareMedia(rec.uriString, rec.mimeType, rec.title) },
                                onRenameScreenshot = { id, name -> scope.launch { repository.renameScreenshot(id, name) } },
                                onDeleteScreenshot = { shot -> scope.launch { repository.deleteScreenshot(shot) } },
                                onShareScreenshot = { shot ->
                                    val mime = if (shot.format.equals("PNG", true)) "image/png" else "image/jpeg"
                                    repository.storageManager.shareMedia(shot.uriString, mime, shot.title)
                                },
                            )

                            StudioDestination.EDITOR -> EditorScreen(
                                repository = repository,
                                recordings = recordings,
                                selectedRecording = editorTarget,
                                onSelectRecording = { editorTarget = it },
                                onImportVideo = { importVideoLauncher.launch(arrayOf("video/*")) },
                                onShowMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
                            )

                            StudioDestination.SETTINGS -> SettingsScreen(
                                settings = settings,
                                storageManager = repository.storageManager,
                                storageOverview = storageOverview,
                                onUpdateSettings = { transform -> scope.launch { repository.preferences.update(transform) } },
                                onPickRecordingsFolder = { recFolderPicker.launch(null) },
                                onPickScreenshotsFolder = { shotFolderPicker.launch(null) },
                                onPickAudioFolder = { audioFolderPicker.launch(null) },
                            )
                        }
                    }
                }
            }
        }

        if (showAnnotationStudio) {
            AnnotationStudioOverlay(
                repository = repository,
                onClose = { showAnnotationStudio = false },
                onSaved = { msg ->
                    scope.launch { snackbarHostState.showSnackbar(msg) }
                },
            )
        }
    }
}
