package com.wallpure.app

import com.wallpure.app.data.remote.ApiKeyInterceptor
import com.wallpure.app.data.remote.RateLimitInterceptor
import com.wallpure.app.data.remote.WallhavenApiException
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

class RateLimitInterceptorTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun apiKeyInterceptor_updatesDynamicallyWithoutRebuild() {
        var currentKey = "first-key"
        val host = server.hostName
        val client = OkHttpClient.Builder()
            .addInterceptor(ApiKeyInterceptor(apiKeyProvider = { currentKey }, apiHostSuffix = host))
            .build()

        server.enqueue(MockResponse().setResponseCode(200).setBody("{}"))
        server.enqueue(MockResponse().setResponseCode(200).setBody("{}"))

        client.newCall(Request.Builder().url(server.url("/api/v1/search")).build()).execute().close()
        assertEquals("first-key", server.takeRequest().getHeader("X-API-Key"))

        currentKey = "second-key"
        client.newCall(Request.Builder().url(server.url("/api/v1/search")).build()).execute().close()
        assertEquals("second-key", server.takeRequest().getHeader("X-API-Key"))

        currentKey = ""
        server.enqueue(MockResponse().setResponseCode(200).setBody("{}"))
        client.newCall(Request.Builder().url(server.url("/api/v1/search")).build()).execute().close()
        assertNull(server.takeRequest().getHeader("X-API-Key"))
    }

    @Test
    fun apiKeyInterceptor_skipsNonWallhavenHost() {
        val interceptor = ApiKeyInterceptor(apiKeyProvider = { "secret" })
        val client = OkHttpClient.Builder().addInterceptor(interceptor).build()
        server.enqueue(MockResponse().setResponseCode(200).setBody("{}"))
        client.newCall(Request.Builder().url(server.url("/api/v1/search")).build()).execute().close()
        assertNull(server.takeRequest().getHeader("X-API-Key"))
    }

    @Test
    fun rateLimitInterceptor_retriesOn429ThenSucceeds() {
        val sleeps = mutableListOf<Long>()
        val host = server.hostName
        val interceptor = RateLimitInterceptor(
            minIntervalMillis = 0L,
            maxRetries = 2,
            sleeper = { sleeps += it },
            apiHostSuffix = host
        )
        val client = OkHttpClient.Builder().addInterceptor(interceptor).build()
        server.enqueue(MockResponse().setResponseCode(429).setHeader("Retry-After", "1"))
        server.enqueue(MockResponse().setResponseCode(200).setBody("ok"))

        client.newCall(Request.Builder().url(server.url("/api/v1/search")).build()).execute().use { resp ->
            assertEquals(200, resp.code)
            assertEquals("ok", resp.body?.string())
        }
        assertEquals(listOf(1000L), sleeps)
    }

    @Test
    fun rateLimitInterceptor_throwsRateLimitedAfterExhaustingRetries() {
        val host = server.hostName
        val interceptor = RateLimitInterceptor(
            minIntervalMillis = 0L,
            maxRetries = 1,
            sleeper = {},
            apiHostSuffix = host
        )
        val client = OkHttpClient.Builder().addInterceptor(interceptor).build()
        server.enqueue(MockResponse().setResponseCode(429).setHeader("Retry-After", "3"))
        server.enqueue(MockResponse().setResponseCode(429).setHeader("Retry-After", "4"))

        try {
            client.newCall(Request.Builder().url(server.url("/api/v1/search")).build()).execute().close()
            fail("Expected RateLimited exception")
        } catch (e: WallhavenApiException.RateLimited) {
            assertEquals(4L, e.retryAfterSeconds)
            assertTrue(e.message!!.contains("429"))
        }
    }

    @Test
    fun rateLimitInterceptor_throwsUnauthorizedOn401() {
        val host = server.hostName
        val interceptor = RateLimitInterceptor(
            minIntervalMillis = 0L,
            maxRetries = 1,
            sleeper = {},
            apiHostSuffix = host
        )
        val client = OkHttpClient.Builder().addInterceptor(interceptor).build()
        server.enqueue(MockResponse().setResponseCode(401))

        try {
            client.newCall(Request.Builder().url(server.url("/api/v1/settings")).build()).execute().close()
            fail("Expected Unauthorized exception")
        } catch (e: WallhavenApiException.Unauthorized) {
            assertTrue(e.message!!.contains("401"))
        }
    }
}
