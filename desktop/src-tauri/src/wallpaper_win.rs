use crate::models::MonitorInfo;

#[cfg(target_os = "windows")]
mod imp {
    use super::MonitorInfo;
    use std::ffi::OsStr;
    use std::os::windows::ffi::OsStrExt;
    use std::process::Command;
    use std::sync::{mpsc, Arc};
    use std::time::{Duration, Instant};
    use windows::core::{PCWSTR, PWSTR};
    use windows::Win32::Foundation::{BOOL, GlobalFree, HANDLE, HGLOBAL, HWND, LPARAM, RECT, WPARAM};
    use windows::Win32::Graphics::Dwm::{
        DwmSetWindowAttribute, DWMWINDOWATTRIBUTE, DWMWA_USE_IMMERSIVE_DARK_MODE,
        DWMWA_WINDOW_CORNER_PREFERENCE,
    };
    use windows::Win32::Graphics::Gdi::{
        EnumDisplayMonitors, GetMonitorInfoW, HDC, HMONITOR, MONITORINFOEXW,
    };
    use windows::Win32::System::Com::{
        CoCreateInstance, CoInitializeEx, CoTaskMemFree, CoUninitialize, CLSCTX_ALL,
        COINIT_APARTMENTTHREADED,
    };
    use windows::Win32::System::DataExchange::{
        CloseClipboard, EmptyClipboard, OpenClipboard, SetClipboardData,
    };
    use windows::Win32::System::Memory::{GlobalAlloc, GlobalLock, GlobalUnlock, GMEM_MOVEABLE};
    use windows::Win32::System::Registry::{
        RegCloseKey, RegDeleteValueW, RegOpenKeyExW, RegQueryValueExW, RegSetValueExW, HKEY,
        HKEY_CURRENT_USER, KEY_READ, KEY_SET_VALUE, REG_DWORD, REG_SZ, REG_VALUE_TYPE,
    };
    use windows::Win32::System::Threading::GetCurrentThreadId;
    use windows::Win32::UI::Input::KeyboardAndMouse::{
        RegisterHotKey, UnregisterHotKey, MOD_ALT, MOD_CONTROL, MOD_NOREPEAT,
    };
    use windows::Win32::UI::Shell::{
        DesktopWallpaper, IDesktopWallpaper, DESKTOP_WALLPAPER_POSITION, DROPFILES, DWPOS_CENTER,
        DWPOS_FILL, DWPOS_FIT, DWPOS_SPAN,
    };
    use windows::Win32::UI::WindowsAndMessaging::{
        GetMessageW, PeekMessageW, PostThreadMessageW, SystemParametersInfoW, MSG, PM_NOREMOVE,
        SPIF_SENDCHANGE, SPIF_UPDATEINIFILE, SPI_SETDESKWALLPAPER, WM_APP, WM_HOTKEY, WM_QUIT,
    };

    const HOTKEY_ID: i32 = 1;
    const VK_N: u32 = 0x4E;
    const WM_APP_SET_HOTKEY: u32 = WM_APP + 1;

    pub struct GlobalHotkeyManager {
        thread_id: u32,
    }

    impl GlobalHotkeyManager {
        pub fn start(initial_enabled: bool, on_trigger: Arc<dyn Fn() + Send + Sync>) -> Self {
            let (tx, rx) = mpsc::sync_channel::<u32>(1);

            std::thread::spawn(move || unsafe {
                let mut msg = MSG::default();
                // Ensure the thread message queue exists before returning thread_id
                let _ = PeekMessageW(&mut msg, HWND::default(), 0, 0, PM_NOREMOVE);
                let tid = GetCurrentThreadId();
                let mut registered = false;

                if initial_enabled {
                    registered = RegisterHotKey(
                        HWND::default(),
                        HOTKEY_ID,
                        MOD_CONTROL | MOD_ALT | MOD_NOREPEAT,
                        VK_N,
                    )
                    .is_ok();
                }
                let _ = tx.send(tid);

                let mut last_fire = Instant::now() - Duration::from_secs(10);
                while GetMessageW(&mut msg, HWND::default(), 0, 0).as_bool() {
                    if msg.message == WM_HOTKEY && msg.wParam.0 == HOTKEY_ID as usize {
                        if last_fire.elapsed() >= Duration::from_secs(2) {
                            last_fire = Instant::now();
                            on_trigger();
                        }
                    } else if msg.message == WM_APP_SET_HOTKEY {
                        let want = msg.wParam.0 != 0;
                        if want && !registered {
                            registered = RegisterHotKey(
                                HWND::default(),
                                HOTKEY_ID,
                                MOD_CONTROL | MOD_ALT | MOD_NOREPEAT,
                                VK_N,
                            )
                            .is_ok();
                        } else if !want && registered {
                            let _ = UnregisterHotKey(HWND::default(), HOTKEY_ID);
                            registered = false;
                        }
                    }
                }
                if registered {
                    let _ = UnregisterHotKey(HWND::default(), HOTKEY_ID);
                }
            });

            let thread_id = rx.recv().unwrap_or(0);
            Self { thread_id }
        }

        pub fn set_enabled(&self, enabled: bool) {
            if self.thread_id != 0 {
                unsafe {
                    let _ = PostThreadMessageW(
                        self.thread_id,
                        WM_APP_SET_HOTKEY,
                        WPARAM(if enabled { 1 } else { 0 }),
                        LPARAM(0),
                    );
                }
            }
        }
    }

    impl Drop for GlobalHotkeyManager {
        fn drop(&mut self) {
            if self.thread_id != 0 {
                unsafe {
                    let _ = PostThreadMessageW(self.thread_id, WM_QUIT, WPARAM(0), LPARAM(0));
                }
            }
        }
    }

    const CF_HDROP_FORMAT: u32 = 15;
    const DWMWCP_ROUND: u32 = 2;

    fn to_wide(s: &str) -> Vec<u16> {
        OsStr::new(s).encode_wide().chain(std::iter::once(0)).collect()
    }

    unsafe fn pwstr_to_string(ptr: PWSTR) -> String {
        if ptr.is_null() {
            return String::new();
        }
        let mut len = 0usize;
        while *ptr.0.add(len) != 0 {
            len += 1;
        }
        let slice = std::slice::from_raw_parts(ptr.0, len);
        String::from_utf16_lossy(slice)
    }

    struct ComGuard(bool);
    impl ComGuard {
        fn init() -> Self {
            unsafe {
                let hr = CoInitializeEx(None, COINIT_APARTMENTTHREADED);
                Self(hr.is_ok())
            }
        }
    }
    impl Drop for ComGuard {
        fn drop(&mut self) {
            if self.0 {
                unsafe {
                    CoUninitialize();
                }
            }
        }
    }

    pub fn configure_window_appearance(hwnd_raw: isize, dark: bool) {
        if hwnd_raw == 0 {
            return;
        }
        let hwnd = HWND(hwnd_raw as *mut _);
        unsafe {
            let dark_val: BOOL = BOOL::from(dark);
            let _ = DwmSetWindowAttribute(
                hwnd,
                DWMWA_USE_IMMERSIVE_DARK_MODE as DWMWINDOWATTRIBUTE,
                &dark_val as *const _ as *const _,
                std::mem::size_of::<BOOL>() as u32,
            );
            let corner_pref: u32 = DWMWCP_ROUND;
            let _ = DwmSetWindowAttribute(
                hwnd,
                DWMWA_WINDOW_CORNER_PREFERENCE as DWMWINDOWATTRIBUTE,
                &corner_pref as *const _ as *const _,
                std::mem::size_of::<u32>() as u32,
            );
        }
    }

    pub fn copy_image_file_to_clipboard(path: &str) -> Result<(), String> {
        let mut wide_path: Vec<u16> = OsStr::new(path).encode_wide().collect();
        wide_path.push(0); // path null terminator
        wide_path.push(0); // double null terminator for CF_HDROP

        let header_size = std::mem::size_of::<DROPFILES>();
        let path_bytes = wide_path.len() * std::mem::size_of::<u16>();
        let total_size = header_size + path_bytes;

        unsafe {
            let hmem = GlobalAlloc(GMEM_MOVEABLE, total_size)
                .map_err(|e| format!("分配剪贴板内存失败: {e}"))?;
            let ptr = GlobalLock(hmem) as *mut u8;
            if ptr.is_null() {
                let _ = GlobalFree(hmem);
                return Err("锁定剪贴板内存失败".to_string());
            }

            std::ptr::write_bytes(ptr, 0, total_size);
            let dropfiles = ptr as *mut DROPFILES;
            (*dropfiles).pFiles = header_size as u32;
            (*dropfiles).fWide = BOOL(1);
            std::ptr::copy_nonoverlapping(
                wide_path.as_ptr() as *const u8,
                ptr.add(header_size),
                path_bytes,
            );
            let _ = GlobalUnlock(hmem);

            if OpenClipboard(HWND::default()).is_err() {
                let _ = GlobalFree(hmem);
                return Err("无法打开系统剪贴板".to_string());
            }
            let _ = EmptyClipboard();
            let set_res = SetClipboardData(CF_HDROP_FORMAT, HANDLE(hmem.0));
            let _ = CloseClipboard();
            if set_res.is_err() {
                let _ = GlobalFree(HGLOBAL(hmem.0));
                return Err("写入系统剪贴板失败".to_string());
            }
        }
        Ok(())
    }

    pub fn list_monitors() -> Vec<MonitorInfo> {
        let _com = ComGuard::init();
        let com_monitors = unsafe { list_monitors_com() };
        if !com_monitors.is_empty() {
            return com_monitors;
        }
        unsafe { list_monitors_gdi() }
    }

    unsafe fn list_monitors_com() -> Vec<MonitorInfo> {
        let Ok(dw): windows::core::Result<IDesktopWallpaper> =
            CoCreateInstance(&DesktopWallpaper, None, CLSCTX_ALL)
        else {
            return Vec::new();
        };
        let Ok(count) = dw.GetMonitorDevicePathCount() else {
            return Vec::new();
        };
        let mut out = Vec::new();
        for i in 0..count {
            let Ok(id_pwstr) = dw.GetMonitorDevicePathAt(i) else {
                continue;
            };
            let id = pwstr_to_string(id_pwstr);
            CoTaskMemFree(Some(id_pwstr.0 as *const _));

            let rect = dw.GetMonitorRECT(PCWSTR(to_wide(&id).as_ptr())).ok();
            if let Some(r) = rect {
                let w = (r.right - r.left).max(0) as u32;
                let h = (r.bottom - r.top).max(0) as u32;
                if w == 0 || h == 0 {
                    continue;
                }
                let is_primary = r.left == 0 && r.top == 0;
                let idx = out.len() + 1;
                let label = if is_primary {
                    format!("显示器 {idx} (主屏)")
                } else {
                    format!("显示器 {idx}")
                };
                out.push(MonitorInfo {
                    index: idx,
                    id,
                    label,
                    x: r.left,
                    y: r.top,
                    width: w,
                    height: h,
                    isPrimary: is_primary,
                });
            }
        }
        out.sort_by_key(|m| (!m.isPrimary, m.x, m.y));
        for (idx, m) in out.iter_mut().enumerate() {
            m.index = idx + 1;
            m.label = if m.isPrimary {
                format!("显示器 {} (主屏)", idx + 1)
            } else {
                format!("显示器 {}", idx + 1)
            };
        }
        out
    }

    unsafe extern "system" fn enum_proc(
        hmon: HMONITOR,
        _hdc: HDC,
        _rect: *mut RECT,
        data: LPARAM,
    ) -> BOOL {
        let out = &mut *(data.0 as *mut Vec<MonitorInfo>);
        let mut info = MONITORINFOEXW::default();
        info.monitorInfo.cbSize = std::mem::size_of::<MONITORINFOEXW>() as u32;
        if GetMonitorInfoW(hmon, &mut info.monitorInfo as *mut _ as *mut _).as_bool() {
            let r = info.monitorInfo.rcMonitor;
            let w = (r.right - r.left).max(0) as u32;
            let h = (r.bottom - r.top).max(0) as u32;
            let is_primary = (info.monitorInfo.dwFlags & 1) != 0;
            let idx = out.len() + 1;
            out.push(MonitorInfo {
                index: idx,
                id: format!("DISPLAY_{idx}"),
                label: if is_primary {
                    format!("显示器 {idx} (主屏)")
                } else {
                    format!("显示器 {idx}")
                },
                x: r.left,
                y: r.top,
                width: w,
                height: h,
                isPrimary: is_primary,
            });
        }
        BOOL(1)
    }

    unsafe fn list_monitors_gdi() -> Vec<MonitorInfo> {
        let mut out: Vec<MonitorInfo> = Vec::new();
        let ptr = &mut out as *mut Vec<MonitorInfo> as isize;
        let _ = EnumDisplayMonitors(None, None, Some(enum_proc), LPARAM(ptr));
        out
    }

    fn fit_position(mode: &str) -> DESKTOP_WALLPAPER_POSITION {
        match mode {
            "fit" => DWPOS_FIT,
            "center" => DWPOS_CENTER,
            "span" => DWPOS_SPAN,
            _ => DWPOS_FILL,
        }
    }

    pub fn apply_wallpaper(
        image_path: &str,
        monitor_id: Option<&str>,
        fit_mode: &str,
    ) -> Result<(), String> {
        let _com = ComGuard::init();
        let wide_path = to_wide(image_path);

        let com_result = unsafe {
            let dw_res: windows::core::Result<IDesktopWallpaper> =
                CoCreateInstance(&DesktopWallpaper, None, CLSCTX_ALL);
            match dw_res {
                Ok(dw) => {
                    let _ = dw.SetPosition(fit_position(fit_mode));
                    let target = monitor_id
                        .filter(|s| !s.trim().is_empty() && !s.starts_with("DISPLAY_"))
                        .map(to_wide);
                    let target_ptr = match target.as_ref() {
                        Some(w) => PCWSTR(w.as_ptr()),
                        None => PCWSTR::null(),
                    };
                    dw.SetWallpaper(target_ptr, PCWSTR(wide_path.as_ptr()))
                        .map_err(|e| e.to_string())
                }
                Err(e) => Err(e.to_string()),
            }
        };

        if com_result.is_ok() {
            return Ok(());
        }

        let ok = unsafe {
            SystemParametersInfoW(
                SPI_SETDESKWALLPAPER,
                0,
                Some(wide_path.as_ptr() as *mut _),
                SPIF_UPDATEINIFILE | SPIF_SENDCHANGE,
            )
        };
        ok.map_err(|e| format!("设置壁纸失败: {e}（COM 回退: {:?}）", com_result.err()))
    }

    pub fn reveal_in_explorer(path: &str) -> Result<(), String> {
        Command::new("explorer.exe")
            .arg(format!("/select,{path}"))
            .spawn()
            .map_err(|e| format!("打开资源管理器失败: {e}"))?;
        Ok(())
    }

    pub fn set_autostart(enabled: bool) -> Result<(), String> {
        let exe = std::env::current_exe().map_err(|e| e.to_string())?;
        let exe_cmd = format!("\"{}\"", exe.to_string_lossy());
        let subkey = to_wide("Software\\Microsoft\\Windows\\CurrentVersion\\Run");
        let name = to_wide("WallPure");

        unsafe {
            let mut key = HKEY::default();
            let status = RegOpenKeyExW(
                HKEY_CURRENT_USER,
                PCWSTR(subkey.as_ptr()),
                0,
                KEY_SET_VALUE,
                &mut key,
            );
            if status.is_err() {
                return Err(format!("无法打开启动项注册表: {:?}", status));
            }
            let res = if enabled {
                let value_wide = to_wide(&exe_cmd);
                let byte_len = value_wide.len() * 2;
                let bytes = std::slice::from_raw_parts(value_wide.as_ptr() as *const u8, byte_len);
                let s = RegSetValueExW(key, PCWSTR(name.as_ptr()), 0, REG_SZ, Some(bytes));
                if s.is_ok() {
                    Ok(())
                } else {
                    Err(format!("写入开机启动项失败: {:?}", s))
                }
            } else {
                let _ = RegDeleteValueW(key, PCWSTR(name.as_ptr()));
                Ok(())
            };
            let _ = RegCloseKey(key);
            res
        }
    }

    pub fn read_windows_system_proxy() -> Option<String> {
        let subkey = to_wide("Software\\Microsoft\\Windows\\CurrentVersion\\Internet Settings");
        let enable_name = to_wide("ProxyEnable");
        let server_name = to_wide("ProxyServer");

        unsafe {
            let mut key = HKEY::default();
            if RegOpenKeyExW(
                HKEY_CURRENT_USER,
                PCWSTR(subkey.as_ptr()),
                0,
                KEY_READ,
                &mut key,
            )
            .is_err()
            {
                return None;
            }

            let mut enable_val: u32 = 0;
            let mut enable_len = std::mem::size_of::<u32>() as u32;
            let mut val_type = REG_VALUE_TYPE::default();
            let ok_enable = RegQueryValueExW(
                key,
                PCWSTR(enable_name.as_ptr()),
                None,
                Some(&mut val_type),
                Some(&mut enable_val as *mut u32 as *mut u8),
                Some(&mut enable_len),
            );
            if ok_enable.is_err() || val_type != REG_DWORD || enable_val == 0 {
                let _ = RegCloseKey(key);
                return None;
            }

            let mut buf = vec![0u8; 512];
            let mut buf_len = buf.len() as u32;
            let ok_server = RegQueryValueExW(
                key,
                PCWSTR(server_name.as_ptr()),
                None,
                Some(&mut val_type),
                Some(buf.as_mut_ptr()),
                Some(&mut buf_len),
            );
            let _ = RegCloseKey(key);
            if ok_server.is_err() || buf_len < 2 {
                return None;
            }
            let u16_slice = std::slice::from_raw_parts(buf.as_ptr() as *const u16, (buf_len / 2) as usize);
            let raw = String::from_utf16_lossy(u16_slice)
                .trim_end_matches('\0')
                .trim()
                .to_string();
            normalize_proxy_server(&raw)
        }
    }

    fn normalize_proxy_server(raw: &str) -> Option<String> {
        if raw.is_empty() {
            return None;
        }
        let picked = if raw.contains('=') {
            raw.split(';')
                .find_map(|p| p.trim().strip_prefix("https="))
                .or_else(|| raw.split(';').find_map(|p| p.trim().strip_prefix("http=")))
                .or_else(|| raw.split(';').find_map(|p| p.trim().strip_prefix("socks=")))
                .unwrap_or("")
        } else {
            raw
        }
        .trim();

        if picked.is_empty() {
            return None;
        }
        if picked.starts_with("http://") || picked.starts_with("https://") || picked.starts_with("socks") {
            Some(picked.to_string())
        } else {
            Some(format!("http://{picked}"))
        }
    }
}

#[cfg(not(target_os = "windows"))]
mod imp {
    use super::MonitorInfo;
    use std::sync::Arc;
    pub struct GlobalHotkeyManager;
    impl GlobalHotkeyManager {
        pub fn start(_initial_enabled: bool, _on_trigger: Arc<dyn Fn() + Send + Sync>) -> Self {
            Self
        }
        pub fn set_enabled(&self, _enabled: bool) {}
    }
    pub fn configure_window_appearance(_hwnd_raw: isize, _dark: bool) {}
    pub fn copy_image_file_to_clipboard(_path: &str) -> Result<(), String> {
        Err("当前仅支持在 Windows 上复制图片文件".to_string())
    }
    pub fn list_monitors() -> Vec<MonitorInfo> {
        Vec::new()
    }
    pub fn apply_wallpaper(_image_path: &str, _monitor_id: Option<&str>, _fit_mode: &str) -> Result<(), String> {
        Err("当前仅支持在 Windows 上设置壁纸".to_string())
    }
    pub fn reveal_in_explorer(_path: &str) -> Result<(), String> {
        Ok(())
    }
    pub fn set_autostart(_enabled: bool) -> Result<(), String> {
        Ok(())
    }
    pub fn read_windows_system_proxy() -> Option<String> {
        None
    }
}

pub use imp::*;
