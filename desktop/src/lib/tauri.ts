import { invoke } from "@tauri-apps/api/core";
import type {
  AppSettings,
  BookmarkEntry,
  CollectionDto,
  ConnectivityResult,
  DownloadRecord,
  DownloadResult,
  FollowedUser,
  MonitorInfo,
  SearchFilter,
  SearchResponseDto,
  UserSettingsDto,
  WallpaperDto,
} from "../types";

export const api = {
  searchWallpapers: (filter: SearchFilter, page: number, seed?: string | null) =>
    invoke<SearchResponseDto>("search_wallpapers", { filter, page, seed: seed ?? null }),

  getWallpaperDetail: (id: string) =>
    invoke<WallpaperDto>("get_wallpaper_detail", { id }),

  verifyApiKey: (apiKey: string) =>
    invoke<UserSettingsDto>("verify_api_key", { apiKey }),

  checkConnectivity: () => invoke<ConnectivityResult>("check_connectivity"),

  getUserCollections: (username: string) =>
    invoke<CollectionDto[]>("get_user_collections", { username }),

  getCollectionWallpapers: (username: string, collectionId: number, page: number) =>
    invoke<SearchResponseDto>("get_collection_wallpapers", { username, collectionId, page }),

  downloadWallpaper: (wallpaper: WallpaperDto) =>
    invoke<DownloadResult>("download_wallpaper", { wallpaper }),

  applyWallpaper: (wallpaper: WallpaperDto, monitorId: string | null, fitMode?: string) =>
    invoke<string>("apply_wallpaper", { wallpaper, monitorId, fitMode }),

  listMonitors: () => invoke<MonitorInfo[]>("list_monitors"),

  revealInExplorer: (path: string) => invoke<void>("reveal_in_explorer", { path }),

  getSettings: () => invoke<AppSettings>("get_settings"),

  getDefaultDownloadDir: () => invoke<string>("get_default_download_dir"),

  saveSettings: (settings: AppSettings) => invoke<AppSettings>("save_settings", { settings }),

  getBookmarks: () => invoke<BookmarkEntry[]>("get_bookmarks"),

  toggleBookmark: (wallpaper: WallpaperDto, folder?: string) =>
    invoke<boolean>("toggle_bookmark", { wallpaper, folder }),

  addBookmarks: (wallpapers: WallpaperDto[], folder?: string) =>
    invoke<number>("add_bookmarks", { wallpapers, folder }),

  removeBookmark: (id: string) => invoke<void>("remove_bookmark", { id }),

  exportBookmarksJson: () => invoke<string>("export_bookmarks_json"),

  importBookmarksJson: (rawJson: string) =>
    invoke<number>("import_bookmarks_json", { rawJson }),

  getDownloads: () => invoke<DownloadRecord[]>("get_downloads"),

  getSearchHistory: () => invoke<string[]>("get_search_history"),

  addSearchHistory: (query: string) => invoke<string[]>("add_search_history", { query }),

  removeSearchHistory: (query: string) => invoke<string[]>("remove_search_history", { query }),

  clearSearchHistory: () => invoke<void>("clear_search_history"),

  getFollowedUsers: () => invoke<FollowedUser[]>("get_followed_users"),

  addFollowedUser: (username: string) => invoke<FollowedUser[]>("add_followed_user", { username }),

  removeFollowedUser: (username: string) =>
    invoke<FollowedUser[]>("remove_followed_user", { username }),

  triggerAutoWallpaperNow: () => invoke<string>("trigger_auto_wallpaper_now"),
};
