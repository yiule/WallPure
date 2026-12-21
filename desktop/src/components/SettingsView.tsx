import { useEffect, useState } from "react";
import { open } from "@tauri-apps/plugin-dialog";
import { Eye, EyeOff, FolderOpen, Loader2, Play, ShieldCheck, Trash2, Wifi } from "lucide-react";
import { api } from "../lib/tauri";
import { formatFileSize } from "../lib/presets";
import type { AppSettings, FitMode, MonitorInfo } from "../types";

interface SettingsViewProps {
  settings: AppSettings;
  defaultDownloadDir: string;
  monitors: MonitorInfo[];
  onSave: (next: AppSettings) => Promise<void>;
  onToast: (msg: string) => void;
}

export function SettingsView({
  settings,
  defaultDownloadDir,
  monitors,
  onSave,
  onToast,
}: SettingsViewProps) {
  const [apiKeyDraft, setApiKeyDraft] = useState(settings.apiKey);
  const [showKey, setShowKey] = useState(false);
  const [verifying, setVerifying] = useState(false);
  const [keyStatus, setKeyStatus] = useState<string | null>(null);

  const [testingNet, setTestingNet] = useState(false);
  const [netStatus, setNetStatus] = useState<string | null>(null);
  const [proxyHost, setProxyHost] = useState(settings.proxyHost);
  const [proxyPort, setProxyPort] = useState(String(settings.proxyPort));
  const [autoQuery, setAutoQuery] = useState(settings.autoWallpaperQuery);
  const [cacheBytes, setCacheBytes] = useState(0);

  useEffect(() => {
    api.getImageCacheBytes().then(setCacheBytes).catch(() => {});
  }, []);

  const update = (patch: Partial<AppSettings>) => {
    void onSave({ ...settings, ...patch });
  };

  return (
    <div className="settings-scroll">
      <div className="settings-inner">
        <h1>设置</h1>

        <section className="settings-group">
          <h2>Wallhaven API 密钥</h2>
          <p className="group-desc">配置后立即生效，解锁 NSFW 分级和个人私密收藏夹。</p>
          <div className="inline-add">
            <div className="input-with-clear flex-1">
              <input
                type={showKey ? "text" : "password"}
                className="text-input"
                value={apiKeyDraft}
                onChange={(e) => setApiKeyDraft(e.target.value.trim())}
                placeholder="输入 Wallhaven API Key"
              />
              <button
                className="clear-inline"
                onClick={() => setShowKey((v) => !v)}
                aria-label="切换显示"
              >
                {showKey ? <EyeOff size={14} /> : <Eye size={14} />}
              </button>
            </div>
            <button
              className="primary-btn"
              disabled={verifying}
              onClick={async () => {
                await onSave({ ...settings, apiKey: apiKeyDraft });
                if (!apiKeyDraft) {
                  setKeyStatus("已清除 API Key");
                  return;
                }
                setVerifying(true);
                setKeyStatus(null);
                try {
                  const res = await api.verifyApiKey(apiKeyDraft);
                  setKeyStatus(`校验通过（每页默认 ${res.per_page} 张）`);
                } catch (e) {
                  setKeyStatus(`校验失败：${String(e)}`);
                } finally {
                  setVerifying(false);
                }
              }}
            >
              {verifying ? <Loader2 size={14} className="spin" /> : <ShieldCheck size={14} />}
              <span>保存并校验</span>
            </button>
          </div>
          {keyStatus && <p className="status-text">{keyStatus}</p>}
        </section>

        <section className="settings-group">
          <h2>外观与画廊显示</h2>
          <div className="setting-row">
            <span>主题模式</span>
            <div className="segmented">
              {(
                [
                  ["dark", "深色"],
                  ["light", "浅色"],
                  ["system", "跟随系统"],
                ] as const
              ).map(([mode, label]) => (
                <button
                  key={mode}
                  className={settings.themeMode === mode ? "active" : ""}
                  onClick={() => update({ themeMode: mode })}
                >
                  {label}
                </button>
              ))}
            </div>
          </div>

          <div className="setting-row">
            <span>瀑布流列数</span>
            <div className="chip-row">
              {(["auto", "3", "4", "5", "6"] as const).map((c) => (
                <button
                  key={c}
                  className={`chip ${settings.columns === c ? "active" : ""}`}
                  onClick={() => update({ columns: c })}
                >
                  {c === "auto" ? "自适应" : `${c} 列`}
                </button>
              ))}
            </div>
          </div>

          <label className="toggle-row">
            <span>卡片左上角显示分辨率</span>
            <input
              type="checkbox"
              checked={settings.showResolutionBadge}
              onChange={(e) => update({ showResolutionBadge: e.target.checked })}
            />
          </label>
          <label className="toggle-row">
            <span>卡片左上角显示文件大小</span>
            <input
              type="checkbox"
              checked={settings.showFileSizeBadge}
              onChange={(e) => update({ showFileSizeBadge: e.target.checked })}
            />
          </label>
          <label className="toggle-row">
            <span>NSFW / Sketchy 彩色边框标注</span>
            <input
              type="checkbox"
              checked={settings.showNsfwBorder}
              onChange={(e) => update({ showNsfwBorder: e.target.checked })}
            />
          </label>
          <label className="toggle-row">
            <span>打开列表时默认隐藏 AI 创作壁纸</span>
            <input
              type="checkbox"
              checked={settings.aiArtFilterDefault}
              onChange={(e) => update({ aiArtFilterDefault: e.target.checked })}
            />
          </label>
        </section>

        <section className="settings-group">
          <h2>下载与存储</h2>
          <div className="setting-row">
            <div>
              <div>保存目录</div>
              <div className="group-desc">{settings.downloadDir || defaultDownloadDir}</div>
            </div>
            <div className="row-actions">
              <button
                className="ghost-btn"
                onClick={async () => {
                  const dir = await open({ directory: true, multiple: false });
                  if (typeof dir === "string") {
                    update({ downloadDir: dir });
                    onToast("已更新下载目录");
                  }
                }}
              >
                <FolderOpen size={14} />
                <span>选择目录</span>
              </button>
              {settings.downloadDir && (
                <button className="ghost-btn" onClick={() => update({ downloadDir: "" })}>
                  恢复默认
                </button>
              )}
            </div>
          </div>

          <div className="setting-row">
            <span>文件命名</span>
            <div className="segmented">
              <button
                className={settings.filenamePattern === "id" ? "active" : ""}
                onClick={() => update({ filenamePattern: "id" })}
              >
                wallhaven-ID
              </button>
              <button
                className={settings.filenamePattern === "id_resolution" ? "active" : ""}
                onClick={() => update({ filenamePattern: "id_resolution" })}
              >
                ID-分辨率
              </button>
            </div>
          </div>

          <label className="toggle-row">
            <span>若文件已存在则跳过下载</span>
            <input
              type="checkbox"
              checked={settings.skipIfExists}
              onChange={(e) => update({ skipIfExists: e.target.checked })}
            />
          </label>

          <div className="setting-row">
            <div>
              <div>本地图片缓存（上限 300 MB）</div>
              <div className="group-desc tabular">当前占用：{formatFileSize(cacheBytes)}</div>
            </div>
            <button
              className="ghost-btn"
              onClick={async () => {
                const next = await api.clearImageCache();
                setCacheBytes(next);
                onToast("已清理本地图片缓存");
              }}
            >
              <Trash2 size={14} />
              <span>清理缓存</span>
            </button>
          </div>
        </section>

        <section className="settings-group">
          <h2>网络与代理</h2>
          <div className="setting-row">
            <span>代理模式</span>
            <div className="segmented">
              {(
                [
                  ["system", "跟随系统代理"],
                  ["manual", "手动指定"],
                  ["direct", "直连"],
                ] as const
              ).map(([m, label]) => (
                <button
                  key={m}
                  className={settings.proxyMode === m ? "active" : ""}
                  onClick={() => update({ proxyMode: m })}
                >
                  {label}
                </button>
              ))}
            </div>
          </div>

          {settings.proxyMode === "manual" && (
            <div className="proxy-form">
              <div className="segmented">
                <button
                  className={settings.proxyType === "http" ? "active" : ""}
                  onClick={() => update({ proxyType: "http" })}
                >
                  HTTP
                </button>
                <button
                  className={settings.proxyType === "socks5" ? "active" : ""}
                  onClick={() => update({ proxyType: "socks5" })}
                >
                  SOCKS5
                </button>
              </div>
              <input
                type="text"
                className="text-input"
                value={proxyHost}
                onChange={(e) => setProxyHost(e.target.value.trim())}
                placeholder="127.0.0.1"
              />
              <input
                type="number"
                className="text-input port-input tabular"
                value={proxyPort}
                onChange={(e) => setProxyPort(e.target.value)}
                placeholder="7890"
              />
              <button
                className="primary-btn"
                onClick={() => {
                  const p = Math.min(65535, Math.max(1, Number.parseInt(proxyPort, 10) || 7890));
                  update({ proxyHost, proxyPort: p });
                  onToast("代理设置已保存");
                }}
              >
                应用
              </button>
            </div>
          )}

          <div className="setting-row">
            <button
              className="ghost-btn"
              disabled={testingNet}
              onClick={async () => {
                setTestingNet(true);
                setNetStatus(null);
                const res = await api.checkConnectivity();
                setNetStatus(`${res.message} · 通道：${res.proxyUsed}`);
                setTestingNet(false);
              }}
            >
              {testingNet ? <Loader2 size={14} className="spin" /> : <Wifi size={14} />}
              <span>测试 Wallhaven 连通性</span>
            </button>
          </div>
          {netStatus && <p className="status-text">{netStatus}</p>}
        </section>

        <section className="settings-group">
          <h2>托盘常驻与自动换壁纸</h2>
          <label className="toggle-row">
            <span>关闭窗口时最小化到系统托盘</span>
            <input
              type="checkbox"
              checked={settings.closeToTray}
              onChange={(e) => update({ closeToTray: e.target.checked })}
            />
          </label>
          <label className="toggle-row">
            <span>开机自动启动 WallPure</span>
            <input
              type="checkbox"
              checked={settings.launchAtStartup}
              onChange={(e) => update({ launchAtStartup: e.target.checked })}
            />
          </label>
          <label className="toggle-row">
            <span>启用定时自动更换壁纸</span>
            <input
              type="checkbox"
              checked={settings.autoWallpaperEnabled}
              onChange={(e) => update({ autoWallpaperEnabled: e.target.checked })}
            />
          </label>

          <div className="setting-row">
            <span>更换周期</span>
            <div className="chip-row">
              {[
                [15, "15分钟"],
                [30, "30分钟"],
                [60, "1小时"],
                [180, "3小时"],
                [360, "6小时"],
                [1440, "每天"],
              ].map(([min, label]) => (
                <button
                  key={min}
                  className={`chip ${settings.autoWallpaperIntervalMinutes === min ? "active" : ""}`}
                  onClick={() => update({ autoWallpaperIntervalMinutes: Number(min) })}
                >
                  {label}
                </button>
              ))}
            </div>
          </div>

          <div className="setting-row">
            <span>壁纸来源</span>
            <div className="segmented">
              {(
                [
                  ["toplist", "热门榜"],
                  ["bookmarks", "本地书签"],
                  ["custom", "关键词"],
                ] as const
              ).map(([src, label]) => (
                <button
                  key={src}
                  className={settings.autoWallpaperSource === src ? "active" : ""}
                  onClick={() => update({ autoWallpaperSource: src })}
                >
                  {label}
                </button>
              ))}
            </div>
          </div>

          {settings.autoWallpaperSource === "custom" && (
            <div className="inline-add">
              <input
                type="text"
                className="text-input"
                value={autoQuery}
                onChange={(e) => setAutoQuery(e.target.value)}
                placeholder="英文关键词，如 landscape"
              />
              <button
                className="ghost-btn"
                onClick={() => {
                  update({ autoWallpaperQuery: autoQuery.trim() });
                  onToast("已保存关键词");
                }}
              >
                保存
              </button>
            </div>
          )}

          <div className="setting-row">
            <span>目标屏幕</span>
            <div className="chip-row">
              <button
                className={`chip ${settings.autoWallpaperMonitorId === null ? "active" : ""}`}
                onClick={() => update({ autoWallpaperMonitorId: null })}
              >
                全部屏幕
              </button>
              {monitors.map((m) => (
                <button
                  key={m.id}
                  className={`chip ${settings.autoWallpaperMonitorId === m.id ? "active" : ""}`}
                  onClick={() => update({ autoWallpaperMonitorId: m.id })}
                >
                  {m.label}
                </button>
              ))}
            </div>
          </div>

          <div className="setting-row">
            <span>缩放模式</span>
            <div className="segmented">
              {(
                [
                  ["fill", "填充"],
                  ["fit", "适应"],
                  ["center", "居中"],
                  ["span", "跨屏"],
                ] as [FitMode, string][]
              ).map(([m, label]) => (
                <button
                  key={m}
                  className={settings.autoWallpaperFitMode === m ? "active" : ""}
                  onClick={() => update({ autoWallpaperFitMode: m })}
                >
                  {label}
                </button>
              ))}
            </div>
          </div>

          <div className="setting-row">
            <button
              className="primary-btn"
              onClick={async () => {
                onToast("正在随机下载并更换壁纸…");
                try {
                  const file = await api.triggerAutoWallpaperNow();
                  onToast(`已更换壁纸：${file}`);
                } catch (e) {
                  onToast(`更换失败：${String(e)}`);
                }
              }}
            >
              <Play size={14} />
              <span>立即换一张试试</span>
            </button>
          </div>
        </section>

        <section className="settings-group">
          <h2>关于</h2>
          <p className="group-desc">
            WallPure Desktop v1.0.2 · Tauri 2 + Rust + React · 无广告、纯净开源 · 壁纸数据来自 wallhaven.cc 公开 API v1。
          </p>
        </section>
      </div>
    </div>
  );
}
