package com.wallpure.app.service

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.wallpure.app.data.local.WallpaperTarget
import com.wallpure.app.data.model.WallpaperDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class WallpaperApplier(
    private val context: Context,
    private val downloader: WallpaperDownloader
) {
    suspend fun applyWallpaper(
        wallpaper: WallpaperDto,
        target: WallpaperTarget
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val file = downloader.downloadToCache(wallpaper)
            applyFromFile(file, target)
        }
    }

    private fun applyFromFile(file: File, target: WallpaperTarget) {
        val manager = WallpaperManager.getInstance(context)
        val flags = when (target) {
            WallpaperTarget.HOME -> WallpaperManager.FLAG_SYSTEM
            WallpaperTarget.LOCK -> WallpaperManager.FLAG_LOCK
            WallpaperTarget.BOTH -> WallpaperManager.FLAG_SYSTEM or WallpaperManager.FLAG_LOCK
        }

        // Decode safely sized to device screen max dimension to avoid OOM on 8K images
        val dm = context.resources.displayMetrics
        val maxTargetDim = maxOf(dm.widthPixels, dm.heightPixels) * 2
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)

        if (bounds.outWidth > maxTargetDim || bounds.outHeight > maxTargetDim) {
            val sample = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxTargetDim)
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val bitmap = BitmapFactory.decodeFile(file.absolutePath, opts)
                ?: throw IllegalStateException("无法解码壁纸图片")
            try {
                manager.setBitmap(bitmap, null, true, flags)
            } finally {
                bitmap.recycle()
            }
        } else {
            file.inputStream().use { input ->
                manager.setStream(input, null, true, flags)
            }
        }
    }

    private fun computeInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var sample = 1
        while (width / sample > maxDim || height / sample > maxDim) {
            sample *= 2
        }
        return sample
    }
}
