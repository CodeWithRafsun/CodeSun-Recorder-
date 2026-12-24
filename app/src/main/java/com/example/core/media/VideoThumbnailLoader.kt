package com.example.core.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object VideoThumbnailLoader {
    private val cache = object : LruCache<String, Bitmap>(24 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }

    suspend fun loadVideoFrame(
        context: Context,
        uriString: String,
        timeUs: Long = 1_000_000L,
        maxWidth: Int = 360,
    ): Bitmap? = withContext(Dispatchers.IO) {
        val key = "$uriString@$timeUs@$maxWidth"
        cache.get(key)?.let { return@withContext it }

        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context.applicationContext, Uri.parse(uriString))
            val raw = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.frameAtTime
                ?: return@withContext null
            val scaled = scaleBitmapDown(raw, maxWidth)
            cache.put(key, scaled)
            scaled
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    suspend fun loadTimelineStrip(
        context: Context,
        uriString: String,
        durationMs: Long,
        count: Int = 8,
    ): List<Bitmap> = withContext(Dispatchers.IO) {
        if (durationMs <= 0L || count <= 0) return@withContext emptyList()
        val result = mutableListOf<Bitmap>()
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context.applicationContext, Uri.parse(uriString))
            val stepUs = (durationMs * 1000L) / count.coerceAtLeast(1)
            for (i in 0 until count) {
                val frame = retriever.getFrameAtTime(i * stepUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                if (frame != null) {
                    result.add(scaleBitmapDown(frame, 180))
                }
            }
        } catch (_: Exception) {
            // Return whatever loaded
        } finally {
            runCatching { retriever.release() }
        }
        result
    }

    suspend fun loadImageThumbnail(
        context: Context,
        uriString: String,
        maxWidth: Int = 480,
    ): Bitmap? = withContext(Dispatchers.IO) {
        val key = "img@$uriString@$maxWidth"
        cache.get(key)?.let { return@withContext it }
        try {
            val uri = Uri.parse(uriString)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            val sampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxWidth)
            val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            } ?: return@withContext null
            cache.put(key, decoded)
            decoded
        } catch (_: Exception) {
            null
        }
    }

    private fun scaleBitmapDown(src: Bitmap, maxWidth: Int): Bitmap {
        if (src.width <= maxWidth) return src
        val ratio = maxWidth.toFloat() / src.width.toFloat()
        val h = (src.height * ratio).toInt().coerceAtLeast(1)
        val out = Bitmap.createScaledBitmap(src, maxWidth, h, true)
        if (out != src) src.recycle()
        return out
    }

    private fun calculateInSampleSize(width: Int, height: Int, reqWidth: Int): Int {
        var inSampleSize = 1
        if (width > reqWidth) {
            val halfW = width / 2
            while (halfW / inSampleSize >= reqWidth) {
                inSampleSize *= 2
            }
        }
        return inSampleSize.coerceAtLeast(1)
    }
}
