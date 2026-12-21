package com.wallpure.app.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.wallpure.app.AppContainer
import com.wallpure.app.data.model.CollectionDto
import com.wallpure.app.data.model.WallpaperDto
import com.wallpure.app.data.remote.CollectionWallpapersPagingSource
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.launch

data class ActiveCollection(
    val username: String,
    val collection: CollectionDto
)

class LibraryViewModel(private val container: AppContainer) : ViewModel() {

    private val _collectionsMap = MutableStateFlow<Map<String, List<CollectionDto>>>(emptyMap())
    val collectionsMap: StateFlow<Map<String, List<CollectionDto>>> = _collectionsMap.asStateFlow()

    private val _loadingUser = MutableStateFlow<String?>(null)
    val loadingUser: StateFlow<String?> = _loadingUser.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private val _activeCollection = MutableStateFlow<ActiveCollection?>(null)
    val activeCollection: StateFlow<ActiveCollection?> = _activeCollection.asStateFlow()

    private val _selectedIds = MutableStateFlow<Set<String>>(emptySet())
    val selectedIds: StateFlow<Set<String>> = _selectedIds.asStateFlow()

    private val _selectedWallpapers = mutableMapOf<String, WallpaperDto>()

    @OptIn(ExperimentalCoroutinesApi::class)
    val activeCollectionWallpapers: Flow<PagingData<WallpaperDto>> =
        _activeCollection.flatMapLatest { active ->
            if (active == null) {
                emptyFlow()
            } else {
                Pager(
                    config = PagingConfig(pageSize = 24, prefetchDistance = 6, enablePlaceholders = false),
                    pagingSourceFactory = {
                        CollectionWallpapersPagingSource(
                            apiProvider = { container.networkProvider.getApi() },
                            username = active.username,
                            collectionId = active.collection.id,
                            hasApiKeyProvider = { container.settingsRepository.current.hasApiKey }
                        )
                    }
                ).flow
            }
        }.cachedIn(viewModelScope)

    fun loadCollectionsFor(username: String) {
        val clean = username.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            _loadingUser.value = clean
            _errorMessage.value = null
            try {
                val res = container.networkProvider.getApi().getCollections(clean)
                _collectionsMap.value = _collectionsMap.value + (clean to res.data)
            } catch (e: Exception) {
                _errorMessage.value = "获取 $clean 的收藏夹失败：${e.localizedMessage ?: "未知错误"}"
            } finally {
                _loadingUser.value = null
            }
        }
    }

    fun openCollection(username: String, collection: CollectionDto) {
        clearSelection()
        _activeCollection.value = ActiveCollection(username, collection)
    }

    fun closeCollection() {
        clearSelection()
        _activeCollection.value = null
    }

    fun toggleSelection(wp: WallpaperDto) {
        val set = _selectedIds.value.toMutableSet()
        if (wp.id in set) {
            set.remove(wp.id)
            _selectedWallpapers.remove(wp.id)
        } else {
            set.add(wp.id)
            _selectedWallpapers[wp.id] = wp
        }
        _selectedIds.value = set
    }

    fun getSelectedWallpapers(): List<WallpaperDto> = _selectedWallpapers.values.toList()

    fun clearSelection() {
        _selectedIds.value = emptySet()
        _selectedWallpapers.clear()
    }
}
