package com.wallpure.app.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import com.wallpure.app.data.local.DownloadNotificationMode
import com.wallpure.app.data.local.FilenamePattern
import com.wallpure.app.data.local.LocalRepository
import com.wallpure.app.data.local.SettingsRepository
import com.wallpure.app.data.model.WallpaperDto
import com.wallpure.app.data.remote.NetworkProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.io.OutputStream

sealed class DownloadResult {
    data class Success(val uri: Uri, val fileName: String, val skipped: Boolean = false) : DownloadResult()
    data class Failure(val message: String) : DownloadResult()
}

class WallpaperDownloader(
    private val context: Context,
    private val networkProvider: NetworkProvider,
    private val settingsRepository: SettingsRepository,
    private val localRepository: LocalRepository
) {
    private val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    init {
        ensureNotificationChannel()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "壁纸下载",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "显示壁纸下载进度与完成状态"
                setShowBadge(false)
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    fun buildFileName(wallpaper: WallpaperDto): String {
        val ext = wallpaper.fileExtension
        return when (settingsRepository.current.filenamePattern) {
            FilenamePattern.WALLHAVEN_ID -> "wallhaven-${wallpaper.id}.$ext"
            FilenamePattern.ID_RESOLUTION -> {
                val res = wallpaper.resolution.ifBlank { "${wallpaper.dimensionX}x${wallpaper.dimensionY}" }
                "wallhaven-${wallpaper.id}-$res.$ext"
            }
        }
    }

    suspend fun download(
        wallpaper: WallpaperDto,
        onProgress: (Float) -> Unit = {}
    ): DownloadResult = withContext(Dispatchers.IO) {
        val settings = settingsRepository.current
        val fileName = buildFileName(wallpaper)
        val url = wallpaper.path.ifBlank { wallpaper.thumbs.original }
        if (url.isBlank()) {
            return@withContext DownloadResult.Failure("壁纸下载地址为空")
        }

        val notifId = wallpaper.id.hashCode()
        val notifMode = settings.downloadNotificationMode

        try {
            // Check custom SAF tree first
            val treeUriStr = settings.downloadTreeUri
            if (treeUriStr.isNotBlank()) {
                val treeUri = Uri.parse(treeUriStr)
                val treeDir = DocumentFile.fromTreeUri(context, treeUri)
                if (treeDir != null && treeDir.canWrite()) {
                    val existing = treeDir.findFile(fileName)
                    if (existing != null && existing.exists() && settings.skipIfExists) {
                        localRepository.markDownloaded(wallpaper.id, existing.uri.toString())
                        return@withContext DownloadResult.Success(existing.uri, fileName, skipped = true)
                    }
                    existing?.delete()
                    val doc = treeDir.createFile(wallpaper.fileType.ifBlank { "image/jpeg" }, fileName)
                        ?: return@withContext DownloadResult.Failure("无法在选定目录创建文件")
                    val out = context.contentResolver.openOutputStream(doc.uri)
                        ?: return@withContext DownloadResult.Failure("无法写入目标文件")
                    out.use { stream ->
                        streamUrlTo(url, stream, notifId, fileName, notifMode, onProgress)
                    }
                    localRepository.markDownloaded(wallpaper.id, doc.uri.toString())
                    notifyComplete(notifId, fileName, notifMode)
                    return@withContext DownloadResult.Success(doc.uri, fileName)
                }
            }

            // Default: MediaStore API (Android 10+ requires zero storage permissions)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                if (settings.skipIfExists) {
                    findExistingMediaStoreUri(fileName)?.let { existingUri ->
                        localRepository.markDownloaded(wallpaper.id, existingUri.toString())
                        return@withContext DownloadResult.Success(existingUri, fileName, skipped = true)
                    }
                }
                val contentValues = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, wallpaper.fileType.ifBlank { "image/jpeg" })
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$SUB_DIR")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val targetUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues)
                    ?: return@withContext DownloadResult.Failure("无法创建相册文件记录")
                try {
                    resolver.openOutputStream(targetUri)?.use { stream ->
                        streamUrlTo(url, stream, notifId, fileName, notifMode, onProgress)
                    } ?: throw IOException("无法打开输出流")
                    val doneValues = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
                    resolver.update(targetUri, doneValues, null, null)
                } catch (e: Exception) {
                    resolver.delete(targetUri, null, null)
                    throw e
                }
                localRepository.markDownloaded(wallpaper.id, targetUri.toString())
                notifyComplete(notifId, fileName, notifMode)
                DownloadResult.Success(targetUri, fileName)
            } else {
                // Legacy Android 7–9 fallback
                @Suppress("DEPRECATION")
                val dir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                    SUB_DIR
                )
                if (!dir.exists()) dir.mkdirs()
                val target = File(dir, fileName)
                if (target.exists() && settings.skipIfExists) {
                    val uri = Uri.fromFile(target)
                    localRepository.markDownloaded(wallpaper.id, uri.toString())
                    return@withContext DownloadResult.Success(uri, fileName, skipped = true)
                }
                target.outputStream().use { stream ->
                    streamUrlTo(url, stream, notifId, fileName, notifMode, onProgress)
                }
                val uri = Uri.fromFile(target)
                localRepository.markDownloaded(wallpaper.id, uri.toString())
                notifyComplete(notifId, fileName, notifMode)
                DownloadResult.Success(uri, fileName)
            }
        } catch (e: Exception) {
            notifyFailure(notifId, fileName, e.localizedMessage ?: "下载失败", notifMode)
            DownloadResult.Failure(e.localizedMessage ?: "下载失败")
        }
    }

    suspend fun downloadToCache(wallpaper: WallpaperDto, onProgress: (Float) -> Unit = {}): File =
        withContext(Dispatchers.IO) {
            val sharedDir = File(context.cacheDir, "shared").apply { mkdirs() }
            val file = File(sharedDir, "wallhaven-${wallpaper.id}.${wallpaper.fileExtension}")
            if (file.exists() && file.length() > 1024L) {
                onProgress(1f)
                return@withContext file
            }
            val temp = File(sharedDir, "${file.name}.tmp")
            val url = wallpaper.path.ifBlank { wallpaper.thumbs.original }
            try {
                temp.outputStream().use { out ->
                    streamUrlTo(
                        url = url,
                        output = out,
                        notifId = 0,
                        fileName = file.name,
                        notifMode = DownloadNotificationMode.NONE,
                        onProgress = onProgress
                    )
                }
                if (file.exists()) file.delete()
                temp.renameTo(file)
                file
            } catch (e: Exception) {
                temp.delete()
                throw e
            }
        }

    suspend fun prepareShareUri(wallpaper: WallpaperDto): Uri {
        val file = downloadToCache(wallpaper)
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    private fun findExistingMediaStoreUri(fileName: String): Uri? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val projection = arrayOf(MediaStore.Images.Media._ID)
        val selection = "${MediaStore.Images.Media.DISPLAY_NAME} = ? AND ${MediaStore.Images.Media.RELATIVE_PATH} = ?"
        val selectionArgs = arrayOf(fileName, "${Environment.DIRECTORY_PICTURES}/$SUB_DIR/")
        context.contentResolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            projection,
            selection,
            selectionArgs,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val id = cursor.getLong(0)
                return Uri.withAppendedPath(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id.toString())
            }
        }
        return null
    }

    private fun streamUrlTo(
        url: String,
        output: OutputStream,
        notifId: Int,
        fileName: String,
        notifMode: DownloadNotificationMode,
        onProgress: (Float) -> Unit
    ) {
        val request = Request.Builder().url(url).get().build()
        networkProvider.getOkHttpClient().newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code}")
            }
            val body = response.body ?: throw IOException("响应体为空")
            val total = body.contentLength()
            val buffer = ByteArray(16 * 1024)
            var downloaded = 0L
            var lastPercent = -1
            body.byteStream().use { input ->
                while (true) {
                    val read = input.read(buffer)
                    if (read == -1) break
                    output.write(buffer, 0, read)
                    downloaded += read
                    if (total > 0L) {
                        val progress = (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                        val percent = (progress * 100).toInt()
                        if (percent != lastPercent && (percent - lastPercent >= 2 || percent == 100)) {
                            lastPercent = percent
                            onProgress(progress)
                            notifyProgress(notifId, fileName, percent, notifMode)
                        }
                    }
                }
            }
            output.flush()
            onProgress(1f)
        }
    }

    private fun canPostNotifications(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun notifyProgress(
        notifId: Int,
        fileName: String,
        percent: Int,
        mode: DownloadNotificationMode
    ) {
        if (!canPostNotifications()) return
        if (mode != DownloadNotificationMode.ALL && mode != DownloadNotificationMode.PROGRESS_ONLY) return
        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("正在下载壁纸")
            .setContentText(fileName)
            .setProgress(100, percent, false)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
        notificationManager.notify(notifId, notif)
    }

    private fun notifyComplete(
        notifId: Int,
        fileName: String,
        mode: DownloadNotificationMode
    ) {
        if (mode == DownloadNotificationMode.PROGRESS_ONLY) {
            notificationManager.cancel(notifId)
            return
        }
        if (!canPostNotifications()) return
        if (mode != DownloadNotificationMode.ALL && mode != DownloadNotificationMode.COMPLETE_ONLY) return
        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("下载完成")
            .setContentText("已保存 $fileName")
            .setAutoCancel(true)
            .build()
        notificationManager.notify(notifId, notif)
    }

    private fun notifyFailure(
        notifId: Int,
        fileName: String,
        reason: String,
        mode: DownloadNotificationMode
    ) {
        if (!canPostNotifications()) return
        if (mode == DownloadNotificationMode.NONE) return
        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle("下载失败：$fileName")
            .setContentText(reason)
            .setAutoCancel(true)
            .build()
        notificationManager.notify(notifId, notif)
    }

    companion object {
        const val CHANNEL_ID = "wallpure_downloads"
        const val SUB_DIR = "WallPure"
    }
}
