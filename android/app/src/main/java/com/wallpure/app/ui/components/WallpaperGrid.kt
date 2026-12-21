package com.wallpure.app.ui.components

import android.content.res.Configuration
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ImageNotSupported
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.wallpure.app.data.local.AppSettings
import com.wallpure.app.data.model.WallpaperDto
import com.wallpure.app.util.Formatters

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PagedWallpaperGrid(
    items: LazyPagingItems<WallpaperDto>,
    settings: AppSettings,
    downloadedIds: Set<String>,
    bookmarkedIds: Set<String>,
    selectedIds: Set<String>,
    onWallpaperClick: (List<WallpaperDto>, Int) -> Unit,
    onWallpaperLongClick: (WallpaperDto) -> Unit,
    onQuickDownload: (WallpaperDto) -> Unit,
    modifier: Modifier = Modifier,
    emptyText: String = "暂无符合条件的壁纸",
    contentPadding: PaddingValues = PaddingValues(8.dp),
    gridState: LazyStaggeredGridState = rememberLazyStaggeredGridState(),
    itemSpacing: Dp = 8.dp,
    cardCornerRadius: Dp = 10.dp,
    refreshIndicatorTopOffset: Dp = 0.dp
) {
    val configuration = LocalConfiguration.current
    val columns = if (configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) {
        settings.landscapeColumns
    } else {
        settings.portraitColumns
    }
    val isRefreshing = items.loadState.refresh is LoadState.Loading && items.itemCount > 0
    val isSelectionMode = selectedIds.isNotEmpty()
    val pullRefreshState = rememberPullToRefreshState()

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = { items.refresh() },
        state = pullRefreshState,
        modifier = modifier.fillMaxSize(),
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = pullRefreshState,
                isRefreshing = isRefreshing,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = refreshIndicatorTopOffset)
            )
        }
    ) {
        when (val refreshState = items.loadState.refresh) {
            is LoadState.Loading if items.itemCount == 0 -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(12.dp))
                        Text("正在加载壁纸…", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            is LoadState.Error if items.itemCount == 0 -> {
                ErrorPlaceholder(
                    message = refreshState.error.localizedMessage ?: "加载失败，请检查网络连接或代理设置",
                    onRetry = { items.retry() }
                )
            }
            is LoadState.NotLoading if items.itemCount == 0 -> {
                EmptyPlaceholder(text = emptyText)
            }
            else -> {
                LazyVerticalStaggeredGrid(
                    columns = StaggeredGridCells.Fixed(columns),
                    state = gridState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = contentPadding,
                    horizontalArrangement = Arrangement.spacedBy(itemSpacing),
                    verticalItemSpacing = itemSpacing
                ) {
                    items(
                        count = items.itemCount,
                        key = { index -> items.peek(index)?.id?.let { "${it}_$index" } ?: "ph_$index" }
                    ) { index ->
                        val wp = items[index]
                        if (wp != null) {
                            WallpaperCard(
                                wallpaper = wp,
                                settings = settings,
                                isDownloaded = wp.id in downloadedIds,
                                isBookmarked = wp.id in bookmarkedIds,
                                isSelected = wp.id in selectedIds,
                                isSelectionMode = isSelectionMode,
                                cornerRadius = cardCornerRadius,
                                onClick = {
                                    if (isSelectionMode) {
                                        onWallpaperLongClick(wp)
                                    } else {
                                        val snapshot = (0 until items.itemCount).mapNotNull { items.peek(it) }
                                        val targetIdx = snapshot.indexOfFirst { it.id == wp.id }.coerceAtLeast(0)
                                        onWallpaperClick(snapshot, targetIdx)
                                    }
                                },
                                onLongClick = { onWallpaperLongClick(wp) },
                                onQuickDownload = { onQuickDownload(wp) }
                            )
                        }
                    }

                    when (val appendState = items.loadState.append) {
                        is LoadState.Loading -> {
                            item(span = StaggeredGridItemSpan.FullLine) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp)
                                }
                            }
                        }
                        is LoadState.Error -> {
                            item(span = StaggeredGridItemSpan.FullLine) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = appendState.error.localizedMessage ?: "加载更多失败",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    IconButton(onClick = { items.retry() }) {
                                        Icon(Icons.Rounded.Refresh, contentDescription = "重试")
                                    }
                                }
                            }
                        }
                        is LoadState.NotLoading if appendState.endOfPaginationReached -> {
                            item(span = StaggeredGridItemSpan.FullLine) {
                                Text(
                                    text = "— 已到底部 —",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 16.dp)
                                )
                            }
                        }
                        else -> Unit
                    }
                }
            }
        }
    }
}

@Composable
fun StaticWallpaperGrid(
    wallpapers: List<WallpaperDto>,
    settings: AppSettings,
    downloadedIds: Set<String>,
    bookmarkedIds: Set<String>,
    selectedIds: Set<String>,
    onWallpaperClick: (List<WallpaperDto>, Int) -> Unit,
    onWallpaperLongClick: (WallpaperDto) -> Unit,
    onQuickDownload: (WallpaperDto) -> Unit,
    modifier: Modifier = Modifier,
    emptyText: String = "这里还没有壁纸",
    contentPadding: PaddingValues = PaddingValues(8.dp)
) {
    if (wallpapers.isEmpty()) {
        EmptyPlaceholder(text = emptyText, modifier = modifier)
        return
    }
    val configuration = LocalConfiguration.current
    val columns = if (configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) {
        settings.landscapeColumns
    } else {
        settings.portraitColumns
    }
    val isSelectionMode = selectedIds.isNotEmpty()

    LazyVerticalStaggeredGrid(
        columns = StaggeredGridCells.Fixed(columns),
        modifier = modifier.fillMaxSize(),
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalItemSpacing = 8.dp
    ) {
        items(
            count = wallpapers.size,
            key = { index -> wallpapers[index].id }
        ) { index ->
            val wp = wallpapers[index]
            WallpaperCard(
                wallpaper = wp,
                settings = settings,
                isDownloaded = wp.id in downloadedIds,
                isBookmarked = wp.id in bookmarkedIds,
                isSelected = wp.id in selectedIds,
                isSelectionMode = isSelectionMode,
                onClick = {
                    if (isSelectionMode) {
                        onWallpaperLongClick(wp)
                    } else {
                        onWallpaperClick(wallpapers, index)
                    }
                },
                onLongClick = { onWallpaperLongClick(wp) },
                onQuickDownload = { onQuickDownload(wp) }
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WallpaperCard(
    wallpaper: WallpaperDto,
    settings: AppSettings,
    isDownloaded: Boolean,
    isBookmarked: Boolean,
    isSelected: Boolean,
    isSelectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onQuickDownload: () -> Unit,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 10.dp
) {
    val shape = RoundedCornerShape(cornerRadius)
    val purityBorderColor = when {
        !settings.showNsfwBorder -> Color.Transparent
        wallpaper.purity.equals("nsfw", ignoreCase = true) -> Color(0xFFEF4444)
        wallpaper.purity.equals("sketchy", ignoreCase = true) -> Color(0xFFF59E0B)
        else -> Color.Transparent
    }
    val hasPurityBorder = purityBorderColor != Color.Transparent
    val borderColor = when {
        isSelected -> MaterialTheme.colorScheme.primary
        hasPurityBorder -> purityBorderColor
        else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    }
    val borderWidth = when {
        isSelected -> 2.5.dp
        hasPurityBorder -> 1.5.dp
        else -> 0.5.dp
    }
    val placeholderColor = Formatters.parseHexColor(
        wallpaper.colors.firstOrNull(),
        MaterialTheme.colorScheme.surfaceVariant
    )
    var useFallbackThumb by remember(wallpaper.id) { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(wallpaper.aspectRatio)
            .clip(shape)
            .background(placeholderColor)
            .border(borderWidth, borderColor, shape)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        val thumbUrl = if (useFallbackThumb) {
            wallpaper.thumbs.large.ifBlank { wallpaper.path }
        } else {
            wallpaper.thumbs.original.ifBlank { wallpaper.thumbs.large.ifBlank { wallpaper.path } }
        }
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current)
                .data(thumbUrl)
                .crossfade(true)
                .build(),
            onError = {
                if (!useFallbackThumb && wallpaper.thumbs.large.isNotBlank()) {
                    useFallbackThumb = true
                }
            },
            contentDescription = wallpaper.id,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        if (isSelected) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.28f))
            )
        }

        // Top-left resolution / file size badges
        if (settings.showResolutionBadge || settings.showFileSizeBadge) {
            Column(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                if (settings.showResolutionBadge && wallpaper.resolution.isNotBlank()) {
                    BadgePill(text = wallpaper.resolution)
                }
                if (settings.showFileSizeBadge && wallpaper.fileSize > 0L) {
                    BadgePill(text = Formatters.fileSize(wallpaper.fileSize))
                }
            }
        }

        // Top-right selection / status indicators
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isSelectionMode) {
                Icon(
                    imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                    contentDescription = if (isSelected) "已选择" else "未选择",
                    tint = if (isSelected) MaterialTheme.colorScheme.primary else Color.White,
                    modifier = Modifier
                        .size(24.dp)
                        .background(Color.Black.copy(alpha = 0.45f), CircleShape)
                )
            } else {
                if (isBookmarked) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .background(Color.Black.copy(alpha = 0.52f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bookmark,
                            contentDescription = "已收藏",
                            tint = Color(0xFFFBBF24),
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
                if (isDownloaded) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .background(Color.Black.copy(alpha = 0.52f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DownloadDone,
                            contentDescription = "已下载",
                            tint = Color(0xFF4ADE80),
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }
        }

        // Bottom-right quick download button
        if (settings.showQuickDownloadButton && !isSelectionMode) {
            Surface(
                onClick = onQuickDownload,
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.55f),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .size(32.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isDownloaded) Icons.Rounded.DownloadDone else Icons.Rounded.Download,
                        contentDescription = "快速下载",
                        tint = if (isDownloaded) Color(0xFF4ADE80) else Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun BadgePill(text: String) {
    Text(
        text = text,
        color = Color.White,
        fontSize = 10.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier
            .background(Color.Black.copy(alpha = 0.56f), RoundedCornerShape(6.dp))
            .padding(horizontal = 5.dp, vertical = 2.dp)
    )
}

@Composable
fun ErrorPlaceholder(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(44.dp)
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(16.dp))
            Button(onClick = onRetry) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("重试")
            }
        }
    }
}

@Composable
fun EmptyPlaceholder(
    text: String,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = Icons.Rounded.ImageNotSupported,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(44.dp)
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}
