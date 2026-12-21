package com.wallpure.app.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.wallpure.app.AppContainer
import com.wallpure.app.data.model.SearchFilter
import com.wallpure.app.data.model.WallpaperDto
import com.wallpure.app.data.model.WallpaperSorting
import com.wallpure.app.data.remote.WallpaperPagingSource
import com.wallpure.app.util.ChineseTagDictionary
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class SearchViewModel(private val container: AppContainer) : ViewModel() {

    private val _queryInput = MutableStateFlow("")
    val queryInput: StateFlow<String> = _queryInput.asStateFlow()

    private val _filter = MutableStateFlow(
        SearchFilter(
            sorting = WallpaperSorting.RELEVANCE,
            aiArtFilter = container.settingsRepository.current.aiArtFilterDefault,
            ratios = if (container.settingsRepository.current.defaultPortraitOnly) setOf("portrait") else emptySet()
        )
    )
    val filter: StateFlow<SearchFilter> = _filter.asStateFlow()

    private val _hasSearched = MutableStateFlow(false)
    val hasSearched: StateFlow<Boolean> = _hasSearched.asStateFlow()

    private val _selectedIds = MutableStateFlow<Set<String>>(emptySet())
    val selectedIds: StateFlow<Set<String>> = _selectedIds.asStateFlow()

    private val _selectedWallpapers = mutableMapOf<String, WallpaperDto>()

    private val apiKeyPresence = container.settingsRepository.settingsFlow
        .map { it.hasApiKey }
        .distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    val results: Flow<PagingData<WallpaperDto>> =
        combine(_filter, _hasSearched, apiKeyPresence) { f, searched, hasKey ->
            Triple(f, searched, hasKey)
        }.flatMapLatest { (f, searched, hasKey) ->
            if (!searched) {
                emptyFlow()
            } else {
                Pager(
                    config = PagingConfig(pageSize = 24, prefetchDistance = 6, enablePlaceholders = false),
                    pagingSourceFactory = {
                        WallpaperPagingSource(
                            apiProvider = { container.networkProvider.getApi() },
                            filter = f,
                            hasApiKeyProvider = { hasKey }
                        )
                    }
                ).flow
            }
        }.cachedIn(viewModelScope)

    fun onQueryChange(next: String) {
        _queryInput.value = next
    }

    fun submitSearch(rawQuery: String = _queryInput.value) {
        val trimmed = rawQuery.trim()
        val translated = ChineseTagDictionary.translateIfExact(trimmed)
        val effectiveQuery = translated ?: trimmed
        _queryInput.value = effectiveQuery
        _filter.value = _filter.value.copy(query = effectiveQuery)
        _hasSearched.value = true
        if (effectiveQuery.isNotEmpty()) {
            viewModelScope.launch { container.localRepository.addSearchHistory(effectiveQuery) }
        }
    }

    fun searchWithColor(hex: String) {
        val clean = hex.trim().removePrefix("#").lowercase()
        _queryInput.value = ""
        _filter.value = _filter.value.copy(
            query = "",
            colorHex = clean,
            sorting = WallpaperSorting.TOPLIST
        )
        _hasSearched.value = true
    }

    fun searchWithQuery(query: String) {
        _queryInput.value = query
        _filter.value = _filter.value.copy(
            query = query,
            colorHex = null,
            sorting = WallpaperSorting.RELEVANCE
        )
        _hasSearched.value = true
        viewModelScope.launch { container.localRepository.addSearchHistory(query) }
    }

    fun applySyntaxSnippet(snippet: String) {
        val current = _queryInput.value.trimEnd()
        _queryInput.value = if (current.isEmpty()) snippet else "$current $snippet"
    }

    fun updateFilter(next: SearchFilter) {
        _filter.value = next.copy(query = _queryInput.value.trim())
        if (_hasSearched.value || next.activeFilterCount > 0 || !next.colorHex.isNullOrBlank()) {
            _hasSearched.value = true
        }
    }

    fun clearToHistory() {
        _hasSearched.value = false
        _queryInput.value = ""
        _filter.value = _filter.value.copy(query = "", colorHex = null)
        clearSelection()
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
