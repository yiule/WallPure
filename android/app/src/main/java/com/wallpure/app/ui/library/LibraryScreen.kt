package com.wallpure.app.ui.library

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.paging.compose.collectAsLazyPagingItems
import com.wallpure.app.AppContainer
import com.wallpure.app.data.model.WallpaperDto
import com.wallpure.app.service.DownloadResult
import com.wallpure.app.ui.components.PagedWallpaperGrid
import com.wallpure.app.ui.components.StaticWallpaperGrid
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel,
    container: AppContainer,
    onOpenDetail: (List<WallpaperDto>, Int) -> Unit,
    onMessage: (String) -> Unit
) {
    val settings by container.settingsRepository.settingsFlow.collectAsState()
    val bookmarks by container.localRepository.bookmarksFlow.collectAsState()
    val bookmarkIds by container.localRepository.bookmarkIdsFlow.collectAsState()
    val downloadedIds by container.localRepository.downloadedIdsFlow.collectAsState()
    val followedUsers by container.localRepository.followedUsersFlow.collectAsState()
    val collectionsMap by viewModel.collectionsMap.collectAsState()
    val loadingUser by viewModel.loadingUser.collectAsState()
    val errorMessage by viewModel.errorMessage.collectAsState()
    val activeCollection by viewModel.activeCollection.collectAsState()
    val selectedIds by viewModel.selectedIds.collectAsState()
    val collectionItems = viewModel.activeCollectionWallpapers.collectAsLazyPagingItems()

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    var tabIndex by remember { mutableIntStateOf(0) }
    var bookmarkSearch by remember { mutableStateOf("") }
    var selectedFolder by remember { mutableStateOf("全部") }
    var usernameInput by remember { mutableStateOf("") }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val jsonText = container.localRepository.exportBookmarksJson()
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { it.write(jsonText.toByteArray()) }
                    }
                }.onSuccess {
                    onMessage("书签已导出")
                }.onFailure {
                    onMessage("导出失败：${it.localizedMessage}")
                }
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val text = withContext(Dispatchers.IO) {
                        context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: ""
                    }
                    container.localRepository.importBookmarksJson(text)
                }.onSuccess { added ->
                    onMessage("已导入 $added 张新书签（已忽略重复项）")
                }.onFailure {
                    onMessage("导入失败：${it.localizedMessage}")
                }
            }
        }
    }

    // Sub-screen: wallpapers inside an opened Wallhaven collection
    val currentCol = activeCollection
    if (currentCol != null) {
        Column(modifier = Modifier.fillMaxSize()) {
            TopAppBar(
                title = { Text("${currentCol.collection.label} (${currentCol.username})") },
                navigationIcon = {
                    IconButton(onClick = { viewModel.closeCollection() }) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
                    }
                }
            )
            PagedWallpaperGrid(
                items = collectionItems,
                settings = settings,
                downloadedIds = downloadedIds,
                bookmarkedIds = bookmarkIds,
                selectedIds = selectedIds,
                onWallpaperClick = onOpenDetail,
                onWallpaperLongClick = { viewModel.toggleSelection(it) },
                onQuickDownload = { wp ->
                    scope.launch {
                        when (val res = container.wallpaperDownloader.download(wp)) {
                            is DownloadResult.Success -> onMessage("已保存 ${res.fileName}")
                            is DownloadResult.Failure -> onMessage("下载失败：${res.message}")
                        }
                    }
                },
                contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 8.dp, bottom = navBarBottom + 84.dp)
            )
        }
        return
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (selectedIds.isNotEmpty()) {
            TopAppBar(
                title = { Text("已选 ${selectedIds.size} 张") },
                navigationIcon = {
                    IconButton(onClick = { viewModel.clearSelection() }) {
                        Icon(Icons.Rounded.Close, contentDescription = "取消")
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            val ids = selectedIds.toList()
                            viewModel.clearSelection()
                            scope.launch {
                                ids.forEach { container.localRepository.removeBookmark(it) }
                                onMessage("已移除 ${ids.size} 张书签")
                            }
                        }
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "移除书签")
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
                title = { Text("收藏", fontWeight = FontWeight.Bold) },
                actions = {
                    if (tabIndex == 0) {
                        IconButton(onClick = { exportLauncher.launch("wallpure-bookmarks.json") }) {
                            Icon(Icons.Rounded.FileUpload, contentDescription = "导出书签")
                        }
                        IconButton(onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) }) {
                            Icon(Icons.Rounded.FileDownload, contentDescription = "导入书签")
                        }
                    }
                }
            )
        }

        PrimaryTabRow(selectedTabIndex = tabIndex) {
            Tab(selected = tabIndex == 0, onClick = { tabIndex = 0; viewModel.clearSelection() }, text = { Text("本地书签 (${bookmarks.size})") })
            Tab(selected = tabIndex == 1, onClick = { tabIndex = 1; viewModel.clearSelection() }, text = { Text("在线收藏夹") })
        }

        if (tabIndex == 0) {
            val folders = remember(bookmarks) {
                listOf("全部") + bookmarks.map { it.folder }.distinct().sorted()
            }
            val filtered = remember(bookmarks, selectedFolder, bookmarkSearch) {
                bookmarks.filter { entry ->
                    val folderMatch = selectedFolder == "全部" || entry.folder == selectedFolder
                    val kw = bookmarkSearch.trim().lowercase()
                    val textMatch = kw.isEmpty() ||
                        entry.wallpaper.id.lowercase().contains(kw) ||
                        entry.wallpaper.resolution.lowercase().contains(kw) ||
                        entry.folder.lowercase().contains(kw)
                    folderMatch && textMatch
                }.map { it.wallpaper }
            }

            OutlinedTextField(
                value = bookmarkSearch,
                onValueChange = { bookmarkSearch = it },
                placeholder = { Text("在书签内搜索 ID / 分辨率 / 分组") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            )
            if (folders.size > 2) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    folders.forEach { folder ->
                        FilterChip(
                            selected = selectedFolder == folder,
                            onClick = { selectedFolder = folder },
                            label = { Text(folder) }
                        )
                    }
                }
            }
            StaticWallpaperGrid(
                wallpapers = filtered,
                settings = settings,
                downloadedIds = downloadedIds,
                bookmarkedIds = bookmarkIds,
                selectedIds = selectedIds,
                onWallpaperClick = onOpenDetail,
                onWallpaperLongClick = { viewModel.toggleSelection(it) },
                onQuickDownload = { wp ->
                    scope.launch {
                        when (val res = container.wallpaperDownloader.download(wp)) {
                            is DownloadResult.Success -> onMessage("已保存 ${res.fileName}")
                            is DownloadResult.Failure -> onMessage("下载失败：${res.message}")
                        }
                    }
                },
                emptyText = "还没有本地书签，在浏览或详情页点击收藏按钮添加",
                contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 8.dp, bottom = navBarBottom + 84.dp)
            )
        } else {
            // Online Wallhaven collections tab
            Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = usernameInput,
                        onValueChange = { usernameInput = it },
                        placeholder = { Text("输入 Wallhaven 用户名") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val name = usernameInput.trim()
                            if (name.isNotEmpty()) {
                                usernameInput = ""
                                scope.launch { container.localRepository.addFollowedUser(name) }
                                viewModel.loadCollectionsFor(name)
                            }
                        }
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("查看")
                    }
                }

                errorMessage?.let { err ->
                    Spacer(Modifier.height(8.dp))
                    Text(err, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }

                Spacer(Modifier.height(12.dp))
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = navBarBottom + 84.dp)
                ) {
                    items(followedUsers, key = { it.username }) { user ->
                        val cols = collectionsMap[user.username]
                        Card(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Rounded.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = user.username,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (loadingUser == user.username) {
                                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                    } else {
                                        IconButton(onClick = { viewModel.loadCollectionsFor(user.username) }) {
                                            Icon(Icons.Rounded.Refresh, contentDescription = "刷新")
                                        }
                                    }
                                    IconButton(onClick = { scope.launch { container.localRepository.removeFollowedUser(user.username) } }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "移除")
                                    }
                                }
                                if (cols == null) {
                                    Text(
                                        text = "点击刷新按钮加载该用户的收藏夹（私密收藏夹需配置 API Key）",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else if (cols.isEmpty()) {
                                    Text(
                                        text = "该用户暂无可见收藏夹",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    Spacer(Modifier.height(6.dp))
                                    cols.forEach { col ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { viewModel.openCollection(user.username, col) }
                                                .padding(vertical = 8.dp, horizontal = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(Icons.Rounded.Folder, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(8.dp))
                                            Text(col.label, modifier = Modifier.weight(1f), fontWeight = FontWeight.Medium)
                                            Icon(
                                                imageVector = if (col.isPublic) Icons.Rounded.Public else Icons.Rounded.Lock,
                                                contentDescription = null,
                                                modifier = Modifier.size(14.dp),
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                "${col.count} 张",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
