package com.wallpure.app.ui.explore

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.wallpure.app.AppContainer
import com.wallpure.app.data.model.SearchFilter
import com.wallpure.app.data.model.TopRange
import com.wallpure.app.data.model.WallpaperDto
import com.wallpure.app.data.model.WallpaperSorting
import com.wallpure.app.data.remote.WallpaperPagingSource
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map

class ExploreViewModel(private val container: AppContainer) : ViewModel() {

    private val _filter = MutableStateFlow(
        SearchFilter(
            sorting = WallpaperSorting.TOPLIST,
            topRange = TopRange.ONE_MONTH,
            aiArtFilter = container.settingsRepository.current.aiArtFilterDefault,
            ratios = if (container.settingsRepository.current.defaultPortraitOnly) setOf("portrait") else emptySet()
        )
    )
    val filter: StateFlow<SearchFilter> = _filter.asStateFlow()

    private val _selectedIds = MutableStateFlow<Set<String>>(emptySet())
    val selectedIds: StateFlow<Set<String>> = _selectedIds.asStateFlow()

    private val _selectedWallpapers = mutableMapOf<String, WallpaperDto>()

    private val apiKeyPresence = container.settingsRepository.settingsFlow
        .map { it.hasApiKey }
        .distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    val wallpapers: Flow<PagingData<WallpaperDto>> =
        combine(_filter, apiKeyPresence) { f, hasKey -> f to hasKey }
            .flatMapLatest { (f, hasKey) ->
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
            .cachedIn(viewModelScope)

    fun setSorting(sorting: WallpaperSorting) {
        _filter.value = _filter.value.copy(sorting = sorting)
    }

    fun setTopRange(range: TopRange) {
        _filter.value = _filter.value.copy(topRange = range)
    }

    fun togglePortraitOnly() {
        val current = _filter.value.ratios
        val next = if ("portrait" in current) current - "portrait" else current + "portrait"
        _filter.value = _filter.value.copy(ratios = next)
    }

    fun toggleAiFilter() {
        _filter.value = _filter.value.copy(aiArtFilter = !_filter.value.aiArtFilter)
    }

    fun updateFilter(next: SearchFilter) {
        _filter.value = next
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
