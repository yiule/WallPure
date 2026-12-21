package com.wallpure.app

import com.wallpure.app.data.model.CollectionsResponseDto
import com.wallpure.app.data.model.SearchResponseDto
import com.wallpure.app.data.model.WallpaperDetailResponseDto
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WallhavenApiParsingTest {

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
    }

    @Test
    fun parseSearchResponse_withNullQuery() {
        val raw = """
            {
              "data": [
                {
                  "id": "zm6qmw",
                  "url": "https://wallhaven.cc/w/zm6qmw",
                  "short_url": "https://whvn.cc/zm6qmw",
                  "views": 1420,
                  "favorites": 85,
                  "purity": "sfw",
                  "category": "anime",
                  "dimension_x": 3840,
                  "dimension_y": 2160,
                  "resolution": "3840x2160",
                  "ratio": "1.78",
                  "file_size": 4194304,
                  "file_type": "image/png",
                  "colors": ["#000000", "#434343"],
                  "path": "https://w.wallhaven.cc/full/zm/wallhaven-zm6qmw.png",
                  "thumbs": {
                    "large": "https://th.wallhaven.cc/lg/zm/zm6qmw.jpg",
                    "original": "https://th.wallhaven.cc/orig/zm/zm6qmw.jpg",
                    "small": "https://th.wallhaven.cc/small/zm/zm6qmw.jpg"
                  }
                }
              ],
              "meta": {
                "current_page": 1,
                "last_page": 10,
                "per_page": 24,
                "total": 240,
                "query": null,
                "seed": "abc123"
              }
            }
        """.trimIndent()

        val parsed = json.decodeFromString<SearchResponseDto>(raw)
        assertEquals(1, parsed.data.size)
        assertEquals("zm6qmw", parsed.data[0].id)
        assertEquals("png", parsed.data[0].fileExtension)
        assertEquals(1.78f, parsed.data[0].aspectRatio, 0.01f)
        assertNull(parsed.meta.queryText)
        assertEquals("abc123", parsed.meta.seed)
    }

    @Test
    fun parseSearchResponse_withStringQueryAndObjectTagQuery() {
        val stringQueryRaw = """
            {"data":[],"meta":{"current_page":1,"last_page":1,"per_page":24,"total":0,"query":"cyberpunk","seed":null}}
        """.trimIndent()
        val parsedStr = json.decodeFromString<SearchResponseDto>(stringQueryRaw)
        assertEquals("cyberpunk", parsedStr.meta.queryText)

        val objectQueryRaw = """
            {"data":[],"meta":{"current_page":1,"last_page":1,"per_page":24,"total":0,"query":{"id":479,"tag":"cyberpunk"},"seed":null}}
        """.trimIndent()
        val parsedObj = json.decodeFromString<SearchResponseDto>(objectQueryRaw)
        assertNotNull(parsedObj.meta.queryText)
        assertTrue(parsedObj.meta.queryText!!.contains("479"))
    }

    @Test
    fun parseWallpaperDetail_withUploaderAvatarMapAndTags() {
        val raw = """
            {
              "data": {
                "id": "abcdef",
                "uploader": {
                  "username": "alice",
                  "group": "User",
                  "avatar": {
                    "200px": "https://wallhaven.cc/avatar/200.png",
                    "128px": "https://wallhaven.cc/avatar/128.png"
                  }
                },
                "tags": [
                  {"id": 1, "name": "landscape", "category": "General", "purity": "sfw"}
                ]
              }
            }
        """.trimIndent()

        val parsed = json.decodeFromString<WallpaperDetailResponseDto>(raw)
        assertEquals("alice", parsed.data.uploader?.username)
        assertEquals("https://wallhaven.cc/avatar/128.png", parsed.data.uploader?.preferredAvatar)
        assertEquals(1, parsed.data.tags.size)
        assertEquals("landscape", parsed.data.tags[0].name)
    }

    @Test
    fun parseCollectionsResponse() {
        val raw = """
            {
              "data": [
                {"id": 1001, "label": "Favorites", "views": 12, "public": 1, "count": 48},
                {"id": 1002, "label": "Private", "views": 0, "public": 0, "count": 5}
              ]
            }
        """.trimIndent()
        val parsed = json.decodeFromString<CollectionsResponseDto>(raw)
        assertEquals(2, parsed.data.size)
        assertTrue(parsed.data[0].isPublic)
        assertEquals(1002L, parsed.data[1].id)
        assertEquals(false, parsed.data[1].isPublic)
    }
}
