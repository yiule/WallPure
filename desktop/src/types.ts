export interface ThumbsDto {
  large: string;
  original: string;
  small: string;
}

export interface UploaderDto {
  username: string;
  group: string;
  avatar: Record<string, string>;
}

export interface TagDto {
  id: number;
  name: string;
  alias: string;
  category_id: number;
  category: string;
  purity: string;
  created_at: string;
}

export interface WallpaperDto {
  id: string;
  url: string;
  short_url: string;
  uploader?: UploaderDto | null;
  views: number;
  favorites: number;
  source: string;
  purity: string;
  category: string;
  dimension_x: number;
  dimension_y: number;
  resolution: string;
  ratio: string;
  file_size: number;
  file_type: string;
  created_at: string;
  colors: string[];
  path: string;
  thumbs: ThumbsDto;
  tags: TagDto[];
}

export interface SearchMetaDto {
  current_page: number;
  last_page: number;
  per_page: number;
  total: number;
  query?: unknown;
  seed?: string | null;
}

export interface SearchResponseDto {
  data: WallpaperDto[];
  meta: SearchMetaDto;
}

export interface CollectionDto {
  id: number;
  label: string;
  views: number;
  public: number;
  count: number;
}

export interface BookmarkEntry {
  wallpaper: WallpaperDto;
  folder: string;
  addedAt: number;
}

export interface DownloadRecord {
  id: string;
  path: string;
  fileName: string;
  resolution: string;
  thumbUrl: string;
  downloadedAt: number;
}

export interface FollowedUser {
  username: string;
  note: string;
  addedAt: number;
}

export type WallpaperSorting =
  | "toplist"
  | "date_added"
  | "random"
  | "favorites"
  | "views"
  | "relevance";

export type TopRange = "1d" | "3d" | "1w" | "1M" | "3M" | "6M" | "1y";

export interface SearchFilter {
  query: string;
  general: boolean;
  anime: boolean;
  people: boolean;
  sfw: boolean;
  sketchy: boolean;
  nsfw: boolean;
  sorting: WallpaperSorting;
  order: "desc" | "asc";
  topRange: TopRange;
  colorHex: string | null;
  aiArtFilter: boolean;
  atleast: string;
  resolutions: string;
  ratios: string[];
}

export interface MonitorInfo {
  index: number;
  id: string;
  label: string;
  x: number;
  y: number;
  width: number;
  height: number;
  isPrimary: boolean;
}

export type FitMode = "fill" | "fit" | "center" | "span";

export interface AppSettings {
  apiKey: string;
  themeMode: "dark" | "light" | "system";
  columns: "auto" | "3" | "4" | "5" | "6";
  showResolutionBadge: boolean;
  showFileSizeBadge: boolean;
  showNsfwBorder: boolean;
  aiArtFilterDefault: boolean;
  downloadDir: string;
  filenamePattern: "id" | "id_resolution";
  skipIfExists: boolean;
  proxyMode: "system" | "manual" | "direct";
  proxyType: "http" | "socks5";
  proxyHost: string;
  proxyPort: number;
  closeToTray: boolean;
  launchAtStartup: boolean;
  autoWallpaperEnabled: boolean;
  autoWallpaperIntervalMinutes: number;
  autoWallpaperSource: "toplist" | "bookmarks" | "custom";
  autoWallpaperQuery: string;
  autoWallpaperMonitorId: string | null;
  autoWallpaperFitMode: FitMode;
  autoWallpaperPaused: boolean;
  blockedTerms: string[];
  globalNextWallpaperHotkey: boolean;
  autoWallpaperPerMonitor: boolean;
  autoWallpaperMonitorRules: MonitorAutoRule[];
  webdavUrl: string;
  webdavUsername: string;
  webdavPassword: string;
}

export interface MonitorAutoRule {
  monitorId: string;
  enabled: boolean;
  source: "toplist" | "bookmarks" | "custom";
  query: string;
  ratioMode: "auto" | "landscape" | "portrait" | "any";
  fitMode: FitMode;
}

export interface WebDavSyncResult {
  addedBookmarks: number;
  addedPresets: number;
  addedBlocked: number;
  totalBookmarks: number;
  totalPresets: number;
  totalBlocked: number;
  message: string;
}

export interface FilterPreset {
  id: string;
  name: string;
  filter: SearchFilter;
  createdAt: number;
}

export interface ReleaseUpdateInfo {
  currentVersion: string;
  latestVersion: string;
  hasUpdate: boolean;
  releaseUrl: string;
  releaseNotes: string;
  publishedAt: string;
}

export interface ConnectivityResult {
  success: boolean;
  latencyMs: number;
  message: string;
  proxyUsed: string;
}

export interface DownloadResult {
  path: string;
  fileName: string;
  skipped: boolean;
}

export interface UserSettingsDto {
  thumb_size: string;
  per_page: string | number;
  ai_art_filter: number;
}
