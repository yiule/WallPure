package com.wallpure.app.service

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.wallpure.app.WallPureApp
import com.wallpure.app.data.local.AutoWallpaperSource
import com.wallpure.app.data.model.FilterQueryBuilder
import com.wallpure.app.data.model.SearchFilter
import com.wallpure.app.data.model.TopRange
import com.wallpure.app.data.model.WallpaperSorting
import java.util.concurrent.TimeUnit

class AutoWallpaperWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? WallPureApp ?: return Result.failure()
        val container = app.container
        val settings = container.settingsRepository.current

        return try {
            val chosen = when (settings.autoWallpaperSource) {
                AutoWallpaperSource.BOOKMARKS -> {
                    val bookmarks = container.localRepository.bookmarksFlow.value
                    bookmarks.randomOrNull()?.wallpaper
                }
                AutoWallpaperSource.TOPLIST -> {
                    val filter = SearchFilter(
                        sorting = WallpaperSorting.TOPLIST,
                        topRange = TopRange.ONE_DAY,
                        aiArtFilter = settings.aiArtFilterDefault,
                        ratios = if (settings.defaultPortraitOnly) setOf("portrait") else emptySet()
                    )
                    val params = FilterQueryBuilder.buildQueryMap(
                        filter = filter,
                        page = 1,
                        hasApiKey = settings.hasApiKey
                    )
                    container.networkProvider.getApi().search(params).data.randomOrNull()
                }
                AutoWallpaperSource.CUSTOM_QUERY -> {
                    val filter = SearchFilter(
                        query = settings.autoWallpaperQuery,
                        sorting = WallpaperSorting.RANDOM,
                        aiArtFilter = settings.aiArtFilterDefault,
                        ratios = if (settings.defaultPortraitOnly) setOf("portrait") else emptySet()
                    )
                    val params = FilterQueryBuilder.buildQueryMap(
                        filter = filter,
                        page = 1,
                        hasApiKey = settings.hasApiKey
                    )
                    container.networkProvider.getApi().search(params).data.randomOrNull()
                }
            } ?: return Result.retry()

            val applied = container.wallpaperApplier.applyWallpaper(chosen, settings.autoWallpaperTarget)
            if (applied.isSuccess) Result.success() else Result.retry()
        } catch (_: Exception) {
            Result.retry()
        }
    }
}

object AutoWallpaperScheduler {
    private const val PERIODIC_WORK_NAME = "wallpure_auto_wallpaper"
    private const val ONE_TIME_WORK_NAME = "wallpure_auto_wallpaper_now"

    fun syncSchedule(
        context: Context,
        enabled: Boolean,
        intervalHours: Int,
        wifiOnly: Boolean
    ) {
        val wm = WorkManager.getInstance(context)
        if (!enabled) {
            wm.cancelUniqueWork(PERIODIC_WORK_NAME)
            return
        }
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .build()
        val request = PeriodicWorkRequestBuilder<AutoWallpaperWorker>(
            intervalHours.toLong().coerceAtLeast(1L),
            TimeUnit.HOURS
        )
            .setConstraints(constraints)
            .build()
        wm.enqueueUniquePeriodicWork(
            PERIODIC_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    fun runNow(context: Context) {
        val request = OneTimeWorkRequestBuilder<AutoWallpaperWorker>().build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            ONE_TIME_WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }
}
