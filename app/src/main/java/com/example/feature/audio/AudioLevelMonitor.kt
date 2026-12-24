package com.example.feature.audio

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import com.example.core.permissions.PermissionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.sqrt

class AudioLevelMonitor(private val context: Context) {
    private val _level = MutableStateFlow(0f)
    val level: StateFlow<Float> = _level.asStateFlow()

    private val _isMonitoring = MutableStateFlow(false)
    val isMonitoring: StateFlow<Boolean> = _isMonitoring.asStateFlow()

    private var monitorJob: Job? = null
    private var audioRecord: AudioRecord? = null

    @SuppressLint("MissingPermission")
    fun start(scope: CoroutineScope, sampleRate: Int = 44100) {
        if (_isMonitoring.value) return
        if (!PermissionManager.hasRecordAudio(context)) return

        val channelConfig = AudioFormat.CHANNEL_IN_MONO
        val encoding = AudioFormat.ENCODING_PCM_16BIT
        val minBuf = AudioRecord.getMinBufferSize(sampleRate, channelConfig, encoding)
        if (minBuf <= 0) return

        monitorJob = scope.launch(Dispatchers.IO) {
            try {
                val record = AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    sampleRate,
                    channelConfig,
                    encoding,
                    maxOf(minBuf, 2048),
                )
                if (record.state != AudioRecord.STATE_INITIALIZED) {
                    record.release()
                    return@launch
                }
                audioRecord = record
                record.startRecording()
                _isMonitoring.value = true

                val buffer = ShortArray(1024)
                while (isActive) {
                    val read = record.read(buffer, 0, buffer.size)
                    if (read > 0) {
                        var sum = 0.0
                        for (i in 0 until read) {
                            val norm = buffer[i] / 32768.0
                            sum += norm * norm
                        }
                        val rms = sqrt(sum / read).toFloat()
                        val scaled = (rms * 3.8f).coerceIn(0f, 1f)
                        // Smooth decay
                        _level.value = if (scaled > _level.value) scaled else _level.value * 0.78f + scaled * 0.22f
                    }
                }
            } catch (_: Exception) {
                // Gracefully stop if mic unavailable
            } finally {
                stopInternal()
            }
        }
    }

    fun stop() {
        monitorJob?.cancel()
        monitorJob = null
        stopInternal()
    }

    private fun stopInternal() {
        try {
            audioRecord?.stop()
        } catch (_: Exception) {
            // Ignored
        }
        try {
            audioRecord?.release()
        } catch (_: Exception) {
            // Ignored
        }
        audioRecord = null
        _isMonitoring.value = false
        _level.value = 0f
    }
}
