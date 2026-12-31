package com.arca.expressive.ui.util

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.ln
import kotlin.math.pow

fun formatBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val exp = (ln(bytes.toDouble()) / ln(1024.0)).toInt().coerceAtMost(6)
    val prefix = "KMGTPE"[exp - 1]
    val value = bytes / 1024.0.pow(exp.toDouble())
    return String.format(Locale.US, "%.1f %sB", value, prefix)
}

fun formatSpeed(bytesPerSec: Long): String {
    if (bytesPerSec <= 0) return "0 B/s"
    return "${formatBytes(bytesPerSec)}/s"
}

fun formatEta(seconds: Long): String {
    if (seconds < 0) return "--:--"
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return if (h > 0) {
        String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.US, "%02d:%02d", m, s)
    }
}

private val dateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM dd, yyyy")
private val dateTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM dd, yyyy HH:mm")

fun formatTimestamp(millis: Long, includeTime: Boolean = false): String {
    if (millis <= 0L) return ""
    val zoned = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
    val formatter = (if (includeTime) dateTimeFormatter else dateFormatter).withLocale(Locale.getDefault())
    return formatter.format(zoned)
}

/**
 * Formats an absolute device path into a concise, human-friendly relative path
 * without the `/storage/emulated/0/` prefix.
 *
 * Examples:
 * - `/storage/emulated/0` -> `Internal Storage`
 * - `/storage/emulated/0/Download` -> `Download`
 * - `/storage/emulated/0/Download/Telegram/photo.jpg` -> `Download/Telegram/photo.jpg`
 */
fun formatFriendlyPath(
    path: String,
    primaryRoot: String = "/storage/emulated/0"
): String {
    val clean = path.replace('\\', '/').trimEnd('/').ifEmpty { "/" }
    val normalizedRoot = primaryRoot.replace('\\', '/').trimEnd('/')
    val candidates = buildList {
        if (normalizedRoot.isNotEmpty()) add(normalizedRoot)
        if (normalizedRoot != "/storage/emulated/0") add("/storage/emulated/0")
    }
    for (root in candidates) {
        if (clean == root) return "Internal Storage"
        if (clean.startsWith("$root/")) {
            return clean.removePrefix("$root/")
        }
    }
    return clean
}

/**
 * Returns the friendly parent folder path for a file (without `/storage/emulated/0/`).
 */
fun formatFriendlyParent(
    path: String,
    primaryRoot: String = "/storage/emulated/0"
): String {
    val clean = path.replace('\\', '/').trimEnd('/')
    val lastSlash = clean.lastIndexOf('/')
    if (lastSlash <= 0) return "/"
    return formatFriendlyPath(clean.substring(0, lastSlash), primaryRoot)
}
