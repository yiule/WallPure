package com.wallpure.app.data.remote

import com.wallpure.app.data.local.AppSettings
import com.wallpure.app.data.local.DohMode
import com.wallpure.app.data.local.ProxyType
import com.wallpure.app.data.local.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.dnsoverhttps.DnsOverHttps
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.util.concurrent.TimeUnit

data class ConnectivityResult(
    val success: Boolean,
    val latencyMs: Long = 0L,
    val message: String
)

private data class NetworkSignature(
    val proxyEnabled: Boolean,
    val proxyType: ProxyType,
    val proxyHost: String,
    val proxyPort: Int,
    val dohMode: DohMode
)

class NetworkProvider(
    private val settingsRepository: SettingsRepository
) {
    val json: Json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
    }

    @Volatile
    private var currentSignature: NetworkSignature? = null

    @Volatile
    private var cachedClient: OkHttpClient? = null

    @Volatile
    private var cachedApi: WallhavenApi? = null

    private val lock = Any()

    fun getOkHttpClient(): OkHttpClient {
        val sig = currentSignatureFromSettings(settingsRepository.current)
        val existing = cachedClient
        if (existing != null && sig == currentSignature) {
            return existing
        }
        return synchronized(lock) {
            val latestSig = currentSignatureFromSettings(settingsRepository.current)
            val latestClient = cachedClient
            if (latestClient != null && latestSig == currentSignature) {
                latestClient
            } else {
                val rebuilt = buildClient(latestSig)
                cachedClient = rebuilt
                cachedApi = buildApi(rebuilt)
                currentSignature = latestSig
                rebuilt
            }
        }
    }

    fun getApi(): WallhavenApi {
        val client = getOkHttpClient()
        val api = cachedApi
        if (api != null) return api
        return synchronized(lock) {
            cachedApi ?: buildApi(client).also { cachedApi = it }
        }
    }

    private fun currentSignatureFromSettings(settings: AppSettings): NetworkSignature = NetworkSignature(
        proxyEnabled = settings.proxyEnabled,
        proxyType = settings.proxyType,
        proxyHost = settings.proxyHost.trim(),
        proxyPort = settings.proxyPort,
        dohMode = settings.dohMode
    )

    private fun buildClient(sig: NetworkSignature): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .addInterceptor(UserAgentInterceptor())
            .addInterceptor(ApiKeyInterceptor(apiKeyProvider = { settingsRepository.current.apiKey }))
            .addInterceptor(RateLimitInterceptor())

        if (sig.proxyEnabled && sig.proxyHost.isNotEmpty() && sig.proxyPort in 1..65535) {
            val type = when (sig.proxyType) {
                ProxyType.HTTP -> Proxy.Type.HTTP
                ProxyType.SOCKS -> Proxy.Type.SOCKS
            }
            builder.proxy(Proxy(type, InetSocketAddress.createUnresolved(sig.proxyHost, sig.proxyPort)))
        }

        val doh = buildDohDns(sig.dohMode)
        if (doh != null) {
            builder.dns(doh)
        }

        return builder.build()
    }

    private fun buildDohDns(mode: DohMode): Dns? {
        if (mode == DohMode.OFF) return null
        val bootstrap = OkHttpClient.Builder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .build()
        return runCatching {
            when (mode) {
                DohMode.CLOUDFLARE -> DnsOverHttps.Builder().client(bootstrap)
                    .url("https://1.1.1.1/dns-query".toHttpUrl())
                    .bootstrapDnsHosts(
                        InetAddress.getByName("1.1.1.1"),
                        InetAddress.getByName("1.0.0.1")
                    )
                    .build()
                DohMode.ALIDNS -> DnsOverHttps.Builder().client(bootstrap)
                    .url("https://dns.alidns.com/dns-query".toHttpUrl())
                    .bootstrapDnsHosts(
                        InetAddress.getByName("223.5.5.5"),
                        InetAddress.getByName("223.6.6.6")
                    )
                    .build()
                DohMode.GOOGLE -> DnsOverHttps.Builder().client(bootstrap)
                    .url("https://dns.google/dns-query".toHttpUrl())
                    .bootstrapDnsHosts(
                        InetAddress.getByName("8.8.8.8"),
                        InetAddress.getByName("8.8.4.4")
                    )
                    .build()
                DohMode.OFF -> null
            }
        }.getOrNull()
    }

    private fun buildApi(client: OkHttpClient): WallhavenApi {
        val contentType = "application/json".toMediaType()
        return Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(client)
            .addConverterFactory(json.asConverterFactory(contentType))
            .build()
            .create(WallhavenApi::class.java)
    }

    suspend fun checkConnectivity(): ConnectivityResult = withContext(Dispatchers.IO) {
        val start = System.currentTimeMillis()
        try {
            val request = Request.Builder()
                .url("${BASE_URL}search?page=1&purity=100")
                .get()
                .build()
            getOkHttpClient().newCall(request).execute().use { response ->
                val latency = System.currentTimeMillis() - start
                if (response.isSuccessful) {
                    ConnectivityResult(true, latency, "连接成功（HTTP ${response.code}，耗时 ${latency}ms）")
                } else {
                    ConnectivityResult(false, latency, "服务响应异常（HTTP ${response.code}）")
                }
            }
        } catch (e: Exception) {
            val latency = System.currentTimeMillis() - start
            ConnectivityResult(false, latency, "连接失败：${e.localizedMessage ?: e.javaClass.simpleName}")
        }
    }

    companion object {
        const val BASE_URL = "https://wallhaven.cc/api/v1/"
    }
}
