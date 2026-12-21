package com.wallpure.app.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

@Serializable
data class SearchResponseDto(
    val data: List<WallpaperDto> = emptyList(),
    val meta: SearchMetaDto = SearchMetaDto()
)

@Serializable
data class WallpaperDetailResponseDto(
    val data: WallpaperDto
)

@Serializable
data class SearchMetaDto(
    @SerialName("current_page") val currentPage: Int = 1,
    @SerialName("last_page") val lastPage: Int = 1,
    @SerialName("per_page") val perPage: Int = 24,
    val total: Int = 0,
    // Wallhaven returns a JSON Object for tag ID queries (e.g. {"id":123,"tag":"..."})
    // or a String for keyword queries, or null.
    val query: JsonElement? = null,
    val seed: String? = null
) {
    val queryText: String?
        get() = when (val q = query) {
            is JsonPrimitive -> q.contentOrNull
            null -> null
            else -> q.toString()
        }
}

@Serializable
data class WallpaperDto(
    val id: String,
    val url: String = "",
    @SerialName("short_url") val shortUrl: String = "",
    val uploader: UploaderDto? = null,
    val views: Int = 0,
    val favorites: Int = 0,
    val source: String = "",
    val purity: String = "sfw",
    val category: String = "general",
    @SerialName("dimension_x") val dimensionX: Int = 0,
    @SerialName("dimension_y") val dimensionY: Int = 0,
    val resolution: String = "",
    val ratio: String = "1.0",
    @SerialName("file_size") val fileSize: Long = 0L,
    @SerialName("file_type") val fileType: String = "image/jpeg",
    @SerialName("created_at") val createdAt: String = "",
    val colors: List<String> = emptyList(),
    val path: String = "",
    val thumbs: ThumbsDto = ThumbsDto(),
    val tags: List<TagDto> = emptyList()
) {
    val aspectRatio: Float
        get() {
            val fromRatio = ratio.toFloatOrNull()
            val computed = when {
                fromRatio != null && fromRatio > 0f -> fromRatio
                dimensionX > 0 && dimensionY > 0 -> dimensionX.toFloat() / dimensionY.toFloat()
                else -> 1.0f
            }
            return computed.coerceIn(0.45f, 2.2f)
        }

    val fileExtension: String
        get() = when {
            fileType.equals("image/png", ignoreCase = true) -> "png"
            fileType.equals("image/webp", ignoreCase = true) -> "webp"
            fileType.equals("image/gif", ignoreCase = true) -> "gif"
            path.substringAfterLast('.', "").length in 2..4 -> path.substringAfterLast('.')
            else -> "jpg"
        }

    val shareLink: String
        get() = shortUrl.ifBlank { url.ifBlank { "https://wallhaven.cc/w/$id" } }
}

@Serializable
data class ThumbsDto(
    val large: String = "",
    val original: String = "",
    val small: String = ""
)

@Serializable
data class UploaderDto(
    val username: String = "",
    val group: String = "",
    val avatar: Map<String, String> = emptyMap()
) {
    val preferredAvatar: String?
        get() = avatar["128px"] ?: avatar["200px"] ?: avatar["100px"] ?: avatar["50px"] ?: avatar.values.firstOrNull()
}

@Serializable
data class TagDto(
    val id: Long = 0L,
    val name: String = "",
    val alias: String = "",
    @SerialName("category_id") val categoryId: Int = 0,
    val category: String = "",
    val purity: String = "sfw",
    @SerialName("created_at") val createdAt: String = ""
)

@Serializable
data class UserSettingsResponseDto(
    val data: UserSettingsDto
)

@Serializable
data class UserSettingsDto(
    @SerialName("thumb_size") val thumbSize: String = "large",
    @SerialName("per_page") val perPage: String = "24",
    val purity: List<String> = emptyList(),
    val categories: List<String> = emptyList(),
    val resolutions: List<String> = emptyList(),
    @SerialName("aspect_ratios") val aspectRatios: List<String> = emptyList(),
    @SerialName("toplist_range") val toplistRange: String = "1M",
    @SerialName("tag_blacklist") val tagBlacklist: List<String> = emptyList(),
    @SerialName("user_blacklist") val userBlacklist: List<String> = emptyList(),
    @SerialName("ai_art_filter") val aiArtFilter: Int = 0
)

@Serializable
data class CollectionsResponseDto(
    val data: List<CollectionDto> = emptyList()
)

@Serializable
data class CollectionDto(
    val id: Long,
    val label: String = "",
    val views: Int = 0,
    val public: Int = 1,
    val count: Int = 0
) {
    val isPublic: Boolean get() = public == 1
}
