package com.example.feature.recorder

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.MediaMetadataRetriever
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.view.Display
import android.view.Surface
import androidx.core.app.NotificationCompat
import com.example.CodeSunApp
import com.example.MainActivity
import com.example.R
import com.example.core.common.Formatters
import com.example.core.media.VideoCodecOption
import com.example.core.permissions.PermissionManager
import com.example.core.storage.AudioSourceOption
import com.example.core.storage.RecordingEntity
import com.example.core.storage.ScreenshotEntity
import com.example.core.storage.StudioSettings
import com.example.feature.annotation.AnnotationOverlayService
import com.example.feature.overlay.FloatingControlService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class ScreenRecordingService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var timerJob: Job? = null
    private var countdownJob: Job? = null

    private var mediaProjection: MediaProjection? = null
    private var mediaRecorder: MediaRecorder? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var internalRecorder: InternalAudioVideoRecorder? = null
    private var activeTempFile: File? = null
    private var activeSettings: StudioSettings? = null
    private var activeWidth = 1080
    private var activeHeight = 1920
    private var activeBitrate = 8_000_000
    private var activeDisplayName = "CSS_recording.mp4"
    private var activeStartWallMs = 0L
    private var pauseAccumulatedMs = 0L
    private var lastResumeWallMs = 0L
    private var wakeLock: PowerManager.WakeLock? = null

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            stopAndSave()
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                @Suppress("DEPRECATION")
                val data: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }
                val isInstantScreenshot = intent.getBooleanExtra(EXTRA_INSTANT_SCREENSHOT, false)
                if (resultCode == Activity.RESULT_OK && data != null) {
                    if (isInstantScreenshot) {
                        startForegroundCompat(buildNotification("Capturing screenshot…", false))
                        captureSingleScreenshotFromIntent(resultCode, data)
                    } else {
                        startRecordingFlow(resultCode, data)
                    }
                } else {
                    RecordingStateHolder.update {
                        it.copy(phase = RecordingPhase.ERROR, errorMessage = "Screen capture permission was denied.")
                    }
                    stopSelf()
                }
            }
            ACTION_PAUSE_RESUME -> togglePauseResume()
            ACTION_STOP -> stopAndSave()
            ACTION_SCREENSHOT -> captureScreenshotDuringRecording()
            ACTION_TOGGLE_MIC -> toggleMicMute()
            ACTION_TOGGLE_DRAWING -> toggleDrawingOverlay()
        }
        return START_NOT_STICKY
    }

    private fun startRecordingFlow(resultCode: Int, data: Intent) {
        serviceScope.launch {
            val repo = (application as CodeSunApp).repository
            val settings = repo.settings.first()
            activeSettings = settings

            val needsMic = settings.audioSource == AudioSourceOption.MICROPHONE ||
                settings.audioSource == AudioSourceOption.INTERNAL_AND_MIC
            val hasMic = PermissionManager.hasRecordAudio(this@ScreenRecordingService)

            val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                var type = ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && needsMic && hasMic) {
                    type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                }
                type
            } else {
                0
            }
            startForegroundCompat(buildNotification("Preparing recording…", false), fgsType)

            // Check storage
            val overview = repo.storageManager.getStorageOverview()
            if (overview.isCriticalSpace) {
                RecordingStateHolder.update {
                    it.copy(phase = RecordingPhase.ERROR, errorMessage = "Storage critically low (< 250 MB). Free up space before recording.")
                }
                stopSelf()
                return@launch
            }

            // Thermal awareness check (API 29+)
            val thermalNote = checkThermalStatus()

            // Countdown
            val countdown = settings.countdownSeconds
            if (countdown > 0) {
                RecordingStateHolder.update {
                    it.copy(
                        phase = RecordingPhase.COUNTDOWN,
                        countdownRemaining = countdown,
                        thermalNotice = thermalNote,
                        errorMessage = null,
                    )
                }
                for (i in countdown downTo 1) {
                    RecordingStateHolder.update { it.copy(countdownRemaining = i) }
                    delay(1000L)
                }
            }

            // Acquire MediaProjection
            val mpm = getSystemService(MediaProjectionManager::class.java)
            val projection = mpm?.getMediaProjection(resultCode, data)
            if (projection == null) {
                RecordingStateHolder.update {
                    it.copy(phase = RecordingPhase.ERROR, errorMessage = "Could not obtain MediaProjection session.")
                }
                stopSelf()
                return@launch
            }
            mediaProjection = projection
            projection.registerCallback(projectionCallback, Handler(Looper.getMainLooper()))

            // Resolve dimensions & bitrate
            val displayManager = getSystemService(DisplayManager::class.java)
            val rotation = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: Surface.ROTATION_0
            val isLandscape = rotation == Surface.ROTATION_90 || rotation == Surface.ROTATION_270
            val dims = repo.capabilities.resolveDimensions(settings.resolution, settings.orientation, isLandscape)
            activeWidth = dims.width
            activeHeight = dims.height
            activeBitrate = if (settings.autoBitrate) {
                repo.capabilities.recommendedBitrateBps(dims, settings.fps, settings.codec)
            } else {
                settings.customBitrateMbps * 1_000_000
            }

            val seq = repo.preferences.nextSequenceNumber()
            activeDisplayName = Formatters.generateFileName(
                settings.filenameTemplate,
                settings.customPrefix,
                seq,
                "mp4",
            )
            val tempFile = repo.storageManager.getTempRecordingFile(activeDisplayName)
            activeTempFile = tempFile

            val effectiveAudio = if (needsMic && !hasMic) {
                if (settings.audioSource == AudioSourceOption.INTERNAL_AND_MIC && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    AudioSourceOption.INTERNAL
                } else {
                    AudioSourceOption.SILENT
                }
            } else {
                settings.audioSource
            }

            val started = try {
                val useInternalPipeline = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                    (effectiveAudio == AudioSourceOption.INTERNAL || effectiveAudio == AudioSourceOption.INTERNAL_AND_MIC)

                if (useInternalPipeline) {
                    val rec = InternalAudioVideoRecorder(
                        mediaProjection = projection,
                        outputFile = tempFile,
                        width = activeWidth,
                        height = activeHeight,
                        densityDpi = repo.capabilities.densityDpi,
                        fps = settings.fps,
                        bitrateBps = activeBitrate,
                        codecOption = settings.codec,
                        audioSource = effectiveAudio,
                        sampleRate = settings.audioSampleRate,
                    )
                    rec.start()
                    internalRecorder = rec
                } else {
                    startMediaRecorderPipeline(
                        projection = projection,
                        outputFile = tempFile,
                        settings = settings,
                        effectiveAudio = effectiveAudio,
                        densityDpi = repo.capabilities.densityDpi,
                    )
                }
                true
            } catch (e: Exception) {
                RecordingStateHolder.update {
                    it.copy(
                        phase = RecordingPhase.ERROR,
                        errorMessage = "Encoder failed: ${e.message ?: "Unsupported configuration"}",
                    )
                }
                false
            }

            if (!started) {
                cleanupHardware()
                stopSelf()
                return@launch
            }

            if (settings.keepScreenOn) acquireWakeLock()

            activeStartWallMs = System.currentTimeMillis()
            lastResumeWallMs = activeStartWallMs
            pauseAccumulatedMs = 0L

            RecordingStateHolder.update {
                it.copy(
                    phase = RecordingPhase.RECORDING,
                    elapsedMs = 0L,
                    countdownRemaining = 0,
                    activeWidth = activeWidth,
                    activeHeight = activeHeight,
                    activeFps = settings.fps,
                    activeCodec = settings.codec.shortName,
                    activeAudioSource = effectiveAudio,
                    isMicMuted = false,
                    thermalNotice = thermalNote,
                    errorMessage = null,
                )
            }

            updateNotification("Recording 00:00 • ${activeHeight}p ${settings.fps}fps", false)
            startTimerLoop()

            if (settings.showFloatingOnRecord && PermissionManager.hasOverlayPermission(this@ScreenRecordingService)) {
                FloatingControlService.start(this@ScreenRecordingService)
            }
            if (settings.showDrawingToolbarDefault && PermissionManager.hasOverlayPermission(this@ScreenRecordingService)) {
                AnnotationOverlayService.start(this@ScreenRecordingService)
                RecordingStateHolder.update { it.copy(isDrawingOverlayActive = true) }
            }
        }
    }

    private fun startMediaRecorderPipeline(
        projection: MediaProjection,
        outputFile: File,
        settings: StudioSettings,
        effectiveAudio: AudioSourceOption,
        densityDpi: Int,
    ) {
        val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(this)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }

        val encoder = when (settings.codec) {
            VideoCodecOption.H265 -> MediaRecorder.VideoEncoder.HEVC
            VideoCodecOption.H264 -> MediaRecorder.VideoEncoder.H264
        }

        recorder.apply {
            if (effectiveAudio == AudioSourceOption.MICROPHONE) {
                setAudioSource(MediaRecorder.AudioSource.MIC)
            }
            setVideoSource(MediaRecorder.VideoSource.SURFACE)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setOutputFile(outputFile.absolutePath)
            setVideoSize(activeWidth, activeHeight)
            setVideoEncoder(encoder)
            setVideoEncodingBitRate(activeBitrate)
            setVideoFrameRate(settings.fps)
            if (effectiveAudio == AudioSourceOption.MICROPHONE) {
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioSamplingRate(settings.audioSampleRate)
                setAudioEncodingBitRate(128_000)
            }
            prepare()
        }

        virtualDisplay = projection.createVirtualDisplay(
            "CodeSunRecorder",
            activeWidth,
            activeHeight,
            densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            recorder.surface,
            null,
            null,
        )
        recorder.start()
        mediaRecorder = recorder
    }

    private fun togglePauseResume() {
        val current = RecordingStateHolder.state.value.phase
        if (current == RecordingPhase.RECORDING) {
            pauseAccumulatedMs += (System.currentTimeMillis() - lastResumeWallMs).coerceAtLeast(0L)
            runCatching { mediaRecorder?.pause() }
            runCatching { internalRecorder?.pause() }
            RecordingStateHolder.update { it.copy(phase = RecordingPhase.PAUSED) }
            updateNotification("Paused • ${Formatters.formatDuration(pauseAccumulatedMs)}", true)
        } else if (current == RecordingPhase.PAUSED) {
            lastResumeWallMs = System.currentTimeMillis()
            runCatching { mediaRecorder?.resume() }
            runCatching { internalRecorder?.resume() }
            RecordingStateHolder.update { it.copy(phase = RecordingPhase.RECORDING) }
            updateNotification("Recording ${Formatters.formatDuration(pauseAccumulatedMs)}", false)
        }
    }

    private fun toggleMicMute() {
        val nextMuted = !RecordingStateHolder.state.value.isMicMuted
        internalRecorder?.setMicMuted(nextMuted)
        RecordingStateHolder.update { it.copy(isMicMuted = nextMuted) }
    }

    private fun toggleDrawingOverlay() {
        if (!PermissionManager.hasOverlayPermission(this)) return
        val next = !RecordingStateHolder.state.value.isDrawingOverlayActive
        if (next) {
            AnnotationOverlayService.start(this)
        } else {
            AnnotationOverlayService.stop(this)
        }
        RecordingStateHolder.update { it.copy(isDrawingOverlayActive = next) }
    }

    private fun captureSingleScreenshotFromIntent(resultCode: Int, data: Intent) {
        serviceScope.launch {
            val mpm = getSystemService(MediaProjectionManager::class.java)
            val projection = mpm?.getMediaProjection(resultCode, data)
            if (projection == null) {
                stopSelf()
                return@launch
            }
            mediaProjection = projection
            projection.registerCallback(projectionCallback, Handler(Looper.getMainLooper()))
            delay(350L)
            performScreenshotWithProjection(projection)
            cleanupHardware()
            stopSelf()
        }
    }

    private fun captureScreenshotDuringRecording() {
        val projection = mediaProjection ?: return
        serviceScope.launch {
            performScreenshotWithProjection(projection)
        }
    }

    private suspend fun performScreenshotWithProjection(projection: MediaProjection) {
        val repo = (application as CodeSunApp).repository
        val settings = repo.settings.first()
        val w = repo.capabilities.nativeWidth
        val h = repo.capabilities.nativeHeight
        val dpi = repo.capabilities.densityDpi

        val bitmap: Bitmap? = withContext(Dispatchers.IO) {
            val reader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2)
            val vd = projection.createVirtualDisplay(
                "CodeSunScreenshot",
                w,
                h,
                dpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface,
                null,
                null,
            )
            try {
                Thread.sleep(220)
                val image = reader.acquireLatestImage() ?: return@withContext null
                val plane = image.planes[0]
                val buffer = plane.buffer
                val pixelStride = plane.pixelStride
                val rowStride = plane.rowStride
                val rowPadding = rowStride - pixelStride * w
                val raw = Bitmap.createBitmap(w + rowPadding / pixelStride, h, Bitmap.Config.ARGB_8888)
                raw.copyPixelsFromBuffer(buffer)
                image.close()
                if (rowPadding == 0) raw else Bitmap.createBitmap(raw, 0, 0, w, h)
            } catch (_: Exception) {
                null
            } finally {
                runCatching { vd?.release() }
                runCatching { reader.close() }
            }
        }

        if (bitmap != null) {
            val seq = repo.preferences.nextSequenceNumber()
            val name = Formatters.generateFileName(
                settings.filenameTemplate,
                "${settings.customPrefix}_Shot",
                seq,
                settings.screenshotFormat.ext,
            )
            val target = repo.storageManager.saveBitmapScreenshot(
                bitmap = bitmap,
                displayName = name,
                format = settings.screenshotFormat,
                customFolderUri = settings.screenshotsFolderUri,
            )
            val sizeBytes = target.file?.length() ?: (bitmap.byteCount / 6L)
            repo.screenshotDao.insert(
                ScreenshotEntity(
                    title = name.substringBeforeLast('.'),
                    uriString = target.uri.toString(),
                    filePath = target.file?.absolutePath,
                    width = bitmap.width,
                    height = bitmap.height,
                    fileSizeBytes = sizeBytes,
                    format = settings.screenshotFormat.id.uppercase(),
                )
            )
            bitmap.recycle()
            RecordingStateHolder.update {
                it.copy(
                    lastScreenshotTimestamp = System.currentTimeMillis(),
                    lastMessage = "Screenshot saved: $name",
                )
            }
        }
    }

    private fun stopAndSave() {
        val phase = RecordingStateHolder.state.value.phase
        if (phase == RecordingPhase.IDLE || phase == RecordingPhase.SAVING) return

        RecordingStateHolder.update { it.copy(phase = RecordingPhase.SAVING) }
        timerJob?.cancel()
        countdownJob?.cancel()

        val tempFile = activeTempFile
        val settings = activeSettings
        val displayName = activeDisplayName
        val recordedElapsed = if (phase == RecordingPhase.PAUSED) {
            pauseAccumulatedMs
        } else {
            pauseAccumulatedMs + (System.currentTimeMillis() - lastResumeWallMs).coerceAtLeast(0L)
        }

        AnnotationOverlayService.stop(this)
        FloatingControlService.stop(this)

        serviceScope.launch(Dispatchers.IO) {
            cleanupHardware()
            val repo = (application as CodeSunApp).repository

            if (tempFile != null && tempFile.exists() && tempFile.length() > 10_000L) {
                val target = repo.storageManager.saveVideoToDestination(
                    sourceFile = tempFile,
                    displayName = displayName,
                    customFolderUri = settings?.recordingsFolderUri,
                    autoOrganizeByDate = settings?.autoOrganizeByDate ?: false,
                )
                val retriever = MediaMetadataRetriever()
                val durationMs = runCatching {
                    retriever.setDataSource(tempFile.absolutePath)
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: recordedElapsed
                }.getOrDefault(recordedElapsed)
                runCatching { retriever.release() }

                val entity = RecordingEntity(
                    title = displayName.removeSuffix(".mp4"),
                    uriString = target.uri.toString(),
                    filePath = target.file?.absolutePath,
                    durationMs = durationMs.coerceAtLeast(recordedElapsed),
                    fileSizeBytes = tempFile.length(),
                    width = activeWidth,
                    height = activeHeight,
                    fps = settings?.fps ?: 30,
                    codec = settings?.codec?.shortName ?: "H.264",
                    audioSource = RecordingStateHolder.state.value.activeAudioSource.displayName,
                    bitrateBps = activeBitrate,
                )
                val id = repo.recordingDao.insert(entity)
                tempFile.delete()

                RecordingStateHolder.update {
                    RecordingSessionState(
                        phase = RecordingPhase.IDLE,
                        lastSavedRecording = entity.copy(id = id),
                        lastMessage = "Saved ${displayName}",
                    )
                }
            } else {
                tempFile?.delete()
                RecordingStateHolder.update {
                    RecordingSessionState(
                        phase = RecordingPhase.IDLE,
                        lastMessage = "Recording stopped (no video data written).",
                    )
                }
            }

            withContext(Dispatchers.Main) {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
    }

    private fun startTimerLoop() {
        timerJob?.cancel()
        timerJob = serviceScope.launch {
            while (true) {
                val s = RecordingStateHolder.state.value
                if (s.phase == RecordingPhase.RECORDING) {
                    val elapsed = pauseAccumulatedMs + (System.currentTimeMillis() - lastResumeWallMs).coerceAtLeast(0L)
                    RecordingStateHolder.update { it.copy(elapsedMs = elapsed) }
                    if (activeSettings?.showRecordingNotification != false) {
                        updateNotification(
                            "Recording ${Formatters.formatDuration(elapsed)} • ${activeHeight}p ${activeSettings?.fps ?: 30}fps",
                            false,
                        )
                    }
                }
                delay(500L)
            }
        }
    }

    private fun cleanupHardware() {
        runCatching { internalRecorder?.stop() }
        internalRecorder = null
        runCatching { mediaRecorder?.stop() }
        runCatching { mediaRecorder?.reset() }
        runCatching { mediaRecorder?.release() }
        mediaRecorder = null
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        runCatching { mediaProjection?.unregisterCallback(projectionCallback) }
        runCatching { mediaProjection?.stop() }
        mediaProjection = null
        releaseWakeLock()
    }

    private fun acquireWakeLock() {
        val pm = getSystemService(PowerManager::class.java)
        wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "CodeSun::RecordingLock")?.apply {
            acquire(2 * 60 * 60 * 1000L)
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null
    }

    private fun checkThermalStatus(): String? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val pm = getSystemService(PowerManager::class.java)
            return when (pm?.currentThermalStatus) {
                PowerManager.THERMAL_STATUS_SEVERE,
                PowerManager.THERMAL_STATUS_CRITICAL,
                PowerManager.THERMAL_STATUS_EMERGENCY,
                -> "Device is warm. Consider 720p/30fps for stability."
                else -> null
            }
        }
        return null
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_recording),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.notification_channel_recording_desc)
            }
            nm?.createNotificationChannel(channel)
        }
    }

    private fun startForegroundCompat(notification: Notification, type: Int = 0) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && type != 0) {
            startForeground(NOTIFICATION_ID, notification, type)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotification(content: String, isPaused: Boolean) {
        val nm = getSystemService(NotificationManager::class.java)
        nm?.notify(NOTIFICATION_ID, buildNotification(content, isPaused))
    }

    private fun buildNotification(content: String, isPaused: Boolean): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val pauseIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, ScreenRecordingService::class.java).apply { action = ACTION_PAUSE_RESUME },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val shotIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, ScreenRecordingService::class.java).apply { action = ACTION_SCREENSHOT },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stopIntent = PendingIntent.getService(
            this,
            3,
            Intent(this, ScreenRecordingService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.presence_video_online)
            .setContentTitle("CodeSun Screen Studio")
            .setContentText(content)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setSilent(true)
            .addAction(0, if (isPaused) "Resume" else "Pause", pauseIntent)
            .addAction(0, "Shot", shotIntent)
            .addAction(0, "Stop", stopIntent)
            .build()
    }

    override fun onDestroy() {
        timerJob?.cancel()
        countdownJob?.cancel()
        cleanupHardware()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val CHANNEL_ID = "codesun_recording_channel"
        const val NOTIFICATION_ID = 1001
        const val ACTION_START = "com.example.recorder.ACTION_START"
        const val ACTION_PAUSE_RESUME = "com.example.recorder.ACTION_PAUSE_RESUME"
        const val ACTION_STOP = "com.example.recorder.ACTION_STOP"
        const val ACTION_SCREENSHOT = "com.example.recorder.ACTION_SCREENSHOT"
        const val ACTION_TOGGLE_MIC = "com.example.recorder.ACTION_TOGGLE_MIC"
        const val ACTION_TOGGLE_DRAWING = "com.example.recorder.ACTION_TOGGLE_DRAWING"

        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_RESULT_DATA = "result_data"
        const val EXTRA_INSTANT_SCREENSHOT = "instant_screenshot"

        fun startRecording(context: Context, resultCode: Int, data: Intent) {
            val intent = Intent(context, ScreenRecordingService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, data)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun takeInstantScreenshot(context: Context, resultCode: Int, data: Intent) {
            val intent = Intent(context, ScreenRecordingService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, data)
                putExtra(EXTRA_INSTANT_SCREENSHOT, true)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun sendAction(context: Context, action: String) {
            context.startService(Intent(context, ScreenRecordingService::class.java).apply { this.action = action })
        }
    }
}
