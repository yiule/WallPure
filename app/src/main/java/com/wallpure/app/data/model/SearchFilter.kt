package com.wallpure.app.data.model

enum class WallpaperSorting(val apiValue: String, val label: String) {
    TOPLIST("toplist", "热门"),
    DATE_ADDED("date_added", "最新"),
    RANDOM("random", "随机"),
    FAVORITES("favorites", "收藏"),
    VIEWS("views", "浏览"),
    RELEVANCE("relevance", "相关度")
}

enum class SortOrder(val apiValue: String, val label: String) {
    DESC("desc", "降序"),
    ASC("asc", "升序")
}

enum class TopRange(val apiValue: String, val label: String) {
    ONE_DAY("1d", "1天"),
    THREE_DAYS("3d", "3天"),
    ONE_WEEK("1w", "1周"),
    ONE_MONTH("1M", "1月"),
    THREE_MONTHS("3M", "3月"),
    SIX_MONTHS("6M", "6月"),
    ONE_YEAR("1y", "1年")
}

data class SearchFilter(
    val query: String = "",
    val general: Boolean = true,
    val anime: Boolean = true,
    val people: Boolean = true,
    val sfw: Boolean = true,
    val sketchy: Boolean = false,
    val nsfw: Boolean = false,
    val sorting: WallpaperSorting = WallpaperSorting.TOPLIST,
    val order: SortOrder = SortOrder.DESC,
    val topRange: TopRange = TopRange.ONE_MONTH,
    val colorHex: String? = null,
    val aiArtFilter: Boolean = false,
    val atleast: String = "",
    val resolutions: String = "",
    val ratios: Set<String> = emptySet()
) {
    fun categoriesMask(): String {
        val g = if (general) '1' else '0'
        val a = if (anime) '1' else '0'
        val p = if (people) '1' else '0'
        val mask = "$g$a$p"
        return if (mask == "000") "111" else mask
    }

    fun purityMask(hasApiKey: Boolean): String {
        val s = if (sfw) '1' else '0'
        val sk = if (sketchy) '1' else '0'
        val n = if (nsfw && hasApiKey) '1' else '0'
        val mask = "$s$sk$n"
        return if (mask == "000") "100" else mask
    }

    val isPortraitOnly: Boolean
        get() = ratios.contains("portrait")

    val activeFilterCount: Int
        get() {
            var count = 0
            if (!(general && anime && people)) count++
            if (sketchy || nsfw) count++
            if (!colorHex.isNullOrBlank()) count++
            if (aiArtFilter) count++
            if (atleast.isNotBlank() || resolutions.isNotBlank()) count++
            if (ratios.isNotEmpty()) count++
            return count
        }
}

object WallhavenColors {
    // Official Wallhaven 29-color palette (without leading '#')
    val ALL: List<String> = listOf(
        "660000", "990000", "cc0000", "cc3333", "ea4c88",
        "993399", "663399", "333399", "0066cc", "0099cc",
        "66cccc", "77cc33", "669900", "336600", "666600",
        "999900", "cccc33", "ffff00", "ffcc33", "ff9900",
        "ff6600", "cc6633", "996633", "663300", "000000",
        "999999", "cccccc", "ffffff", "424153"
    )
}

object WallhavenRatios {
    val PRESETS: List<Pair<String, String>> = listOf(
        "portrait" to "竖屏",
        "landscape" to "横屏",
        "9x16" to "9:16",
        "9x18" to "9:18",
        "9x20" to "9:20",
        "16x9" to "16:9",
        "16x10" to "16:10",
        "21x9" to "21:9",
        "4x3" to "4:3",
        "1x1" to "1:1"
    )
}

object WallhavenResolutions {
    val MOBILE_PRESETS: List<String> = listOf(
        "1080x1920", "1080x2400", "1440x2560", "1440x3200"
    )
    val DESKTOP_PRESETS: List<String> = listOf(
        "1920x1080", "2560x1440", "3440x1440", "3840x2160", "5120x2880"
    )
}

object FilterQueryBuilder {
    fun buildQueryMap(
        filter: SearchFilter,
        page: Int,
        hasApiKey: Boolean,
        seed: String? = null
    ): Map<String, String> = buildMap {
        val trimmedQuery = filter.query.trim()
        if (trimmedQuery.isNotEmpty()) {
            put("q", trimmedQuery)
        }
        put("categories", filter.categoriesMask())
        put("purity", filter.purityMask(hasApiKey))
        put("sorting", filter.sorting.apiValue)
        put("order", filter.order.apiValue)
        if (filter.sorting == WallpaperSorting.TOPLIST) {
            put("topRange", filter.topRange.apiValue)
        }
        filter.colorHex
            ?.trim()
            ?.removePrefix("#")
            ?.lowercase()
            ?.takeIf { it.matches(Regex("[0-9a-f]{6}")) }
            ?.let { put("colors", it) }
        if (filter.aiArtFilter) {
            put("ai_art_filter", "1")
        }
        if (filter.resolutions.isNotBlank()) {
            put("resolutions", filter.resolutions.trim())
        } else if (filter.atleast.isNotBlank()) {
            put("atleast", filter.atleast.trim())
        }
        if (filter.ratios.isNotEmpty()) {
            put("ratios", filter.ratios.joinToString(","))
        }
        if (filter.sorting == WallpaperSorting.RANDOM && !seed.isNullOrBlank()) {
            put("seed", seed)
        }
        put("page", page.coerceAtLeast(1).toString())
    }
}
