package com.wallpure.app.ui.detail

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.view.WindowCompat
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.wallpure.app.AppContainer
import com.wallpure.app.data.local.WallpaperTarget
import com.wallpure.app.data.model.WallpaperDto
import com.wallpure.app.service.DownloadResult
import com.wallpure.app.ui.theme.findHostActivity
import com.wallpure.app.util.Formatters
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import me.saket.telephoto.zoomable.ZoomSpec
import me.saket.telephoto.zoomable.coil3.ZoomableAsyncImage
import me.saket.telephoto.zoomable.rememberZoomableImageState
import me.saket.telephoto.zoomable.rememberZoomableState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DetailScreen(
    container: AppContainer,
    initialWallpaperId: String?,
    onBack: () -> Unit,
    onSearchQuery: (String) -> Unit,
    onSearchColor: (String) -> Unit,
    onMessage: (String) -> Unit
) {
    val session by container.detailSessionStore.session.collectAsState()
    val bookmarkedIds by container.localRepository.bookmarkIdsFlow.collectAsState()
    val downloadedIds by container.localRepository.downloadedIdsFlow.collectAsState()
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()

    // Force light (white) system bar icons over the pure black viewer canvas
    DisposableEffect(view) {
        val window = view.context.findHostActivity()?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val prevLightStatus = controller?.isAppearanceLightStatusBars
        val prevLightNav = controller?.isAppearanceLightNavigationBars
        controller?.apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        onDispose {
            if (controller != null && prevLightStatus != null && prevLightNav != null) {
                controller.isAppearanceLightStatusBars = prevLightStatus
                controller.isAppearanceLightNavigationBars = prevLightNav
            }
        }
    }

    var directLoading by remember(initialWallpaperId) { mutableStateOf(false) }
    var directError by remember(initialWallpaperId) { mutableStateOf<String?>(null) }

    // If opened via DeepLink/Share with an explicit wallpaper ID, fetch it directly
    LaunchedEffect(initialWallpaperId) {
        if (!initialWallpaperId.isNullOrBlank()) {
            directLoading = true
            directError = null
            try {
                val detail = container.networkProvider.getApi().getWallpaper(initialWallpaperId).data
                container.detailSessionStore.openSingle(detail)
            } catch (e: Exception) {
                directError = e.localizedMessage ?: "无法加载该壁纸"
            } finally {
                directLoading = false
            }
        }
    }

    val wallpapers = session.wallpapers
    if (wallpapers.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            when {
                directLoading -> CircularProgressIndicator(color = Color.White)
                directError != null -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(directError!!, color = Color.White)
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = onBack) { Text("返回") }
                }
                else -> Button(onClick = onBack) { Text("返回") }
            }
        }
        return
    }

    val pagerState = rememberPagerState(
        initialPage = session.initialIndex.coerceIn(0, wallpapers.lastIndex),
        pageCount = { wallpapers.size }
    )
    val currentWallpaper = wallpapers.getOrNull(pagerState.currentPage) ?: wallpapers.first()

    // Full detail cache (tags, uploader, source)
    var enrichedCache by remember { mutableStateOf<Map<String, WallpaperDto>>(emptyMap()) }
    val activeDetail = enrichedCache[currentWallpaper.id] ?: currentWallpaper

    var showHud by remember { mutableStateOf(true) }
    var showInfoSheet by remember { mutableStateOf(false) }
    var showApplyDialog by remember { mutableStateOf(false) }
    var slideshowPlaying by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableFloatStateOf(-1f) }
    var isApplying by remember { mutableStateOf(false) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var isDraggingDown by remember { mutableStateOf(false) }
    var currentPageZoomed by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    val dismissThresholdPx = remember(density) { with(density) { 130.dp.toPx() } }
    val settledOffsetY by animateFloatAsState(
        targetValue = dragOffsetY,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "detail_drag_y"
    )
    val activeDragY = if (isDraggingDown) dragOffsetY else settledOffsetY
    val bgAlpha = (1f - activeDragY / 700f).coerceIn(0.32f, 1f)

    // Fetch full metadata lazily when current page settles
    LaunchedEffect(currentWallpaper.id) {
        if (currentWallpaper.id !in enrichedCache && currentWallpaper.tags.isEmpty()) {
            runCatching {
                container.networkProvider.getApi().getWallpaper(currentWallpaper.id).data
            }.onSuccess { detail ->
                enrichedCache = enrichedCache + (detail.id to detail)
            }
        }
    }

    // Slideshow mode
    LaunchedEffect(slideshowPlaying, pagerState.currentPage, wallpapers.size) {
        if (slideshowPlaying && wallpapers.size > 1) {
            delay(5000L)
            val next = (pagerState.currentPage + 1) % wallpapers.size
            pagerState.animateScrollToPage(next)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = bgAlpha))
    ) {
        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationY = activeDragY
                    val s = (1f - activeDragY / 2600f).coerceIn(0.86f, 1f)
                    scaleX = s
                    scaleY = s
                }
                .pointerInput(currentPageZoomed) {
                    if (currentPageZoomed) return@pointerInput
                    detectVerticalDragGestures(
                        onDragEnd = {
                            if (dragOffsetY >= dismissThresholdPx) {
                                onBack()
                            } else {
                                dragOffsetY = 0f
                                isDraggingDown = false
                            }
                        },
                        onDragCancel = {
                            dragOffsetY = 0f
                            isDraggingDown = false
                        },
                        onVerticalDrag = { _, dragAmount ->
                            if (dragAmount > 0f || dragOffsetY > 0f) {
                                dragOffsetY = (dragOffsetY + dragAmount).coerceAtLeast(0f)
                                isDraggingDown = dragOffsetY > 4f
                            }
                        }
                    )
                }
        ) { pageIndex ->
            val wp = wallpapers[pageIndex]
            val zoomableState = rememberZoomableState(zoomSpec = ZoomSpec(maxZoomFactor = 5f))
            val imageState = rememberZoomableImageState(zoomableState)
            val fullUrl = wp.path.ifBlank { wp.thumbs.original.ifBlank { wp.thumbs.large } }

            LaunchedEffect(zoomableState.zoomFraction, pagerState.currentPage) {
                if (pageIndex == pagerState.currentPage) {
                    currentPageZoomed = (zoomableState.zoomFraction ?: 0f) > 0.02f
                }
            }

            Box(modifier = Modifier.fillMaxSize()) {
                // Fast uncropped thumbnail placeholder matching the grid cache
                val placeholderUrl = wp.thumbs.original.ifBlank { wp.thumbs.large }
                if (!imageState.isImageDisplayed && placeholderUrl.isNotBlank()) {
                    AsyncImage(
                        model = placeholderUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                ZoomableAsyncImage(
                    state = imageState,
                    model = ImageRequest.Builder(context)
                        .data(fullUrl)
                        .crossfade(true)
                        .build(),
                    contentDescription = wp.id,
                    contentScale = ContentScale.Fit,
                    onClick = { showHud = !showHud },
                    modifier = Modifier.fillMaxSize()
                )

                if (!imageState.isImageDisplayed) {
                    CircularProgressIndicator(
                        color = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
            }
        }

        // Top overlay HUD
        AnimatedVisibility(
            visible = showHud && !isDraggingDown,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.72f), Color.Transparent))
                    )
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回", tint = Color.White)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = activeDetail.resolution.ifBlank { activeDetail.id },
                        color = Color.White,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "${pagerState.currentPage + 1} / ${wallpapers.size} · ${Formatters.fileSize(activeDetail.fileSize)}",
                        color = Color.White.copy(alpha = 0.75f),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                if (wallpapers.size > 1) {
                    IconButton(onClick = { slideshowPlaying = !slideshowPlaying }) {
                        Icon(
                            imageVector = if (slideshowPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = "幻灯片播放",
                            tint = Color.White
                        )
                    }
                }
                IconButton(onClick = { showInfoSheet = true }) {
                    Icon(Icons.Rounded.Info, contentDescription = "壁纸详情", tint = Color.White)
                }
            }
        }

        // Bottom overlay HUD
        AnimatedVisibility(
            visible = showHud && !isDraggingDown,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.8f)))
                    )
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                if (downloadProgress in 0f..0.99f) {
                    LinearProgressIndicator(
                        progress = { downloadProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                }
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = Color.Black.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val isBookmarked = activeDetail.id in bookmarkedIds
                        val isDownloaded = activeDetail.id in downloadedIds

                        HudActionButton(
                            icon = if (isDownloaded) Icons.Rounded.DownloadDone else Icons.Rounded.Download,
                            label = if (isDownloaded) "已保存" else "下载",
                            tint = if (isDownloaded) Color(0xFF4ADE80) else Color.White,
                            onClick = {
                                scope.launch {
                                    downloadProgress = 0f
                                    when (val res = container.wallpaperDownloader.download(activeDetail) { p ->
                                        downloadProgress = p
                                    }) {
                                        is DownloadResult.Success ->
                                            onMessage(if (res.skipped) "文件已存在，已跳过" else "已保存 ${res.fileName}")
                                        is DownloadResult.Failure ->
                                            onMessage("下载失败：${res.message}")
                                    }
                                    downloadProgress = -1f
                                }
                            }
                        )
                        HudActionButton(
                            icon = Icons.Rounded.Wallpaper,
                            label = "设为壁纸",
                            onClick = { showApplyDialog = true }
                        )
                        HudActionButton(
                            icon = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                            label = if (isBookmarked) "已收藏" else "收藏",
                            tint = if (isBookmarked) Color(0xFFFBBF24) else Color.White,
                            onClick = {
                                scope.launch {
                                    val saved = container.localRepository.toggleBookmark(activeDetail)
                                    onMessage(if (saved) "已加入本地书签" else "已从书签移除")
                                }
                            }
                        )
                        HudActionButton(
                            icon = Icons.Rounded.Share,
                            label = "分享",
                            onClick = {
                                scope.launch {
                                    runCatching {
                                        val shareUri = container.wallpaperDownloader.prepareShareUri(activeDetail)
                                        val intent = Intent(Intent.ACTION_SEND).apply {
                                            type = activeDetail.fileType.ifBlank { "image/*" }
                                            putExtra(Intent.EXTRA_STREAM, shareUri)
                                            putExtra(Intent.EXTRA_TEXT, activeDetail.shareLink)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(Intent.createChooser(intent, "分享壁纸"))
                                    }.onFailure {
                                        val textIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_TEXT, activeDetail.shareLink)
                                        }
                                        context.startActivity(Intent.createChooser(textIntent, "分享壁纸链接"))
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    if (showInfoSheet) {
        WallpaperInfoBottomSheet(
            wallpaper = activeDetail,
            onTagClick = { tag ->
                showInfoSheet = false
                onSearchQuery(tag)
            },
            onColorClick = { hex ->
                showInfoSheet = false
                onSearchColor(hex)
            },
            onUploaderClick = { username ->
                showInfoSheet = false
                onSearchQuery("@$username")
            },
            onFindSimilar = { id ->
                showInfoSheet = false
                onSearchQuery("like:$id")
            },
            onDismiss = { showInfoSheet = false }
        )
    }

    if (showApplyDialog) {
        WallpaperPreviewDialog(
            wallpaper = activeDetail,
            isApplying = isApplying,
            onApply = { target ->
                isApplying = true
                scope.launch {
                    val result = container.wallpaperApplier.applyWallpaper(activeDetail, target)
                    isApplying = false
                    showApplyDialog = false
                    if (result.isSuccess) {
                        onMessage("已设置为${target.label}")
                    } else {
                        onMessage("设置失败：${result.exceptionOrNull()?.localizedMessage ?: "未知错误"}")
                    }
                }
            },
            onDismiss = { if (!isApplying) showApplyDialog = false }
        )
    }
}

@Composable
private fun HudActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color = Color.White,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(imageVector = icon, contentDescription = label, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(2.dp))
        Text(text = label, color = tint, fontSize = 11.sp)
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun WallpaperInfoBottomSheet(
    wallpaper: WallpaperDto,
    onTagClick: (String) -> Unit,
    onColorClick: (String) -> Unit,
    onUploaderClick: (String) -> Unit,
    onFindSimilar: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Text("壁纸信息", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(12.dp))

            // Uploader row
            wallpaper.uploader?.takeIf { it.username.isNotBlank() }?.let { uploader ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                        .clickable { onUploaderClick(uploader.username) }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AsyncImage(
                        model = uploader.preferredAvatar,
                        contentDescription = uploader.username,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surface)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(uploader.username, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "点击搜索该作者的全部壁纸",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
            }

            // Metadata grid
            MetaRow("ID", wallpaper.id)
            MetaRow("分辨率", "${wallpaper.resolution} (${wallpaper.ratio})")
            MetaRow("大小 / 格式", "${Formatters.fileSize(wallpaper.fileSize)} · ${wallpaper.fileExtension.uppercase()}")
            MetaRow("浏览 / 收藏", "${Formatters.count(wallpaper.views)} · ${Formatters.count(wallpaper.favorites)}")
            MetaRow("分类 / 分级", "${wallpaper.category} · ${wallpaper.purity.uppercase()}")
            if (wallpaper.createdAt.isNotBlank()) MetaRow("上传时间", wallpaper.createdAt)
            if (wallpaper.source.isNotBlank()) MetaRow("来源", wallpaper.source)
            MetaRow("链接", wallpaper.shareLink)

            Spacer(Modifier.height(12.dp))
            OutlinedButton(
                onClick = { onFindSimilar(wallpaper.id) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("查找相似壁纸 (like:${wallpaper.id})")
            }

            // Palette colors
            if (wallpaper.colors.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                Text("主色调（点击搜同色系）", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    wallpaper.colors.forEach { hex ->
                        val color = Formatters.parseHexColor(hex)
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.clickable { onColorClick(hex) }
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(color)
                                    .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(hex.uppercase(), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            // Tags
            if (wallpaper.tags.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                Text("标签（点击搜索）", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    wallpaper.tags.forEach { tag ->
                        AssistChip(
                            onClick = { onTagClick(tag.name) },
                            label = { Text(tag.name) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MetaRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun WallpaperPreviewDialog(
    wallpaper: WallpaperDto,
    isApplying: Boolean,
    onApply: (WallpaperTarget) -> Unit,
    onDismiss: () -> Unit
) {
    var target by remember { mutableStateOf(WallpaperTarget.BOTH) }
    var previewOverlay by remember { mutableStateOf(1) } // 0=pure, 1=lock, 2=home
    val nowTime = remember { SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date()) }
    val nowDate = remember { SimpleDateFormat("M月d日 EEEE", Locale.SIMPLIFIED_CHINESE).format(Date()) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            AsyncImage(
                model = wallpaper.thumbs.original.ifBlank { wallpaper.thumbs.large.ifBlank { wallpaper.path } },
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )

            // Simulated lockscreen overlay
            if (previewOverlay == 1) {
                Column(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 88.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(20.dp))
                    Spacer(Modifier.height(6.dp))
                    Text(nowTime, color = Color.White, fontSize = 64.sp, fontWeight = FontWeight.Light)
                    Text(nowDate, color = Color.White.copy(alpha = 0.88f), fontSize = 15.sp)
                }
            }

            // Simulated homescreen icon grid overlay
            if (previewOverlay == 2) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 220.dp, start = 28.dp, end = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(22.dp)
                ) {
                    repeat(2) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            repeat(4) {
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color.White.copy(alpha = 0.25f))
                                        .border(1.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                                )
                            }
                        }
                    }
                }
            }

            // Bottom control card
            Surface(
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.navigationBars)
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("壁纸实时预览", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf("纯净" to 0, "锁屏" to 1, "桌面" to 2).forEach { (label, idx) ->
                                AssistChip(
                                    onClick = { previewOverlay = idx },
                                    leadingIcon = if (idx == 1) {
                                        { Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(14.dp)) }
                                    } else if (idx == 2) {
                                        { Icon(Icons.Rounded.Smartphone, contentDescription = null, modifier = Modifier.size(14.dp)) }
                                    } else null,
                                    label = { Text(label) }
                                )
                            }
                        }
                    }

                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        WallpaperTarget.entries.forEachIndexed { idx, item ->
                            SegmentedButton(
                                selected = target == item,
                                onClick = { target = item },
                                shape = SegmentedButtonDefaults.itemShape(idx, WallpaperTarget.entries.size)
                            ) {
                                Text(item.label)
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = onDismiss,
                            enabled = !isApplying,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("取消")
                        }
                        Button(
                            onClick = { onApply(target) },
                            enabled = !isApplying,
                            modifier = Modifier.weight(1.5f)
                        ) {
                            if (isApplying) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                                Spacer(Modifier.width(8.dp))
                                Text("正在应用…")
                            } else {
                                Text("应用壁纸")
                            }
                        }
                    }
                }
            }
        }
    }
}
