package com.wallpure.app.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "wallpure_settings"
)

enum class ThemeMode(val label: String) {
    SYSTEM("跟随系统"),
    DARK("深色模式"),
    LIGHT("浅色模式")
}

enum class DownloadNotificationMode(val label: String) {
    ALL("进度与完成均显示"),
    COMPLETE_ONLY("仅显示完成"),
    PROGRESS_ONLY("仅显示进度"),
    NONE("不显示通知")
}

enum class FilenamePattern(val label: String) {
    WALLHAVEN_ID("wallhaven-{id}.{ext}"),
    ID_RESOLUTION("wallhaven-{id}-{resolution}.{ext}")
}

enum class ProxyType(val label: String) {
    HTTP("HTTP"),
    SOCKS("SOCKS5")
}

enum class DohMode(val label: String) {
    OFF("关闭（系统 DNS）"),
    CLOUDFLARE("Cloudflare (1.1.1.1)"),
    ALIDNS("阿里 DNS (223.5.5.5)"),
    GOOGLE("Google (8.8.8.8)")
}

enum class AutoWallpaperSource(val label: String) {
    BOOKMARKS("本地书签随机"),
    TOPLIST("热门榜单随机"),
    CUSTOM_QUERY("自定义关键词")
}

enum class WallpaperTarget(val label: String) {
    BOTH("桌面 + 锁屏"),
    HOME("仅桌面"),
    LOCK("仅锁屏")
}

data class AppSettings(
    val apiKey: String = "",
    val themeMode: ThemeMode = ThemeMode.DARK,
    val dynamicColor: Boolean = true,
    val portraitColumns: Int = 2,
    val landscapeColumns: Int = 4,
    val showResolutionBadge: Boolean = false,
    val showFileSizeBadge: Boolean = false,
    val showNsfwBorder: Boolean = true,
    val showQuickDownloadButton: Boolean = false,
    val aiArtFilterDefault: Boolean = false,
    val defaultPortraitOnly: Boolean = false,
    val downloadNotificationMode: DownloadNotificationMode = DownloadNotificationMode.ALL,
    val skipIfExists: Boolean = true,
    val downloadTreeUri: String = "",
    val filenamePattern: FilenamePattern = FilenamePattern.WALLHAVEN_ID,
    val proxyEnabled: Boolean = false,
    val proxyType: ProxyType = ProxyType.HTTP,
    val proxyHost: String = "",
    val proxyPort: Int = 7890,
    val dohMode: DohMode = DohMode.OFF,
    val autoWallpaperEnabled: Boolean = false,
    val autoWallpaperIntervalHours: Int = 6,
    val autoWallpaperSource: AutoWallpaperSource = AutoWallpaperSource.TOPLIST,
    val autoWallpaperQuery: String = "",
    val autoWallpaperTarget: WallpaperTarget = WallpaperTarget.BOTH,
    val autoWallpaperWifiOnly: Boolean = true
) {
    val hasApiKey: Boolean get() = apiKey.isNotBlank()
}

class SettingsRepository(private val context: Context) {

    private object Keys {
        val API_KEY = stringPreferencesKey("api_key")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val PORTRAIT_COLUMNS = intPreferencesKey("portrait_columns")
        val LANDSCAPE_COLUMNS = intPreferencesKey("landscape_columns")
        val SHOW_RESOLUTION_BADGE = booleanPreferencesKey("show_card_resolution_badge")
        val SHOW_FILE_SIZE_BADGE = booleanPreferencesKey("show_file_size_badge")
        val SHOW_NSFW_BORDER = booleanPreferencesKey("show_nsfw_border")
        val SHOW_QUICK_DOWNLOAD = booleanPreferencesKey("show_quick_download")
        val AI_ART_FILTER_DEFAULT = booleanPreferencesKey("ai_art_filter_default")
        val DEFAULT_PORTRAIT_ONLY = booleanPreferencesKey("default_portrait_only")
        val DOWNLOAD_NOTIFICATION_MODE = stringPreferencesKey("download_notification_mode")
        val SKIP_IF_EXISTS = booleanPreferencesKey("skip_if_exists")
        val DOWNLOAD_TREE_URI = stringPreferencesKey("download_tree_uri")
        val FILENAME_PATTERN = stringPreferencesKey("filename_pattern")
        val PROXY_ENABLED = booleanPreferencesKey("proxy_enabled")
        val PROXY_TYPE = stringPreferencesKey("proxy_type")
        val PROXY_HOST = stringPreferencesKey("proxy_host")
        val PROXY_PORT = intPreferencesKey("proxy_port")
        val DOH_MODE = stringPreferencesKey("doh_mode")
        val AUTO_WP_ENABLED = booleanPreferencesKey("auto_wp_enabled")
        val AUTO_WP_INTERVAL_HOURS = intPreferencesKey("auto_wp_interval_hours")
        val AUTO_WP_SOURCE = stringPreferencesKey("auto_wp_source")
        val AUTO_WP_QUERY = stringPreferencesKey("auto_wp_query")
        val AUTO_WP_TARGET = stringPreferencesKey("auto_wp_target")
        val AUTO_WP_WIFI_ONLY = booleanPreferencesKey("auto_wp_wifi_only")
    }

    private val exceptionHandler = CoroutineExceptionHandler { _, _ -> }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO + exceptionHandler)
    private val _settings = MutableStateFlow(AppSettings())
    val settingsFlow: StateFlow<AppSettings> = _settings.asStateFlow()

    val current: AppSettings
        get() = _settings.value

    init {
        scope.launch {
            context.settingsDataStore.data
                .catch { /* keep default AppSettings on read failure */ }
                .map(::mapPreferences)
                .collect { _settings.value = it }
        }
    }

    private fun mapPreferences(prefs: Preferences): AppSettings = AppSettings(
        apiKey = prefs[Keys.API_KEY].orEmpty(),
        themeMode = enumOrDefault(prefs[Keys.THEME_MODE], ThemeMode.DARK),
        dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: true,
        portraitColumns = (prefs[Keys.PORTRAIT_COLUMNS] ?: 2).coerceIn(2, 3),
        landscapeColumns = (prefs[Keys.LANDSCAPE_COLUMNS] ?: 4).coerceIn(3, 5),
        showResolutionBadge = prefs[Keys.SHOW_RESOLUTION_BADGE] ?: false,
        showFileSizeBadge = prefs[Keys.SHOW_FILE_SIZE_BADGE] ?: false,
        showNsfwBorder = prefs[Keys.SHOW_NSFW_BORDER] ?: true,
        showQuickDownloadButton = prefs[Keys.SHOW_QUICK_DOWNLOAD] ?: false,
        aiArtFilterDefault = prefs[Keys.AI_ART_FILTER_DEFAULT] ?: false,
        defaultPortraitOnly = prefs[Keys.DEFAULT_PORTRAIT_ONLY] ?: false,
        downloadNotificationMode = enumOrDefault(
            prefs[Keys.DOWNLOAD_NOTIFICATION_MODE],
            DownloadNotificationMode.ALL
        ),
        skipIfExists = prefs[Keys.SKIP_IF_EXISTS] ?: true,
        downloadTreeUri = prefs[Keys.DOWNLOAD_TREE_URI].orEmpty(),
        filenamePattern = enumOrDefault(prefs[Keys.FILENAME_PATTERN], FilenamePattern.WALLHAVEN_ID),
        proxyEnabled = prefs[Keys.PROXY_ENABLED] ?: false,
        proxyType = enumOrDefault(prefs[Keys.PROXY_TYPE], ProxyType.HTTP),
        proxyHost = prefs[Keys.PROXY_HOST].orEmpty(),
        proxyPort = (prefs[Keys.PROXY_PORT] ?: 7890).coerceIn(1, 65535),
        dohMode = enumOrDefault(prefs[Keys.DOH_MODE], DohMode.OFF),
        autoWallpaperEnabled = prefs[Keys.AUTO_WP_ENABLED] ?: false,
        autoWallpaperIntervalHours = (prefs[Keys.AUTO_WP_INTERVAL_HOURS] ?: 6).coerceIn(1, 168),
        autoWallpaperSource = enumOrDefault(prefs[Keys.AUTO_WP_SOURCE], AutoWallpaperSource.TOPLIST),
        autoWallpaperQuery = prefs[Keys.AUTO_WP_QUERY].orEmpty(),
        autoWallpaperTarget = enumOrDefault(prefs[Keys.AUTO_WP_TARGET], WallpaperTarget.BOTH),
        autoWallpaperWifiOnly = prefs[Keys.AUTO_WP_WIFI_ONLY] ?: true
    )

    private inline fun <reified T : Enum<T>> enumOrDefault(raw: String?, default: T): T {
        if (raw.isNullOrBlank()) return default
        return runCatching { enumValueOf<T>(raw) }.getOrDefault(default)
    }

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        val next = transform(_settings.value)
        _settings.value = next
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.API_KEY] = next.apiKey.trim()
            prefs[Keys.THEME_MODE] = next.themeMode.name
            prefs[Keys.DYNAMIC_COLOR] = next.dynamicColor
            prefs[Keys.PORTRAIT_COLUMNS] = next.portraitColumns.coerceIn(2, 3)
            prefs[Keys.LANDSCAPE_COLUMNS] = next.landscapeColumns.coerceIn(3, 5)
            prefs[Keys.SHOW_RESOLUTION_BADGE] = next.showResolutionBadge
            prefs[Keys.SHOW_FILE_SIZE_BADGE] = next.showFileSizeBadge
            prefs[Keys.SHOW_NSFW_BORDER] = next.showNsfwBorder
            prefs[Keys.SHOW_QUICK_DOWNLOAD] = next.showQuickDownloadButton
            prefs[Keys.AI_ART_FILTER_DEFAULT] = next.aiArtFilterDefault
            prefs[Keys.DEFAULT_PORTRAIT_ONLY] = next.defaultPortraitOnly
            prefs[Keys.DOWNLOAD_NOTIFICATION_MODE] = next.downloadNotificationMode.name
            prefs[Keys.SKIP_IF_EXISTS] = next.skipIfExists
            prefs[Keys.DOWNLOAD_TREE_URI] = next.downloadTreeUri
            prefs[Keys.FILENAME_PATTERN] = next.filenamePattern.name
            prefs[Keys.PROXY_ENABLED] = next.proxyEnabled
            prefs[Keys.PROXY_TYPE] = next.proxyType.name
            prefs[Keys.PROXY_HOST] = next.proxyHost.trim()
            prefs[Keys.PROXY_PORT] = next.proxyPort.coerceIn(1, 65535)
            prefs[Keys.DOH_MODE] = next.dohMode.name
            prefs[Keys.AUTO_WP_ENABLED] = next.autoWallpaperEnabled
            prefs[Keys.AUTO_WP_INTERVAL_HOURS] = next.autoWallpaperIntervalHours.coerceIn(1, 168)
            prefs[Keys.AUTO_WP_SOURCE] = next.autoWallpaperSource.name
            prefs[Keys.AUTO_WP_QUERY] = next.autoWallpaperQuery.trim()
            prefs[Keys.AUTO_WP_TARGET] = next.autoWallpaperTarget.name
            prefs[Keys.AUTO_WP_WIFI_ONLY] = next.autoWallpaperWifiOnly
        }
    }
}
