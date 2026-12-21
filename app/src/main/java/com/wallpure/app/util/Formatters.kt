package com.wallpure.app.util

import androidx.compose.ui.graphics.Color
import java.util.Locale

object Formatters {
    fun fileSize(bytes: Long): String {
        if (bytes <= 0L) return "-"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb)
        val mb = kb / 1024.0
        return String.format(Locale.US, "%.1f MB", mb)
    }

    fun count(num: Int): String = when {
        num >= 1_000_000 -> String.format(Locale.US, "%.1fM", num / 1_000_000.0)
        num >= 1_000 -> String.format(Locale.US, "%.1fK", num / 1_000.0)
        else -> num.toString()
    }

    fun parseHexColor(hex: String?, fallback: Color = Color(0xFF1E293B)): Color {
        if (hex.isNullOrBlank()) return fallback
        val clean = hex.trim().removePrefix("#")
        if (clean.length != 6) return fallback
        return runCatching {
            Color(android.graphics.Color.parseColor("#$clean"))
        }.getOrDefault(fallback)
    }
}
