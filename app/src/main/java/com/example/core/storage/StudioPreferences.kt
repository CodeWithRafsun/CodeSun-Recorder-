package com.example.core.storage

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.common.FilenameTemplate
import com.example.core.media.OrientationOption
import com.example.core.media.ResolutionOption
import com.example.core.media.VideoCodecOption
import com.example.ui.theme.AccentPreset
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.UiDensity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.studioDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "codesun_studio_prefs"
)

enum class AudioSourceOption(val id: String, val displayName: String, val subtitle: String) {
    SILENT("silent", "Silent", "Video only, no audio track"),
    MICROPHONE("mic", "Microphone", "Voice & ambient sound"),
    INTERNAL("internal", "Internal Audio", "Device media audio (Android 10+)"),
    INTERNAL_AND_MIC("both", "Internal + Mic", "Mixed system audio & commentary"),
}

enum class ScreenshotFormat(val id: String, val ext: String, val mime: String) {
    PNG("png", "png", "image/png"),
    JPEG("jpeg", "jpg", "image/jpeg"),
}

enum class ToolbarEdgePosition(val id: String, val displayName: String) {
    RIGHT("right", "Right Edge"),
    LEFT("left", "Left Edge"),
    TOP("top", "Top"),
    BOTTOM("bottom", "Bottom"),
}

data class StudioSettings(
    // Recording
    val resolution: ResolutionOption = ResolutionOption.P1080,
    val fps: Int = 30,
    val codec: VideoCodecOption = VideoCodecOption.H264,
    val autoBitrate: Boolean = true,
    val customBitrateMbps: Int = 10,
    val orientation: OrientationOption = OrientationOption.AUTO,
    val audioSource: AudioSourceOption = AudioSourceOption.MICROPHONE,
    val audioSampleRate: Int = 48000,
    val countdownSeconds: Int = 3,
    val showTouchVisualizer: Boolean = false,
    val keepScreenOn: Boolean = true,
    val showRecordingNotification: Boolean = true,
    // Floating Controls
    val floatingCompactMode: Boolean = false,
    val floatingOpacity: Float = 0.92f,
    val floatingPosition: ToolbarEdgePosition = ToolbarEdgePosition.RIGHT,
    val showFloatingOnRecord: Boolean = true,
    val showDrawingToolbarDefault: Boolean = false,
    // Storage
    val recordingsFolderUri: String? = null,
    val screenshotsFolderUri: String? = null,
    val audioFolderUri: String? = null,
    val filenameTemplate: FilenameTemplate = FilenameTemplate.DATE_TIME,
    val customPrefix: String = "CodeSun",
    val sequenceCounter: Int = 1,
    val autoOrganizeByDate: Boolean = false,
    val screenshotFormat: ScreenshotFormat = ScreenshotFormat.PNG,
    // Appearance
    val themeMode: ThemeMode = ThemeMode.DARK,
    val accentPreset: AccentPreset = AccentPreset.EMERALD,
    val uiDensity: UiDensity = UiDensity.COMFORTABLE,
    val reduceMotion: Boolean = false,
)

class StudioPreferencesRepository(context: Context) {
    private val dataStore = context.applicationContext.studioDataStore

    private object Keys {
        val RESOLUTION = stringPreferencesKey("resolution")
        val FPS = intPreferencesKey("fps")
        val CODEC = stringPreferencesKey("codec")
        val AUTO_BITRATE = booleanPreferencesKey("auto_bitrate")
        val CUSTOM_BITRATE_MBPS = intPreferencesKey("custom_bitrate_mbps")
        val ORIENTATION = stringPreferencesKey("orientation")
        val AUDIO_SOURCE = stringPreferencesKey("audio_source")
        val AUDIO_SAMPLE_RATE = intPreferencesKey("audio_sample_rate")
        val COUNTDOWN = intPreferencesKey("countdown_seconds")
        val SHOW_TOUCH = booleanPreferencesKey("show_touch_visualizer")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val SHOW_NOTIFICATION = booleanPreferencesKey("show_recording_notification")

        val FLOATING_COMPACT = booleanPreferencesKey("floating_compact")
        val FLOATING_OPACITY = floatPreferencesKey("floating_opacity")
        val FLOATING_POS = stringPreferencesKey("floating_position")
        val SHOW_FLOATING_ON_RECORD = booleanPreferencesKey("show_floating_on_record")
        val SHOW_DRAWING_DEFAULT = booleanPreferencesKey("show_drawing_toolbar_default")

        val RECORDINGS_FOLDER = stringPreferencesKey("recordings_folder_uri")
        val SCREENSHOTS_FOLDER = stringPreferencesKey("screenshots_folder_uri")
        val AUDIO_FOLDER = stringPreferencesKey("audio_folder_uri")
        val FILENAME_TEMPLATE = stringPreferencesKey("filename_template")
        val CUSTOM_PREFIX = stringPreferencesKey("custom_prefix")
        val SEQUENCE_COUNTER = intPreferencesKey("sequence_counter")
        val AUTO_ORGANIZE = booleanPreferencesKey("auto_organize")
        val SCREENSHOT_FORMAT = stringPreferencesKey("screenshot_format")

        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT_PRESET = stringPreferencesKey("accent_preset")
        val UI_DENSITY = stringPreferencesKey("ui_density")
        val REDUCE_MOTION = booleanPreferencesKey("reduce_motion")
    }

    val settingsFlow: Flow<StudioSettings> = dataStore.data.map { p ->
        StudioSettings(
            resolution = ResolutionOption.entries.firstOrNull { it.id == p[Keys.RESOLUTION] }
                ?: ResolutionOption.P1080,
            fps = p[Keys.FPS] ?: 30,
            codec = VideoCodecOption.entries.firstOrNull { it.id == p[Keys.CODEC] }
                ?: VideoCodecOption.H264,
            autoBitrate = p[Keys.AUTO_BITRATE] ?: true,
            customBitrateMbps = p[Keys.CUSTOM_BITRATE_MBPS] ?: 10,
            orientation = OrientationOption.entries.firstOrNull { it.id == p[Keys.ORIENTATION] }
                ?: OrientationOption.AUTO,
            audioSource = AudioSourceOption.entries.firstOrNull { it.id == p[Keys.AUDIO_SOURCE] }
                ?: AudioSourceOption.MICROPHONE,
            audioSampleRate = p[Keys.AUDIO_SAMPLE_RATE] ?: 48000,
            countdownSeconds = p[Keys.COUNTDOWN] ?: 3,
            showTouchVisualizer = p[Keys.SHOW_TOUCH] ?: false,
            keepScreenOn = p[Keys.KEEP_SCREEN_ON] ?: true,
            showRecordingNotification = p[Keys.SHOW_NOTIFICATION] ?: true,
            floatingCompactMode = p[Keys.FLOATING_COMPACT] ?: false,
            floatingOpacity = (p[Keys.FLOATING_OPACITY] ?: 0.92f).coerceIn(0.45f, 1.0f),
            floatingPosition = ToolbarEdgePosition.entries.firstOrNull { it.id == p[Keys.FLOATING_POS] }
                ?: ToolbarEdgePosition.RIGHT,
            showFloatingOnRecord = p[Keys.SHOW_FLOATING_ON_RECORD] ?: true,
            showDrawingToolbarDefault = p[Keys.SHOW_DRAWING_DEFAULT] ?: false,
            recordingsFolderUri = p[Keys.RECORDINGS_FOLDER],
            screenshotsFolderUri = p[Keys.SCREENSHOTS_FOLDER],
            audioFolderUri = p[Keys.AUDIO_FOLDER],
            filenameTemplate = FilenameTemplate.entries.firstOrNull { it.name == p[Keys.FILENAME_TEMPLATE] }
                ?: FilenameTemplate.DATE_TIME,
            customPrefix = p[Keys.CUSTOM_PREFIX] ?: "CodeSun",
            sequenceCounter = p[Keys.SEQUENCE_COUNTER] ?: 1,
            autoOrganizeByDate = p[Keys.AUTO_ORGANIZE] ?: false,
            screenshotFormat = ScreenshotFormat.entries.firstOrNull { it.id == p[Keys.SCREENSHOT_FORMAT] }
                ?: ScreenshotFormat.PNG,
            themeMode = ThemeMode.entries.firstOrNull { it.name == p[Keys.THEME_MODE] }
                ?: ThemeMode.DARK,
            accentPreset = AccentPreset.entries.firstOrNull { it.name == p[Keys.ACCENT_PRESET] }
                ?: AccentPreset.EMERALD,
            uiDensity = UiDensity.entries.firstOrNull { it.name == p[Keys.UI_DENSITY] }
                ?: UiDensity.COMFORTABLE,
            reduceMotion = p[Keys.REDUCE_MOTION] ?: false,
        )
    }

    suspend fun update(transform: (StudioSettings) -> StudioSettings) {
        dataStore.edit { p ->
            val current = StudioSettings(
                resolution = ResolutionOption.entries.firstOrNull { it.id == p[Keys.RESOLUTION] } ?: ResolutionOption.P1080,
                fps = p[Keys.FPS] ?: 30,
                codec = VideoCodecOption.entries.firstOrNull { it.id == p[Keys.CODEC] } ?: VideoCodecOption.H264,
                autoBitrate = p[Keys.AUTO_BITRATE] ?: true,
                customBitrateMbps = p[Keys.CUSTOM_BITRATE_MBPS] ?: 10,
                orientation = OrientationOption.entries.firstOrNull { it.id == p[Keys.ORIENTATION] } ?: OrientationOption.AUTO,
                audioSource = AudioSourceOption.entries.firstOrNull { it.id == p[Keys.AUDIO_SOURCE] } ?: AudioSourceOption.MICROPHONE,
                audioSampleRate = p[Keys.AUDIO_SAMPLE_RATE] ?: 48000,
                countdownSeconds = p[Keys.COUNTDOWN] ?: 3,
                showTouchVisualizer = p[Keys.SHOW_TOUCH] ?: false,
                keepScreenOn = p[Keys.KEEP_SCREEN_ON] ?: true,
                showRecordingNotification = p[Keys.SHOW_NOTIFICATION] ?: true,
                floatingCompactMode = p[Keys.FLOATING_COMPACT] ?: false,
                floatingOpacity = p[Keys.FLOATING_OPACITY] ?: 0.92f,
                floatingPosition = ToolbarEdgePosition.entries.firstOrNull { it.id == p[Keys.FLOATING_POS] } ?: ToolbarEdgePosition.RIGHT,
                showFloatingOnRecord = p[Keys.SHOW_FLOATING_ON_RECORD] ?: true,
                showDrawingToolbarDefault = p[Keys.SHOW_DRAWING_DEFAULT] ?: false,
                recordingsFolderUri = p[Keys.RECORDINGS_FOLDER],
                screenshotsFolderUri = p[Keys.SCREENSHOTS_FOLDER],
                audioFolderUri = p[Keys.AUDIO_FOLDER],
                filenameTemplate = FilenameTemplate.entries.firstOrNull { it.name == p[Keys.FILENAME_TEMPLATE] } ?: FilenameTemplate.DATE_TIME,
                customPrefix = p[Keys.CUSTOM_PREFIX] ?: "CodeSun",
                sequenceCounter = p[Keys.SEQUENCE_COUNTER] ?: 1,
                autoOrganizeByDate = p[Keys.AUTO_ORGANIZE] ?: false,
                screenshotFormat = ScreenshotFormat.entries.firstOrNull { it.id == p[Keys.SCREENSHOT_FORMAT] } ?: ScreenshotFormat.PNG,
                themeMode = ThemeMode.entries.firstOrNull { it.name == p[Keys.THEME_MODE] } ?: ThemeMode.DARK,
                accentPreset = AccentPreset.entries.firstOrNull { it.name == p[Keys.ACCENT_PRESET] } ?: AccentPreset.EMERALD,
                uiDensity = UiDensity.entries.firstOrNull { it.name == p[Keys.UI_DENSITY] } ?: UiDensity.COMFORTABLE,
                reduceMotion = p[Keys.REDUCE_MOTION] ?: false,
            )
            val next = transform(current)
            p[Keys.RESOLUTION] = next.resolution.id
            p[Keys.FPS] = next.fps
            p[Keys.CODEC] = next.codec.id
            p[Keys.AUTO_BITRATE] = next.autoBitrate
            p[Keys.CUSTOM_BITRATE_MBPS] = next.customBitrateMbps.coerceIn(1, 60)
            p[Keys.ORIENTATION] = next.orientation.id
            p[Keys.AUDIO_SOURCE] = next.audioSource.id
            p[Keys.AUDIO_SAMPLE_RATE] = next.audioSampleRate
            p[Keys.COUNTDOWN] = next.countdownSeconds.coerceIn(0, 10)
            p[Keys.SHOW_TOUCH] = next.showTouchVisualizer
            p[Keys.KEEP_SCREEN_ON] = next.keepScreenOn
            p[Keys.SHOW_NOTIFICATION] = next.showRecordingNotification
            p[Keys.FLOATING_COMPACT] = next.floatingCompactMode
            p[Keys.FLOATING_OPACITY] = next.floatingOpacity.coerceIn(0.45f, 1.0f)
            p[Keys.FLOATING_POS] = next.floatingPosition.id
            p[Keys.SHOW_FLOATING_ON_RECORD] = next.showFloatingOnRecord
            p[Keys.SHOW_DRAWING_DEFAULT] = next.showDrawingToolbarDefault
            if (next.recordingsFolderUri != null) p[Keys.RECORDINGS_FOLDER] = next.recordingsFolderUri else p.remove(Keys.RECORDINGS_FOLDER)
            if (next.screenshotsFolderUri != null) p[Keys.SCREENSHOTS_FOLDER] = next.screenshotsFolderUri else p.remove(Keys.SCREENSHOTS_FOLDER)
            if (next.audioFolderUri != null) p[Keys.AUDIO_FOLDER] = next.audioFolderUri else p.remove(Keys.AUDIO_FOLDER)
            p[Keys.FILENAME_TEMPLATE] = next.filenameTemplate.name
            p[Keys.CUSTOM_PREFIX] = next.customPrefix
            p[Keys.SEQUENCE_COUNTER] = next.sequenceCounter
            p[Keys.AUTO_ORGANIZE] = next.autoOrganizeByDate
            p[Keys.SCREENSHOT_FORMAT] = next.screenshotFormat.id
            p[Keys.THEME_MODE] = next.themeMode.name
            p[Keys.ACCENT_PRESET] = next.accentPreset.name
            p[Keys.UI_DENSITY] = next.uiDensity.name
            p[Keys.REDUCE_MOTION] = next.reduceMotion
        }
    }

    suspend fun nextSequenceNumber(): Int {
        var result = 1
        dataStore.edit { p ->
            result = p[Keys.SEQUENCE_COUNTER] ?: 1
            p[Keys.SEQUENCE_COUNTER] = result + 1
        }
        return result
    }
}
