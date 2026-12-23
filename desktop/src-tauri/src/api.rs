use crate::models::{
    AppSettings, CollectionsResponseDto, ConnectivityResult, ReleaseUpdateInfo, SearchFilter,
    SearchResponseDto, SyncBundle, UserSettingsResponseDto, WallpaperDetailResponseDto,
    WallpaperDto,
};
use crate::storage::{evict_image_cache_if_needed, MAX_IMAGE_CACHE_BYTES};
use crate::wallpaper_win;
use futures_util::StreamExt;
use reqwest::{Client, Proxy, Response};
use serde::de::DeserializeOwned;
use std::path::{Path, PathBuf};
use std::sync::Mutex;
use std::time::{Duration, Instant};
use tokio::io::AsyncWriteExt;
use url::Url;

const BASE_URL: &str = "https://wallhaven.cc/api/v1";

pub struct WallhavenClient {
    throttle: Mutex<Instant>,
}

impl WallhavenClient {
    pub fn new() -> Self {
        Self {
            throttle: Mutex::new(Instant::now() - Duration::from_secs(5)),
        }
    }

    fn resolve_proxy(settings: &AppSettings) -> Option<String> {
        match settings.proxyMode.as_str() {
            "direct" => None,
            "manual" => {
                let host = settings.proxyHost.trim();
                if host.is_empty() || settings.proxyPort == 0 {
                    None
                } else {
                    let scheme = if settings.proxyType.eq_ignore_ascii_case("socks5") {
                        "socks5h"
                    } else {
                        "http"
                    };
                    Some(format!("{scheme}://{host}:{}", settings.proxyPort))
                }
            }
            _ => wallpaper_win::read_windows_system_proxy(),
        }
    }

    fn build_http_client(&self, settings: &AppSettings) -> Result<(Client, String), String> {
        let mut builder = Client::builder()
            .user_agent(format!("WallPure-Desktop/{} (Windows)", env!("CARGO_PKG_VERSION")))
            .connect_timeout(Duration::from_secs(15))
            .timeout(Duration::from_secs(45));

        let proxy_desc = match settings.proxyMode.as_str() {
            "direct" => {
                builder = builder.no_proxy();
                "直连".to_string()
            }
            _ => {
                if let Some(proxy_url) = Self::resolve_proxy(settings) {
                    let proxy = Proxy::all(&proxy_url)
                        .map_err(|e| format!("代理地址无效 ({proxy_url}): {e}"))?;
                    builder = builder.proxy(proxy);
                    proxy_url
                } else {
                    "直连（未检测到系统代理）".to_string()
                }
            }
        };

        let client = builder
            .build()
            .map_err(|e| format!("初始化网络客户端失败: {e}"))?;
        Ok((client, proxy_desc))
    }

    async fn wait_rate_limit(&self) {
        let wait_dur = {
            let mut last = self.throttle.lock().unwrap();
            let now = Instant::now();
            let elapsed = now.saturating_duration_since(*last);
            let min_gap = Duration::from_millis(250);
            if elapsed < min_gap {
                let w = min_gap - elapsed;
                *last = now + w;
                w
            } else {
                *last = now;
                Duration::ZERO
            }
        };
        if !wait_dur.is_zero() {
            tokio::time::sleep(wait_dur).await;
        }
    }

    async fn get_with_retry(
        &self,
        settings: &AppSettings,
        url: &str,
        query: &[(String, String)],
    ) -> Result<Response, String> {
        let (client, _) = self.build_http_client(settings)?;
        let api_key = settings.apiKey.trim().to_string();

        for attempt in 0..=2u32 {
            self.wait_rate_limit().await;
            let mut req = client.get(url).query(query);
            if !api_key.is_empty() {
                req = req.header("X-API-Key", &api_key);
            }
            let resp = req.send().await.map_err(|e| format!("网络请求失败: {e}"))?;
            match resp.status().as_u16() {
                429 => {
                    if attempt >= 2 {
                        return Err("请求过于频繁（429），请稍后重试".to_string());
                    }
                    let retry_sec = resp
                        .headers()
                        .get("retry-after")
                        .and_then(|v| v.to_str().ok())
                        .and_then(|s| s.parse::<u64>().ok())
                        .map(|s| s.clamp(1, 5))
                        .unwrap_or(1 << attempt);
                    tokio::time::sleep(Duration::from_secs(retry_sec)).await;
                }
                401 => return Err("API 密钥无效或无权限访问（401）".to_string()),
                404 => return Err("未找到对应资源（404）".to_string()),
                s if !(200..300).contains(&s) => return Err(format!("服务端返回错误（HTTP {s}）")),
                _ => return Ok(resp),
            }
        }
        Err("请求失败，请重试".to_string())
    }

    async fn parse_json<T: DeserializeOwned>(resp: Response, label: &str) -> Result<T, String> {
        let body = resp
            .text()
            .await
            .map_err(|e| format!("读取{label}响应失败: {e}"))?;
        serde_json::from_str::<T>(&body).map_err(|e| format!("解析{label}失败: {e}"))
    }

    pub async fn search(
        &self,
        settings: &AppSettings,
        filter: &SearchFilter,
        page: u32,
        seed: Option<&str>,
    ) -> Result<SearchResponseDto, String> {
        let has_key = !settings.apiKey.trim().is_empty();
        let pairs = filter.to_query_pairs_with_blocked(page, has_key, seed, &settings.blockedTerms);
        let url = format!("{BASE_URL}/search");
        let resp = self.get_with_retry(settings, &url, &pairs).await?;
        Self::parse_json(resp, "搜索结果").await
    }

    pub fn is_newer_version(current: &str, latest: &str) -> bool {
        let parse = |raw: &str| -> Vec<u64> {
            raw.trim()
                .trim_start_matches(['v', 'V'])
                .split('-')
                .next()
                .unwrap_or("")
                .split('.')
                .map(|part| part.trim().parse::<u64>().unwrap_or(0))
                .collect()
        };
        let cur = parse(current);
        let lat = parse(latest);
        let max_len = cur.len().max(lat.len());
        for i in 0..max_len {
            let c = *cur.get(i).unwrap_or(&0);
            let l = *lat.get(i).unwrap_or(&0);
            if l != c {
                return l > c;
            }
        }
        false
    }

    pub fn parse_release_tag_from_url(url: &str) -> Option<String> {
        let marker = "/releases/tag/";
        let idx = url.find(marker)?;
        let rest = &url[idx + marker.len()..];
        let tag = rest
            .split(['?', '#', '/'])
            .next()
            .unwrap_or("")
            .trim();
        if tag.is_empty() {
            None
        } else {
            Some(tag.to_string())
        }
    }

    async fn check_latest_release_via_redirect(
        client: &Client,
        current: String,
    ) -> Result<ReleaseUpdateInfo, String> {
        let resp = client
            .head("https://github.com/yiule/WallPure/releases/latest")
            .send()
            .await
            .map_err(|e| format!("检查更新失败: {e}"))?;
        let final_url = resp.url().as_str().to_string();
        let Some(tag) = Self::parse_release_tag_from_url(&final_url) else {
            return Err("仓库暂无已发布的 Release 版本".to_string());
        };
        let latest = tag.trim_start_matches(['v', 'V']).to_string();
        Ok(ReleaseUpdateInfo {
            hasUpdate: !latest.is_empty() && Self::is_newer_version(&current, &latest),
            currentVersion: current,
            latestVersion: if latest.is_empty() { tag.clone() } else { latest },
            releaseUrl: format!("https://github.com/yiule/WallPure/releases/tag/{tag}"),
            releaseNotes: "已通过 GitHub 页面直连完成版本检测（API 当前限流），点击前往下载查看完整更新说明。".to_string(),
            publishedAt: String::new(),
        })
    }

    pub async fn check_latest_release(
        &self,
        settings: &AppSettings,
    ) -> Result<ReleaseUpdateInfo, String> {
        let (client, _) = self.build_http_client(settings)?;
        let current = env!("CARGO_PKG_VERSION").to_string();
        let resp = client
            .get("https://api.github.com/repos/yiule/WallPure/releases/latest")
            .header("Accept", "application/vnd.github+json")
            .send()
            .await
            .map_err(|e| format!("检查更新失败: {e}"))?;
        let status = resp.status().as_u16();
        if status == 404 {
            return Err("仓库暂无已发布的 Release 版本".to_string());
        }
        if !resp.status().is_success() {
            return Self::check_latest_release_via_redirect(&client, current).await;
        }
        let body = resp
            .text()
            .await
            .map_err(|e| format!("读取更新信息失败: {e}"))?;
        let val: serde_json::Value =
            serde_json::from_str(&body).map_err(|e| format!("解析更新信息失败: {e}"))?;

        let tag = val
            .get("tag_name")
            .and_then(|v| v.as_str())
            .unwrap_or("")
            .trim()
            .to_string();
        let latest = tag.trim_start_matches(['v', 'V']).to_string();
        let release_url = val
            .get("html_url")
            .and_then(|v| v.as_str())
            .filter(|u| u.starts_with("https://github.com/"))
            .unwrap_or("https://github.com/yiule/WallPure/releases")
            .to_string();
        let notes = val
            .get("body")
            .and_then(|v| v.as_str())
            .unwrap_or("")
            .to_string();
        let published_at = val
            .get("published_at")
            .and_then(|v| v.as_str())
            .unwrap_or("")
            .to_string();

        Ok(ReleaseUpdateInfo {
            hasUpdate: !latest.is_empty() && Self::is_newer_version(&current, &latest),
            currentVersion: current,
            latestVersion: if latest.is_empty() { tag } else { latest },
            releaseUrl: release_url,
            releaseNotes: notes,
            publishedAt: published_at,
        })
    }

    pub fn resolve_webdav_file_url(raw_url: &str) -> Result<String, String> {
        let trimmed = raw_url.trim();
        if trimmed.is_empty() {
            return Err("请先填写 WebDAV 地址".to_string());
        }
        let parsed = Url::parse(trimmed).map_err(|e| format!("WebDAV 地址无效: {e}"))?;
        match parsed.scheme() {
            "http" | "https" => {}
            other => return Err(format!("不支持的协议 ({other})，请使用 http:// 或 https://")),
        }
        let path_lower = parsed.path().to_ascii_lowercase();
        if path_lower.ends_with(".json") {
            return Ok(parsed.to_string());
        }
        let mut base = parsed.to_string();
        if !base.ends_with('/') {
            base.push('/');
        }
        base.push_str("wallpure-sync.json");
        Ok(base)
    }

    fn apply_basic_auth(req: reqwest::RequestBuilder, settings: &AppSettings) -> reqwest::RequestBuilder {
        let user = settings.webdavUsername.trim();
        if !user.is_empty() {
            req.basic_auth(user, Some(settings.webdavPassword.as_str()))
        } else {
            req
        }
    }

    fn parent_dir_url(file_url: &str) -> Option<String> {
        let pos = file_url.rfind('/')?;
        let dir = &file_url[..=pos];
        if dir.starts_with("http://") || dir.starts_with("https://") {
            Some(dir.to_string())
        } else {
            None
        }
    }

    pub async fn webdav_test(&self, settings: &AppSettings) -> Result<String, String> {
        let file_url = Self::resolve_webdav_file_url(&settings.webdavUrl)?;
        let (client, _) = self.build_http_client(settings)?;

        let dir_url = Self::parent_dir_url(&file_url).unwrap_or_else(|| file_url.clone());
        let opts_method = reqwest::Method::from_bytes(b"OPTIONS").unwrap_or(reqwest::Method::GET);
        let opts_res = Self::apply_basic_auth(client.request(opts_method, &dir_url), settings)
            .send()
            .await;

        if let Ok(resp) = opts_res {
            let code = resp.status().as_u16();
            if code == 401 || code == 403 {
                return Err(format!("WebDAV 鉴权失败（HTTP {code}），请检查用户名/应用密码"));
            }
            if (200..300).contains(&code) {
                return Ok(format!("WebDAV 连接成功（HTTP {code}）"));
            }
        }

        let resp = Self::apply_basic_auth(client.get(&file_url), settings)
            .send()
            .await
            .map_err(|e| format!("连接 WebDAV 失败: {e}"))?;
        let code = resp.status().as_u16();
        match code {
            200..=299 => Ok("WebDAV 连接成功（已找到云端备份文件）".to_string()),
            404 => Ok("WebDAV 连接与鉴权成功（云端尚无备份文件，可直接同步上传）".to_string()),
            401 | 403 => Err(format!("WebDAV 鉴权失败（HTTP {code}），请检查用户名/应用密码")),
            _ => Err(format!("WebDAV 响应异常（HTTP {code}）")),
        }
    }

    pub async fn webdav_upload_bundle(
        &self,
        settings: &AppSettings,
        bundle: &SyncBundle,
    ) -> Result<(), String> {
        let file_url = Self::resolve_webdav_file_url(&settings.webdavUrl)?;
        let (client, _) = self.build_http_client(settings)?;
        let payload = serde_json::to_string_pretty(bundle).map_err(|e| e.to_string())?;

        let resp = Self::apply_basic_auth(
            client
                .put(&file_url)
                .header(reqwest::header::CONTENT_TYPE, "application/json; charset=utf-8")
                .body(payload.clone()),
            settings,
        )
        .send()
        .await
        .map_err(|e| format!("上传 WebDAV 失败: {e}"))?;

        if resp.status().as_u16() == 409 {
            if let Some(dir_url) = Self::parent_dir_url(&file_url) {
                if let Ok(mkcol) = reqwest::Method::from_bytes(b"MKCOL") {
                    let _ = Self::apply_basic_auth(client.request(mkcol, &dir_url), settings)
                        .send()
                        .await;
                }
            }
            let retry = Self::apply_basic_auth(
                client
                    .put(&file_url)
                    .header(reqwest::header::CONTENT_TYPE, "application/json; charset=utf-8")
                    .body(payload),
                settings,
            )
            .send()
            .await
            .map_err(|e| format!("重试上传 WebDAV 失败: {e}"))?;
            if !retry.status().is_success() {
                return Err(format!("上传 WebDAV 失败（HTTP {}）", retry.status().as_u16()));
            }
            return Ok(());
        }

        let code = resp.status().as_u16();
        if code == 401 || code == 403 {
            return Err(format!("WebDAV 鉴权失败（HTTP {code}），请检查用户名/应用密码"));
        }
        if !resp.status().is_success() {
            return Err(format!("上传 WebDAV 失败（HTTP {code}）"));
        }
        Ok(())
    }

    pub async fn webdav_download_bundle(
        &self,
        settings: &AppSettings,
    ) -> Result<Option<SyncBundle>, String> {
        let file_url = Self::resolve_webdav_file_url(&settings.webdavUrl)?;
        let (client, _) = self.build_http_client(settings)?;

        let resp = Self::apply_basic_auth(client.get(&file_url), settings)
            .send()
            .await
            .map_err(|e| format!("拉取 WebDAV 失败: {e}"))?;
        let code = resp.status().as_u16();
        if code == 404 {
            return Ok(None);
        }
        if code == 401 || code == 403 {
            return Err(format!("WebDAV 鉴权失败（HTTP {code}），请检查用户名/应用密码"));
        }
        if !resp.status().is_success() {
            return Err(format!("拉取 WebDAV 失败（HTTP {code}）"));
        }
        let body = resp
            .text()
            .await
            .map_err(|e| format!("读取 WebDAV 备份失败: {e}"))?;
        let bundle: SyncBundle =
            serde_json::from_str(&body).map_err(|e| format!("解析 WebDAV 备份 JSON 失败: {e}"))?;
        Ok(Some(bundle))
    }

    pub async fn get_detail(
        &self,
        settings: &AppSettings,
        id: &str,
    ) -> Result<WallpaperDto, String> {
        let url = format!("{BASE_URL}/w/{}", id.trim());
        let resp = self.get_with_retry(settings, &url, &[]).await?;
        let parsed: WallpaperDetailResponseDto = Self::parse_json(resp, "壁纸详情").await?;
        Ok(parsed.data)
    }

    pub async fn verify_api_key(&self, settings: &AppSettings) -> Result<UserSettingsResponseDto, String> {
        let url = format!("{BASE_URL}/settings");
        let resp = self.get_with_retry(settings, &url, &[]).await?;
        Self::parse_json(resp, "账号设置").await
    }

    pub async fn get_user_collections(
        &self,
        settings: &AppSettings,
        username: &str,
    ) -> Result<CollectionsResponseDto, String> {
        let url = format!("{BASE_URL}/collections/{}", username.trim());
        let resp = self.get_with_retry(settings, &url, &[]).await?;
        Self::parse_json(resp, "收藏夹列表").await
    }

    pub async fn get_collection_wallpapers(
        &self,
        settings: &AppSettings,
        username: &str,
        collection_id: i64,
        page: u32,
    ) -> Result<SearchResponseDto, String> {
        let url = format!("{BASE_URL}/collections/{}/{}", username.trim(), collection_id);
        let pairs = vec![("page".to_string(), page.max(1).to_string())];
        let resp = self.get_with_retry(settings, &url, &pairs).await?;
        Self::parse_json(resp, "收藏夹壁纸").await
    }

    pub async fn check_connectivity(&self, settings: &AppSettings) -> ConnectivityResult {
        let start = Instant::now();
        let (client, proxy_desc) = match self.build_http_client(settings) {
            Ok(v) => v,
            Err(err) => {
                return ConnectivityResult {
                    success: false,
                    latencyMs: 0,
                    message: err,
                    proxyUsed: settings.proxyMode.clone(),
                };
            }
        };
        let url = format!("{BASE_URL}/search?page=1&purity=100");
        match client.get(&url).send().await {
            Ok(resp) => {
                let latency = start.elapsed().as_millis() as u64;
                if resp.status().is_success() {
                    ConnectivityResult {
                        success: true,
                        latencyMs: latency,
                        message: format!("连接成功（HTTP {}，耗时 {}ms）", resp.status().as_u16(), latency),
                        proxyUsed: proxy_desc,
                    }
                } else {
                    ConnectivityResult {
                        success: false,
                        latencyMs: latency,
                        message: format!("响应异常（HTTP {}）", resp.status().as_u16()),
                        proxyUsed: proxy_desc,
                    }
                }
            }
            Err(e) => ConnectivityResult {
                success: false,
                latencyMs: start.elapsed().as_millis() as u64,
                message: format!("连接失败：{e}"),
                proxyUsed: proxy_desc,
            },
        }
    }

    pub async fn download_to_dir(
        &self,
        settings: &AppSettings,
        wallpaper: &WallpaperDto,
        dir: &Path,
    ) -> Result<(PathBuf, String, bool), String> {
        tokio::fs::create_dir_all(dir)
            .await
            .map_err(|e| format!("创建下载目录失败: {e}"))?;

        let ext = wallpaper.file_extension();
        let file_name = if settings.filenamePattern == "id_resolution" && !wallpaper.resolution.is_empty() {
            format!("wallhaven-{}-{}.{}", wallpaper.id, wallpaper.resolution, ext)
        } else {
            format!("wallhaven-{}.{}", wallpaper.id, ext)
        };
        let dest = dir.join(&file_name);
        if settings.skipIfExists && dest.is_file() {
            return Ok((dest, file_name, true));
        }

        let download_url = if !wallpaper.path.trim().is_empty() {
            wallpaper.path.as_str()
        } else if !wallpaper.thumbs.original.trim().is_empty() {
            wallpaper.thumbs.original.as_str()
        } else {
            wallpaper.thumbs.large.as_str()
        };
        if download_url.is_empty() {
            return Err("该壁纸缺少有效下载地址".to_string());
        }

        let (client, _) = self.build_http_client(settings)?;
        let resp = client
            .get(download_url)
            .send()
            .await
            .map_err(|e| format!("下载请求失败: {e}"))?;
        if !resp.status().is_success() {
            return Err(format!("下载失败（HTTP {}）", resp.status().as_u16()));
        }

        let tmp = dir.join(format!("{file_name}.part"));
        let mut file = tokio::fs::File::create(&tmp)
            .await
            .map_err(|e| format!("创建临时文件失败: {e}"))?;
        let mut stream = resp.bytes_stream();
        while let Some(chunk) = stream.next().await {
            let bytes = chunk.map_err(|e| format!("读取下载流失败: {e}"))?;
            file.write_all(&bytes)
                .await
                .map_err(|e| format!("写入文件失败: {e}"))?;
        }
        file.flush().await.map_err(|e| e.to_string())?;
        drop(file);

        if dest.exists() {
            let _ = tokio::fs::remove_file(&dest).await;
        }
        tokio::fs::rename(&tmp, &dest)
            .await
            .map_err(|e| format!("保存文件失败: {e}"))?;
        Ok((dest, file_name, false))
    }

    pub fn is_allowed_image_url(raw_url: &str) -> bool {
        let Ok(parsed) = Url::parse(raw_url) else {
            return false;
        };
        if parsed.scheme() != "https" {
            return false;
        }
        let Some(host) = parsed.host_str() else {
            return false;
        };
        let lower = host.to_ascii_lowercase();
        lower == "wallhaven.cc" || lower.ends_with(".wallhaven.cc")
    }

    fn fnv1a_hex(input: &str) -> String {
        let mut hash: u64 = 0xcbf29ce484222325;
        for b in input.as_bytes() {
            hash ^= *b as u64;
            hash = hash.wrapping_mul(0x100000001b3);
        }
        format!("{hash:016x}")
    }

    fn guess_ext_and_mime(url: &str, content_type: Option<&str>) -> (&'static str, &'static str) {
        if let Some(ct) = content_type {
            let lower = ct.to_ascii_lowercase();
            if lower.contains("png") {
                return ("png", "image/png");
            }
            if lower.contains("webp") {
                return ("webp", "image/webp");
            }
            if lower.contains("gif") {
                return ("gif", "image/gif");
            }
            if lower.contains("jpeg") || lower.contains("jpg") {
                return ("jpg", "image/jpeg");
            }
        }
        let path_part = url.split('?').next().unwrap_or(url).to_ascii_lowercase();
        if path_part.ends_with(".png") {
            ("png", "image/png")
        } else if path_part.ends_with(".webp") {
            ("webp", "image/webp")
        } else if path_part.ends_with(".gif") {
            ("gif", "image/gif")
        } else {
            ("jpg", "image/jpeg")
        }
    }

    pub async fn fetch_image_cached(
        &self,
        settings: &AppSettings,
        cache_dir: &Path,
        image_url: &str,
    ) -> Result<(Vec<u8>, String), String> {
        if !Self::is_allowed_image_url(image_url) {
            return Err("拒绝加载非 Wallhaven HTTPS 图片地址".to_string());
        }
        let hash = Self::fnv1a_hex(image_url);
        let (guess_ext, guess_mime) = Self::guess_ext_and_mime(image_url, None);
        let guess_path = cache_dir.join(format!("{hash}.{guess_ext}"));
        if guess_path.is_file() {
            if let Ok(bytes) = tokio::fs::read(&guess_path).await {
                if !bytes.is_empty() {
                    return Ok((bytes, guess_mime.to_string()));
                }
            }
        }

        let _ = tokio::fs::create_dir_all(cache_dir).await;
        let (client, _) = self.build_http_client(settings)?;
        let resp = client
            .get(image_url)
            .send()
            .await
            .map_err(|e| format!("代理拉取图片失败: {e}"))?;
        if !resp.status().is_success() {
            return Err(format!("图片响应异常（HTTP {}）", resp.status().as_u16()));
        }
        let ct = resp
            .headers()
            .get(reqwest::header::CONTENT_TYPE)
            .and_then(|v| v.to_str().ok())
            .map(|s| s.to_string());
        let (ext, mime) = Self::guess_ext_and_mime(image_url, ct.as_deref());
        let bytes = resp
            .bytes()
            .await
            .map_err(|e| format!("读取图片内容失败: {e}"))?
            .to_vec();

        if !bytes.is_empty() {
            let final_path = cache_dir.join(format!("{hash}.{ext}"));
            let tmp_path = cache_dir.join(format!("{hash}.{ext}.part"));
            if tokio::fs::write(&tmp_path, &bytes).await.is_ok() {
                let _ = tokio::fs::rename(&tmp_path, &final_path).await;
                evict_image_cache_if_needed(cache_dir, MAX_IMAGE_CACHE_BYTES);
            }
        }
        Ok((bytes, mime.to_string()))
    }
}
