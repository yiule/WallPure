package com.wallpure.app.data.remote

import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException

sealed class WallhavenApiException(message: String) : IOException(message) {
    class RateLimited(val retryAfterSeconds: Long) :
        WallhavenApiException("请求过于频繁（429），请 ${retryAfterSeconds} 秒后重试")

    class Unauthorized :
        WallhavenApiException("API 密钥无效或无权限访问（401）")

    class NotFound :
        WallhavenApiException("未找到对应壁纸或收藏夹（404）")

    class HttpError(val code: Int, detail: String = "") :
        WallhavenApiException("网络请求失败（HTTP $code）${if (detail.isNotBlank()) "：$detail" else ""}")
}

class ApiKeyInterceptor(
    private val apiKeyProvider: () -> String,
    private val apiHostSuffix: String = "wallhaven.cc"
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val isWallhavenApi = original.url.host.endsWith(apiHostSuffix) &&
            original.url.encodedPath.startsWith("/api/")
        val key = apiKeyProvider().trim()
        val request = if (isWallhavenApi && key.isNotEmpty() && original.header("X-API-Key") == null) {
            original.newBuilder()
                .header("X-API-Key", key)
                .build()
        } else {
            original
        }
        return chain.proceed(request)
    }
}

class UserAgentInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request().newBuilder()
            .header("User-Agent", "WallPure/1.0 (Android)")
            .build()
        return chain.proceed(request)
    }
}

class RateLimitInterceptor(
    private val minIntervalMillis: Long = 250L,
    private val maxRetries: Int = 2,
    private val sleeper: (Long) -> Unit = { Thread.sleep(it) },
    private val clockMillis: () -> Long = { System.currentTimeMillis() },
    private val apiHostSuffix: String = "wallhaven.cc"
) : Interceptor {

    private val lock = Any()
    private var lastApiRequestAt = 0L

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val isApiCall = request.url.host.endsWith(apiHostSuffix) &&
            request.url.encodedPath.startsWith("/api/")
        if (!isApiCall) {
            return chain.proceed(request)
        }

        var attempt = 0
        while (true) {
            throttle()
            val response = chain.proceed(request)
            when (response.code) {
                429 -> {
                    val retryAfterSec = response.header("Retry-After")?.toLongOrNull()?.coerceIn(1L, 30L)
                    response.close()
                    if (attempt >= maxRetries) {
                        throw WallhavenApiException.RateLimited(retryAfterSec ?: 5L)
                    }
                    val delayMs = (retryAfterSec?.times(1000L) ?: (1000L shl attempt)).coerceAtMost(5000L)
                    attempt++
                    sleeper(delayMs)
                }
                401 -> {
                    response.close()
                    throw WallhavenApiException.Unauthorized()
                }
                404 -> {
                    response.close()
                    throw WallhavenApiException.NotFound()
                }
                else -> return response
            }
        }
    }

    private fun throttle() {
        if (minIntervalMillis <= 0L) return
        val waitMs: Long
        synchronized(lock) {
            val now = clockMillis()
            val elapsed = now - lastApiRequestAt
            waitMs = if (lastApiRequestAt == 0L || elapsed >= minIntervalMillis) {
                0L
            } else {
                minIntervalMillis - elapsed
            }
            lastApiRequestAt = now + waitMs
        }
        if (waitMs > 0L) {
            sleeper(waitMs)
        }
    }
}
