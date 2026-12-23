mod api;
mod commands;
mod models;
mod storage;
mod wallpaper_win;

use api::WallhavenClient;
use commands::AppState;
use std::sync::{Arc, OnceLock};
use std::time::{Duration, Instant};
use storage::AppStorage;
use tauri::{
    http::{header, Response, StatusCode},
    menu::{Menu, MenuItem, PredefinedMenuItem},
    tray::{MouseButton, MouseButtonState, TrayIconBuilder, TrayIconEvent},
    Manager, WindowEvent,
};
use url::Url;

fn build_error_response(status: StatusCode, msg: String) -> Response<Vec<u8>> {
    Response::builder()
        .status(status)
        .header(header::CONTENT_TYPE, "text/plain; charset=utf-8")
        .header(header::ACCESS_CONTROL_ALLOW_ORIGIN, "*")
        .body(msg.into_bytes())
        .unwrap_or_else(|_| Response::new(Vec::new()))
}

#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
    let storage = Arc::new(AppStorage::new());
    let client = Arc::new(WallhavenClient::new());

    let protocol_storage = storage.clone();
    let protocol_client = client.clone();

    let scheduler_storage = storage.clone();
    let scheduler_client = client.clone();

    let hotkey_storage = storage.clone();
    let hotkey_client = client.clone();
    let hotkey: Arc<OnceLock<wallpaper_win::GlobalHotkeyManager>> = Arc::new(OnceLock::new());
    let setup_hotkey = hotkey.clone();

    tauri::Builder::default()
        .plugin(tauri_plugin_single_instance::init(|app, _args, _cwd| {
            if let Some(w) = app.get_webview_window("main") {
                let _ = w.show();
                let _ = w.unminimize();
                let _ = w.set_focus();
            }
        }))
        .plugin(tauri_plugin_dialog::init())
        .plugin(tauri_plugin_opener::init())
        .register_asynchronous_uri_scheme_protocol("wallimg", move |_ctx, request, responder| {
            let uri_str = request.uri().to_string();
            let target_url = Url::parse(&uri_str)
                .ok()
                .and_then(|u| u.query_pairs().find(|(k, _)| k == "url").map(|(_, v)| v.into_owned()));

            let Some(image_url) = target_url.filter(|s| !s.is_empty()) else {
                responder.respond(build_error_response(
                    StatusCode::BAD_REQUEST,
                    "missing url query parameter".to_string(),
                ));
                return;
            };

            let s = protocol_storage.clone();
            let c = protocol_client.clone();
            tauri::async_runtime::spawn(async move {
                let settings = s.get_settings();
                let cache_dir = s.image_cache_dir();
                match c.fetch_image_cached(&settings, &cache_dir, &image_url).await {
                    Ok((bytes, mime)) => {
                        let resp = Response::builder()
                            .status(StatusCode::OK)
                            .header(header::CONTENT_TYPE, mime)
                            .header(header::CACHE_CONTROL, "public, max-age=86400")
                            .header(header::ACCESS_CONTROL_ALLOW_ORIGIN, "*")
                            .body(bytes)
                            .unwrap_or_else(|_| build_error_response(StatusCode::INTERNAL_SERVER_ERROR, "response error".to_string()));
                        responder.respond(resp);
                    }
                    Err(err) => {
                        responder.respond(build_error_response(StatusCode::BAD_GATEWAY, err));
                    }
                }
            });
        })
        .manage(AppState {
            storage: storage.clone(),
            client: client.clone(),
            hotkey: hotkey.clone(),
        })
        .setup(move |app| {
            // Start global hotkey only inside main instance setup (after single-instance check)
            let initial_hotkey = storage.get_settings().globalNextWallpaperHotkey;
            let _ = setup_hotkey.set(wallpaper_win::GlobalHotkeyManager::start(
                initial_hotkey,
                Arc::new(move || {
                    let s = hotkey_storage.clone();
                    let c = hotkey_client.clone();
                    tauri::async_runtime::spawn(async move {
                        let _ = commands::run_auto_wallpaper_once(&s, &c).await;
                    });
                }),
            ));

            // Apply DWM dark frame & Windows 11 rounded corners
            #[cfg(target_os = "windows")]
            if let Some(win) = app.get_webview_window("main") {
                if let Ok(hwnd) = win.hwnd() {
                    let is_dark = storage.get_settings().themeMode != "light";
                    wallpaper_win::configure_window_appearance(hwnd.0 as isize, is_dark);
                }
            }

            // System tray menu
            let show_i = MenuItem::with_id(app, "show", "显示主窗口", true, None::<&str>)?;
            let next_i = MenuItem::with_id(app, "next", "立即换一张壁纸", true, None::<&str>)?;
            let pause_i = MenuItem::with_id(app, "toggle_pause", "暂停 / 恢复自动换图", true, None::<&str>)?;
            let sep = PredefinedMenuItem::separator(app)?;
            let quit_i = MenuItem::with_id(app, "quit", "退出 WallPure", true, None::<&str>)?;
            let menu = Menu::with_items(app, &[&show_i, &next_i, &pause_i, &sep, &quit_i])?;

            let tray_storage = storage.clone();
            let tray_client = client.clone();

            let mut tray_builder = TrayIconBuilder::new()
                .menu(&menu)
                .tooltip("WallPure")
                .on_menu_event(move |app_handle, event| match event.id.as_ref() {
                    "show" => {
                        if let Some(w) = app_handle.get_webview_window("main") {
                            let _ = w.show();
                            let _ = w.unminimize();
                            let _ = w.set_focus();
                        }
                    }
                    "next" => {
                        let s = tray_storage.clone();
                        let c = tray_client.clone();
                        tauri::async_runtime::spawn(async move {
                            let _ = commands::run_auto_wallpaper_once(&s, &c).await;
                        });
                    }
                    "toggle_pause" => {
                        let mut cur = tray_storage.get_settings();
                        cur.autoWallpaperPaused = !cur.autoWallpaperPaused;
                        let _ = tray_storage.save_settings(cur);
                    }
                    "quit" => {
                        app_handle.exit(0);
                    }
                    _ => {}
                })
                .on_tray_icon_event(|tray, event| {
                    if let TrayIconEvent::Click {
                        button: MouseButton::Left,
                        button_state: MouseButtonState::Up,
                        ..
                    } = event
                    {
                        if let Some(w) = tray.app_handle().get_webview_window("main") {
                            let _ = w.show();
                            let _ = w.unminimize();
                            let _ = w.set_focus();
                        }
                    }
                });

            if let Some(icon) = app.default_window_icon().cloned() {
                tray_builder = tray_builder.icon(icon);
            }
            let _ = tray_builder.build(app);

            // Background auto-wallpaper rotation loop
            tauri::async_runtime::spawn(async move {
                let mut last_run = Instant::now();
                loop {
                    tokio::time::sleep(Duration::from_secs(30)).await;
                    let s = scheduler_storage.get_settings();
                    if !s.autoWallpaperEnabled || s.autoWallpaperPaused {
                        continue;
                    }
                    let interval = Duration::from_secs((s.autoWallpaperIntervalMinutes.max(1) as u64) * 60);
                    if last_run.elapsed() >= interval {
                        last_run = Instant::now();
                        let _ = commands::run_auto_wallpaper_once(&scheduler_storage, &scheduler_client).await;
                    }
                }
            });

            Ok(())
        })
        .on_window_event(|window, event| {
            if let WindowEvent::CloseRequested { api, .. } = event {
                let state = window.app_handle().state::<AppState>();
                if state.storage.get_settings().closeToTray {
                    api.prevent_close();
                    let _ = window.hide();
                }
            }
        })
        .invoke_handler(tauri::generate_handler![
            commands::search_wallpapers,
            commands::get_wallpaper_detail,
            commands::verify_api_key,
            commands::check_connectivity,
            commands::get_user_collections,
            commands::get_collection_wallpapers,
            commands::download_wallpaper,
            commands::apply_wallpaper,
            commands::list_monitors,
            commands::reveal_in_explorer,
            commands::get_settings,
            commands::get_default_download_dir,
            commands::save_settings,
            commands::get_bookmarks,
            commands::toggle_bookmark,
            commands::add_bookmarks,
            commands::remove_bookmark,
            commands::export_bookmarks_json,
            commands::export_bookmarks_to_file,
            commands::import_bookmarks_json,
            commands::import_bookmarks_from_file,
            commands::get_image_cache_bytes,
            commands::clear_image_cache,
            commands::copy_wallpaper_to_clipboard,
            commands::set_window_theme,
            commands::get_downloads,
            commands::get_search_history,
            commands::add_search_history,
            commands::remove_search_history,
            commands::clear_search_history,
            commands::get_followed_users,
            commands::add_followed_user,
            commands::remove_followed_user,
            commands::trigger_auto_wallpaper_now,
            commands::get_filter_presets,
            commands::save_filter_preset,
            commands::delete_filter_preset,
            commands::check_latest_release,
            commands::webdav_test,
            commands::webdav_push,
            commands::webdav_pull_merge,
            commands::webdav_sync,
        ])
        .run(tauri::generate_context!())
        .expect("error while running WallPure desktop application");
}
