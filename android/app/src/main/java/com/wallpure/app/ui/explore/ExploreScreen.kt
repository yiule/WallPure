package com.wallpure.app.ui.explore

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.paging.compose.collectAsLazyPagingItems
import com.wallpure.app.AppContainer
import com.wallpure.app.data.model.TopRange
import com.wallpure.app.data.model.WallpaperDto
import com.wallpure.app.data.model.WallpaperSorting
import com.wallpure.app.service.DownloadResult
import com.wallpure.app.ui.components.FilterBottomSheet
import com.wallpure.app.ui.components.PagedWallpaperGrid
import kotlinx.coroutines.launch
import kotlin.math.abs

private val EaseOutCubicCustom = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
private val TopBarContentHeight = 48.dp

@Composable
fun ExploreScreen(
    viewModel: ExploreViewModel,
    container: AppContainer,
    onOpenDetail: (List<WallpaperDto>, Int) -> Unit,
    onOpenSettings: () -> Unit,
    onBarsVisibilityChange: (Boolean) -> Unit,
    onMessage: (String) -> Unit
) {
    val settings by container.settingsRepository.settingsFlow.collectAsState()
    val downloadedIds by container.localRepository.downloadedIdsFlow.collectAsState()
    val bookmarkedIds by container.localRepository.bookmarkIdsFlow.collectAsState()
    val filter by viewModel.filter.collectAsState()
    val selectedIds by viewModel.selectedIds.collectAsState()
    val pagingItems = viewModel.wallpapers.collectAsLazyPagingItems()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    var showFilterSheet by remember { mutableStateOf(false) }
    var showQuickFilterBar by remember { mutableStateOf(false) }
    var showRangeMenu by remember { mutableStateOf(false) }

    val gridState = rememberLazyStaggeredGridState()
    var barsVisible by remember { mutableStateOf(true) }
    var accumulatedDeltaPx by remember { mutableFloatStateOf(0f) }
    var topBarHeightPx by remember { mutableIntStateOf(0) }
    val scrollThresholdPx = remember(density) { with(density) { 24.dp.toPx() } }

    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    val hasNonDefaultFilter = filter.activeFilterCount > 0 ||
        (filter.sorting == WallpaperSorting.TOPLIST && filter.topRange != TopRange.ONE_MONTH)

    val tabs = remember {
        listOf(
            WallpaperSorting.TOPLIST,
            WallpaperSorting.DATE_ADDED,
            WallpaperSorting.RANDOM,
            WallpaperSorting.FAVORITES,
            WallpaperSorting.VIEWS
        )
    }

    val nestedScrollConnection = remember(scrollThresholdPx) {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                val dy = consumed.y
                if (abs(dy) > 2f && showQuickFilterBar) {
                    showQuickFilterBar = false
                }
                val isAtTop = gridState.firstVisibleItemIndex == 0 && gridState.firstVisibleItemScrollOffset == 0
                val cannotScroll = !gridState.canScrollForward && !gridState.canScrollBackward
                if (isAtTop || cannotScroll || selectedIds.isNotEmpty()) {
                    barsVisible = true
                    accumulatedDeltaPx = 0f
                    return Offset.Zero
                }
                if (dy == 0f) return Offset.Zero
                if ((dy < 0f && accumulatedDeltaPx > 0f) || (dy > 0f && accumulatedDeltaPx < 0f)) {
                    accumulatedDeltaPx = 0f
                }
                accumulatedDeltaPx += dy
                if (accumulatedDeltaPx < -scrollThresholdPx) {
                    barsVisible = false
                    showQuickFilterBar = false
                    accumulatedDeltaPx = 0f
                } else if (accumulatedDeltaPx > scrollThresholdPx) {
                    barsVisible = true
                    accumulatedDeltaPx = 0f
                }
                return Offset.Zero
            }
        }
    }

    // Force controls visible when at top, list cannot scroll, or in selection mode
    LaunchedEffect(
        gridState.firstVisibleItemIndex,
        gridState.firstVisibleItemScrollOffset,
        gridState.canScrollForward,
        gridState.canScrollBackward,
        selectedIds.isNotEmpty()
    ) {
        val isAtTop = gridState.firstVisibleItemIndex == 0 && gridState.firstVisibleItemScrollOffset == 0
        val cannotScroll = !gridState.canScrollForward && !gridState.canScrollBackward
        if (isAtTop || cannotScroll || selectedIds.isNotEmpty()) {
            barsVisible = true
            accumulatedDeltaPx = 0f
        }
    }

    val effectiveBarsVisible = barsVisible || selectedIds.isNotEmpty() || showQuickFilterBar
    LaunchedEffect(effectiveBarsVisible) {
        onBarsVisibilityChange(effectiveBarsVisible)
    }

    val hideProgress by animateFloatAsState(
        targetValue = if (effectiveBarsVisible) 0f else 1f,
        animationSpec = tween(durationMillis = 230, easing = EaseOutCubicCustom),
        label = "exploreTopBarHide"
    )

    val topBarBg = if (isDark) {
        Color(0xFF0A0A0C).copy(alpha = 0.88f)
    } else {
        MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
    }
    val topBarPrimaryContent = if (isDark) Color.White else MaterialTheme.colorScheme.onSurface
    val topBarMutedContent = if (isDark) {
        Color(0xFF8E8E93)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Edge-to-edge micro-immersive masonry grid
        PagedWallpaperGrid(
            items = pagingItems,
            settings = settings,
            downloadedIds = downloadedIds,
            bookmarkedIds = bookmarkedIds,
            selectedIds = selectedIds,
            onWallpaperClick = onOpenDetail,
            onWallpaperLongClick = { viewModel.toggleSelection(it) },
            onQuickDownload = { wp ->
                scope.launch {
                    when (val res = container.wallpaperDownloader.download(wp)) {
                        is DownloadResult.Success ->
                            onMessage(if (res.skipped) "已存在，已跳过 ${res.fileName}" else "已保存 ${res.fileName}")
                        is DownloadResult.Failure ->
                            onMessage("下载失败：${res.message}")
                    }
                }
            },
            gridState = gridState,
            itemSpacing = 4.dp,
            cardCornerRadius = 4.dp,
            refreshIndicatorTopOffset = statusBarTop + TopBarContentHeight,
            contentPadding = PaddingValues(
                start = 4.dp,
                end = 4.dp,
                top = statusBarTop + TopBarContentHeight + 4.dp,
                bottom = navBarBottom + 84.dp
            ),
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(nestedScrollConnection)
        )

        // Tap-outside scrim to dismiss the quick filter bar
        if (showQuickFilterBar && selectedIds.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures { showQuickFilterBar = false }
                    }
            )
        }

        // Single-row floating translucent top bar + expandable quick filter bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .graphicsLayer {
                    translationY = -hideProgress * topBarHeightPx
                }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(topBarBg)
                    .onSizeChanged { topBarHeightPx = it.height }
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .height(TopBarContentHeight)
                    .padding(horizontal = 6.dp)
            ) {
                if (selectedIds.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { viewModel.clearSelection() },
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "取消选择",
                                tint = topBarPrimaryContent
                            )
                        }
                        Text(
                            text = "已选 ${selectedIds.size} 张",
                            color = topBarPrimaryContent,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 4.dp)
                        )
                        IconButton(
                            onClick = {
                                val list = viewModel.getSelectedWallpapers()
                                viewModel.clearSelection()
                                scope.launch {
                                    container.localRepository.addBookmarks(list)
                                    onMessage("已将 ${list.size} 张壁纸加入书签")
                                }
                            },
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.BookmarkAdd,
                                contentDescription = "批量收藏",
                                tint = topBarPrimaryContent
                            )
                        }
                        IconButton(
                            onClick = {
                                val list = viewModel.getSelectedWallpapers()
                                viewModel.clearSelection()
                                scope.launch {
                                    onMessage("开始批量下载 ${list.size} 张壁纸…")
                                    var ok = 0
                                    list.forEach { wp ->
                                        if (container.wallpaperDownloader.download(wp) is DownloadResult.Success) ok++
                                    }
                                    onMessage("批量下载完成：$ok / ${list.size}")
                                }
                            },
                            modifier = Modifier.size(44.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = "批量下载",
                                tint = topBarPrimaryContent
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Left: compact channel tabs
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(rememberScrollState())
                                .padding(start = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            tabs.forEach { sort ->
                                val selected = filter.sorting == sort
                                Box(
                                    modifier = Modifier
                                        .height(44.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null
                                        ) {
                                            viewModel.setSorting(sort)
                                        }
                                        .padding(horizontal = 10.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = sort.label,
                                        color = if (selected) topBarPrimaryContent else topBarMutedContent,
                                        fontSize = if (selected) 15.sp else 14.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        // Right: filter funnel (with 6dp indicator dot) & settings gear
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .clickable { showQuickFilterBar = !showQuickFilterBar },
                            contentAlignment = Alignment.Center
                        ) {
                            Box {
                                Icon(
                                    imageVector = Icons.Rounded.FilterList,
                                    contentDescription = "快捷筛选",
                                    tint = if (showQuickFilterBar || hasNonDefaultFilter) {
                                        topBarPrimaryContent
                                    } else {
                                        topBarMutedContent
                                    },
                                    modifier = Modifier.size(23.dp)
                                )
                                if (hasNonDefaultFilter) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .align(Alignment.TopEnd)
                                            .background(MaterialTheme.colorScheme.primary, CircleShape)
                                    )
                                }
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onOpenSettings),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = "设置",
                                tint = topBarPrimaryContent.copy(alpha = 0.88f),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }

            // Expandable translucent quick-filter pill strip
            AnimatedVisibility(
                visible = showQuickFilterBar && selectedIds.isEmpty(),
                enter = fadeIn(tween(180)) + slideInVertically(tween(200, easing = EaseOutCubicCustom)) { -it / 2 },
                exit = fadeOut(tween(150)) + slideOutVertically(tween(160)) { -it / 2 }
            ) {
                val pillSurfaceColor = if (isDark) {
                    Color(0xFF141418).copy(alpha = 0.90f)
                } else {
                    MaterialTheme.colorScheme.surface.copy(alpha = 0.95f)
                }
                val pillBorderColor = if (isDark) {
                    Color.White.copy(alpha = 0.12f)
                } else {
                    Color.Black.copy(alpha = 0.10f)
                }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = pillSurfaceColor,
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                        .border(0.75.dp, pillBorderColor, RoundedCornerShape(16.dp))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (filter.sorting == WallpaperSorting.TOPLIST) {
                            Box {
                                FilterChip(
                                    selected = true,
                                    onClick = { showRangeMenu = true },
                                    label = { Text("榜单：${filter.topRange.label}") },
                                    trailingIcon = {
                                        Icon(
                                            imageVector = Icons.Rounded.ArrowDropDown,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                )
                                DropdownMenu(
                                    expanded = showRangeMenu,
                                    onDismissRequest = { showRangeMenu = false }
                                ) {
                                    TopRange.entries.forEach { range ->
                                        DropdownMenuItem(
                                            text = { Text(range.label) },
                                            onClick = {
                                                showRangeMenu = false
                                                viewModel.setTopRange(range)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                        FilterChip(
                            selected = filter.isPortraitOnly,
                            onClick = { viewModel.togglePortraitOnly() },
                            leadingIcon = {
                                Icon(Icons.Rounded.Smartphone, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = { Text("仅竖屏") }
                        )
                        FilterChip(
                            selected = filter.aiArtFilter,
                            onClick = { viewModel.toggleAiFilter() },
                            leadingIcon = {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = { Text("屏蔽 AI") }
                        )
                        if (!filter.colorHex.isNullOrBlank()) {
                            FilterChip(
                                selected = true,
                                onClick = { viewModel.updateFilter(filter.copy(colorHex = null)) },
                                label = { Text("色系 #${filter.colorHex?.uppercase()}") },
                                trailingIcon = {
                                    Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(14.dp))
                                }
                            )
                        }
                        FilterChip(
                            selected = false,
                            onClick = {
                                showQuickFilterBar = false
                                showFilterSheet = true
                            },
                            colors = FilterChipDefaults.filterChipColors(),
                            leadingIcon = {
                                Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            label = { Text("更多筛选") }
                        )
                        Spacer(Modifier.width(2.dp))
                    }
                }
            }
        }
    }

    if (showFilterSheet) {
        FilterBottomSheet(
            currentFilter = filter,
            hasApiKey = settings.hasApiKey,
            onApply = { viewModel.updateFilter(it) },
            onDismiss = { showFilterSheet = false }
        )
    }
}
