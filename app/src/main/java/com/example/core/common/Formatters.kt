package com.example.core.common

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.log10
import kotlin.math.pow

object Formatters {
    fun formatDuration(durationMs: Long): String {
        val safe = durationMs.coerceAtLeast(0L)
        val hours = TimeUnit.MILLISECONDS.toHours(safe)
        val minutes = TimeUnit.MILLISECONDS.toMinutes(safe) % 60
        val seconds = TimeUnit.MILLISECONDS.toSeconds(safe) % 60
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun formatDurationPrecise(durationMs: Long): String {
        val safe = durationMs.coerceAtLeast(0L)
        val minutes = TimeUnit.MILLISECONDS.toMinutes(safe)
        val seconds = TimeUnit.MILLISECONDS.toSeconds(safe) % 60
        val tenths = (safe % 1000) / 100
        return String.format(Locale.US, "%02d:%02d.%d", minutes, seconds, tenths)
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val units = arrayOf("B", "KB", "MB", "GB", "TB")
        val digitGroups = (log10(bytes.toDouble()) / log10(1024.0)).toInt().coerceIn(0, units.lastIndex)
        val value = bytes / 1024.0.pow(digitGroups.toDouble())
        return if (digitGroups >= 2) {
            String.format(Locale.US, "%.1f %s", value, units[digitGroups])
        } else {
            String.format(Locale.US, "%.0f %s", value, units[digitGroups])
        }
    }

    fun formatBitrate(bps: Int): String {
        val mbps = bps / 1_000_000f
        return if (mbps >= 1f) {
            String.format(Locale.US, "%.1f Mbps", mbps)
        } else {
            "${bps / 1_000} kbps"
        }
    }

    fun formatRelativeDate(timestampMs: Long): String {
        val now = System.currentTimeMillis()
        val diff = (now - timestampMs).coerceAtLeast(0L)
        return when {
            diff < TimeUnit.MINUTES.toMillis(1) -> "Just now"
            diff < TimeUnit.HOURS.toMillis(1) -> "${TimeUnit.MILLISECONDS.toMinutes(diff)}m ago"
            diff < TimeUnit.DAYS.toMillis(1) -> "${TimeUnit.MILLISECONDS.toHours(diff)}h ago"
            diff < TimeUnit.DAYS.toMillis(7) -> "${TimeUnit.MILLISECONDS.toDays(diff)}d ago"
            else -> SimpleDateFormat("MMM d, yyyy", Locale.US).format(Date(timestampMs))
        }
    }

    fun formatFullDateTime(timestampMs: Long): String =
        SimpleDateFormat("MMM d, yyyy • HH:mm", Locale.US).format(Date(timestampMs))

    fun generateFileName(
        template: FilenameTemplate,
        customPrefix: String,
        sequenceNumber: Int,
        extension: String,
    ): String {
        val cleanPrefix = customPrefix
            .trim()
            .replace(Regex("[^A-Za-z0-9_-]"), "_")
            .ifBlank { "CodeSun" }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val seq = String.format(Locale.US, "%04d", sequenceNumber.coerceAtLeast(1))
        val ext = extension.trimStart('.')
        return when (template) {
            FilenameTemplate.DATE_TIME -> "CSS_$stamp.$ext"
            FilenameTemplate.PREFIX_DATE -> "${cleanPrefix}_$stamp.$ext"
            FilenameTemplate.SEQUENTIAL -> "${cleanPrefix}_$seq.$ext"
        }
    }
}

enum class FilenameTemplate(val displayName: String, val example: String) {
    DATE_TIME("Date & Time", "CSS_20261224_142030.mp4"),
    PREFIX_DATE("Prefix + Date", "CodeSun_20261224_142030.mp4"),
    SEQUENTIAL("Sequential", "CodeSun_0001.mp4"),
}
