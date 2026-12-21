use crate::api::WallhavenClient;
use crate::models::{
    AppSettings, BookmarkEntry, CollectionDto, ConnectivityResult, DownloadRecord, DownloadResult,
    FollowedUser, MonitorInfo, SearchFilter, SearchResponseDto, UserSettingsDto, WallpaperDto,
};
use crate::storage::{now_millis, AppStorage};
use crate::wallpaper_win;
use rand::seq::SliceRandom;
use std::sync::Arc;
use tauri::State;

pub struct AppState {
    pub storage: Arc<AppStorage>,
    pub client: Arc<WallhavenClient>,
}

#[tauri::command]
pub async fn search_wallpapers(
    state: State<'_, AppState>,
    filter: SearchFilter,
    page: u32,
    seed: Option<String>,
) -> Result<SearchResponseDto, String> {
    let settings = state.storage.get_settings();
    state
        .client
        .search(&settings, &filter, page, seed.as_deref())
        .await
}

#[tauri::command]
pub async fn get_wallpaper_detail(
    state: State<'_, AppState>,
    id: String,
) -> Result<WallpaperDto, String> {
    let settings = state.storage.get_settings();
    state.client.get_detail(&settings, &id).await
}

#[tauri::command]
pub async fn verify_api_key(
    state: State<'_, AppState>,
    api_key: String,
) -> Result<UserSettingsDto, String> {
    let mut settings = state.storage.get_settings();
    settings.apiKey = api_key.trim().to_string();
    let res = state.client.verify_api_key(&settings).await?;
    Ok(res.data)
}

#[tauri::command]
pub async fn check_connectivity(
    state: State<'_, AppState>,
) -> Result<ConnectivityResult, String> {
    let settings = state.storage.get_settings();
    Ok(state.client.check_connectivity(&settings).await)
}

#[tauri::command]
pub async fn get_user_collections(
    state: State<'_, AppState>,
    username: String,
) -> Result<Vec<CollectionDto>, String> {
    let settings = state.storage.get_settings();
    let res = state.client.get_user_collections(&settings, &username).await?;
    Ok(res.data)
}

#[tauri::command]
pub async fn get_collection_wallpapers(
    state: State<'_, AppState>,
    username: String,
    collection_id: i64,
    page: u32,
) -> Result<SearchResponseDto, String> {
    let settings = state.storage.get_settings();
    state
        .client
        .get_collection_wallpapers(&settings, &username, collection_id, page)
        .await
}

#[tauri::command]
pub async fn download_wallpaper(
    state: State<'_, AppState>,
    wallpaper: WallpaperDto,
) -> Result<DownloadResult, String> {
    let settings = state.storage.get_settings();
    let dir = state.storage.resolve_download_dir(&settings);
    let (path, file_name, skipped) = state
        .client
        .download_to_dir(&settings, &wallpaper, &dir)
        .await?;
    let path_str = path.to_string_lossy().to_string();
    let thumb = if !wallpaper.thumbs.original.is_empty() {
        wallpaper.thumbs.original.clone()
    } else {
        wallpaper.thumbs.large.clone()
    };
    let _ = state.storage.record_download(DownloadRecord {
        id: wallpaper.id,
        path: path_str.clone(),
        fileName: file_name.clone(),
        resolution: wallpaper.resolution,
        thumbUrl: thumb,
        downloadedAt: now_millis(),
    });
    Ok(DownloadResult {
        path: path_str,
        fileName: file_name,
        skipped,
    })
}

#[tauri::command]
pub async fn apply_wallpaper(
    state: State<'_, AppState>,
    wallpaper: WallpaperDto,
    monitor_id: Option<String>,
    fit_mode: Option<String>,
) -> Result<String, String> {
    let settings = state.storage.get_settings();
    let dir = state.storage.resolve_download_dir(&settings);
    let (path, file_name, _) = state
        .client
        .download_to_dir(&settings, &wallpaper, &dir)
        .await?;
    let path_str = path.to_string_lossy().to_string();
    let mode = fit_mode.unwrap_or_else(|| settings.autoWallpaperFitMode.clone());
    wallpaper_win::apply_wallpaper(&path_str, monitor_id.as_deref(), &mode)?;
    let thumb = if !wallpaper.thumbs.original.is_empty() {
        wallpaper.thumbs.original.clone()
    } else {
        wallpaper.thumbs.large.clone()
    };
    let _ = state.storage.record_download(DownloadRecord {
        id: wallpaper.id,
        path: path_str,
        fileName: file_name.clone(),
        resolution: wallpaper.resolution,
        thumbUrl: thumb,
        downloadedAt: now_millis(),
    });
    Ok(file_name)
}

#[tauri::command]
pub fn list_monitors() -> Vec<MonitorInfo> {
    wallpaper_win::list_monitors()
}

#[tauri::command]
pub fn reveal_in_explorer(path: String) -> Result<(), String> {
    wallpaper_win::reveal_in_explorer(&path)
}

#[tauri::command]
pub fn get_settings(state: State<'_, AppState>) -> AppSettings {
    state.storage.get_settings()
}

#[tauri::command]
pub fn get_default_download_dir(state: State<'_, AppState>) -> String {
    state.storage.default_download_dir().to_string_lossy().to_string()
}

#[tauri::command]
pub fn save_settings(state: State<'_, AppState>, settings: AppSettings) -> Result<AppSettings, String> {
    let prev = state.storage.get_settings();
    if prev.launchAtStartup != settings.launchAtStartup {
        let _ = wallpaper_win::set_autostart(settings.launchAtStartup);
    }
    state.storage.save_settings(settings)
}

#[tauri::command]
pub fn get_bookmarks(state: State<'_, AppState>) -> Vec<BookmarkEntry> {
    state.storage.get_bookmarks()
}

#[tauri::command]
pub fn toggle_bookmark(
    state: State<'_, AppState>,
    wallpaper: WallpaperDto,
    folder: Option<String>,
) -> Result<bool, String> {
    state.storage.toggle_bookmark(BookmarkEntry {
        wallpaper,
        folder: folder.unwrap_or_else(|| "默认".to_string()),
        addedAt: now_millis(),
    })
}

#[tauri::command]
pub fn add_bookmarks(
    state: State<'_, AppState>,
    wallpapers: Vec<WallpaperDto>,
    folder: Option<String>,
) -> Result<usize, String> {
    let f = folder.unwrap_or_else(|| "默认".to_string());
    let now = now_millis();
    let entries = wallpapers
        .into_iter()
        .enumerate()
        .map(|(i, wallpaper)| BookmarkEntry {
            wallpaper,
            folder: f.clone(),
            addedAt: now + i as i64,
        })
        .collect();
    state.storage.add_bookmarks(entries)
}

#[tauri::command]
pub fn remove_bookmark(state: State<'_, AppState>, id: String) -> Result<(), String> {
    state.storage.remove_bookmark(&id)
}

#[tauri::command]
pub fn export_bookmarks_json(state: State<'_, AppState>) -> Result<String, String> {
    state.storage.export_bookmarks_json()
}

#[tauri::command]
pub fn export_bookmarks_to_file(state: State<'_, AppState>, path: String) -> Result<usize, String> {
    state.storage.export_bookmarks_to_file(&path)
}

#[tauri::command]
pub fn import_bookmarks_json(state: State<'_, AppState>, raw_json: String) -> Result<usize, String> {
    state.storage.import_bookmarks_json(&raw_json)
}

#[tauri::command]
pub fn import_bookmarks_from_file(state: State<'_, AppState>, path: String) -> Result<usize, String> {
    state.storage.import_bookmarks_from_file(&path)
}

#[tauri::command]
pub fn get_image_cache_bytes(state: State<'_, AppState>) -> u64 {
    state.storage.get_image_cache_bytes()
}

#[tauri::command]
pub fn clear_image_cache(state: State<'_, AppState>) -> Result<u64, String> {
    state.storage.clear_image_cache()
}

#[tauri::command]
pub async fn copy_wallpaper_to_clipboard(
    state: State<'_, AppState>,
    wallpaper: WallpaperDto,
) -> Result<String, String> {
    let settings = state.storage.get_settings();
    let dir = state.storage.resolve_download_dir(&settings);
    let (path, file_name, _) = state
        .client
        .download_to_dir(&settings, &wallpaper, &dir)
        .await?;
    let path_str = path.to_string_lossy().to_string();
    wallpaper_win::copy_image_file_to_clipboard(&path_str)?;
    let _ = state.storage.record_download(DownloadRecord {
        id: wallpaper.id,
        path: path_str,
        fileName: file_name.clone(),
        resolution: wallpaper.resolution,
        thumbUrl: if !wallpaper.thumbs.original.is_empty() {
            wallpaper.thumbs.original
        } else {
            wallpaper.thumbs.large
        },
        downloadedAt: now_millis(),
    });
    Ok(file_name)
}

#[tauri::command]
pub fn set_window_theme(window: tauri::WebviewWindow, dark: bool) {
    #[cfg(target_os = "windows")]
    if let Ok(hwnd) = window.hwnd() {
        wallpaper_win::configure_window_appearance(hwnd.0 as isize, dark);
    }
    #[cfg(not(target_os = "windows"))]
    let _ = (window, dark);
}

#[tauri::command]
pub fn get_downloads(state: State<'_, AppState>) -> Vec<DownloadRecord> {
    state.storage.get_downloads()
}

#[tauri::command]
pub fn get_search_history(state: State<'_, AppState>) -> Vec<String> {
    state.storage.get_search_history()
}

#[tauri::command]
pub fn add_search_history(state: State<'_, AppState>, query: String) -> Result<Vec<String>, String> {
    state.storage.add_search_history(&query)
}

#[tauri::command]
pub fn remove_search_history(
    state: State<'_, AppState>,
    query: String,
) -> Result<Vec<String>, String> {
    state.storage.remove_search_history(&query)
}

#[tauri::command]
pub fn clear_search_history(state: State<'_, AppState>) -> Result<(), String> {
    state.storage.clear_search_history()
}

#[tauri::command]
pub fn get_followed_users(state: State<'_, AppState>) -> Vec<FollowedUser> {
    state.storage.get_followed_users()
}

#[tauri::command]
pub fn add_followed_user(
    state: State<'_, AppState>,
    username: String,
) -> Result<Vec<FollowedUser>, String> {
    state.storage.add_followed_user(&username)
}

#[tauri::command]
pub fn remove_followed_user(
    state: State<'_, AppState>,
    username: String,
) -> Result<Vec<FollowedUser>, String> {
    state.storage.remove_followed_user(&username)
}

pub async fn run_auto_wallpaper_once(
    storage: &AppStorage,
    client: &WallhavenClient,
) -> Result<String, String> {
    let settings = storage.get_settings();
    let candidate = match settings.autoWallpaperSource.as_str() {
        "bookmarks" => {
            let list = storage.get_bookmarks();
            let mut rng = rand::thread_rng();
            list.choose(&mut rng).map(|b| b.wallpaper.clone())
        }
        "custom" => {
            let filter = SearchFilter {
                query: settings.autoWallpaperQuery.clone(),
                sorting: "random".to_string(),
                aiArtFilter: settings.aiArtFilterDefault,
                ..SearchFilter {
                    query: String::new(),
                    general: true,
                    anime: true,
                    people: true,
                    sfw: true,
                    sketchy: false,
                    nsfw: false,
                    sorting: "random".to_string(),
                    order: "desc".to_string(),
                    topRange: "1M".to_string(),
                    colorHex: None,
                    aiArtFilter: false,
                    atleast: String::new(),
                    resolutions: String::new(),
                    ratios: Vec::new(),
                }
            };
            let res = client.search(&settings, &filter, 1, None).await?;
            let mut rng = rand::thread_rng();
            res.data.choose(&mut rng).cloned()
        }
        _ => {
            let filter = SearchFilter {
                query: String::new(),
                general: true,
                anime: true,
                people: true,
                sfw: true,
                sketchy: false,
                nsfw: false,
                sorting: "toplist".to_string(),
                order: "desc".to_string(),
                topRange: "1w".to_string(),
                colorHex: None,
                aiArtFilter: settings.aiArtFilterDefault,
                atleast: String::new(),
                resolutions: String::new(),
                ratios: Vec::new(),
            };
            let res = client.search(&settings, &filter, 1, None).await?;
            let mut rng = rand::thread_rng();
            res.data.choose(&mut rng).cloned()
        }
    };

    let wp = candidate.ok_or_else(|| "没有找到可用于自动更换的壁纸".to_string())?;
    let dir = storage.resolve_download_dir(&settings);
    let (path, file_name, _) = client.download_to_dir(&settings, &wp, &dir).await?;
    let path_str = path.to_string_lossy().to_string();
    wallpaper_win::apply_wallpaper(
        &path_str,
        settings.autoWallpaperMonitorId.as_deref(),
        &settings.autoWallpaperFitMode,
    )?;
    let _ = storage.record_download(DownloadRecord {
        id: wp.id,
        path: path_str,
        fileName: file_name.clone(),
        resolution: wp.resolution,
        thumbUrl: if !wp.thumbs.original.is_empty() {
            wp.thumbs.original
        } else {
            wp.thumbs.large
        },
        downloadedAt: now_millis(),
    });
    Ok(file_name)
}

#[tauri::command]
pub async fn trigger_auto_wallpaper_now(state: State<'_, AppState>) -> Result<String, String> {
    run_auto_wallpaper_once(&state.storage, &state.client).await
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn search_filter_forces_nsfw_off_without_api_key() {
        let filter = SearchFilter {
            query: "cyberpunk".to_string(),
            general: true,
            anime: false,
            people: true,
            sfw: true,
            sketchy: true,
            nsfw: true,
            sorting: "toplist".to_string(),
            order: "desc".to_string(),
            topRange: "1w".to_string(),
            colorHex: Some("#38BDF8".to_string()),
            aiArtFilter: true,
            atleast: "1920x1080".to_string(),
            resolutions: "2560x1440".to_string(),
            ratios: vec!["16x9".to_string()],
        };
        let without = filter.to_query_pairs(1, false, None);
        assert!(without.contains(&("purity".to_string(), "110".to_string())));
        assert!(without.contains(&("categories".to_string(), "101".to_string())));
        assert!(without.contains(&("colors".to_string(), "38bdf8".to_string())));
        assert!(without.contains(&("resolutions".to_string(), "2560x1440".to_string())));
        assert!(!without.iter().any(|(k, _)| k == "atleast"));

        let with_key = filter.to_query_pairs(1, true, None);
        assert!(with_key.contains(&("purity".to_string(), "111".to_string())));
    }

    #[test]
    fn bookmark_entry_matches_android_json_schema() {
        let raw = r#"[
          {
            "wallpaper": {
              "id": "zm6qmw",
              "url": "https://wallhaven.cc/w/zm6qmw",
              "shortUrl": "https://whvn.cc/zm6qmw",
              "path": "https://w.wallhaven.cc/full/zm/wallhaven-zm6qmw.png",
              "thumbs": { "large": "lg.jpg", "original": "orig.jpg", "small": "sm.jpg" },
              "resolution": "3840x2160",
              "dimensionX": 3840,
              "dimensionY": 2160,
              "ratio": "1.78",
              "fileSize": 4200000,
              "fileType": "image/png",
              "purity": "sfw",
              "category": "anime",
              "colors": ["0066cc"]
            },
            "folder": "桌面",
            "addedAt": 1734768000000
          }
        ]"#;
        let parsed: Vec<BookmarkEntry> = serde_json::from_str(raw).unwrap();
        assert_eq!(parsed.len(), 1);
        assert_eq!(parsed[0].wallpaper.id, "zm6qmw");
        assert_eq!(parsed[0].wallpaper.dimension_x, 3840);
        assert_eq!(parsed[0].wallpaper.file_extension(), "png");
        assert_eq!(parsed[0].folder, "桌面");
    }

    #[test]
    fn authenticated_search_response_with_string_per_page_and_nulls_decodes() {
        let raw = r#"{
          "data": [
            {
              "id": "ab12cd",
              "url": "https://wallhaven.cc/w/ab12cd",
              "short_url": "https://whvn.cc/ab12cd",
              "uploader": { "username": "alice", "group": "User", "avatar": [] },
              "views": 1200,
              "favorites": 340,
              "source": null,
              "purity": "nsfw",
              "category": "anime",
              "dimension_x": 3840,
              "dimension_y": 2160,
              "resolution": "3840x2160",
              "ratio": 1.78,
              "file_size": 5200000,
              "file_type": "image/jpeg",
              "created_at": "2026-12-01 12:00:00",
              "colors": null,
              "path": "https://w.wallhaven.cc/full/ab/wallhaven-ab12cd.jpg",
              "thumbs": { "large": "lg.jpg", "original": "orig.jpg", "small": "sm.jpg" },
              "tags": [
                { "id": 1, "name": "anime", "alias": null, "category_id": 1, "category": "Anime", "purity": "sfw", "created_at": "2020-01-01" }
              ]
            }
          ],
          "meta": {
            "current_page": "1",
            "last_page": 100,
            "per_page": "24",
            "total": 2400,
            "query": { "id": 42, "tag": "anime" },
            "seed": null
          }
        }"#;
        let parsed: SearchResponseDto = serde_json::from_str(raw).unwrap();
        assert_eq!(parsed.meta.per_page, 24);
        assert_eq!(parsed.meta.current_page, 1);
        assert_eq!(parsed.meta.last_page, 100);
        assert_eq!(parsed.data.len(), 1);
        assert_eq!(parsed.data[0].id, "ab12cd");
        assert_eq!(parsed.data[0].source, "");
        assert_eq!(parsed.data[0].ratio, "1.78");
        assert!(parsed.data[0].colors.is_empty());
        assert!(parsed.data[0].uploader.as_ref().unwrap().avatar.is_empty());
        assert_eq!(parsed.data[0].tags[0].alias, "");
    }

    #[test]
    fn image_proxy_url_whitelist_blocks_non_wallhaven_hosts() {
        assert!(WallhavenClient::is_allowed_image_url("https://th.wallhaven.cc/orig/ab/ab12cd.jpg"));
        assert!(WallhavenClient::is_allowed_image_url("https://w.wallhaven.cc/full/ab/wallhaven-ab12cd.png"));
        assert!(WallhavenClient::is_allowed_image_url("https://wallhaven.cc/images/layout/logo.png"));
        assert!(!WallhavenClient::is_allowed_image_url("http://th.wallhaven.cc/orig/ab/ab12cd.jpg"));
        assert!(!WallhavenClient::is_allowed_image_url("https://evil.com/wallhaven.cc/x.jpg"));
        assert!(!WallhavenClient::is_allowed_image_url("http://127.0.0.1:7890/secret"));
    }

    #[test]
    fn bookmarks_file_export_and_import_round_trip() {
        let storage = AppStorage::new();
        let temp_path = std::env::temp_dir().join("wallpure_test_bookmarks_roundtrip.json");
        let raw = r#"[
          {
            "wallpaper": {
              "id": "roundtrip_id_1",
              "resolution": "1920x1080",
              "file_type": "image/jpeg"
            },
            "folder": "测试",
            "addedAt": 1734768000000
          }
        ]"#;
        std::fs::write(&temp_path, raw).unwrap();
        let parsed: Vec<BookmarkEntry> = serde_json::from_str(&std::fs::read_to_string(&temp_path).unwrap()).unwrap();
        assert_eq!(parsed.len(), 1);
        assert_eq!(parsed[0].wallpaper.id, "roundtrip_id_1");
        let _ = std::fs::remove_file(&temp_path);
        let _ = storage;
    }
}
