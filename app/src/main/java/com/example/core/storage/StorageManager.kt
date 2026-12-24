package com.example.core.storage

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class StorageOverview(
    val totalBytes: Long,
    val availableBytes: Long,
    val usedByStudioBytes: Long,
    val isLowSpace: Boolean,
    val isCriticalSpace: Boolean,
) {
    val usedFraction: Float
        get() = if (totalBytes > 0L) ((totalBytes - availableBytes).toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
}

data class CreatedMediaTarget(
    val uri: Uri,
    val file: File?,
    val displayName: String,
    val isMediaStore: Boolean,
)

class StorageManager(private val context: Context) {
    private val appContext = context.applicationContext

    fun getStorageOverview(usedByStudioBytes: Long = 0L): StorageOverview {
        return try {
            val path = appContext.getExternalFilesDir(null) ?: appContext.filesDir
            val stat = StatFs(path.absolutePath)
            val total = stat.totalBytes
            val avail = stat.availableBytes
            StorageOverview(
                totalBytes = total,
                availableBytes = avail,
                usedByStudioBytes = usedByStudioBytes,
                isLowSpace = avail < 1_000_000_000L, // < 1 GB
                isCriticalSpace = avail < 250_000_000L, // < 250 MB
            )
        } catch (_: Exception) {
            StorageOverview(0L, 0L, usedByStudioBytes, false, false)
        }
    }

    fun getTempRecordingFile(name: String): File {
        val dir = File(appContext.cacheDir, "active_recordings").apply { mkdirs() }
        return File(dir, name)
    }

    fun getTempExportFile(name: String): File {
        val dir = File(appContext.cacheDir, "exports").apply { mkdirs() }
        return File(dir, name)
    }

    fun getFolderDisplayName(uriString: String?, defaultLabel: String): String {
        if (uriString.isNullOrBlank()) return defaultLabel
        return try {
            val doc = DocumentFile.fromTreeUri(appContext, Uri.parse(uriString))
            doc?.name ?: defaultLabel
        } catch (_: Exception) {
            defaultLabel
        }
    }

    fun persistTreePermission(uri: Uri) {
        try {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            appContext.contentResolver.takePersistableUriPermission(uri, flags)
        } catch (_: Exception) {
            // Provider may not support persistable permissions
        }
    }

    suspend fun saveVideoToDestination(
        sourceFile: File,
        displayName: String,
        customFolderUri: String?,
        autoOrganizeByDate: Boolean,
    ): CreatedMediaTarget = withContext(Dispatchers.IO) {
        // 1) Try user-selected SAF tree first
        if (!customFolderUri.isNullOrBlank()) {
            val saved = saveFileToSafTree(sourceFile, displayName, "video/mp4", Uri.parse(customFolderUri))
            if (saved != null) return@withContext saved
        }

        // 2) Save via MediaStore (Movies/CodeSun Screen Studio[/yyyy-MM])
        val dateSub = if (autoOrganizeByDate) {
            "/" + SimpleDateFormat("yyyy-MM", Locale.US).format(Date())
        } else {
            ""
        }
        val relative = "${Environment.DIRECTORY_MOVIES}/CodeSun Screen Studio$dateSub"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, relative)
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val uri = appContext.contentResolver.insert(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                values,
            )
            if (uri != null) {
                try {
                    appContext.contentResolver.openOutputStream(uri)?.use { out ->
                        sourceFile.inputStream().use { inp -> inp.copyTo(out) }
                    }
                    values.clear()
                    values.put(MediaStore.Video.Media.IS_PENDING, 0)
                    appContext.contentResolver.update(uri, values, null, null)
                    return@withContext CreatedMediaTarget(uri, null, displayName, true)
                } catch (_: Exception) {
                    appContext.contentResolver.delete(uri, null, null)
                }
            }
        }

        // 3) Fallback to app-specific external Movies directory (no permissions needed)
        val fallbackDir = File(
            appContext.getExternalFilesDir(Environment.DIRECTORY_MOVIES),
            "CodeSun Screen Studio",
        ).apply { mkdirs() }
        val target = File(fallbackDir, displayName)
        sourceFile.copyTo(target, overwrite = true)
        val uri = FileProvider.getUriForFile(
            appContext,
            "${appContext.packageName}.fileprovider",
            target,
        )
        CreatedMediaTarget(uri, target, displayName, false)
    }

    suspend fun saveAudioToDestination(
        sourceFile: File,
        displayName: String,
        mimeType: String,
        customFolderUri: String?,
    ): CreatedMediaTarget = withContext(Dispatchers.IO) {
        if (!customFolderUri.isNullOrBlank()) {
            val saved = saveFileToSafTree(sourceFile, displayName, mimeType, Uri.parse(customFolderUri))
            if (saved != null) return@withContext saved
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Audio.Media.MIME_TYPE, mimeType)
                put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/CodeSun Audio")
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
            val uri = appContext.contentResolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
            if (uri != null) {
                try {
                    appContext.contentResolver.openOutputStream(uri)?.use { out ->
                        sourceFile.inputStream().use { inp -> inp.copyTo(out) }
                    }
                    values.clear()
                    values.put(MediaStore.Audio.Media.IS_PENDING, 0)
                    appContext.contentResolver.update(uri, values, null, null)
                    return@withContext CreatedMediaTarget(uri, null, displayName, true)
                } catch (_: Exception) {
                    appContext.contentResolver.delete(uri, null, null)
                }
            }
        }
        val dir = File(appContext.getExternalFilesDir(Environment.DIRECTORY_MUSIC), "CodeSun Audio").apply { mkdirs() }
        val target = File(dir, displayName)
        sourceFile.copyTo(target, overwrite = true)
        val uri = FileProvider.getUriForFile(appContext, "${appContext.packageName}.fileprovider", target)
        CreatedMediaTarget(uri, target, displayName, false)
    }

    suspend fun saveBitmapScreenshot(
        bitmap: Bitmap,
        displayName: String,
        format: ScreenshotFormat,
        customFolderUri: String?,
    ): CreatedMediaTarget = withContext(Dispatchers.IO) {
        val compressFormat = if (format == ScreenshotFormat.PNG) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
        val quality = if (format == ScreenshotFormat.PNG) 100 else 92

        if (!customFolderUri.isNullOrBlank()) {
            try {
                val tree = DocumentFile.fromTreeUri(appContext, Uri.parse(customFolderUri))
                val file = tree?.createFile(format.mime, displayName)
                if (file != null) {
                    appContext.contentResolver.openOutputStream(file.uri)?.use { out ->
                        bitmap.compress(compressFormat, quality, out)
                    }
                    return@withContext CreatedMediaTarget(file.uri, null, displayName, false)
                }
            } catch (_: Exception) {
                // Fall back to MediaStore
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Images.Media.MIME_TYPE, format.mime)
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/CodeSun Screenshots")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val uri = appContext.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            if (uri != null) {
                try {
                    appContext.contentResolver.openOutputStream(uri)?.use { out ->
                        bitmap.compress(compressFormat, quality, out)
                    }
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    appContext.contentResolver.update(uri, values, null, null)
                    return@withContext CreatedMediaTarget(uri, null, displayName, true)
                } catch (_: Exception) {
                    appContext.contentResolver.delete(uri, null, null)
                }
            }
        }

        val dir = File(appContext.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "CodeSun Screenshots").apply { mkdirs() }
        val target = File(dir, displayName)
        target.outputStream().use { out -> bitmap.compress(compressFormat, quality, out) }
        val uri = FileProvider.getUriForFile(appContext, "${appContext.packageName}.fileprovider", target)
        CreatedMediaTarget(uri, target, displayName, false)
    }

    private fun saveFileToSafTree(
        sourceFile: File,
        displayName: String,
        mimeType: String,
        treeUri: Uri,
    ): CreatedMediaTarget? {
        return try {
            val tree = DocumentFile.fromTreeUri(appContext, treeUri) ?: return null
            if (!tree.canWrite()) return null
            val doc = tree.createFile(mimeType, displayName) ?: return null
            appContext.contentResolver.openOutputStream(doc.uri)?.use { out ->
                sourceFile.inputStream().use { inp -> inp.copyTo(out) }
            }
            CreatedMediaTarget(doc.uri, null, displayName, false)
        } catch (_: Exception) {
            null
        }
    }

    suspend fun deleteMedia(uriString: String, filePath: String?): Boolean = withContext(Dispatchers.IO) {
        var deleted = false
        if (!filePath.isNullOrBlank()) {
            val f = File(filePath)
            if (f.exists()) deleted = f.delete()
        }
        try {
            val uri = Uri.parse(uriString)
            if (uri.scheme == "content") {
                val rows = appContext.contentResolver.delete(uri, null, null)
                if (rows > 0) deleted = true
            }
        } catch (_: Exception) {
            // Best effort
        }
        deleted
    }

    fun shareMedia(uriString: String, mimeType: String, title: String) {
        try {
            val uri = Uri.parse(uriString)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(send, title).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            appContext.startActivity(chooser)
        } catch (_: Exception) {
            // Ignored if no handler
        }
    }
}
