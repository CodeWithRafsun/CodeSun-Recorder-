package com.example.core.storage

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.example.core.media.DeviceMediaCapabilities
import com.example.core.media.HardwareEncoderDetector
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File

class StudioRepository(private val context: Context) {
    private val appContext = context.applicationContext
    private val database = StudioDatabase.getInstance(appContext)
    val recordingDao = database.recordingDao()
    val screenshotDao = database.screenshotDao()
    val editorProjectDao = database.editorProjectDao()
    val preferences = StudioPreferencesRepository(appContext)
    val storageManager = StorageManager(appContext)

    val capabilities: DeviceMediaCapabilities by lazy {
        HardwareEncoderDetector.detect(appContext)
    }

    val recordings: Flow<List<RecordingEntity>> = recordingDao.observeAll()
    val recentRecordings: Flow<List<RecordingEntity>> = recordingDao.observeRecent(5)
    val screenshots: Flow<List<ScreenshotEntity>> = screenshotDao.observeAll()
    val editorProjects: Flow<List<EditorProjectEntity>> = editorProjectDao.observeAll()
    val settings: Flow<StudioSettings> = preferences.settingsFlow

    val totalStudioBytes: Flow<Long> = recordings.map { list -> list.sumOf { it.fileSizeBytes } }

    suspend fun renameRecording(id: Long, newTitle: String) {
        val clean = newTitle.trim()
        if (clean.isNotEmpty()) recordingDao.rename(id, clean)
    }

    suspend fun deleteRecording(entity: RecordingEntity) {
        storageManager.deleteMedia(entity.uriString, entity.filePath)
        recordingDao.deleteById(entity.id)
    }

    suspend fun deleteRecordings(entities: List<RecordingEntity>) {
        entities.forEach { storageManager.deleteMedia(it.uriString, it.filePath) }
        recordingDao.deleteByIds(entities.map { it.id })
    }

    suspend fun renameScreenshot(id: Long, newTitle: String) {
        val clean = newTitle.trim()
        if (clean.isNotEmpty()) screenshotDao.rename(id, clean)
    }

    suspend fun deleteScreenshot(entity: ScreenshotEntity) {
        storageManager.deleteMedia(entity.uriString, entity.filePath)
        screenshotDao.deleteById(entity.id)
    }

    suspend fun importVideoUri(uri: Uri): RecordingEntity? = withContext(Dispatchers.IO) {
        try {
            val retriever = MediaMetadataRetriever()
            retriever.setDataSource(appContext, uri)
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val bitrate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toIntOrNull() ?: 0
            val mime = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE) ?: "video/mp4"
            retriever.release()

            val sizeBytes = try {
                appContext.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length.coerceAtLeast(0L) } ?: 0L
            } catch (_: Exception) {
                0L
            }

            val name = queryDisplayName(uri) ?: "Imported_${System.currentTimeMillis()}.mp4"
            val entity = RecordingEntity(
                title = name.removeSuffix(".mp4").removeSuffix(".mkv"),
                uriString = uri.toString(),
                durationMs = durationMs,
                fileSizeBytes = sizeBytes,
                width = width,
                height = height,
                fps = 30,
                codec = if (mime.contains("hevc", ignoreCase = true)) "HEVC" else "H.264",
                audioSource = "Imported",
                bitrateBps = bitrate,
                createdAtMs = System.currentTimeMillis(),
                mimeType = mime,
            )
            val id = recordingDao.insert(entity)
            entity.copy(id = id)
        } catch (_: Exception) {
            null
        }
    }

    suspend fun recoverInterruptedRecordings(): Int = withContext(Dispatchers.IO) {
        val dir = File(appContext.cacheDir, "active_recordings")
        if (!dir.exists()) return@withContext 0
        val files = dir.listFiles { f -> f.isFile && f.extension.equals("mp4", ignoreCase = true) && f.length() > 64_000L }
            ?: return@withContext 0
        var recovered = 0
        files.forEach { file ->
            try {
                val target = storageManager.saveVideoToDestination(
                    sourceFile = file,
                    displayName = "Recovered_${file.name}",
                    customFolderUri = null,
                    autoOrganizeByDate = false,
                )
                val retriever = MediaMetadataRetriever()
                val duration = runCatching {
                    retriever.setDataSource(file.absolutePath)
                    val d = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                    val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
                    val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
                    Triple(d, w, h)
                }.getOrDefault(Triple(0L, 0, 0))
                runCatching { retriever.release() }
                if (duration.first > 0L) {
                    recordingDao.insert(
                        RecordingEntity(
                            title = target.displayName.removeSuffix(".mp4"),
                            uriString = target.uri.toString(),
                            filePath = target.file?.absolutePath,
                            durationMs = duration.first,
                            fileSizeBytes = file.length(),
                            width = duration.second,
                            height = duration.third,
                            audioSource = "Recovered",
                        )
                    )
                    recovered++
                }
                file.delete()
            } catch (_: Exception) {
                // Leave file or skip corrupted temp
            }
        }
        recovered
    }

    private fun queryDisplayName(uri: Uri): String? {
        return try {
            appContext.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        } catch (_: Exception) {
            null
        }
    }
}
