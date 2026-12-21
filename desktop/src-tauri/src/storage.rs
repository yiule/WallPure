use crate::models::{AppSettings, BookmarkEntry, DownloadRecord, FollowedUser};
use std::fs;
use std::path::PathBuf;
use std::sync::Mutex;

pub struct AppStorage {
    data_dir: PathBuf,
    settings: Mutex<AppSettings>,
    bookmarks: Mutex<Vec<BookmarkEntry>>,
    downloads: Mutex<Vec<DownloadRecord>>,
    history: Mutex<Vec<String>>,
    followed: Mutex<Vec<FollowedUser>>,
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

        Self {
            data_dir,
            settings: Mutex::new(settings),
            bookmarks: Mutex::new(bookmarks),
            downloads: Mutex::new(downloads),
            history: Mutex::new(history),
            followed: Mutex::new(followed),
        }
    }

    pub fn default_download_dir(&self) -> PathBuf {
        dirs::picture_dir()
            .unwrap_or_else(|| self.data_dir.clone())
            .join("WallPure")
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

    pub fn import_bookmarks_json(&self, raw_json: &str) -> Result<usize, String> {
        let parsed: Vec<BookmarkEntry> =
            serde_json::from_str(raw_json).map_err(|e| format!("JSON 格式无效: {e}"))?;
        self.add_bookmarks(parsed)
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
}

pub fn now_millis() -> i64 {
    std::time::SystemTime::now()
        .duration_since(std::time::UNIX_EPOCH)
        .map(|d| d.as_millis() as i64)
        .unwrap_or(0)
}
