package com.example.core.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.abs

data class ExportRequest(
    val sourceUriString: String,
    val trimStartMs: Long,
    val trimEndMs: Long,
    val durationMs: Long,
    val rotationDegrees: Int = 0,
    val muteAudio: Boolean = false,
    val speed: Float = 1.0f,
    val outputFile: File,
)

sealed interface ExportResult {
    data class Success(val file: File, val durationMs: Long, val sizeBytes: Long) : ExportResult
    data object Cancelled : ExportResult
    data class Error(val message: String) : ExportResult
}

object MediaExportEngine {

    /**
     * Lossless MediaExtractor + MediaMuxer trim, mute, rotation-hint, and optional speed retiming.
     */
    suspend fun exportMp4(
        context: Context,
        request: ExportRequest,
        isCancelled: () -> Boolean,
        onProgress: (Float) -> Unit,
    ): ExportResult = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        try {
            extractor.setDataSource(context.applicationContext, Uri.parse(request.sourceUriString), null)
            val trackCount = extractor.trackCount
            if (trackCount <= 0) return@withContext ExportResult.Error("No playable tracks found in source video.")

            muxer = MediaMuxer(request.outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            if (request.rotationDegrees != 0) {
                val normalized = ((request.rotationDegrees % 360) + 360) % 360
                muxer.setOrientationHint(normalized)
            }

            val indexMap = HashMap<Int, Int>()
            val dropAudioForSpeed = abs(request.speed - 1.0f) > 0.05f
            var maxBufferSize = 256 * 1024

            for (i in 0 until trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                val isVideo = mime.startsWith("video/")
                val isAudio = mime.startsWith("audio/")
                if (isVideo || (isAudio && !request.muteAudio && !dropAudioForSpeed)) {
                    extractor.selectTrack(i)
                    val dstIdx = muxer.addTrack(format)
                    indexMap[i] = dstIdx
                    if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                        maxBufferSize = maxOf(maxBufferSize, format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE))
                    }
                }
            }

            if (indexMap.isEmpty()) {
                return@withContext ExportResult.Error("No compatible video or audio tracks to export.")
            }

            val startUs = (request.trimStartMs.coerceAtLeast(0L)) * 1000L
            val endUs = (request.trimEndMs.coerceAtLeast(request.trimStartMs + 200L)) * 1000L
            val spanUs = (endUs - startUs).coerceAtLeast(1_000L)
            val speed = request.speed.coerceIn(0.25f, 4.0f)

            muxer.start()
            extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)

            val buffer = ByteBuffer.allocate(maxBufferSize.coerceAtLeast(512 * 1024))
            val info = MediaCodec.BufferInfo()
            var firstSampleUs = -1L

            while (true) {
                if (isCancelled()) {
                    runCatching { muxer.stop() }
                    runCatching { muxer.release() }
                    request.outputFile.delete()
                    return@withContext ExportResult.Cancelled
                }

                val trackIdx = extractor.sampleTrackIndex
                if (trackIdx < 0) break

                val sampleTimeUs = extractor.sampleTime
                if (sampleTimeUs > endUs) break

                val dstTrack = indexMap[trackIdx]
                if (dstTrack == null) {
                    extractor.advance()
                    continue
                }

                buffer.clear()
                val size = extractor.readSampleData(buffer, 0)
                if (size < 0) break

                if (sampleTimeUs >= startUs) {
                    if (firstSampleUs < 0L) firstSampleUs = sampleTimeUs
                    val relativeUs = (sampleTimeUs - firstSampleUs).coerceAtLeast(0L)
                    info.offset = 0
                    info.size = size
                    info.presentationTimeUs = (relativeUs / speed).toLong()
                    val sampleFlags = extractor.sampleFlags
                    info.flags = if ((sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                        MediaCodec.BUFFER_FLAG_KEY_FRAME
                    } else {
                        0
                    }
                    muxer.writeSampleData(dstTrack, buffer, info)
                    val progress = ((sampleTimeUs - startUs).toFloat() / spanUs.toFloat()).coerceIn(0f, 1f)
                    onProgress(progress)
                }

                extractor.advance()
            }

            onProgress(1f)
            runCatching { muxer.stop() }
            runCatching { muxer.release() }
            muxer = null

            val outDurationMs = ((spanUs / 1000L) / speed).toLong().coerceAtLeast(100L)
            ExportResult.Success(
                file = request.outputFile,
                durationMs = outDurationMs,
                sizeBytes = request.outputFile.length(),
            )
        } catch (e: Exception) {
            runCatching { muxer?.release() }
            request.outputFile.delete()
            ExportResult.Error(e.message ?: "Export failed during muxing.")
        } finally {
            runCatching { extractor.release() }
        }
    }

    /**
     * Extracts the audio track from a video container into a standalone M4A file.
     */
    suspend fun extractAudioM4a(
        context: Context,
        sourceUriString: String,
        outputFile: File,
        onProgress: (Float) -> Unit,
    ): ExportResult = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        try {
            extractor.setDataSource(context.applicationContext, Uri.parse(sourceUriString), null)
            var audioTrack = -1
            var durationUs = 0L
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrack = i
                    if (fmt.containsKey(MediaFormat.KEY_DURATION)) {
                        durationUs = fmt.getLong(MediaFormat.KEY_DURATION)
                    }
                    break
                }
            }
            if (audioTrack < 0) {
                return@withContext ExportResult.Error("This video does not contain an audio track.")
            }

            extractor.selectTrack(audioTrack)
            val fmt = extractor.getTrackFormat(audioTrack)
            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val dst = muxer.addTrack(fmt)
            muxer.start()

            val buffer = ByteBuffer.allocate(256 * 1024)
            val info = MediaCodec.BufferInfo()
            while (true) {
                buffer.clear()
                val size = extractor.readSampleData(buffer, 0)
                if (size < 0) break
                val timeUs = extractor.sampleTime.coerceAtLeast(0L)
                info.set(0, size, timeUs, 0)
                muxer.writeSampleData(dst, buffer, info)
                if (durationUs > 0L) onProgress((timeUs.toFloat() / durationUs.toFloat()).coerceIn(0f, 1f))
                extractor.advance()
            }

            onProgress(1f)
            runCatching { muxer.stop() }
            runCatching { muxer.release() }
            muxer = null
            ExportResult.Success(outputFile, durationUs / 1000L, outputFile.length())
        } catch (e: Exception) {
            runCatching { muxer?.release() }
            outputFile.delete()
            ExportResult.Error(e.message ?: "Failed to extract audio.")
        } finally {
            runCatching { extractor.release() }
        }
    }

    /**
     * Captures a filtered, rotated, text-overlaid still frame from the video timeline.
     */
    suspend fun renderFilteredFrame(
        context: Context,
        sourceUriString: String,
        positionMs: Long,
        rotationDegrees: Int,
        brightness: Float,
        contrast: Float,
        saturation: Float,
        overlayText: String,
        watermarkText: String,
    ): Bitmap? = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context.applicationContext, Uri.parse(sourceUriString))
            val raw = retriever.getFrameAtTime(positionMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST)
                ?: return@withContext null

            val rotated = if (rotationDegrees % 360 != 0) {
                val m = Matrix().apply { postRotate(rotationDegrees.toFloat()) }
                Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true).also {
                    if (it != raw) raw.recycle()
                }
            } else {
                raw
            }

            val output = Bitmap.createBitmap(rotated.width, rotated.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(output)

            val satMatrix = ColorMatrix().apply { setSaturation(saturation.coerceIn(0f, 2f)) }
            val b = brightness * 255f
            val c = contrast.coerceIn(0.5f, 2f)
            val t = (-0.5f * c + 0.5f) * 255f + b
            val bcMatrix = ColorMatrix(
                floatArrayOf(
                    c, 0f, 0f, 0f, t,
                    0f, c, 0f, 0f, t,
                    0f, 0f, c, 0f, t,
                    0f, 0f, 0f, 1f, 0f,
                )
            )
            satMatrix.postConcat(bcMatrix)

            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                colorFilter = ColorMatrixColorFilter(satMatrix)
            }
            canvas.drawBitmap(rotated, 0f, 0f, paint)
            rotated.recycle()

            if (overlayText.isNotBlank()) {
                val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = AndroidColor.WHITE
                    textSize = (output.width * 0.05f).coerceIn(28f, 72f)
                    isFakeBoldText = true
                    textAlign = Paint.Align.CENTER
                    setShadowLayer(8f, 0f, 3f, AndroidColor.argb(180, 0, 0, 0))
                }
                canvas.drawText(overlayText, output.width / 2f, output.height * 0.85f, textPaint)
            }

            if (watermarkText.isNotBlank()) {
                val wmPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = AndroidColor.argb(180, 16, 185, 129)
                    textSize = (output.width * 0.03f).coerceIn(18f, 40f)
                    isFakeBoldText = true
                    textAlign = Paint.Align.RIGHT
                }
                canvas.drawText(watermarkText, output.width - 28f, output.height - 28f, wmPaint)
            }

            output
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }
}
