package com.example.feature.recorder

import com.example.core.storage.AudioSourceOption
import com.example.core.storage.RecordingEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class RecordingPhase {
    IDLE,
    COUNTDOWN,
    RECORDING,
    PAUSED,
    SAVING,
    ERROR,
}

data class RecordingSessionState(
    val phase: RecordingPhase = RecordingPhase.IDLE,
    val elapsedMs: Long = 0L,
    val countdownRemaining: Int = 0,
    val activeWidth: Int = 0,
    val activeHeight: Int = 0,
    val activeFps: Int = 30,
    val activeCodec: String = "H.264",
    val activeAudioSource: AudioSourceOption = AudioSourceOption.MICROPHONE,
    val isMicMuted: Boolean = false,
    val isDrawingOverlayActive: Boolean = false,
    val isFloatingOverlayActive: Boolean = false,
    val lastSavedRecording: RecordingEntity? = null,
    val lastMessage: String? = null,
    val errorMessage: String? = null,
    val thermalNotice: String? = null,
    val lastScreenshotTimestamp: Long = 0L,
) {
    val isSessionActive: Boolean
        get() = phase == RecordingPhase.RECORDING || phase == RecordingPhase.PAUSED || phase == RecordingPhase.COUNTDOWN
}

object RecordingStateHolder {
    private val _state = MutableStateFlow(RecordingSessionState())
    val state: StateFlow<RecordingSessionState> = _state.asStateFlow()

    fun update(transform: (RecordingSessionState) -> RecordingSessionState) {
        _state.update(transform)
    }

    fun clearMessages() {
        _state.update { it.copy(lastMessage = null, errorMessage = null) }
    }
}
