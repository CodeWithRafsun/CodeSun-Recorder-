package com.example.feature.recorder

import android.annotation.SuppressLint
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.os.Build
import android.os.Bundle
import android.view.Surface
import androidx.annotation.RequiresApi
import com.example.core.media.VideoCodecOption
import com.example.core.storage.AudioSourceOption
import java.io.File
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max

/**
 * Hardware-backed MediaCodec + MediaMuxer recorder supporting internal device audio
 * (AudioPlaybackCapture API 29+) and mixed internal + microphone AAC encoding.
 */
class InternalAudioVideoRecorder(
    private val mediaProjection: MediaProjection,
    private val outputFile: File,
    private val width: Int,
    private val height: Int,
    private val densityDpi: Int,
    private val fps: Int,
    private val bitrateBps: Int,
    private val codecOption: VideoCodecOption,
    private val audioSource: AudioSourceOption,
    private val sampleRate: Int,
) {
    private val running = AtomicBoolean(false)
    private val paused = AtomicBoolean(false)
    private val micMuted = AtomicBoolean(false)
    private val muxerLock = Any()

    private var videoEncoder: MediaCodec? = null
    private var audioEncoder: MediaCodec? = null
    private var muxer: MediaMuxer? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var inputSurface: Surface? = null

    private var internalAudioRecord: AudioRecord? = null
    private var micAudioRecord: AudioRecord? = null

    private var videoTrackIndex = -1
    private var audioTrackIndex = -1
    private var muxerStarted = false
    private var expectAudio = false

    private var videoThread: Thread? = null
    private var audioThread: Thread? = null

    private var pauseStartNs = 0L
    @Volatile
    private var totalPausedNs = 0L

    @SuppressLint("MissingPermission")
    @RequiresApi(Build.VERSION_CODES.Q)
    fun start() {
        val mime = codecOption.mimeType
        val videoFormat = MediaFormat.createVideoFormat(mime, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, bitrateBps)
            setInteger(MediaFormat.KEY_FRAME_RATE, fps)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }

        val vEnc = MediaCodec.createEncoderByType(mime)
        vEnc.configure(videoFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        inputSurface = vEnc.createInputSurface()
        vEnc.start()
        videoEncoder = vEnc

        expectAudio = audioSource != AudioSourceOption.SILENT
        if (expectAudio) {
            setupAudioEncoderAndRecords()
        }

        muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

        virtualDisplay = mediaProjection.createVirtualDisplay(
            "CodeSunCapture",
            width,
            height,
            densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            inputSurface,
            null,
            null,
        )

        running.set(true)
        videoThread = Thread({ drainVideoLoop() }, "CodeSun-VideoDrain").apply { start() }
        if (expectAudio) {
            audioThread = Thread({ captureAndEncodeAudioLoop() }, "CodeSun-AudioDrain").apply { start() }
        }
    }

    @SuppressLint("MissingPermission")
    @RequiresApi(Build.VERSION_CODES.Q)
    private fun setupAudioEncoderAndRecords() {
        val channelCount = 1
        val channelIn = AudioFormat.CHANNEL_IN_MONO
        val encoding = AudioFormat.ENCODING_PCM_16BIT
        val minBuf = max(AudioRecord.getMinBufferSize(sampleRate, channelIn, encoding), 4096)

        val aFormat = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, channelCount).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, 128_000)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, minBuf * 2)
        }
        val aEnc = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        aEnc.configure(aFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        aEnc.start()
        audioEncoder = aEnc

        val audioFmt = AudioFormat.Builder()
            .setEncoding(encoding)
            .setSampleRate(sampleRate)
            .setChannelMask(channelIn)
            .build()

        if (audioSource == AudioSourceOption.INTERNAL || audioSource == AudioSourceOption.INTERNAL_AND_MIC) {
            val config = AudioPlaybackCaptureConfiguration.Builder(mediaProjection)
                .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                .addMatchingUsage(AudioAttributes.USAGE_GAME)
                .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                .build()
            internalAudioRecord = AudioRecord.Builder()
                .setAudioFormat(audioFmt)
                .setBufferSizeInBytes(minBuf * 2)
                .setAudioPlaybackCaptureConfig(config)
                .build()
            if (internalAudioRecord?.state == AudioRecord.STATE_INITIALIZED) {
                internalAudioRecord?.startRecording()
            } else {
                internalAudioRecord?.release()
                internalAudioRecord = null
            }
        }

        if (audioSource == AudioSourceOption.MICROPHONE || audioSource == AudioSourceOption.INTERNAL_AND_MIC) {
            micAudioRecord = AudioRecord.Builder()
                .setAudioSource(MediaRecorder.AudioSource.MIC)
                .setAudioFormat(audioFmt)
                .setBufferSizeInBytes(minBuf * 2)
                .build()
            if (micAudioRecord?.state == AudioRecord.STATE_INITIALIZED) {
                micAudioRecord?.startRecording()
            } else {
                micAudioRecord?.release()
                micAudioRecord = null
            }
        }

        if (internalAudioRecord == null && micAudioRecord == null) {
            expectAudio = false
            runCatching { aEnc.stop(); aEnc.release() }
            audioEncoder = null
        }
    }

    fun pause() {
        if (paused.compareAndSet(false, true)) {
            pauseStartNs = System.nanoTime()
            videoEncoder?.setParameters(Bundle().apply { putInt(MediaCodec.PARAMETER_KEY_SUSPEND, 1) })
        }
    }

    fun resume() {
        if (paused.compareAndSet(true, false)) {
            totalPausedNs += (System.nanoTime() - pauseStartNs).coerceAtLeast(0L)
            videoEncoder?.setParameters(Bundle().apply { putInt(MediaCodec.PARAMETER_KEY_SUSPEND, 0) })
        }
    }

    fun setMicMuted(muted: Boolean) {
        micMuted.set(muted)
    }

    fun stop() {
        running.set(false)
        runCatching { videoEncoder?.signalEndOfInputStream() }
        runCatching { videoThread?.join(2500) }
        runCatching { audioThread?.join(2500) }

        runCatching { virtualDisplay?.release() }
        runCatching { inputSurface?.release() }
        runCatching { internalAudioRecord?.stop(); internalAudioRecord?.release() }
        runCatching { micAudioRecord?.stop(); micAudioRecord?.release() }
        runCatching { videoEncoder?.stop(); videoEncoder?.release() }
        runCatching { audioEncoder?.stop(); audioEncoder?.release() }
        synchronized(muxerLock) {
            if (muxerStarted) {
                runCatching { muxer?.stop() }
            }
            runCatching { muxer?.release() }
            muxer = null
            muxerStarted = false
        }
    }

    private fun startMuxerIfReady() {
        synchronized(muxerLock) {
            if (muxerStarted) return
            val videoReady = videoTrackIndex >= 0
            val audioReady = !expectAudio || audioTrackIndex >= 0
            if (videoReady && audioReady) {
                muxer?.start()
                muxerStarted = true
            }
        }
    }

    private fun drainVideoLoop() {
        val enc = videoEncoder ?: return
        val bufferInfo = MediaCodec.BufferInfo()
        val startNs = System.nanoTime()
        while (running.get()) {
            val idx = enc.dequeueOutputBuffer(bufferInfo, 10_000)
            when {
                idx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    synchronized(muxerLock) {
                        if (videoTrackIndex < 0) {
                            videoTrackIndex = muxer?.addTrack(enc.outputFormat) ?: -1
                        }
                    }
                    startMuxerIfReady()
                }
                idx >= 0 -> {
                    val outBuf = enc.getOutputBuffer(idx)
                    if (outBuf != null && bufferInfo.size > 0 && !paused.get()) {
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                            val adjustedUs = ((System.nanoTime() - startNs - totalPausedNs) / 1000L).coerceAtLeast(0L)
                            bufferInfo.presentationTimeUs = adjustedUs
                            synchronized(muxerLock) {
                                if (muxerStarted && videoTrackIndex >= 0) {
                                    outBuf.position(bufferInfo.offset)
                                    outBuf.limit(bufferInfo.offset + bufferInfo.size)
                                    muxer?.writeSampleData(videoTrackIndex, outBuf, bufferInfo)
                                }
                            }
                        }
                    }
                    enc.releaseOutputBuffer(idx, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                }
            }
        }
    }

    private fun captureAndEncodeAudioLoop() {
        val enc = audioEncoder ?: return
        val chunkShorts = 1024
        val internalBuf = ShortArray(chunkShorts)
        val micBuf = ShortArray(chunkShorts)
        val mixedBytes = ByteArray(chunkShorts * 2)
        val bufferInfo = MediaCodec.BufferInfo()
        var samplesWritten = 0L

        while (running.get()) {
            if (paused.get()) {
                Thread.sleep(20)
                continue
            }
            val internalRead = internalAudioRecord?.read(internalBuf, 0, chunkShorts) ?: 0
            val micRead = if (micMuted.get()) 0 else (micAudioRecord?.read(micBuf, 0, chunkShorts) ?: 0)
            val count = max(internalRead, micRead)
            if (count > 0) {
                for (i in 0 until count) {
                    val a = if (i < internalRead) internalBuf[i].toInt() else 0
                    val b = if (i < micRead) micBuf[i].toInt() else 0
                    val sum = (a + b).coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                    mixedBytes[i * 2] = (sum.toInt() and 0xFF).toByte()
                    mixedBytes[i * 2 + 1] = ((sum.toInt() shr 8) and 0xFF).toByte()
                }
                val inIdx = enc.dequeueInputBuffer(10_000)
                if (inIdx >= 0) {
                    val inBuf: ByteBuffer? = enc.getInputBuffer(inIdx)
                    inBuf?.clear()
                    inBuf?.put(mixedBytes, 0, count * 2)
                    val ptsUs = (samplesWritten * 1_000_000L) / sampleRate
                    enc.queueInputBuffer(inIdx, 0, count * 2, ptsUs, 0)
                    samplesWritten += count
                }
            } else {
                Thread.sleep(8)
            }

            var outIdx = enc.dequeueOutputBuffer(bufferInfo, 0)
            while (outIdx >= 0 || outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    synchronized(muxerLock) {
                        if (audioTrackIndex < 0) {
                            audioTrackIndex = muxer?.addTrack(enc.outputFormat) ?: -1
                        }
                    }
                    startMuxerIfReady()
                } else {
                    val outBuf = enc.getOutputBuffer(outIdx)
                    if (outBuf != null && bufferInfo.size > 0 && (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                        synchronized(muxerLock) {
                            if (muxerStarted && audioTrackIndex >= 0) {
                                outBuf.position(bufferInfo.offset)
                                outBuf.limit(bufferInfo.offset + bufferInfo.size)
                                muxer?.writeSampleData(audioTrackIndex, outBuf, bufferInfo)
                            }
                        }
                    }
                    enc.releaseOutputBuffer(outIdx, false)
                }
                outIdx = enc.dequeueOutputBuffer(bufferInfo, 0)
            }
        }
    }
}
