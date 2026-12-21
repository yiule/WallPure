package com.wallpure.app.data.remote

import androidx.paging.PagingSource
import androidx.paging.PagingState
import com.wallpure.app.data.model.FilterQueryBuilder
import com.wallpure.app.data.model.SearchFilter
import com.wallpure.app.data.model.WallpaperDto
import com.wallpure.app.data.model.WallpaperSorting

class WallpaperPagingSource(
    private val apiProvider: () -> WallhavenApi,
    private val filter: SearchFilter,
    private val hasApiKeyProvider: () -> Boolean
) : PagingSource<Int, WallpaperDto>() {

    private var randomSeed: String? = null

    override fun getRefreshKey(state: PagingState<Int, WallpaperDto>): Int? {
        return state.anchorPosition?.let { anchor ->
            val closest = state.closestPageToPosition(anchor)
            closest?.prevKey?.plus(1) ?: closest?.nextKey?.minus(1)
        }
    }

    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, WallpaperDto> {
        val page = params.key ?: 1
        return try {
            val seedToSend = if (filter.sorting == WallpaperSorting.RANDOM && page > 1) randomSeed else null
            val queryMap = FilterQueryBuilder.buildQueryMap(
                filter = filter,
                page = page,
                hasApiKey = hasApiKeyProvider(),
                seed = seedToSend
            )
            val response = apiProvider().search(queryMap)
            if (filter.sorting == WallpaperSorting.RANDOM && !response.meta.seed.isNullOrBlank()) {
                randomSeed = response.meta.seed
            }
            val nextKey = if (page < response.meta.lastPage && response.data.isNotEmpty()) {
                page + 1
            } else {
                null
            }
            LoadResult.Page(
                data = response.data,
                prevKey = if (page == 1) null else page - 1,
                nextKey = nextKey
            )
        } catch (e: Exception) {
            LoadResult.Error(e)
        }
    }
}

class CollectionWallpapersPagingSource(
    private val apiProvider: () -> WallhavenApi,
    private val username: String,
    private val collectionId: Long,
    private val hasApiKeyProvider: () -> Boolean
) : PagingSource<Int, WallpaperDto>() {

    override fun getRefreshKey(state: PagingState<Int, WallpaperDto>): Int? {
        return state.anchorPosition?.let { anchor ->
            val closest = state.closestPageToPosition(anchor)
            closest?.prevKey?.plus(1) ?: closest?.nextKey?.minus(1)
        }
    }

    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, WallpaperDto> {
        val page = params.key ?: 1
        return try {
            val purity = if (hasApiKeyProvider()) "111" else "110"
            val response = apiProvider().getCollectionWallpapers(
                username = username,
                id = collectionId,
                purity = purity,
                page = page
            )
            val nextKey = if (page < response.meta.lastPage && response.data.isNotEmpty()) {
                page + 1
            } else {
                null
            }
            LoadResult.Page(
                data = response.data,
                prevKey = if (page == 1) null else page - 1,
                nextKey = nextKey
            )
        } catch (e: Exception) {
            LoadResult.Error(e)
        }
    }
}
