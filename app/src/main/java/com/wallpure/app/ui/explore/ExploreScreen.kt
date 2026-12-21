package com.wallpure.app.ui.explore

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.paging.compose.collectAsLazyPagingItems
import com.wallpure.app.AppContainer
import com.wallpure.app.data.model.TopRange
import com.wallpure.app.data.model.WallpaperDto
import com.wallpure.app.data.model.WallpaperSorting
import com.wallpure.app.service.DownloadResult
import com.wallpure.app.ui.components.FilterBottomSheet
import com.wallpure.app.ui.components.PagedWallpaperGrid
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExploreScreen(
    viewModel: ExploreViewModel,
    container: AppContainer,
    onOpenDetail: (List<WallpaperDto>, Int) -> Unit,
    onMessage: (String) -> Unit
) {
    val settings by container.settingsRepository.settingsFlow.collectAsState()
    val downloadedIds by container.localRepository.downloadedIdsFlow.collectAsState()
    val bookmarkedIds by container.localRepository.bookmarkIdsFlow.collectAsState()
    val filter by viewModel.filter.collectAsState()
    val selectedIds by viewModel.selectedIds.collectAsState()
    val pagingItems = viewModel.wallpapers.collectAsLazyPagingItems()
    val scope = rememberCoroutineScope()

    var showFilterSheet by remember { mutableStateOf(false) }
    var showRangeMenu by remember { mutableStateOf(false) }

    val tabs = remember {
        listOf(
            WallpaperSorting.TOPLIST,
            WallpaperSorting.DATE_ADDED,
            WallpaperSorting.RANDOM,
            WallpaperSorting.FAVORITES,
            WallpaperSorting.VIEWS
        )
    }

    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection)
    ) {
        if (selectedIds.isNotEmpty()) {
            TopAppBar(
                title = { Text("已选 ${selectedIds.size} 张") },
                navigationIcon = {
                    IconButton(onClick = { viewModel.clearSelection() }) {
                        Icon(Icons.Rounded.Close, contentDescription = "取消选择")
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            val list = viewModel.getSelectedWallpapers()
                            viewModel.clearSelection()
                            scope.launch {
                                container.localRepository.addBookmarks(list)
                                onMessage("已将 ${list.size} 张壁纸加入书签")
                            }
                        }
                    ) {
                        Icon(Icons.Rounded.BookmarkAdd, contentDescription = "批量收藏")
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
                        }
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = "批量下载")
                    }
                }
            )
        } else {
            TopAppBar(
                title = {
                    Text(
                        text = "WallPure",
                        fontWeight = FontWeight.Bold
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    scrolledContainerColor = MaterialTheme.colorScheme.surface
                ),
                scrollBehavior = scrollBehavior,
                actions = {
                    IconButton(onClick = { showFilterSheet = true }) {
                        BadgedBox(
                            badge = {
                                if (filter.activeFilterCount > 0) {
                                    Badge { Text("${filter.activeFilterCount}") }
                                }
                            }
                        ) {
                            Icon(Icons.Rounded.FilterList, contentDescription = "高级筛选")
                        }
                    }
                }
            )
        }

        val selectedTabIndex = tabs.indexOf(filter.sorting).coerceAtLeast(0)
        PrimaryTabRow(selectedTabIndex = selectedTabIndex) {
            tabs.forEach { sort ->
                Tab(
                    selected = filter.sorting == sort,
                    onClick = { viewModel.setSorting(sort) },
                    text = { Text(sort.label, maxLines = 1) }
                )
            }
        }

        // Quick filter bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 6.dp),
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
                    DropdownMenu(expanded = showRangeMenu, onDismissRequest = { showRangeMenu = false }) {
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
            Spacer(Modifier.width(4.dp))
        }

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
            contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 16.dp)
        )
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
