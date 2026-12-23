import { useEffect, useState } from "react";
import {
  Ban,
  Bookmark,
  BookmarkCheck,
  ChevronLeft,
  ChevronRight,
  Copy,
  Download,
  ExternalLink,
  Info,
  Loader2,
  Monitor,
  Pause,
  Play,
  Search,
  X,
} from "lucide-react";
import { openUrl } from "@tauri-apps/plugin-opener";
import { api, proxyImageUrl } from "../lib/tauri";
import { formatCount, formatFileSize } from "../lib/presets";
import type { WallpaperDto } from "../types";

interface LightboxModalProps {
  items: WallpaperDto[];
  index: number;
  bookmarkedIds: Set<string>;
  downloadedIds: Set<string>;
  onIndexChange: (i: number) => void;
  onClose: () => void;
  onToggleBookmark: (wp: WallpaperDto) => void;
  onDownload: (wp: WallpaperDto) => void;
  onCopyImage: (wp: WallpaperDto) => void;
  onOpenApply: (wp: WallpaperDto) => void;
  onSearchTag: (query: string, mode?: "replace" | "append" | "exclude") => void;
  onBlockTerm?: (term: string) => void;
  onSearchColor: (hex: string) => void;
}

export function LightboxModal({
  items,
  index,
  bookmarkedIds,
  downloadedIds,
  onIndexChange,
  onClose,
  onToggleBookmark,
  onDownload,
  onCopyImage,
  onOpenApply,
  onSearchTag,
  onBlockTerm,
  onSearchColor,
}: LightboxModalProps) {
  const wp = items[index];
  const [detail, setDetail] = useState<WallpaperDto | null>(null);
  const [showHud, setShowHud] = useState(true);
  const [showInfo, setShowInfo] = useState(false);
  const [slideshow, setSlideshow] = useState(false);
  const [zoom, setZoom] = useState(1);
  const [offset, setOffset] = useState({ x: 0, y: 0 });
  const [dragging, setDragging] = useState<{ x: number; y: number } | null>(null);
  const [fullLoaded, setFullLoaded] = useState(false);

  const active = detail && detail.id === wp?.id ? detail : wp;

  // Fetch full metadata + preload next image for zero-wait arrow switching
  useEffect(() => {
    if (!wp) return;
    setZoom(1);
    setOffset({ x: 0, y: 0 });
    setFullLoaded(false);
    setDetail(null);

    const nextWp = items[index + 1];
    if (nextWp) {
      const preload = new Image();
      preload.src = proxyImageUrl(nextWp.path || nextWp.thumbs.original || nextWp.thumbs.large);
    }

    if (wp.tags.length === 0) {
      let cancelled = false;
      api
        .getWallpaperDetail(wp.id)
        .then((d) => {
          if (!cancelled) setDetail(d);
        })
        .catch(() => {});
      return () => {
        cancelled = true;
      };
    }
  }, [wp?.id, index, items]);

  // Slideshow timer (5s interval)
  useEffect(() => {
    if (!slideshow || items.length <= 1) return;
    const timer = window.setTimeout(() => {
      onIndexChange((index + 1) % items.length);
    }, 5000);
    return () => window.clearTimeout(timer);
  }, [slideshow, index, items.length, onIndexChange]);

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (!wp) return;
      if (e.key === "Escape") onClose();
      else if (e.key === "ArrowLeft" && index > 0) onIndexChange(index - 1);
      else if (e.key === "ArrowRight" && index < items.length - 1) onIndexChange(index + 1);
      else if (e.key === " ") {
        e.preventDefault();
        setShowHud((v) => !v);
      } else if (e.key.toLowerCase() === "d") onDownload(active);
      else if (e.key.toLowerCase() === "c") onCopyImage(active);
      else if (e.key.toLowerCase() === "s") onToggleBookmark(active);
      else if (e.key.toLowerCase() === "w") onOpenApply(active);
      else if (e.key.toLowerCase() === "p" && items.length > 1) setSlideshow((v) => !v);
      else if (e.key.toLowerCase() === "i") setShowInfo((v) => !v);
    };
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [
    wp,
    active,
    index,
    items.length,
    onClose,
    onIndexChange,
    onDownload,
    onCopyImage,
    onToggleBookmark,
    onOpenApply,
  ]);

  if (!wp) return null;

  const isBookmarked = bookmarkedIds.has(wp.id);
  const isDownloaded = downloadedIds.has(wp.id);
  const thumbUrl = proxyImageUrl(wp.thumbs.original || wp.thumbs.large);
  const fullUrl = proxyImageUrl(wp.path || wp.thumbs.original || wp.thumbs.large);

  return (
    <div className="lightbox">
      <div
        className="lightbox-stage"
        onWheel={(e) => {
          const next = Math.min(5, Math.max(1, zoom + (e.deltaY < 0 ? 0.25 : -0.25)));
          setZoom(next);
          if (next === 1) setOffset({ x: 0, y: 0 });
        }}
        onDoubleClick={() => {
          if (zoom > 1) {
            setZoom(1);
            setOffset({ x: 0, y: 0 });
          } else {
            setZoom(2);
          }
        }}
        onMouseDown={(e) => {
          if (zoom > 1) {
            setDragging({ x: e.clientX - offset.x, y: e.clientY - offset.y });
          }
        }}
        onMouseMove={(e) => {
          if (dragging) {
            setOffset({ x: e.clientX - dragging.x, y: e.clientY - dragging.y });
          }
        }}
        onMouseUp={() => setDragging(null)}
        onMouseLeave={() => setDragging(null)}
      >
        {!fullLoaded && thumbUrl && (
          <img className="lightbox-img placeholder" src={thumbUrl} alt="" />
        )}
        <img
          className="lightbox-img"
          src={fullUrl}
          alt={wp.id}
          draggable={false}
          onLoad={() => setFullLoaded(true)}
          style={{
            transform: `translate(${offset.x}px, ${offset.y}px) scale(${zoom})`,
            cursor: zoom > 1 ? (dragging ? "grabbing" : "grab") : "zoom-in",
            opacity: fullLoaded ? 1 : 0,
          }}
        />
        {!fullLoaded && (
          <div className="lightbox-loader">
            <Loader2 size={24} className="spin" />
          </div>
        )}

        {index > 0 && showHud && (
          <button
            className="lb-nav prev"
            onClick={(e) => {
              e.stopPropagation();
              onIndexChange(index - 1);
            }}
            aria-label="上一张"
          >
            <ChevronLeft size={24} />
          </button>
        )}
        {index < items.length - 1 && showHud && (
          <button
            className="lb-nav next"
            onClick={(e) => {
              e.stopPropagation();
              onIndexChange(index + 1);
            }}
            aria-label="下一张"
          >
            <ChevronRight size={24} />
          </button>
        )}

        {showHud && (
          <div className="lb-topbar">
            <div className="lb-meta">
              <strong className="tabular">{active.resolution || active.id}</strong>
              <span className="tabular">
                {index + 1} / {items.length} · {formatFileSize(active.file_size)}
              </span>
            </div>
            <div className="lb-actions">
              <button className="lb-btn primary" onClick={() => onOpenApply(active)} title="快捷键 W">
                <Monitor size={15} />
                <span>设为壁纸</span>
              </button>
              <button className="lb-btn" onClick={() => onCopyImage(active)} title="复制原图 (C)">
                <Copy size={15} />
                <span>复制图片</span>
              </button>
              <button className="lb-btn" onClick={() => onDownload(active)} title="快捷键 D">
                <Download size={15} />
                <span>{isDownloaded ? "已下载" : "下载"}</span>
              </button>
              <button
                className={`lb-btn ${isBookmarked ? "amber" : ""}`}
                onClick={() => onToggleBookmark(active)}
                title="快捷键 S"
              >
                {isBookmarked ? <BookmarkCheck size={15} /> : <Bookmark size={15} />}
                <span>{isBookmarked ? "已收藏" : "收藏"}</span>
              </button>
              {items.length > 1 && (
                <button
                  className={`lb-btn ${slideshow ? "active" : ""}`}
                  onClick={() => setSlideshow((v) => !v)}
                  title="幻灯片播放 (P)"
                >
                  {slideshow ? <Pause size={15} /> : <Play size={15} />}
                </button>
              )}
              <button
                className={`lb-btn ${showInfo ? "active" : ""}`}
                onClick={() => setShowInfo((v) => !v)}
                title="快捷键 I"
              >
                <Info size={15} />
              </button>
              <button className="lb-btn" onClick={onClose} title="Esc">
                <X size={16} />
              </button>
            </div>
          </div>
        )}

        {showHud && (
          <div className="lb-hint">
            ← / → 切图 · 滚轮缩放 · W 设壁纸 · C 复制图片 · D 下载 · S 收藏 · P 幻灯片 · I 详情 · Space 隐藏
          </div>
        )}
      </div>

      {showInfo && (
        <aside className="lb-inspector">
          <div className="inspector-header">
            <h3>壁纸详情</h3>
            <button className="icon-btn" onClick={() => setShowInfo(false)}>
              <X size={15} />
            </button>
          </div>

          <div className="inspector-body">
            {active.uploader?.username && (
              <div className="uploader-card">
                <button
                  className="uploader-row"
                  onClick={() => {
                    onClose();
                    onSearchTag(`@${active.uploader?.username}`, "replace");
                  }}
                >
                  <span className="uploader-name">{active.uploader.username}</span>
                  <span className="muted">查看作者全部壁纸</span>
                </button>
                {onBlockTerm && (
                  <button
                    className="icon-btn danger-hover"
                    onClick={() => onBlockTerm(`@${active.uploader?.username}`)}
                    title={`永久屏蔽作者 @${active.uploader.username}`}
                    aria-label="屏蔽该作者"
                  >
                    <Ban size={14} />
                  </button>
                )}
              </div>
            )}

            <dl className="meta-table">
              <dt>ID</dt>
              <dd className="tabular">{active.id}</dd>
              <dt>分辨率</dt>
              <dd className="tabular">
                {active.resolution} ({active.ratio})
              </dd>
              <dt>大小</dt>
              <dd className="tabular">{formatFileSize(active.file_size)}</dd>
              <dt>浏览 / 收藏</dt>
              <dd className="tabular">
                {formatCount(active.views)} / {formatCount(active.favorites)}
              </dd>
              <dt>分类 / 分级</dt>
              <dd>
                {active.category} / {active.purity.toUpperCase()}
              </dd>
              {active.created_at && (
                <>
                  <dt>上传时间</dt>
                  <dd className="tabular">{active.created_at}</dd>
                </>
              )}
            </dl>

            <div className="inspector-actions">
              <button
                className="chip chip-wide"
                onClick={() => {
                  onClose();
                  onSearchTag(`like:${active.id}`);
                }}
              >
                <Search size={13} />
                <span>查找相似壁纸</span>
              </button>
              <button
                className="chip chip-wide"
                onClick={() => openUrl(active.short_url || `https://wallhaven.cc/w/${active.id}`)}
              >
                <ExternalLink size={13} />
                <span>在浏览器打开</span>
              </button>
            </div>

            {active.colors.length > 0 && (
              <div className="inspector-group">
                <h4>主色调</h4>
                <div className="palette-row">
                  {active.colors.map((hex) => (
                    <button
                      key={hex}
                      className="palette-chip"
                      onClick={() => {
                        onClose();
                        onSearchColor(hex);
                      }}
                    >
                      <span
                        className="palette-dot"
                        style={{ backgroundColor: `#${hex.replace(/^#/, "")}` }}
                      />
                      <span className="tabular">{hex.toUpperCase()}</span>
                    </button>
                  ))}
                </div>
              </div>
            )}

            {active.tags.length > 0 && (
              <div className="inspector-group">
                <h4>标签</h4>
                <p className="tag-tip">左键搜索 · Shift 追加 · Alt 排除 · 右键永久屏蔽</p>
                <div className="chip-row">
                  {active.tags.map((t) => (
                    <button
                      key={t.id}
                      className="chip"
                      onClick={(e) => {
                        const mode = e.shiftKey ? "append" : e.altKey ? "exclude" : "replace";
                        onClose();
                        onSearchTag(t.name, mode);
                      }}
                      onContextMenu={(e) => {
                        if (!onBlockTerm) return;
                        e.preventDefault();
                        onBlockTerm(t.name);
                      }}
                      title="左键搜索 / Shift 追加 / Alt 排除 / 右键屏蔽"
                    >
                      {t.name}
                    </button>
                  ))}
                </div>
              </div>
            )}
          </div>
        </aside>
      )}
    </div>
  );
}
