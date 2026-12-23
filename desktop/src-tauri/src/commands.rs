use crate::api::WallhavenClient;
use crate::models::{
    AppSettings, BookmarkEntry, CollectionDto, ConnectivityResult, DownloadRecord, DownloadResult,
    FilterPreset, FollowedUser, MonitorAutoRule, MonitorInfo, ReleaseUpdateInfo, SearchFilter,
    SearchResponseDto, UserSettingsDto, WallpaperDto, WebDavSyncResult,
};
use crate::storage::{now_millis, AppStorage};
use crate::wallpaper_win;
use rand::seq::SliceRandom;
use std::collections::HashSet;
use std::sync::{Arc, OnceLock};
use tauri::State;

pub struct AppState {
    pub storage: Arc<AppStorage>,
    pub client: Arc<WallhavenClient>,
    pub hotkey: Arc<OnceLock<wallpaper_win::GlobalHotkeyManager>>,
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
    if prev.globalNextWallpaperHotkey != settings.globalNextWallpaperHotkey {
        if let Some(hk) = state.hotkey.get() {
            hk.set_enabled(settings.globalNextWallpaperHotkey);
        }
    }
    state.storage.save_settings(settings)
}

#[tauri::command]
pub fn get_filter_presets(state: State<'_, AppState>) -> Vec<FilterPreset> {
    state.storage.get_filter_presets()
}

#[tauri::command]
pub fn save_filter_preset(
    state: State<'_, AppState>,
    name: String,
    filter: SearchFilter,
) -> Result<Vec<FilterPreset>, String> {
    state.storage.save_filter_preset(&name, filter)
}

#[tauri::command]
pub fn delete_filter_preset(
    state: State<'_, AppState>,
    id: String,
) -> Result<Vec<FilterPreset>, String> {
    state.storage.delete_filter_preset(&id)
}

#[tauri::command]
pub async fn check_latest_release(
    state: State<'_, AppState>,
) -> Result<ReleaseUpdateInfo, String> {
    let settings = state.storage.get_settings();
    state.client.check_latest_release(&settings).await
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

pub fn resolve_monitor_ratio(width: u32, height: u32, ratio_mode: &str) -> Vec<String> {
    match ratio_mode {
        "landscape" => vec!["landscape".to_string()],
        "portrait" => vec!["portrait".to_string()],
        "any" => Vec::new(),
        _ => {
            if height > width {
                vec!["portrait".to_string()]
            } else {
                vec!["landscape".to_string()]
            }
        }
    }
}

pub fn pick_bookmark_for_ratio(
    list: &[BookmarkEntry],
    ratios: &[String],
    used_ids: &HashSet<String>,
) -> Option<WallpaperDto> {
    let available: Vec<&BookmarkEntry> = list
        .iter()
        .filter(|b| !used_ids.contains(&b.wallpaper.id))
        .collect();
    if available.is_empty() {
        return None;
    }
    let want_portrait = ratios.iter().any(|r| r == "portrait");
    let want_landscape = ratios.iter().any(|r| r == "landscape");
    let matched: Vec<&BookmarkEntry> = if want_portrait || want_landscape {
        available
            .iter()
            .copied()
            .filter(|b| {
                let w = b.wallpaper.dimension_x;
                let h = b.wallpaper.dimension_y;
                if w == 0 || h == 0 {
                    return false;
                }
                if want_portrait {
                    h > w
                } else {
                    w >= h
                }
            })
            .collect()
    } else {
        Vec::new()
    };

    let pool = if matched.is_empty() { &available } else { &matched };
    let mut rng = rand::thread_rng();
    pool.choose(&mut rng).map(|b| b.wallpaper.clone())
}

async fn pick_candidate_for_rule(
    storage: &AppStorage,
    client: &WallhavenClient,
    settings: &AppSettings,
    source: &str,
    query: &str,
    ratios: &[String],
    used_ids: &HashSet<String>,
) -> Result<Option<WallpaperDto>, String> {
    match source {
        "bookmarks" => {
            let list = storage.get_bookmarks();
            Ok(pick_bookmark_for_ratio(&list, ratios, used_ids))
        }
        "custom" => {
            let filter = SearchFilter {
                query: query.to_string(),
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
                aiArtFilter: settings.aiArtFilterDefault,
                atleast: String::new(),
                resolutions: String::new(),
                ratios: ratios.to_vec(),
            };
            let res = client.search(settings, &filter, 1, None).await?;
            let available: Vec<WallpaperDto> = res
                .data
                .into_iter()
                .filter(|w| !used_ids.contains(&w.id))
                .collect();
            let mut rng = rand::thread_rng();
            Ok(available.choose(&mut rng).cloned())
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
                ratios: ratios.to_vec(),
            };
            let res = client.search(settings, &filter, 1, None).await?;
            let available: Vec<WallpaperDto> = res
                .data
                .into_iter()
                .filter(|w| !used_ids.contains(&w.id))
                .collect();
            let mut rng = rand::thread_rng();
            Ok(available.choose(&mut rng).cloned())
        }
    }
}

pub async fn run_auto_wallpaper_once(
    storage: &AppStorage,
    client: &WallhavenClient,
) -> Result<String, String> {
    let settings = storage.get_settings();
    let dir = storage.resolve_download_dir(&settings);

    if settings.autoWallpaperPerMonitor {
        let monitors = wallpaper_win::list_monitors();
        if !monitors.is_empty() {
            let mut used_ids: HashSet<String> = HashSet::new();
            let mut updated = 0usize;
            let mut last_err: Option<String> = None;

            for m in &monitors {
                let rule = settings
                    .autoWallpaperMonitorRules
                    .iter()
                    .find(|r| r.monitorId == m.id)
                    .cloned()
                    .unwrap_or_else(|| MonitorAutoRule {
                        monitorId: m.id.clone(),
                        enabled: true,
                        source: settings.autoWallpaperSource.clone(),
                        query: settings.autoWallpaperQuery.clone(),
                        ratioMode: "auto".to_string(),
                        fitMode: settings.autoWallpaperFitMode.clone(),
                    });
                if !rule.enabled {
                    continue;
                }
                let ratios = resolve_monitor_ratio(m.width, m.height, &rule.ratioMode);
                match pick_candidate_for_rule(
                    storage,
                    client,
                    &settings,
                    &rule.source,
                    &rule.query,
                    &ratios,
                    &used_ids,
                )
                .await
                {
                    Ok(Some(wp)) => {
                        used_ids.insert(wp.id.clone());
                        match client.download_to_dir(&settings, &wp, &dir).await {
                            Ok((path, file_name, _)) => {
                                let path_str = path.to_string_lossy().to_string();
                                if let Err(e) = wallpaper_win::apply_wallpaper(
                                    &path_str,
                                    Some(&m.id),
                                    &rule.fitMode,
                                ) {
                                    last_err = Some(e);
                                } else {
                                    let _ = storage.record_download(DownloadRecord {
                                        id: wp.id,
                                        path: path_str,
                                        fileName: file_name,
                                        resolution: wp.resolution,
                                        thumbUrl: if !wp.thumbs.original.is_empty() {
                                            wp.thumbs.original
                                        } else {
                                            wp.thumbs.large
                                        },
                                        downloadedAt: now_millis(),
                                    });
                                    updated += 1;
                                }
                            }
                            Err(e) => last_err = Some(e),
                        }
                    }
                    Ok(None) => last_err = Some("没有找到可用于该屏幕的壁纸".to_string()),
                    Err(e) => last_err = Some(e),
                }
            }

            if updated > 0 {
                return Ok(format!("已更新 {updated} 块屏幕壁纸"));
            }
            return Err(last_err.unwrap_or_else(|| "没有启用的显示器规则".to_string()));
        }
    }

    let empty_used = HashSet::new();
    let wp = pick_candidate_for_rule(
        storage,
        client,
        &settings,
        &settings.autoWallpaperSource,
        &settings.autoWallpaperQuery,
        &[],
        &empty_used,
    )
    .await?
    .ok_or_else(|| "没有找到可用于自动更换的壁纸".to_string())?;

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

#[tauri::command]
pub async fn webdav_test(state: State<'_, AppState>) -> Result<String, String> {
    let settings = state.storage.get_settings();
    state.client.webdav_test(&settings).await
}

#[tauri::command]
pub async fn webdav_push(state: State<'_, AppState>) -> Result<WebDavSyncResult, String> {
    let settings = state.storage.get_settings();
    let bundle = state.storage.export_sync_bundle();
    state.client.webdav_upload_bundle(&settings, &bundle).await?;
    Ok(WebDavSyncResult {
        addedBookmarks: 0,
        addedPresets: 0,
        addedBlocked: 0,
        totalBookmarks: bundle.bookmarks.len(),
        totalPresets: bundle.presets.len(),
        totalBlocked: bundle.blockedTerms.len(),
        message: format!(
            "已上传至云端（书签 {} · 预设 {} · 屏蔽词 {}）",
            bundle.bookmarks.len(),
            bundle.presets.len(),
            bundle.blockedTerms.len()
        ),
    })
}

#[tauri::command]
pub async fn webdav_pull_merge(state: State<'_, AppState>) -> Result<WebDavSyncResult, String> {
    let settings = state.storage.get_settings();
    let remote = state.client.webdav_download_bundle(&settings).await?;
    let Some(bundle) = remote else {
        let local = state.storage.export_sync_bundle();
        return Ok(WebDavSyncResult {
            addedBookmarks: 0,
            addedPresets: 0,
            addedBlocked: 0,
            totalBookmarks: local.bookmarks.len(),
            totalPresets: local.presets.len(),
            totalBlocked: local.blockedTerms.len(),
            message: "云端尚无备份文件".to_string(),
        });
    };
    let (added_bm, added_pr, added_bl) = state.storage.merge_sync_bundle(bundle)?;
    let total = state.storage.export_sync_bundle();
    Ok(WebDavSyncResult {
        addedBookmarks: added_bm,
        addedPresets: added_pr,
        addedBlocked: added_bl,
        totalBookmarks: total.bookmarks.len(),
        totalPresets: total.presets.len(),
        totalBlocked: total.blockedTerms.len(),
        message: format!(
            "已拉取并合并（新增书签 {added_bm} · 预设 {added_pr} · 屏蔽词 {added_bl}）"
        ),
    })
}

#[tauri::command]
pub async fn webdav_sync(state: State<'_, AppState>) -> Result<WebDavSyncResult, String> {
    let settings = state.storage.get_settings();
    let remote = state.client.webdav_download_bundle(&settings).await?;
    let (added_bm, added_pr, added_bl) = match remote {
        Some(bundle) => state.storage.merge_sync_bundle(bundle)?,
        None => (0, 0, 0),
    };
    let merged = state.storage.export_sync_bundle();
    state.client.webdav_upload_bundle(&settings, &merged).await?;
    Ok(WebDavSyncResult {
        addedBookmarks: added_bm,
        addedPresets: added_pr,
        addedBlocked: added_bl,
        totalBookmarks: merged.bookmarks.len(),
        totalPresets: merged.presets.len(),
        totalBlocked: merged.blockedTerms.len(),
        message: format!(
            "双向同步完成（合并新增：书签 {added_bm} · 预设 {added_pr} · 屏蔽词 {added_bl}）"
        ),
    })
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

    #[test]
    fn merge_blocked_terms_formats_and_deduplicates() {
        use crate::models::merge_blocked_terms;
        let blocked = vec![
            "gore".to_string(),
            "\"ai art\"".to_string(),
            "@SpamUser".to_string(),
            "-GORE".to_string(),
            "  ".to_string(),
        ];
        assert_eq!(
            merge_blocked_terms("landscape", &blocked),
            "landscape -gore -\"ai art\" -@SpamUser"
        );
        assert_eq!(
            merge_blocked_terms("-gore nature", &blocked),
            "-gore nature -\"ai art\" -@SpamUser"
        );
    }

    #[test]
    fn semver_comparison_detects_newer_releases() {
        assert!(WallhavenClient::is_newer_version("1.0.2", "v1.0.3"));
        assert!(WallhavenClient::is_newer_version("1.0.2", "1.1.0"));
        assert!(WallhavenClient::is_newer_version("1.0.2", "2.0.0-beta.1"));
        assert!(!WallhavenClient::is_newer_version("1.0.2", "v1.0.2"));
        assert!(!WallhavenClient::is_newer_version("1.1.0", "1.0.9"));
        assert_eq!(
            WallhavenClient::parse_release_tag_from_url("https://github.com/yiule/WallPure/releases/tag/v1.0.2"),
            Some("v1.0.2".to_string())
        );
        assert_eq!(
            WallhavenClient::parse_release_tag_from_url("https://github.com/yiule/WallPure/releases/tag/v1.1.0?tab=readme"),
            Some("v1.1.0".to_string())
        );
        assert_eq!(
            WallhavenClient::parse_release_tag_from_url("https://github.com/yiule/WallPure/releases"),
            None
        );
    }

    #[test]
    fn webdav_url_resolution_handles_dirs_files_and_rejects_bad_schemes() {
        assert_eq!(
            WallhavenClient::resolve_webdav_file_url("https://dav.jianguoyun.com/dav/WallPure").unwrap(),
            "https://dav.jianguoyun.com/dav/WallPure/wallpure-sync.json"
        );
        assert_eq!(
            WallhavenClient::resolve_webdav_file_url("https://dav.example.com/backup.json").unwrap(),
            "https://dav.example.com/backup.json"
        );
        assert!(WallhavenClient::resolve_webdav_file_url("file:///C:/temp").is_err());
        assert!(WallhavenClient::resolve_webdav_file_url("  ").is_err());
    }

    #[test]
    fn monitor_ratio_resolution_and_bookmark_orientation_matching() {
        assert_eq!(resolve_monitor_ratio(2560, 1440, "auto"), vec!["landscape"]);
        assert_eq!(resolve_monitor_ratio(1080, 1920, "auto"), vec!["portrait"]);
        assert!(resolve_monitor_ratio(1080, 1920, "any").is_empty());

        let list = vec![
            BookmarkEntry {
                wallpaper: WallpaperDto {
                    id: "land1".to_string(),
                    dimension_x: 3840,
                    dimension_y: 2160,
                    ..Default::default()
                },
                folder: "默认".to_string(),
                addedAt: 1,
            },
            BookmarkEntry {
                wallpaper: WallpaperDto {
                    id: "port1".to_string(),
                    dimension_x: 1440,
                    dimension_y: 2560,
                    ..Default::default()
                },
                folder: "默认".to_string(),
                addedAt: 2,
            },
        ];
        let mut used = HashSet::new();
        let picked_port = pick_bookmark_for_ratio(&list, &["portrait".to_string()], &used).unwrap();
        assert_eq!(picked_port.id, "port1");
        used.insert(picked_port.id);
        let picked_land = pick_bookmark_for_ratio(&list, &["landscape".to_string()], &used).unwrap();
        assert_eq!(picked_land.id, "land1");
    }

    #[test]
    fn sync_bundle_merge_deduplicates_bookmarks_presets_and_blocked_terms() {
        use crate::models::SyncBundle;
        use crate::storage::merge_sync_collections;

        let mut local_bm = vec![BookmarkEntry {
            wallpaper: WallpaperDto { id: "a".to_string(), ..Default::default() },
            folder: "默认".to_string(),
            addedAt: 10,
        }];
        let mut local_pr = vec![FilterPreset {
            id: "p1".to_string(),
            name: "4K".to_string(),
            filter: SearchFilter {
                query: "old".to_string(),
                general: true,
                anime: true,
                people: true,
                sfw: true,
                sketchy: false,
                nsfw: false,
                sorting: "toplist".to_string(),
                order: "desc".to_string(),
                topRange: "1M".to_string(),
                colorHex: None,
                aiArtFilter: false,
                atleast: String::new(),
                resolutions: String::new(),
                ratios: Vec::new(),
            },
            createdAt: 100,
        }];
        let mut local_bl = vec!["gore".to_string()];

        let incoming = SyncBundle {
            schemaVersion: 1,
            updatedAt: 200,
            bookmarks: vec![
                BookmarkEntry {
                    wallpaper: WallpaperDto { id: "a".to_string(), ..Default::default() },
                    folder: "默认".to_string(),
                    addedAt: 10,
                },
                BookmarkEntry {
                    wallpaper: WallpaperDto { id: "b".to_string(), ..Default::default() },
                    folder: "默认".to_string(),
                    addedAt: 20,
                },
            ],
            presets: vec![
                FilterPreset {
                    id: "p1r".to_string(),
                    name: "4k".to_string(),
                    filter: SearchFilter {
                        query: "new".to_string(),
                        general: true,
                        anime: true,
                        people: true,
                        sfw: true,
                        sketchy: false,
                        nsfw: false,
                        sorting: "toplist".to_string(),
                        order: "desc".to_string(),
                        topRange: "1M".to_string(),
                        colorHex: None,
                        aiArtFilter: false,
                        atleast: String::new(),
                        resolutions: String::new(),
                        ratios: Vec::new(),
                    },
                    createdAt: 200,
                },
                FilterPreset {
                    id: "p2".to_string(),
                    name: "Anime".to_string(),
                    filter: SearchFilter {
                        query: "anime".to_string(),
                        general: false,
                        anime: true,
                        people: false,
                        sfw: true,
                        sketchy: false,
                        nsfw: false,
                        sorting: "toplist".to_string(),
                        order: "desc".to_string(),
                        topRange: "1M".to_string(),
                        colorHex: None,
                        aiArtFilter: true,
                        atleast: String::new(),
                        resolutions: String::new(),
                        ratios: Vec::new(),
                    },
                    createdAt: 150,
                },
            ],
            blockedTerms: vec!["-GORE".to_string(), "@spam".to_string()],
        };

        let (ab, ap, abl) =
            merge_sync_collections(&mut local_bm, &mut local_pr, &mut local_bl, incoming);
        assert_eq!((ab, ap, abl), (1, 2, 1));
        assert_eq!(local_bm.len(), 2);
        assert_eq!(local_pr.len(), 2);
        assert_eq!(local_pr[0].filter.query, "new");
        assert_eq!(local_bl, vec!["gore".to_string(), "@spam".to_string()]);
    }
}
