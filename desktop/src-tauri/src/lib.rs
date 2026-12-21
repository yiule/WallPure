mod api;
mod commands;
mod models;
mod storage;
mod wallpaper_win;

use api::WallhavenClient;
use commands::AppState;
use std::sync::Arc;
use std::time::{Duration, Instant};
use storage::AppStorage;
use tauri::{
    menu::{Menu, MenuItem, PredefinedMenuItem},
    tray::{MouseButton, MouseButtonState, TrayIconBuilder, TrayIconEvent},
    Manager, WindowEvent,
};

#[cfg_attr(mobile, tauri::mobile_entry_point)]
pub fn run() {
    let storage = Arc::new(AppStorage::new());
    let client = Arc::new(WallhavenClient::new());

    let scheduler_storage = storage.clone();
    let scheduler_client = client.clone();

    tauri::Builder::default()
        .plugin(tauri_plugin_dialog::init())
        .plugin(tauri_plugin_opener::init())
        .manage(AppState {
            storage: storage.clone(),
            client: client.clone(),
        })
        .setup(move |app| {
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
            commands::import_bookmarks_json,
            commands::get_downloads,
            commands::get_search_history,
            commands::add_search_history,
            commands::remove_search_history,
            commands::clear_search_history,
            commands::get_followed_users,
            commands::add_followed_user,
            commands::remove_followed_user,
            commands::trigger_auto_wallpaper_now,
        ])
        .run(tauri::generate_context!())
        .expect("error while running WallPure desktop application");
}
