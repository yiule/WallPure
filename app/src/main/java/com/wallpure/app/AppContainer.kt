package com.wallpure.app

import android.content.Context
import com.wallpure.app.data.local.LocalRepository
import com.wallpure.app.data.local.SettingsRepository
import com.wallpure.app.data.remote.NetworkProvider
import com.wallpure.app.service.WallpaperApplier
import com.wallpure.app.service.WallpaperDownloader
import com.wallpure.app.ui.common.DetailSessionStore

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val settingsRepository = SettingsRepository(appContext)
    val localRepository = LocalRepository(appContext)
    val networkProvider = NetworkProvider(settingsRepository)
    val wallpaperDownloader = WallpaperDownloader(
        context = appContext,
        networkProvider = networkProvider,
        settingsRepository = settingsRepository,
        localRepository = localRepository
    )
    val wallpaperApplier = WallpaperApplier(
        context = appContext,
        downloader = wallpaperDownloader
    )
    val detailSessionStore = DetailSessionStore()
}
