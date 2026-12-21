package com.wallpure.app.ui.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.paging.compose.collectAsLazyPagingItems
import com.wallpure.app.AppContainer
import com.wallpure.app.data.model.WallpaperDto
import com.wallpure.app.service.DownloadResult
import com.wallpure.app.ui.components.FilterBottomSheet
import com.wallpure.app.ui.components.PagedWallpaperGrid
import com.wallpure.app.util.ChineseTagDictionary
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    viewModel: SearchViewModel,
    container: AppContainer,
    onOpenDetail: (List<WallpaperDto>, Int) -> Unit,
    onMessage: (String) -> Unit
) {
    val settings by container.settingsRepository.settingsFlow.collectAsState()
    val downloadedIds by container.localRepository.downloadedIdsFlow.collectAsState()
    val bookmarkedIds by container.localRepository.bookmarkIdsFlow.collectAsState()
    val history by container.localRepository.searchHistoryFlow.collectAsState()
    val queryInput by viewModel.queryInput.collectAsState()
    val filter by viewModel.filter.collectAsState()
    val hasSearched by viewModel.hasSearched.collectAsState()
    val selectedIds by viewModel.selectedIds.collectAsState()
    val results = viewModel.results.collectAsLazyPagingItems()
    val scope = rememberCoroutineScope()

    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    var showFilterSheet by remember { mutableStateOf(false) }
    val suggestions = remember(queryInput) { ChineseTagDictionary.suggest(queryInput) }

    Column(modifier = Modifier.fillMaxSize()) {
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
                                onMessage("已收藏 ${list.size} 张壁纸")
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
                                onMessage("开始批量下载 ${list.size} 张…")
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
                title = { Text("搜索", fontWeight = FontWeight.Bold) },
                actions = {
                    IconButton(onClick = { showFilterSheet = true }) {
                        BadgedBox(
                            badge = {
                                if (filter.activeFilterCount > 0) {
                                    Badge { Text("${filter.activeFilterCount}") }
                                }
                            }
                        ) {
                            Icon(Icons.Rounded.FilterList, contentDescription = "筛选")
                        }
                    }
                }
            )
        }

        // Search input box
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = queryInput,
                onValueChange = { viewModel.onQueryChange(it) },
                placeholder = { Text("支持中文联想或英文标签 / @作者 / like:id") },
                singleLine = true,
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (queryInput.isNotEmpty()) {
                        IconButton(onClick = { viewModel.clearToHistory() }) {
                            Icon(Icons.Rounded.Close, contentDescription = "清除")
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { viewModel.submitSearch() }),
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(6.dp))
            IconButton(onClick = { viewModel.submitSearch() }) {
                Icon(Icons.Rounded.Search, contentDescription = "搜索")
            }
        }

        // Chinese -> English tag suggestion row
        if (suggestions.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Translate,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                suggestions.forEach { s ->
                    SuggestionChip(
                        onClick = {
                            val next = ChineseTagDictionary.applySuggestion(queryInput, s.en)
                            viewModel.submitSearch(next)
                        },
                        label = { Text("${s.zh} → ${s.en}") }
                    )
                }
            }
        }

        // Advanced syntax helpers
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                "-排除词" to "-",
                "+必含词" to "+",
                "@作者" to "@",
                "仅 PNG" to "type:png",
                "仅 JPG" to "type:jpg",
                "相似图" to "like:"
            ).forEach { (label, snippet) ->
                AssistChip(
                    onClick = { viewModel.applySyntaxSnippet(snippet) },
                    label = { Text(label) }
                )
            }
            if (!filter.colorHex.isNullOrBlank()) {
                FilterChip(
                    selected = true,
                    onClick = { viewModel.updateFilter(filter.copy(colorHex = null)) },
                    label = { Text("色系 #${filter.colorHex?.uppercase()}") },
                    trailingIcon = { Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(14.dp)) }
                )
            }
        }

        if (!hasSearched) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp)
            ) {
                Text(
                    text = "热门标签快捷搜",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(
                        "赛博朋克" to "cyberpunk",
                        "极简" to "minimalism",
                        "二次元" to "anime",
                        "风景" to "landscape",
                        "星空" to "space",
                        "暗黑" to "dark",
                        "机甲" to "mecha",
                        "国风" to "\"chinese style\"",
                        "日落" to "sunset",
                        "猫咪" to "cat",
                        "汽车" to "car",
                        "雨天" to "rain"
                    ).forEach { (zh, en) ->
                        AssistChip(
                            onClick = { viewModel.searchWithQuery(en) },
                            label = { Text(zh) }
                        )
                    }
                }

                if (history.isNotEmpty()) {
                    Spacer(Modifier.height(20.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "搜索历史",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        TextButton(onClick = { scope.launch { container.localRepository.clearSearchHistory() } }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("清空")
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    history.forEach { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.searchWithQuery(item) }
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.History,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(text = item, modifier = Modifier.weight(1f))
                            IconButton(
                                onClick = { scope.launch { container.localRepository.removeSearchHistory(item) } },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "删除", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        } else {
            PagedWallpaperGrid(
                items = results,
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
                                onMessage(if (res.skipped) "已跳过 ${res.fileName}" else "已保存 ${res.fileName}")
                            is DownloadResult.Failure ->
                                onMessage("下载失败：${res.message}")
                        }
                    }
                },
                emptyText = "未找到匹配壁纸，尝试中文联想词或放宽筛选条件",
                contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 4.dp, bottom = navBarBottom + 84.dp)
            )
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
