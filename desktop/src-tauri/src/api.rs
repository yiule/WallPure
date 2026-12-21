use crate::models::{
    AppSettings, CollectionsResponseDto, ConnectivityResult, SearchFilter, SearchResponseDto,
    UserSettingsResponseDto, WallpaperDetailResponseDto, WallpaperDto,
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
            .user_agent("WallPure-Desktop/1.0.1 (Windows)")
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
        let pairs = filter.to_query_pairs(page, has_key, seed);
        let url = format!("{BASE_URL}/search");
        let resp = self.get_with_retry(settings, &url, &pairs).await?;
        Self::parse_json(resp, "搜索结果").await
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
