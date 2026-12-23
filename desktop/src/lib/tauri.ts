import { invoke } from "@tauri-apps/api/core";
import type {
  AppSettings,
  BookmarkEntry,
  CollectionDto,
  ConnectivityResult,
  DownloadRecord,
  DownloadResult,
  FilterPreset,
  FollowedUser,
  MonitorInfo,
  ReleaseUpdateInfo,
  SearchFilter,
  SearchResponseDto,
  UserSettingsDto,
  WallpaperDto,
  WebDavSyncResult,
} from "../types";

export function proxyImageUrl(url: string): string {
  if (!url) return "";
  if (
    typeof window !== "undefined" &&
    "__TAURI_INTERNALS__" in window &&
    url.startsWith("https://")
  ) {
    return `http://wallimg.localhost/?url=${encodeURIComponent(url)}`;
  }
  return url;
}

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

  copyWallpaperToClipboard: (wallpaper: WallpaperDto) =>
    invoke<string>("copy_wallpaper_to_clipboard", { wallpaper }),

  listMonitors: () => invoke<MonitorInfo[]>("list_monitors"),

  revealInExplorer: (path: string) => invoke<void>("reveal_in_explorer", { path }),

  getSettings: () => invoke<AppSettings>("get_settings"),

  getDefaultDownloadDir: () => invoke<string>("get_default_download_dir"),

  saveSettings: (settings: AppSettings) => invoke<AppSettings>("save_settings", { settings }),

  setWindowTheme: (dark: boolean) => invoke<void>("set_window_theme", { dark }),

  getImageCacheBytes: () => invoke<number>("get_image_cache_bytes"),

  clearImageCache: () => invoke<number>("clear_image_cache"),

  getBookmarks: () => invoke<BookmarkEntry[]>("get_bookmarks"),

  toggleBookmark: (wallpaper: WallpaperDto, folder?: string) =>
    invoke<boolean>("toggle_bookmark", { wallpaper, folder }),

  addBookmarks: (wallpapers: WallpaperDto[], folder?: string) =>
    invoke<number>("add_bookmarks", { wallpapers, folder }),

  removeBookmark: (id: string) => invoke<void>("remove_bookmark", { id }),

  exportBookmarksJson: () => invoke<string>("export_bookmarks_json"),

  exportBookmarksToFile: (path: string) =>
    invoke<number>("export_bookmarks_to_file", { path }),

  importBookmarksJson: (rawJson: string) =>
    invoke<number>("import_bookmarks_json", { rawJson }),

  importBookmarksFromFile: (path: string) =>
    invoke<number>("import_bookmarks_from_file", { path }),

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

  getFilterPresets: () => invoke<FilterPreset[]>("get_filter_presets"),

  saveFilterPreset: (name: string, filter: SearchFilter) =>
    invoke<FilterPreset[]>("save_filter_preset", { name, filter }),

  deleteFilterPreset: (id: string) =>
    invoke<FilterPreset[]>("delete_filter_preset", { id }),

  checkLatestRelease: () => invoke<ReleaseUpdateInfo>("check_latest_release"),

  webdavTest: () => invoke<string>("webdav_test"),

  webdavPush: () => invoke<WebDavSyncResult>("webdav_push"),

  webdavPullMerge: () => invoke<WebDavSyncResult>("webdav_pull_merge"),

  webdavSync: () => invoke<WebDavSyncResult>("webdav_sync"),
};
