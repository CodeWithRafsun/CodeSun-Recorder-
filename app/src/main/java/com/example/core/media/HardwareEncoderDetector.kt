package com.example.core.media

import android.content.Context
import android.hardware.display.DisplayManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.os.Build
import android.util.DisplayMetrics
import android.view.Display

enum class VideoCodecOption(
    val id: String,
    val displayName: String,
    val shortName: String,
    val mimeType: String,
) {
    H264("h264", "H.264 / AVC", "H.264", MediaFormat.MIMETYPE_VIDEO_AVC),
    H265("h265", "H.265 / HEVC", "HEVC", MediaFormat.MIMETYPE_VIDEO_HEVC),
}

enum class ResolutionOption(
    val id: String,
    val label: String,
    val shortLabel: String,
    val shortEdge: Int,
) {
    NATIVE("native", "Native Display", "Native", 0),
    P480("480p", "480p SD", "480p", 480),
    P720("720p", "720p HD", "720p", 720),
    P1080("1080p", "1080p Full HD", "1080p", 1080),
    P1440("1440p", "1440p QHD", "1440p", 1440),
    P2160("2160p", "2160p 4K UHD", "4K", 2160),
}

enum class OrientationOption(val id: String, val displayName: String) {
    AUTO("auto", "Auto (Match Display)"),
    PORTRAIT("portrait", "Lock Portrait"),
    LANDSCAPE("landscape", "Lock Landscape"),
}

data class ResolutionDimensions(val width: Int, val height: Int)

data class CodecCapability(
    val codec: VideoCodecOption,
    val supported: Boolean,
    val hardwareAccelerated: Boolean,
    val encoderName: String?,
    val maxWidth: Int,
    val maxHeight: Int,
    val maxFpsAt1080p: Int,
)

data class DeviceMediaCapabilities(
    val nativeWidth: Int,
    val nativeHeight: Int,
    val densityDpi: Int,
    val displayRefreshRate: Int,
    val codecCapabilities: Map<VideoCodecOption, CodecCapability>,
    val supportedResolutions: Map<VideoCodecOption, List<ResolutionOption>>,
    val supportedFpsByCodec: Map<VideoCodecOption, List<Int>>,
    val supportedSampleRates: List<Int>,
    val supportsInternalAudio: Boolean,
    val supportsPauseResume: Boolean,
    val maxRecommendedBitrateMbps: Int,
) {
    fun resolveDimensions(
        resolution: ResolutionOption,
        orientation: OrientationOption,
        isCurrentlyLandscape: Boolean,
    ): ResolutionDimensions {
        val baseShort = minOf(nativeWidth, nativeHeight).coerceAtLeast(480)
        val baseLong = maxOf(nativeWidth, nativeHeight).coerceAtLeast(baseShort)
        val aspect = baseLong.toFloat() / baseShort.toFloat()

        val targetShort = if (resolution == ResolutionOption.NATIVE) {
            baseShort
        } else {
            minOf(resolution.shortEdge, baseShort).coerceAtLeast(480)
        }
        val targetLong = (targetShort * aspect).toInt()

        // Align to even macroblock-friendly dimensions
        val evenShort = (targetShort / 2) * 2
        val evenLong = (targetLong / 2) * 2

        val landscape = when (orientation) {
            OrientationOption.LANDSCAPE -> true
            OrientationOption.PORTRAIT -> false
            OrientationOption.AUTO -> isCurrentlyLandscape
        }
        return if (landscape) {
            ResolutionDimensions(evenLong, evenShort)
        } else {
            ResolutionDimensions(evenShort, evenLong)
        }
    }

    fun recommendedBitrateBps(
        dims: ResolutionDimensions,
        fps: Int,
        codec: VideoCodecOption,
    ): Int {
        val pixels = dims.width.toLong() * dims.height.toLong()
        val basePerPixelFps = if (codec == VideoCodecOption.H265) 0.075 else 0.115
        val computed = (pixels * fps * basePerPixelFps).toLong()
        val minBps = 1_500_000L
        val maxBps = (maxRecommendedBitrateMbps.coerceAtLeast(12)) * 1_000_000L
        return computed.coerceIn(minBps, maxBps).toInt()
    }
}

object HardwareEncoderDetector {
    private val allFpsChoices = listOf(15, 24, 30, 48, 60)

    fun detect(context: Context): DeviceMediaCapabilities {
        val displayManager = context.getSystemService(DisplayManager::class.java)
        val display = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        display?.getRealMetrics(metrics)
        val rawW = if (metrics.widthPixels > 0) metrics.widthPixels else 1080
        val rawH = if (metrics.heightPixels > 0) metrics.heightPixels else 2400
        val dpi = if (metrics.densityDpi > 0) metrics.densityDpi else DisplayMetrics.DENSITY_XHIGH
        val refreshRate = display?.refreshRate?.toInt()?.coerceAtLeast(30) ?: 60

        val codecList = MediaCodecList(MediaCodecList.REGULAR_CODECS)
        val codecCaps = mutableMapOf<VideoCodecOption, CodecCapability>()
        val supportedRes = mutableMapOf<VideoCodecOption, List<ResolutionOption>>()
        val supportedFps = mutableMapOf<VideoCodecOption, List<Int>>()

        VideoCodecOption.entries.forEach { option ->
            val cap = inspectEncoder(codecList, option)
            codecCaps[option] = cap

            val shortNative = minOf(rawW, rawH)
            val longNative = maxOf(rawW, rawH)
            val aspect = longNative.toFloat() / shortNative.toFloat().coerceAtLeast(1f)

            val validRes = ResolutionOption.entries.filter { res ->
                if (!cap.supported) return@filter false
                val targetShort = if (res == ResolutionOption.NATIVE) shortNative else res.shortEdge
                if (res != ResolutionOption.NATIVE && targetShort > shortNative) return@filter false
                val targetLong = (targetShort * aspect).toInt()
                val fitsPortrait = targetShort <= cap.maxWidth && targetLong <= cap.maxHeight
                val fitsLandscape = targetLong <= cap.maxWidth && targetShort <= cap.maxHeight
                fitsPortrait || fitsLandscape
            }.ifEmpty { listOf(ResolutionOption.P720) }

            supportedRes[option] = validRes

            val maxRate = minOf(cap.maxFpsAt1080p, maxOf(refreshRate, 30))
            supportedFps[option] = allFpsChoices.filter { it <= maxRate }.ifEmpty { listOf(30) }
        }

        val sampleRates = listOf(44100, 48000).filter { rate ->
            val minBuf = AudioRecord.getMinBufferSize(
                rate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
            minBuf > 0
        }.ifEmpty { listOf(44100) }

        return DeviceMediaCapabilities(
            nativeWidth = rawW,
            nativeHeight = rawH,
            densityDpi = dpi,
            displayRefreshRate = refreshRate,
            codecCapabilities = codecCaps,
            supportedResolutions = supportedRes,
            supportedFpsByCodec = supportedFps,
            supportedSampleRates = sampleRates,
            supportsInternalAudio = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q,
            supportsPauseResume = true,
            maxRecommendedBitrateMbps = if (codecCaps[VideoCodecOption.H264]?.maxWidth ?: 0 >= 2160) 40 else 20,
        )
    }

    private fun inspectEncoder(
        codecList: MediaCodecList,
        option: VideoCodecOption,
    ): CodecCapability {
        val candidates = codecList.codecInfos.filter { info ->
            info.isEncoder && info.supportedTypes.any { it.equals(option.mimeType, ignoreCase = true) }
        }
        if (candidates.isEmpty()) {
            return CodecCapability(
                codec = option,
                supported = false,
                hardwareAccelerated = false,
                encoderName = null,
                maxWidth = 0,
                maxHeight = 0,
                maxFpsAt1080p = 0,
            )
        }

        val best = candidates.firstOrNull { isHardwareAccelerated(it) } ?: candidates.first()
        val isHw = isHardwareAccelerated(best)

        return try {
            val caps = best.getCapabilitiesForType(option.mimeType).videoCapabilities
                ?: return CodecCapability(
                    codec = option,
                    supported = true,
                    hardwareAccelerated = isHw,
                    encoderName = best.name,
                    maxWidth = 1920,
                    maxHeight = 1920,
                    maxFpsAt1080p = 30,
                )
            val widths = caps.supportedWidths
            val heights = caps.supportedHeights
            val maxW = widths.upper
            val maxH = heights.upper
            val fps1080 = runCatching {
                caps.getSupportedFrameRatesFor(
                    1080.coerceAtMost(maxW),
                    1920.coerceAtMost(maxH),
                ).upper.toInt()
            }.getOrElse {
                runCatching {
                    caps.getSupportedFrameRatesFor(
                        1280.coerceAtMost(maxW),
                        720.coerceAtMost(maxH),
                    ).upper.toInt()
                }.getOrDefault(30)
            }
            CodecCapability(
                codec = option,
                supported = true,
                hardwareAccelerated = isHw,
                encoderName = best.name,
                maxWidth = maxW,
                maxHeight = maxH,
                maxFpsAt1080p = fps1080.coerceAtLeast(24),
            )
        } catch (_: Exception) {
            CodecCapability(
                codec = option,
                supported = true,
                hardwareAccelerated = isHw,
                encoderName = best.name,
                maxWidth = 1920,
                maxHeight = 1920,
                maxFpsAt1080p = 30,
            )
        }
    }

    private fun isHardwareAccelerated(info: MediaCodecInfo): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            info.isHardwareAccelerated
        } else {
            val name = info.name.lowercase()
            !name.startsWith("omx.google.") && !name.startsWith("c2.android.")
        }
    }
}
