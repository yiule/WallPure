use serde::{Deserialize, Deserializer, Serialize};
use serde_json::Value;
use std::collections::HashMap;

fn parse_u64_value(v: Value, default: u64) -> u64 {
    match v {
        Value::Number(n) => n
            .as_u64()
            .or_else(|| n.as_i64().filter(|i| *i >= 0).map(|i| i as u64))
            .or_else(|| n.as_f64().filter(|f| *f >= 0.0).map(|f| f as u64))
            .unwrap_or(default),
        Value::String(s) => s
            .trim()
            .parse::<u64>()
            .or_else(|_| s.trim().parse::<f64>().map(|f| f.max(0.0) as u64))
            .unwrap_or(default),
        _ => default,
    }
}

fn parse_i64_value(v: Value, default: i64) -> i64 {
    match v {
        Value::Number(n) => n
            .as_i64()
            .or_else(|| n.as_u64().map(|u| u as i64))
            .or_else(|| n.as_f64().map(|f| f as i64))
            .unwrap_or(default),
        Value::String(s) => s
            .trim()
            .parse::<i64>()
            .or_else(|_| s.trim().parse::<f64>().map(|f| f as i64))
            .unwrap_or(default),
        _ => default,
    }
}

fn parse_string_value(v: Value, default: &str) -> String {
    match v {
        Value::String(s) => s,
        Value::Number(n) => n.to_string(),
        Value::Bool(b) => b.to_string(),
        _ => default.to_string(),
    }
}

fn de_u32_default_one<'de, D: Deserializer<'de>>(d: D) -> Result<u32, D::Error> {
    let v = Option::<Value>::deserialize(d)?.unwrap_or(Value::Null);
    Ok(parse_u64_value(v, 1) as u32)
}

fn de_u32_default_24<'de, D: Deserializer<'de>>(d: D) -> Result<u32, D::Error> {
    let v = Option::<Value>::deserialize(d)?.unwrap_or(Value::Null);
    Ok(parse_u64_value(v, 24) as u32)
}

fn de_u32_lenient<'de, D: Deserializer<'de>>(d: D) -> Result<u32, D::Error> {
    let v = Option::<Value>::deserialize(d)?.unwrap_or(Value::Null);
    Ok(parse_u64_value(v, 0) as u32)
}

fn de_u64_lenient<'de, D: Deserializer<'de>>(d: D) -> Result<u64, D::Error> {
    let v = Option::<Value>::deserialize(d)?.unwrap_or(Value::Null);
    Ok(parse_u64_value(v, 0))
}

fn de_i64_lenient<'de, D: Deserializer<'de>>(d: D) -> Result<i64, D::Error> {
    let v = Option::<Value>::deserialize(d)?.unwrap_or(Value::Null);
    Ok(parse_i64_value(v, 0))
}

fn de_i32_lenient<'de, D: Deserializer<'de>>(d: D) -> Result<i32, D::Error> {
    let v = Option::<Value>::deserialize(d)?.unwrap_or(Value::Null);
    Ok(parse_i64_value(v, 0) as i32)
}

fn de_string_lenient<'de, D: Deserializer<'de>>(d: D) -> Result<String, D::Error> {
    let v = Option::<Value>::deserialize(d)?.unwrap_or(Value::Null);
    Ok(parse_string_value(v, ""))
}

fn de_string_or_purity<'de, D: Deserializer<'de>>(d: D) -> Result<String, D::Error> {
    let v = Option::<Value>::deserialize(d)?.unwrap_or(Value::Null);
    let s = parse_string_value(v, "sfw");
    Ok(if s.is_empty() { "sfw".to_string() } else { s })
}

fn de_string_or_category<'de, D: Deserializer<'de>>(d: D) -> Result<String, D::Error> {
    let v = Option::<Value>::deserialize(d)?.unwrap_or(Value::Null);
    let s = parse_string_value(v, "general");
    Ok(if s.is_empty() { "general".to_string() } else { s })
}

fn de_string_or_ratio<'de, D: Deserializer<'de>>(d: D) -> Result<String, D::Error> {
    let v = Option::<Value>::deserialize(d)?.unwrap_or(Value::Null);
    let s = parse_string_value(v, "1.0");
    Ok(if s.is_empty() { "1.0".to_string() } else { s })
}

fn de_string_or_file_type<'de, D: Deserializer<'de>>(d: D) -> Result<String, D::Error> {
    let v = Option::<Value>::deserialize(d)?.unwrap_or(Value::Null);
    let s = parse_string_value(v, "image/jpeg");
    Ok(if s.is_empty() { "image/jpeg".to_string() } else { s })
}

fn de_vec_lenient<'de, D: Deserializer<'de>, T: Deserialize<'de>>(d: D) -> Result<Vec<T>, D::Error> {
    Ok(Option::<Vec<T>>::deserialize(d)?.unwrap_or_default())
}

fn de_map_lenient<'de, D: Deserializer<'de>>(d: D) -> Result<HashMap<String, String>, D::Error> {
    let v = Option::<Value>::deserialize(d)?.unwrap_or(Value::Null);
    match v {
        Value::Object(map) => Ok(map
            .into_iter()
            .map(|(k, val)| (k, parse_string_value(val, "")))
            .collect()),
        _ => Ok(HashMap::new()),
    }
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct SearchResponseDto {
    #[serde(default, deserialize_with = "de_vec_lenient")]
    pub data: Vec<WallpaperDto>,
    #[serde(default)]
    pub meta: SearchMetaDto,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct WallpaperDetailResponseDto {
    pub data: WallpaperDto,
}

#[derive(Debug, Clone, Default, Serialize, Deserialize)]
pub struct SearchMetaDto {
    #[serde(default = "default_page_one", deserialize_with = "de_u32_default_one")]
    pub current_page: u32,
    #[serde(default = "default_page_one", deserialize_with = "de_u32_default_one")]
    pub last_page: u32,
    #[serde(default = "default_per_page", deserialize_with = "de_u32_default_24")]
    pub per_page: u32,
    #[serde(default, deserialize_with = "de_u64_lenient")]
    pub total: u64,
    #[serde(default)]
    pub query: Option<Value>,
    #[serde(default)]
    pub seed: Option<String>,
}

fn default_page_one() -> u32 {
    1
}
fn default_per_page() -> u32 {
    24
}

#[derive(Debug, Clone, Default, Serialize, Deserialize)]
pub struct ThumbsDto {
    #[serde(default, deserialize_with = "de_string_lenient")]
    pub large: String,
    #[serde(default, deserialize_with = "de_string_lenient")]
    pub original: String,
    #[serde(default, deserialize_with = "de_string_lenient")]
    pub small: String,
}

#[derive(Debug, Clone, Default, Serialize, Deserialize)]
pub struct UploaderDto {
    #[serde(default, deserialize_with = "de_string_lenient")]
    pub username: String,
    #[serde(default, deserialize_with = "de_string_lenient")]
    pub group: String,
    #[serde(default, deserialize_with = "de_map_lenient")]
    pub avatar: HashMap<String, String>,
}

#[derive(Debug, Clone, Default, Serialize, Deserialize)]
pub struct TagDto {
    #[serde(default, deserialize_with = "de_i64_lenient")]
    pub id: i64,
    #[serde(default, deserialize_with = "de_string_lenient")]
    pub name: String,
    #[serde(default, deserialize_with = "de_string_lenient")]
    pub alias: String,
    #[serde(default, deserialize_with = "de_i64_lenient")]
    pub category_id: i64,
    #[serde(default, deserialize_with = "de_string_lenient")]
    pub category: String,
    #[serde(default = "default_purity", deserialize_with = "de_string_or_purity")]
    pub purity: String,
    #[serde(default, deserialize_with = "de_string_lenient")]
    pub created_at: String,
}

fn default_purity() -> String {
    "sfw".to_string()
}

/// Compatible with both Wallhaven API v1 JSON and Android BookmarkEntry JSON export.
#[derive(Debug, Clone, Default, Serialize, Deserialize)]
pub struct WallpaperDto {
    pub id: String,
    #[serde(default, deserialize_with = "de_string_lenient")]
    pub url: String,
    #[serde(default, alias = "shortUrl", deserialize_with = "de_string_lenient")]
    pub short_url: String,
    #[serde(default)]
    pub uploader: Option<UploaderDto>,
    #[serde(default, deserialize_with = "de_u64_lenient")]
    pub views: u64,
    #[serde(default, deserialize_with = "de_u64_lenient")]
    pub favorites: u64,
    #[serde(default, deserialize_with = "de_string_lenient")]
    pub source: String,
    #[serde(default = "default_purity", deserialize_with = "de_string_or_purity")]
    pub purity: String,
    #[serde(default = "default_category", deserialize_with = "de_string_or_category")]
    pub category: String,
    #[serde(default, alias = "dimensionX", deserialize_with = "de_u32_lenient")]
    pub dimension_x: u32,
    #[serde(default, alias = "dimensionY", deserialize_with = "de_u32_lenient")]
    pub dimension_y: u32,
    #[serde(default, deserialize_with = "de_string_lenient")]
    pub resolution: String,
    #[serde(default = "default_ratio", deserialize_with = "de_string_or_ratio")]
    pub ratio: String,
    #[serde(default, alias = "fileSize", deserialize_with = "de_u64_lenient")]
    pub file_size: u64,
    #[serde(
        default = "default_file_type",
        alias = "fileType",
        deserialize_with = "de_string_or_file_type"
    )]
    pub file_type: String,
    #[serde(default, alias = "createdAt", deserialize_with = "de_string_lenient")]
    pub created_at: String,
    #[serde(default, deserialize_with = "de_vec_lenient")]
    pub colors: Vec<String>,
    #[serde(default, deserialize_with = "de_string_lenient")]
    pub path: String,
    #[serde(default)]
    pub thumbs: ThumbsDto,
    #[serde(default, deserialize_with = "de_vec_lenient")]
    pub tags: Vec<TagDto>,
}

fn default_category() -> String {
    "general".to_string()
}
fn default_ratio() -> String {
    "1.0".to_string()
}
fn default_file_type() -> String {
    "image/jpeg".to_string()
}

impl WallpaperDto {
    pub fn file_extension(&self) -> &str {
        if self.file_type.eq_ignore_ascii_case("image/png") {
            "png"
        } else if self.file_type.eq_ignore_ascii_case("image/webp") {
            "webp"
        } else if self.file_type.eq_ignore_ascii_case("image/gif") {
            "gif"
        } else if let Some(ext) = self.path.rsplit('.').next() {
            if (2..=4).contains(&ext.len()) {
                return ext;
            }
            "jpg"
        } else {
            "jpg"
        }
    }
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct UserSettingsResponseDto {
    pub data: UserSettingsDto,
}

#[derive(Debug, Clone, Default, Serialize, Deserialize)]
pub struct UserSettingsDto {
    #[serde(default, deserialize_with = "de_string_lenient")]
    pub thumb_size: String,
    #[serde(default)]
    pub per_page: Value,
    #[serde(default, deserialize_with = "de_i32_lenient")]
    pub ai_art_filter: i32,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct CollectionsResponseDto {
    #[serde(default, deserialize_with = "de_vec_lenient")]
    pub data: Vec<CollectionDto>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct CollectionDto {
    #[serde(deserialize_with = "de_i64_lenient")]
    pub id: i64,
    #[serde(default, deserialize_with = "de_string_lenient")]
    pub label: String,
    #[serde(default, deserialize_with = "de_u64_lenient")]
    pub views: u64,
    #[serde(default, deserialize_with = "de_i32_lenient")]
    pub public: i32,
    #[serde(default, deserialize_with = "de_u64_lenient")]
    pub count: u64,
}

/// Exact JSON schema match with Android `com.wallpure.app.data.local.BookmarkEntry`
#[allow(non_snake_case)]
#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct BookmarkEntry {
    pub wallpaper: WallpaperDto,
    #[serde(default = "default_folder")]
    pub folder: String,
    #[serde(default, alias = "added_at")]
    pub addedAt: i64,
}

fn default_folder() -> String {
    "默认".to_string()
}

#[allow(non_snake_case)]
#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct DownloadRecord {
    pub id: String,
    pub path: String,
    pub fileName: String,
    pub resolution: String,
    pub thumbUrl: String,
    pub downloadedAt: i64,
}

#[allow(non_snake_case)]
#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct FollowedUser {
    pub username: String,
    #[serde(default)]
    pub note: String,
    #[serde(default)]
    pub addedAt: i64,
}

#[allow(non_snake_case)]
#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct SearchFilter {
    #[serde(default)]
    pub query: String,
    #[serde(default = "bool_true")]
    pub general: bool,
    #[serde(default = "bool_true")]
    pub anime: bool,
    #[serde(default = "bool_true")]
    pub people: bool,
    #[serde(default = "bool_true")]
    pub sfw: bool,
    #[serde(default)]
    pub sketchy: bool,
    #[serde(default)]
    pub nsfw: bool,
    #[serde(default = "default_sorting")]
    pub sorting: String,
    #[serde(default = "default_order")]
    pub order: String,
    #[serde(default = "default_top_range")]
    pub topRange: String,
    #[serde(default)]
    pub colorHex: Option<String>,
    #[serde(default)]
    pub aiArtFilter: bool,
    #[serde(default)]
    pub atleast: String,
    #[serde(default)]
    pub resolutions: String,
    #[serde(default)]
    pub ratios: Vec<String>,
}

fn bool_true() -> bool {
    true
}
fn default_sorting() -> String {
    "toplist".to_string()
}
fn default_order() -> String {
    "desc".to_string()
}
fn default_top_range() -> String {
    "1M".to_string()
}

impl SearchFilter {
    pub fn categories_mask(&self) -> String {
        let mask = format!(
            "{}{}{}",
            if self.general { '1' } else { '0' },
            if self.anime { '1' } else { '0' },
            if self.people { '1' } else { '0' }
        );
        if mask == "000" {
            "111".to_string()
        } else {
            mask
        }
    }

    pub fn purity_mask(&self, has_api_key: bool) -> String {
        let mask = format!(
            "{}{}{}",
            if self.sfw { '1' } else { '0' },
            if self.sketchy { '1' } else { '0' },
            if self.nsfw && has_api_key { '1' } else { '0' }
        );
        if mask == "000" {
            "100".to_string()
        } else {
            mask
        }
    }

    #[cfg(test)]
    pub fn to_query_pairs(&self, page: u32, has_api_key: bool, seed: Option<&str>) -> Vec<(String, String)> {
        self.to_query_pairs_with_blocked(page, has_api_key, seed, &[])
    }

    pub fn to_query_pairs_with_blocked(
        &self,
        page: u32,
        has_api_key: bool,
        seed: Option<&str>,
        blocked: &[String],
    ) -> Vec<(String, String)> {
        let mut pairs = Vec::new();
        let merged = merge_blocked_terms(&self.query, blocked);
        if !merged.is_empty() {
            pairs.push(("q".to_string(), merged));
        }
        pairs.push(("categories".to_string(), self.categories_mask()));
        pairs.push(("purity".to_string(), self.purity_mask(has_api_key)));
        pairs.push(("sorting".to_string(), self.sorting.clone()));
        pairs.push(("order".to_string(), self.order.clone()));
        if self.sorting == "toplist" {
            pairs.push(("topRange".to_string(), self.topRange.clone()));
        }
        if let Some(hex) = self.colorHex.as_deref() {
            let clean = hex.trim().trim_start_matches('#').to_lowercase();
            if clean.len() == 6 && clean.chars().all(|c| c.is_ascii_hexdigit()) {
                pairs.push(("colors".to_string(), clean));
            }
        }
        if self.aiArtFilter {
            pairs.push(("ai_art_filter".to_string(), "1".to_string()));
        }
        if !self.resolutions.trim().is_empty() {
            pairs.push(("resolutions".to_string(), self.resolutions.trim().to_string()));
        } else if !self.atleast.trim().is_empty() {
            pairs.push(("atleast".to_string(), self.atleast.trim().to_string()));
        }
        if !self.ratios.is_empty() {
            pairs.push(("ratios".to_string(), self.ratios.join(",")));
        }
        if self.sorting == "random" {
            if let Some(s) = seed.filter(|s| !s.trim().is_empty()) {
                pairs.push(("seed".to_string(), s.to_string()));
            }
        }
        pairs.push(("page".to_string(), page.max(1).to_string()));
        pairs
    }
}

pub fn merge_blocked_terms(query: &str, blocked: &[String]) -> String {
    let mut result = query.trim().to_string();
    let mut existing_lower: Vec<String> = split_query_tokens(&result)
        .into_iter()
        .map(|t| t.to_lowercase())
        .collect();

    for raw in blocked {
        let mut clean = raw.trim().trim_start_matches(['+', '-']).trim();
        if clean.len() >= 2 && clean.starts_with('"') && clean.ends_with('"') {
            clean = clean[1..clean.len() - 1].trim();
        }
        if clean.is_empty() {
            continue;
        }
        let formatted = if clean.chars().any(char::is_whitespace) {
            format!("-\"{clean}\"")
        } else {
            format!("-{clean}")
        };
        let lower_token = formatted.to_lowercase();
        if existing_lower.iter().any(|t| t == &lower_token) {
            continue;
        }
        if !result.is_empty() {
            result.push(' ');
        }
        result.push_str(&formatted);
        existing_lower.push(lower_token);
    }
    result
}

fn split_query_tokens(input: &str) -> Vec<String> {
    let mut tokens = Vec::new();
    let mut current = String::new();
    let mut in_quotes = false;
    for ch in input.chars() {
        match ch {
            '"' => {
                in_quotes = !in_quotes;
                current.push(ch);
            }
            c if c.is_whitespace() && !in_quotes => {
                if !current.is_empty() {
                    tokens.push(std::mem::take(&mut current));
                }
            }
            _ => current.push(ch),
        }
    }
    if !current.is_empty() {
        tokens.push(current);
    }
    tokens
}

#[allow(non_snake_case)]
#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct FilterPreset {
    pub id: String,
    pub name: String,
    pub filter: SearchFilter,
    #[serde(default)]
    pub createdAt: i64,
}

#[allow(non_snake_case)]
#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ReleaseUpdateInfo {
    pub currentVersion: String,
    pub latestVersion: String,
    pub hasUpdate: bool,
    pub releaseUrl: String,
    pub releaseNotes: String,
    pub publishedAt: String,
}

#[allow(non_snake_case)]
#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct MonitorAutoRule {
    pub monitorId: String,
    #[serde(default = "bool_true")]
    pub enabled: bool,
    #[serde(default = "default_auto_source")]
    pub source: String, // "toplist" | "bookmarks" | "custom"
    #[serde(default)]
    pub query: String,
    #[serde(default = "default_ratio_mode")]
    pub ratioMode: String, // "auto" | "landscape" | "portrait" | "any"
    #[serde(default = "default_fit_mode")]
    pub fitMode: String, // "fill" | "fit" | "center" | "span"
}

fn default_ratio_mode() -> String {
    "auto".to_string()
}

fn default_sync_version() -> u32 {
    1
}

#[allow(non_snake_case)]
#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct SyncBundle {
    #[serde(default = "default_sync_version")]
    pub schemaVersion: u32,
    #[serde(default)]
    pub updatedAt: i64,
    #[serde(default)]
    pub bookmarks: Vec<BookmarkEntry>,
    #[serde(default)]
    pub presets: Vec<FilterPreset>,
    #[serde(default)]
    pub blockedTerms: Vec<String>,
}

#[allow(non_snake_case)]
#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct WebDavSyncResult {
    pub addedBookmarks: usize,
    pub addedPresets: usize,
    pub addedBlocked: usize,
    pub totalBookmarks: usize,
    pub totalPresets: usize,
    pub totalBlocked: usize,
    pub message: String,
}

#[allow(non_snake_case)]
#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct MonitorInfo {
    pub index: usize,
    pub id: String,
    pub label: String,
    pub x: i32,
    pub y: i32,
    pub width: u32,
    pub height: u32,
    pub isPrimary: bool,
}

#[allow(non_snake_case)]
#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct AppSettings {
    #[serde(default)]
    pub apiKey: String,
    #[serde(default = "default_theme")]
    pub themeMode: String, // "dark" | "light" | "system"
    #[serde(default = "default_columns")]
    pub columns: String, // "auto" | "3" | "4" | "5" | "6"
    #[serde(default)]
    pub showResolutionBadge: bool,
    #[serde(default)]
    pub showFileSizeBadge: bool,
    #[serde(default = "bool_true")]
    pub showNsfwBorder: bool,
    #[serde(default)]
    pub aiArtFilterDefault: bool,
    #[serde(default)]
    pub downloadDir: String,
    #[serde(default = "default_filename_pattern")]
    pub filenamePattern: String, // "id" | "id_resolution"
    #[serde(default = "bool_true")]
    pub skipIfExists: bool,
    #[serde(default = "default_proxy_mode")]
    pub proxyMode: String, // "system" | "manual" | "direct"
    #[serde(default = "default_proxy_type")]
    pub proxyType: String, // "http" | "socks5"
    #[serde(default)]
    pub proxyHost: String,
    #[serde(default = "default_proxy_port")]
    pub proxyPort: u16,
    #[serde(default = "bool_true")]
    pub closeToTray: bool,
    #[serde(default)]
    pub launchAtStartup: bool,
    #[serde(default)]
    pub autoWallpaperEnabled: bool,
    #[serde(default = "default_auto_interval")]
    pub autoWallpaperIntervalMinutes: u32,
    #[serde(default = "default_auto_source")]
    pub autoWallpaperSource: String, // "toplist" | "bookmarks" | "custom"
    #[serde(default)]
    pub autoWallpaperQuery: String,
    #[serde(default)]
    pub autoWallpaperMonitorId: Option<String>, // None = all monitors
    #[serde(default = "default_fit_mode")]
    pub autoWallpaperFitMode: String, // "fill" | "fit" | "center" | "span"
    #[serde(default)]
    pub autoWallpaperPaused: bool,
    #[serde(default)]
    pub blockedTerms: Vec<String>,
    #[serde(default = "bool_true")]
    pub globalNextWallpaperHotkey: bool,
    #[serde(default)]
    pub autoWallpaperPerMonitor: bool,
    #[serde(default)]
    pub autoWallpaperMonitorRules: Vec<MonitorAutoRule>,
    #[serde(default)]
    pub webdavUrl: String,
    #[serde(default)]
    pub webdavUsername: String,
    #[serde(default)]
    pub webdavPassword: String,
}

fn default_theme() -> String {
    "dark".to_string()
}
fn default_columns() -> String {
    "auto".to_string()
}
fn default_filename_pattern() -> String {
    "id".to_string()
}
fn default_proxy_mode() -> String {
    "system".to_string()
}
fn default_proxy_type() -> String {
    "http".to_string()
}
fn default_proxy_port() -> u16 {
    7890
}
fn default_auto_interval() -> u32 {
    60
}
fn default_auto_source() -> String {
    "toplist".to_string()
}
fn default_fit_mode() -> String {
    "fill".to_string()
}

impl Default for AppSettings {
    fn default() -> Self {
        Self {
            apiKey: String::new(),
            themeMode: default_theme(),
            columns: default_columns(),
            showResolutionBadge: false,
            showFileSizeBadge: false,
            showNsfwBorder: true,
            aiArtFilterDefault: false,
            downloadDir: String::new(),
            filenamePattern: default_filename_pattern(),
            skipIfExists: true,
            proxyMode: default_proxy_mode(),
            proxyType: default_proxy_type(),
            proxyHost: String::new(),
            proxyPort: default_proxy_port(),
            closeToTray: true,
            launchAtStartup: false,
            autoWallpaperEnabled: false,
            autoWallpaperIntervalMinutes: default_auto_interval(),
            autoWallpaperSource: default_auto_source(),
            autoWallpaperQuery: String::new(),
            autoWallpaperMonitorId: None,
            autoWallpaperFitMode: default_fit_mode(),
            autoWallpaperPaused: false,
            blockedTerms: Vec::new(),
            globalNextWallpaperHotkey: true,
            autoWallpaperPerMonitor: false,
            autoWallpaperMonitorRules: Vec::new(),
            webdavUrl: String::new(),
            webdavUsername: String::new(),
            webdavPassword: String::new(),
        }
    }
}

#[allow(non_snake_case)]
#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ConnectivityResult {
    pub success: bool,
    pub latencyMs: u64,
    pub message: String,
    pub proxyUsed: String,
}

#[allow(non_snake_case)]
#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct DownloadResult {
    pub path: String,
    pub fileName: String,
    pub skipped: bool,
}
