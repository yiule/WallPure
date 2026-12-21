package com.wallpure.app

import com.wallpure.app.data.model.FilterQueryBuilder
import com.wallpure.app.data.model.SearchFilter
import com.wallpure.app.data.model.SortOrder
import com.wallpure.app.data.model.TopRange
import com.wallpure.app.data.model.WallpaperSorting
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class FilterQueryBuilderTest {

    @Test
    fun nsfwIsForcedOffWithoutApiKey() {
        val filter = SearchFilter(
            sfw = true,
            sketchy = true,
            nsfw = true
        )
        val withoutKey = FilterQueryBuilder.buildQueryMap(filter, page = 1, hasApiKey = false)
        assertEquals("110", withoutKey["purity"])

        val withKey = FilterQueryBuilder.buildQueryMap(filter, page = 1, hasApiKey = true)
        assertEquals("111", withKey["purity"])
    }

    @Test
    fun buildsAllParametersCorrectly() {
        val filter = SearchFilter(
            query = "cyberpunk",
            general = true,
            anime = false,
            people = true,
            sorting = WallpaperSorting.TOPLIST,
            order = SortOrder.DESC,
            topRange = TopRange.ONE_WEEK,
            colorHex = "#6600CC",
            aiArtFilter = true,
            atleast = "1080x2400",
            ratios = setOf("portrait")
        )
        val params = FilterQueryBuilder.buildQueryMap(filter, page = 2, hasApiKey = true)
        assertEquals("cyberpunk", params["q"])
        assertEquals("101", params["categories"])
        assertEquals("toplist", params["sorting"])
        assertEquals("desc", params["order"])
        assertEquals("1w", params["topRange"])
        assertEquals("6600cc", params["colors"])
        assertEquals("1", params["ai_art_filter"])
        assertEquals("1080x2400", params["atleast"])
        assertEquals("portrait", params["ratios"])
        assertEquals("2", params["page"])
    }

    @Test
    fun exactResolutionsOverrideAtleastAndSeedOnlyForRandom() {
        val filter = SearchFilter(
            sorting = WallpaperSorting.DATE_ADDED,
            atleast = "1920x1080",
            resolutions = "2560x1440"
        )
        val params = FilterQueryBuilder.buildQueryMap(filter, page = 1, hasApiKey = false, seed = "xyz")
        assertEquals("2560x1440", params["resolutions"])
        assertNull(params["atleast"])
        assertNull(params["seed"])
        assertFalse(params.containsKey("topRange"))

        val randomParams = FilterQueryBuilder.buildQueryMap(
            filter.copy(sorting = WallpaperSorting.RANDOM),
            page = 2,
            hasApiKey = false,
            seed = "xyz"
        )
        assertEquals("xyz", randomParams["seed"])
    }
}
