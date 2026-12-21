package com.wallpure.app.util

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class TagSuggestion(
    val zh: String,
    val en: String
)

object ChineseTagDictionary {
    private val json = Json { ignoreUnknownKeys = true }

    private val entries: List<TagSuggestion> by lazy {
        runCatching {
            ChineseTagDictionary::class.java.classLoader
                ?.getResourceAsStream("tag-dictionary.json")
                ?.bufferedReader(Charsets.UTF_8)
                ?.use { reader ->
                    json.decodeFromString<List<TagSuggestion>>(reader.readText())
                }
        }.getOrNull().orEmpty()
    }

    fun suggest(rawQuery: String, limit: Int = 8): List<TagSuggestion> {
        val token = rawQuery.trim().substringAfterLast(' ').removePrefix("-").removePrefix("+")
        if (token.isEmpty()) return emptyList()
        val hasCjk = token.any { it.code in 0x4E00..0x9FFF }
        if (!hasCjk && token.length < 2) return emptyList()
        val lower = token.lowercase()
        val exact = entries.filter { it.zh.equals(token, ignoreCase = true) || it.en.equals(lower) }
        val partial = entries.filter {
            (it.zh.contains(token, ignoreCase = true) || it.en.contains(lower)) && it !in exact
        }
        return (exact + partial).distinctBy { it.en }.take(limit)
    }

    fun translateIfExact(query: String): String? {
        val trimmed = query.trim()
        return entries.firstOrNull { it.zh.equals(trimmed, ignoreCase = true) }?.en
    }

    fun applySuggestion(currentQuery: String, englishTag: String): String {
        val trimmedEnd = currentQuery.trimEnd()
        val lastSpace = trimmedEnd.lastIndexOf(' ')
        val prefix = if (lastSpace >= 0) trimmedEnd.substring(0, lastSpace + 1) else ""
        val lastToken = if (lastSpace >= 0) trimmedEnd.substring(lastSpace + 1) else trimmedEnd
        val sign = when {
            lastToken.startsWith("-") -> "-"
            lastToken.startsWith("+") -> "+"
            else -> ""
        }
        val formattedTag = if (englishTag.contains(' ')) "\"$englishTag\"" else englishTag
        return "$prefix$sign$formattedTag".trim()
    }
}
