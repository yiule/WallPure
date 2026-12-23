use crate::models::{
    AppSettings, BookmarkEntry, DownloadRecord, FilterPreset, FollowedUser, SearchFilter,
    SyncBundle,
};
use std::fs;
use std::path::{Path, PathBuf};
use std::sync::Mutex;
use std::time::SystemTime;

pub const MAX_IMAGE_CACHE_BYTES: u64 = 300 * 1024 * 1024;

pub struct AppStorage {
    data_dir: PathBuf,
    settings: Mutex<AppSettings>,
    bookmarks: Mutex<Vec<BookmarkEntry>>,
    downloads: Mutex<Vec<DownloadRecord>>,
    history: Mutex<Vec<String>>,
    followed: Mutex<Vec<FollowedUser>>,
    presets: Mutex<Vec<FilterPreset>>,
}

impl AppStorage {
    pub fn new() -> Self {
        let base = dirs::data_dir()
            .or_else(dirs::config_dir)
            .unwrap_or_else(|| PathBuf::from("."));
        let data_dir = base.join("WallPure");
        let _ = fs::create_dir_all(&data_dir);

        let settings: AppSettings = Self::read_json(&data_dir.join("settings.json")).unwrap_or_default();
        let bookmarks: Vec<BookmarkEntry> =
            Self::read_json(&data_dir.join("bookmarks.json")).unwrap_or_default();
        let downloads: Vec<DownloadRecord> =
            Self::read_json(&data_dir.join("downloads.json")).unwrap_or_default();
        let history: Vec<String> =
            Self::read_json(&data_dir.join("history.json")).unwrap_or_default();
        let followed: Vec<FollowedUser> =
            Self::read_json(&data_dir.join("followed.json")).unwrap_or_default();
        let presets: Vec<FilterPreset> =
            Self::read_json(&data_dir.join("presets.json")).unwrap_or_default();

        Self {
            data_dir,
            settings: Mutex::new(settings),
            bookmarks: Mutex::new(bookmarks),
            downloads: Mutex::new(downloads),
            history: Mutex::new(history),
            followed: Mutex::new(followed),
            presets: Mutex::new(presets),
        }
    }

    pub fn default_download_dir(&self) -> PathBuf {
        dirs::picture_dir()
            .unwrap_or_else(|| self.data_dir.clone())
            .join("WallPure")
    }

    pub fn image_cache_dir(&self) -> PathBuf {
        let dir = self.data_dir.join("image_cache");
        let _ = fs::create_dir_all(&dir);
        dir
    }

    pub fn get_image_cache_bytes(&self) -> u64 {
        let dir = self.image_cache_dir();
        dir_size_bytes(&dir)
    }

    pub fn clear_image_cache(&self) -> Result<u64, String> {
        let dir = self.image_cache_dir();
        if let Ok(entries) = fs::read_dir(&dir) {
            for entry in entries.flatten() {
                let path = entry.path();
                if path.is_file() {
                    let _ = fs::remove_file(path);
                }
            }
        }
        Ok(dir_size_bytes(&dir))
    }

    pub fn resolve_download_dir(&self, settings: &AppSettings) -> PathBuf {
        let custom = settings.downloadDir.trim();
        if !custom.is_empty() {
            PathBuf::from(custom)
        } else {
            self.default_download_dir()
        }
    }

    fn read_json<T: serde::de::DeserializeOwned>(path: &PathBuf) -> Option<T> {
        let text = fs::read_to_string(path).ok()?;
        serde_json::from_str(&text).ok()
    }

    fn write_json<T: serde::Serialize>(path: &PathBuf, value: &T) -> Result<(), String> {
        let text = serde_json::to_string_pretty(value).map_err(|e| e.to_string())?;
        fs::write(path, text).map_err(|e| e.to_string())
    }

    pub fn get_settings(&self) -> AppSettings {
        self.settings.lock().unwrap().clone()
    }

    pub fn save_settings(&self, next: AppSettings) -> Result<AppSettings, String> {
        Self::write_json(&self.data_dir.join("settings.json"), &next)?;
        *self.settings.lock().unwrap() = next.clone();
        Ok(next)
    }

    pub fn get_bookmarks(&self) -> Vec<BookmarkEntry> {
        self.bookmarks.lock().unwrap().clone()
    }

    pub fn toggle_bookmark(&self, entry: BookmarkEntry) -> Result<bool, String> {
        let mut guard = self.bookmarks.lock().unwrap();
        if let Some(pos) = guard.iter().position(|b| b.wallpaper.id == entry.wallpaper.id) {
            guard.remove(pos);
            Self::write_json(&self.data_dir.join("bookmarks.json"), &*guard)?;
            Ok(false)
        } else {
            guard.insert(0, entry);
            Self::write_json(&self.data_dir.join("bookmarks.json"), &*guard)?;
            Ok(true)
        }
    }

    pub fn add_bookmarks(&self, entries: Vec<BookmarkEntry>) -> Result<usize, String> {
        let mut guard = self.bookmarks.lock().unwrap();
        let mut added = 0usize;
        for entry in entries {
            if entry.wallpaper.id.trim().is_empty() {
                continue;
            }
            if !guard.iter().any(|b| b.wallpaper.id == entry.wallpaper.id) {
                guard.insert(0, entry);
                added += 1;
            }
        }
        Self::write_json(&self.data_dir.join("bookmarks.json"), &*guard)?;
        Ok(added)
    }

    pub fn remove_bookmark(&self, id: &str) -> Result<(), String> {
        let mut guard = self.bookmarks.lock().unwrap();
        guard.retain(|b| b.wallpaper.id != id);
        Self::write_json(&self.data_dir.join("bookmarks.json"), &*guard)
    }

    pub fn export_bookmarks_json(&self) -> Result<String, String> {
        let guard = self.bookmarks.lock().unwrap();
        serde_json::to_string_pretty(&*guard).map_err(|e| e.to_string())
    }

    pub fn export_bookmarks_to_file(&self, path: &str) -> Result<usize, String> {
        let guard = self.bookmarks.lock().unwrap();
        let count = guard.len();
        let text = serde_json::to_string_pretty(&*guard).map_err(|e| e.to_string())?;
        fs::write(path, text).map_err(|e| format!("写入书签文件失败: {e}"))?;
        Ok(count)
    }

    pub fn import_bookmarks_json(&self, raw_json: &str) -> Result<usize, String> {
        let parsed: Vec<BookmarkEntry> =
            serde_json::from_str(raw_json).map_err(|e| format!("JSON 格式无效: {e}"))?;
        self.add_bookmarks(parsed)
    }

    pub fn import_bookmarks_from_file(&self, path: &str) -> Result<usize, String> {
        let raw = fs::read_to_string(path).map_err(|e| format!("读取书签文件失败: {e}"))?;
        self.import_bookmarks_json(&raw)
    }

    pub fn get_downloads(&self) -> Vec<DownloadRecord> {
        self.downloads.lock().unwrap().clone()
    }

    pub fn record_download(&self, rec: DownloadRecord) -> Result<(), String> {
        let mut guard = self.downloads.lock().unwrap();
        guard.retain(|d| d.id != rec.id);
        guard.insert(0, rec);
        guard.truncate(500);
        Self::write_json(&self.data_dir.join("downloads.json"), &*guard)
    }

    pub fn get_search_history(&self) -> Vec<String> {
        self.history.lock().unwrap().clone()
    }

    pub fn add_search_history(&self, query: &str) -> Result<Vec<String>, String> {
        let trimmed = query.trim();
        let mut guard = self.history.lock().unwrap();
        if !trimmed.is_empty() {
            guard.retain(|h| h != trimmed);
            guard.insert(0, trimmed.to_string());
            guard.truncate(30);
            Self::write_json(&self.data_dir.join("history.json"), &*guard)?;
        }
        Ok(guard.clone())
    }

    pub fn remove_search_history(&self, query: &str) -> Result<Vec<String>, String> {
        let mut guard = self.history.lock().unwrap();
        guard.retain(|h| h != query);
        Self::write_json(&self.data_dir.join("history.json"), &*guard)?;
        Ok(guard.clone())
    }

    pub fn clear_search_history(&self) -> Result<(), String> {
        let mut guard = self.history.lock().unwrap();
        guard.clear();
        Self::write_json(&self.data_dir.join("history.json"), &*guard)
    }

    pub fn get_followed_users(&self) -> Vec<FollowedUser> {
        self.followed.lock().unwrap().clone()
    }

    pub fn add_followed_user(&self, username: &str) -> Result<Vec<FollowedUser>, String> {
        let clean = username.trim();
        let mut guard = self.followed.lock().unwrap();
        if !clean.is_empty() && !guard.iter().any(|u| u.username.eq_ignore_ascii_case(clean)) {
            guard.insert(
                0,
                FollowedUser {
                    username: clean.to_string(),
                    note: String::new(),
                    addedAt: now_millis(),
                },
            );
            Self::write_json(&self.data_dir.join("followed.json"), &*guard)?;
        }
        Ok(guard.clone())
    }

    pub fn remove_followed_user(&self, username: &str) -> Result<Vec<FollowedUser>, String> {
        let mut guard = self.followed.lock().unwrap();
        guard.retain(|u| !u.username.eq_ignore_ascii_case(username));
        Self::write_json(&self.data_dir.join("followed.json"), &*guard)?;
        Ok(guard.clone())
    }

    pub fn get_filter_presets(&self) -> Vec<FilterPreset> {
        self.presets.lock().unwrap().clone()
    }

    pub fn save_filter_preset(
        &self,
        name: &str,
        filter: SearchFilter,
    ) -> Result<Vec<FilterPreset>, String> {
        let clean = name.trim();
        if clean.is_empty() {
            return Err("预设名称不能为空".to_string());
        }
        let mut guard = self.presets.lock().unwrap();
        let now = now_millis();
        if let Some(pos) = guard.iter().position(|p| p.name.eq_ignore_ascii_case(clean)) {
            let mut existing = guard.remove(pos);
            existing.name = clean.to_string();
            existing.filter = filter;
            existing.createdAt = now;
            guard.insert(0, existing);
        } else {
            guard.insert(
                0,
                FilterPreset {
                    id: format!("preset_{now}"),
                    name: clean.to_string(),
                    filter,
                    createdAt: now,
                },
            );
        }
        guard.truncate(30);
        Self::write_json(&self.data_dir.join("presets.json"), &*guard)?;
        Ok(guard.clone())
    }

    pub fn delete_filter_preset(&self, id: &str) -> Result<Vec<FilterPreset>, String> {
        let mut guard = self.presets.lock().unwrap();
        guard.retain(|p| p.id != id);
        Self::write_json(&self.data_dir.join("presets.json"), &*guard)?;
        Ok(guard.clone())
    }

    pub fn export_sync_bundle(&self) -> SyncBundle {
        let bookmarks = self.get_bookmarks();
        let presets = self.get_filter_presets();
        let blocked = self.get_settings().blockedTerms;
        SyncBundle {
            schemaVersion: 1,
            updatedAt: now_millis(),
            bookmarks,
            presets,
            blockedTerms: blocked,
        }
    }

    pub fn merge_sync_bundle(&self, incoming: SyncBundle) -> Result<(usize, usize, usize), String> {
        let mut bookmarks = self.bookmarks.lock().unwrap();
        let mut presets = self.presets.lock().unwrap();
        let mut settings = self.settings.lock().unwrap();

        let (added_bm, added_pr, added_bl) =
            merge_sync_collections(&mut bookmarks, &mut presets, &mut settings.blockedTerms, incoming);

        if added_bm > 0 {
            Self::write_json(&self.data_dir.join("bookmarks.json"), &*bookmarks)?;
        }
        if added_pr > 0 {
            Self::write_json(&self.data_dir.join("presets.json"), &*presets)?;
        }
        if added_bl > 0 {
            Self::write_json(&self.data_dir.join("settings.json"), &*settings)?;
        }
        Ok((added_bm, added_pr, added_bl))
    }
}

pub fn merge_sync_collections(
    bookmarks: &mut Vec<BookmarkEntry>,
    presets: &mut Vec<FilterPreset>,
    blocked_terms: &mut Vec<String>,
    incoming: SyncBundle,
) -> (usize, usize, usize) {
    let mut added_bm = 0usize;
    for entry in incoming.bookmarks {
        if entry.wallpaper.id.trim().is_empty() {
            continue;
        }
        if !bookmarks.iter().any(|b| b.wallpaper.id == entry.wallpaper.id) {
            bookmarks.push(entry);
            added_bm += 1;
        }
    }

    let mut added_pr = 0usize;
    for remote in incoming.presets {
        let name = remote.name.trim().to_string();
        if name.is_empty() {
            continue;
        }
        if let Some(local) = presets.iter_mut().find(|p| p.name.eq_ignore_ascii_case(&name)) {
            if remote.createdAt > local.createdAt {
                local.filter = remote.filter;
                local.createdAt = remote.createdAt;
                added_pr += 1;
            }
        } else {
            presets.push(FilterPreset {
                id: if remote.id.trim().is_empty() {
                    format!("preset_{}", now_millis())
                } else {
                    remote.id
                },
                name,
                filter: remote.filter,
                createdAt: remote.createdAt,
            });
            added_pr += 1;
        }
    }
    if added_pr > 0 {
        presets.sort_by(|a, b| b.createdAt.cmp(&a.createdAt));
        presets.truncate(30);
    }

    let mut added_bl = 0usize;
    for raw in incoming.blockedTerms {
        let mut clean = raw.trim().trim_start_matches(['+', '-']).trim();
        if clean.len() >= 2 && clean.starts_with('"') && clean.ends_with('"') {
            clean = clean[1..clean.len() - 1].trim();
        }
        if clean.is_empty() {
            continue;
        }
        if !blocked_terms.iter().any(|b| b.eq_ignore_ascii_case(clean)) {
            blocked_terms.push(clean.to_string());
            added_bl += 1;
        }
    }

    (added_bm, added_pr, added_bl)
}

pub fn dir_size_bytes(dir: &Path) -> u64 {
    let Ok(entries) = fs::read_dir(dir) else {
        return 0;
    };
    let mut total = 0u64;
    for entry in entries.flatten() {
        let p = entry.path();
        if let Ok(meta) = fs::metadata(&p) {
            if meta.is_file() {
                total += meta.len();
            }
        }
    }
    total
}

pub fn evict_image_cache_if_needed(dir: &Path, max_bytes: u64) {
    let Ok(entries) = fs::read_dir(dir) else {
        return;
    };
    let mut files: Vec<(PathBuf, u64, SystemTime)> = Vec::new();
    let mut total = 0u64;
    for entry in entries.flatten() {
        let path = entry.path();
        if let Ok(meta) = fs::metadata(&path) {
            if meta.is_file() {
                let len = meta.len();
                let mtime = meta.modified().unwrap_or(SystemTime::UNIX_EPOCH);
                total += len;
                files.push((path, len, mtime));
            }
        }
    }
    if total <= max_bytes {
        return;
    }
    files.sort_by_key(|(_, _, mtime)| *mtime);
    for (path, len, _) in files {
        if total <= max_bytes {
            break;
        }
        if fs::remove_file(&path).is_ok() {
            total = total.saturating_sub(len);
        }
    }
}

pub fn now_millis() -> i64 {
    std::time::SystemTime::now()
        .duration_since(std::time::UNIX_EPOCH)
        .map(|d| d.as_millis() as i64)
        .unwrap_or(0)
}
