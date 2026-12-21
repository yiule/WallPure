package com.wallpure.app.data.remote

import com.wallpure.app.data.model.CollectionsResponseDto
import com.wallpure.app.data.model.SearchResponseDto
import com.wallpure.app.data.model.UserSettingsResponseDto
import com.wallpure.app.data.model.WallpaperDetailResponseDto
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.QueryMap

interface WallhavenApi {

    @GET("search")
    suspend fun search(
        @QueryMap params: Map<String, String>
    ): SearchResponseDto

    @GET("w/{id}")
    suspend fun getWallpaper(
        @Path("id") id: String
    ): WallpaperDetailResponseDto

    @GET("settings")
    suspend fun getUserSettings(): UserSettingsResponseDto

    @GET("collections/{username}")
    suspend fun getCollections(
        @Path("username") username: String
    ): CollectionsResponseDto

    @GET("collections/{username}/{id}")
    suspend fun getCollectionWallpapers(
        @Path("username") username: String,
        @Path("id") id: Long,
        @Query("purity") purity: String = "111",
        @Query("page") page: Int = 1
    ): SearchResponseDto
}
