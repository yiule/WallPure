package com.wallpure.app.util

object DeepLinkParser {
    private val WALLHAVEN_URL_REGEX = Regex(
        """https?://(?:www\.)?(?:wallhaven\.cc/w/|whvn\.cc/)([a-zA-Z0-9]{6})(?:[/?#\s]|$)""",
        RegexOption.IGNORE_CASE
    )
    private val DIRECT_ID_REGEX = Regex("""^[a-zA-Z0-9]{6}$""")

    fun parseWallpaperId(input: String?): String? {
        if (input.isNullOrBlank()) return null
        val trimmed = input.trim()
        WALLHAVEN_URL_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.let {
            return it.lowercase()
        }
        if (DIRECT_ID_REGEX.matches(trimmed)) {
            return trimmed.lowercase()
        }
        return null
    }
}
