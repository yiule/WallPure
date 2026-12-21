package com.wallpure.app

import com.wallpure.app.util.ChineseTagDictionary
import com.wallpure.app.util.DeepLinkParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UtilityTests {

    @Test
    fun chineseTagDictionary_suggestsAndApplies() {
        val suggestions = ChineseTagDictionary.suggest("赛博")
        assertTrue(suggestions.any { it.en == "cyberpunk" })

        assertEquals("minimalism", ChineseTagDictionary.translateIfExact("极简"))
        assertNull(ChineseTagDictionary.translateIfExact("unknown-word"))

        assertEquals("dark cyberpunk", ChineseTagDictionary.applySuggestion("dark 赛博", "cyberpunk"))
        assertEquals("-anime", ChineseTagDictionary.applySuggestion("-动漫", "anime"))
        assertEquals("\"chinese style\"", ChineseTagDictionary.applySuggestion("国风", "chinese style"))
    }

    @Test
    fun deepLinkParser_extractsIdsFromUrlsAndShareText() {
        assertEquals("zm6qmw", DeepLinkParser.parseWallpaperId("https://wallhaven.cc/w/zm6qmw"))
        assertEquals("zm6qmw", DeepLinkParser.parseWallpaperId("https://whvn.cc/zm6qmw"))
        assertEquals("ab12cd", DeepLinkParser.parseWallpaperId("Look at this wallpaper: https://wallhaven.cc/w/AB12CD?foo=bar"))
        assertEquals("xy89zw", DeepLinkParser.parseWallpaperId("xy89zw"))
        assertNull(DeepLinkParser.parseWallpaperId("https://example.com/image.png"))
        assertNull(DeepLinkParser.parseWallpaperId("not-an-id"))
    }
}
