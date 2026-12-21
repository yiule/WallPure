package com.wallpure.app.ui.common

import com.wallpure.app.data.model.WallpaperDto
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class DetailSession(
    val wallpapers: List<WallpaperDto> = emptyList(),
    val initialIndex: Int = 0
)

class DetailSessionStore {
    private val _session = MutableStateFlow(DetailSession())
    val session: StateFlow<DetailSession> = _session.asStateFlow()

    fun open(wallpapers: List<WallpaperDto>, initialIndex: Int) {
        if (wallpapers.isEmpty()) return
        _session.value = DetailSession(
            wallpapers = wallpapers,
            initialIndex = initialIndex.coerceIn(0, wallpapers.lastIndex)
        )
    }

    fun openSingle(wallpaper: WallpaperDto) {
        _session.value = DetailSession(wallpapers = listOf(wallpaper), initialIndex = 0)
    }
}
