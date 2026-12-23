import { memo, useEffect, useMemo, useRef, useState } from "react";
import {
  Bookmark,
  BookmarkCheck,
  Check,
  Copy,
  Download,
  ImageOff,
  Link,
  Loader2,
  Monitor,
  RefreshCw,
} from "lucide-react";
import { formatFileSize, getAspectRatio } from "../lib/presets";
import { proxyImageUrl } from "../lib/tauri";
import { OverlayScrollbar } from "./OverlayScrollbar";
import type { AppSettings, MonitorInfo, WallpaperDto } from "../types";

interface MasonryGridProps {
  items: WallpaperDto[];
  settings: AppSettings;
  monitors: MonitorInfo[];
  loading: boolean;
  loadingMore: boolean;
  hasMore: boolean;
  error: string | null;
  bookmarkedIds: Set<string>;
  downloadedIds: Set<string>;
  selectedIds: Set<string>;
  emptyText?: string;
  immersiveTop?: boolean;
  scrollbarTopOffset?: number;
  onCardHoverEnter?: (wp: WallpaperDto) => void;
  onCardHoverLeave?: (wp: WallpaperDto) => void;
  onRetry: () => void;
  onLoadMore: () => void;
  onOpen: (wp: WallpaperDto, index: number) => void;
  onToggleBookmark: (wp: WallpaperDto) => void;
  onDownload: (wp: WallpaperDto) => void;
  onQuickApply: (wp: WallpaperDto) => void;
  onApplyDirect: (wp: WallpaperDto, monitorId: string | null) => void;
  onCopyImage: (wp: WallpaperDto) => void;
  onCopyLink: (wp: WallpaperDto) => void;
  onToggleSelect: (wp: WallpaperDto) => void;
  onClearSelection: () => void;
  onBatchBookmark: () => void;
  onBatchDownload: () => void;
}

function useContainerColumns(
  ref: React.RefObject<HTMLDivElement | null>,
  mode: AppSettings["columns"]
) {
  const [cols, setCols] = useState(4);
  useEffect(() => {
    if (mode !== "auto") {
      setCols(Number.parseInt(mode, 10) || 4);
      return;
    }
    const el = ref.current;
    if (!el) return;
    const calc = (w: number) => {
      if (w >= 1800) return 6;
      if (w >= 1240) return 5;
      if (w >= 900) return 4;
      if (w >= 600) return 3;
      return 2;
    };
    setCols(calc(el.clientWidth));
    const ro = new ResizeObserver((entries) => {
      for (const entry of entries) {
        setCols(calc(entry.contentRect.width));
      }
    });
    ro.observe(el);
    return () => ro.disconnect();
  }, [ref, mode]);
  return cols;
}

export function MasonryGrid({
  items,
  settings,
  monitors,
  loading,
  loadingMore,
  hasMore,
  error,
  bookmarkedIds,
  downloadedIds,
  selectedIds,
  emptyText = "暂无符合条件的壁纸",
  immersiveTop = false,
  scrollbarTopOffset = 4,
  onCardHoverEnter,
  onCardHoverLeave,
  onRetry,
  onLoadMore,
  onOpen,
  onToggleBookmark,
  onDownload,
  onQuickApply,
  onApplyDirect,
  onCopyImage,
  onCopyLink,
  onToggleSelect,
  onClearSelection,
  onBatchBookmark,
  onBatchDownload,
}: MasonryGridProps) {
  const wrapRef = useRef<HTMLDivElement>(null);
  const sentinelRef = useRef<HTMLDivElement>(null);
  const cols = useContainerColumns(wrapRef, settings.columns);
  const [ctxMenu, setCtxMenu] = useState<{
    wp: WallpaperDto;
    x: number;
    y: number;
  } | null>(null);

  useEffect(() => {
    const close = () => setCtxMenu(null);
    const onKey = (e: KeyboardEvent) => {
      if (e.key === "Escape") close();
    };
    window.addEventListener("mousedown", close);
    window.addEventListener("keydown", onKey);
    return () => {
      window.removeEventListener("mousedown", close);
      window.removeEventListener("keydown", onKey);
    };
  }, []);

  useEffect(() => {
    const el = sentinelRef.current;
    if (!el || !hasMore || loading || loadingMore) return;
    const io = new IntersectionObserver(
      (entries) => {
        if (entries.some((e) => e.isIntersecting)) {
          onLoadMore();
        }
      },
      { rootMargin: "600px" }
    );
    io.observe(el);
    return () => io.disconnect();
  }, [hasMore, loading, loadingMore, onLoadMore, items.length]);

  const columns = useMemo(() => {
    const buckets: { wp: WallpaperDto; idx: number }[][] = Array.from(
      { length: cols },
      () => []
    );
    const heights = new Array(cols).fill(0);
    items.forEach((wp, idx) => {
      let minCol = 0;
      for (let i = 1; i < cols; i++) {
        if (heights[i] < heights[minCol]) minCol = i;
      }
      buckets[minCol].push({ wp, idx });
      heights[minCol] += 1 / getAspectRatio(wp);
    });
    return buckets;
  }, [items, cols]);

  if (loading && items.length === 0) {
    return (
      <div className="state-center">
        <Loader2 size={28} className="spin" />
        <p>正在加载壁纸…</p>
      </div>
    );
  }

  if (error && items.length === 0) {
    return (
      <div className="state-center">
        <p className="error-text">{error}</p>
        <button className="primary-btn" onClick={onRetry}>
          <RefreshCw size={15} />
          <span>重试</span>
        </button>
      </div>
    );
  }

  if (items.length === 0) {
    return (
      <div className="state-center">
        <ImageOff size={34} className="muted" />
        <p>{emptyText}</p>
      </div>
    );
  }

  const selectionMode = selectedIds.size > 0;

  return (
    <div className="masonry-viewport">
      <div
        className={`masonry-scroll ${immersiveTop ? "explore-grid" : ""}`}
        ref={wrapRef}
        onScroll={() => {
          if (ctxMenu) setCtxMenu(null);
        }}
      >
      {selectionMode && (
        <div className="selection-bar">
          <span>已选择 {selectedIds.size} 张</span>
          <div className="selection-actions">
            <button className="ghost-btn" onClick={onBatchBookmark}>
              <Bookmark size={14} />
              <span>批量收藏</span>
            </button>
            <button className="primary-btn" onClick={onBatchDownload}>
              <Download size={14} />
              <span>批量下载</span>
            </button>
            <button className="ghost-btn" onClick={onClearSelection}>
              取消
            </button>
          </div>
        </div>
      )}

      <div className="masonry-columns" style={{ gridTemplateColumns: `repeat(${cols}, minmax(0, 1fr))` }}>
        {columns.map((colItems, cIdx) => (
          <div className="masonry-col" key={cIdx}>
            {colItems.map(({ wp, idx }) => (
              <WallpaperCard
                key={wp.id}
                wp={wp}
                settings={settings}
                isBookmarked={bookmarkedIds.has(wp.id)}
                isDownloaded={downloadedIds.has(wp.id)}
                isSelected={selectedIds.has(wp.id)}
                selectionMode={selectionMode}
                onOpen={() => (selectionMode ? onToggleSelect(wp) : onOpen(wp, idx))}
                onContextMenu={(e) => {
                  e.preventDefault();
                  const menuW = 220;
                  const menuH = 220 + monitors.length * 32;
                  const x = Math.min(e.clientX, window.innerWidth - menuW - 8);
                  const y = Math.min(e.clientY, window.innerHeight - menuH - 8);
                  setCtxMenu({ wp, x: Math.max(8, x), y: Math.max(8, y) });
                }}
                onToggleSelect={() => onToggleSelect(wp)}
                onToggleBookmark={() => onToggleBookmark(wp)}
                onDownload={() => onDownload(wp)}
                onQuickApply={() => onQuickApply(wp)}
                onHoverEnter={() => onCardHoverEnter?.(wp)}
                onHoverLeave={() => onCardHoverLeave?.(wp)}
              />
            ))}
          </div>
        ))}
      </div>

      <div ref={sentinelRef} className="grid-footer">
        {loadingMore && (
          <span className="footer-loading">
            <Loader2 size={16} className="spin" /> 正在加载更多…
          </span>
        )}
        {error && items.length > 0 && (
          <button className="ghost-btn" onClick={onRetry}>
            <RefreshCw size={14} /> 加载失败，点击重试
          </button>
        )}
        {!hasMore && items.length > 0 && !loadingMore && (
          <span className="muted">已显示全部结果</span>
        )}
      </div>

      {ctxMenu && (
        <div
          className="context-menu"
          style={{ left: ctxMenu.x, top: ctxMenu.y }}
          onMouseDown={(e) => e.stopPropagation()}
        >
          <button
            className="menu-item"
            onClick={() => {
              const target = ctxMenu.wp;
              setCtxMenu(null);
              onApplyDirect(target, null);
            }}
          >
            <Monitor size={14} />
            <span>设为全部屏幕壁纸</span>
          </button>
          {monitors.map((m) => (
            <button
              key={m.id}
              className="menu-item"
              onClick={() => {
                const target = ctxMenu.wp;
                setCtxMenu(null);
                onApplyDirect(target, m.id);
              }}
            >
              <Monitor size={14} />
              <span>
                设为 {m.label} ({m.width}x{m.height})
              </span>
            </button>
          ))}
          <div className="menu-sep" />
          <button
            className="menu-item"
            onClick={() => {
              const target = ctxMenu.wp;
              setCtxMenu(null);
              onDownload(target);
            }}
          >
            <Download size={14} />
            <span>下载原图</span>
          </button>
          <button
            className="menu-item"
            onClick={() => {
              const target = ctxMenu.wp;
              setCtxMenu(null);
              onCopyImage(target);
            }}
          >
            <Copy size={14} />
            <span>复制原图到剪贴板</span>
          </button>
          <button
            className="menu-item"
            onClick={() => {
              const target = ctxMenu.wp;
              setCtxMenu(null);
              onToggleBookmark(target);
            }}
          >
            {bookmarkedIds.has(ctxMenu.wp.id) ? (
              <BookmarkCheck size={14} />
            ) : (
              <Bookmark size={14} />
            )}
            <span>{bookmarkedIds.has(ctxMenu.wp.id) ? "取消收藏" : "收藏"}</span>
          </button>
          <button
            className="menu-item"
            onClick={() => {
              const target = ctxMenu.wp;
              setCtxMenu(null);
              onCopyLink(target);
            }}
          >
            <Link size={14} />
            <span>复制壁纸链接</span>
          </button>
        </div>
      )}
      </div>
      <OverlayScrollbar
        scrollRef={wrapRef}
        topOffset={scrollbarTopOffset}
        contentDep={items.length * 10 + cols}
      />
    </div>
  );
}

interface WallpaperCardProps {
  wp: WallpaperDto;
  settings: AppSettings;
  isBookmarked: boolean;
  isDownloaded: boolean;
  isSelected: boolean;
  selectionMode: boolean;
  onOpen: () => void;
  onContextMenu: (e: React.MouseEvent) => void;
  onToggleSelect: () => void;
  onToggleBookmark: () => void;
  onDownload: () => void;
  onQuickApply: () => void;
  onHoverEnter?: () => void;
  onHoverLeave?: () => void;
}

const WallpaperCard = memo(function WallpaperCard({
  wp,
  settings,
  isBookmarked,
  isDownloaded,
  isSelected,
  selectionMode,
  onOpen,
  onContextMenu,
  onToggleSelect,
  onToggleBookmark,
  onDownload,
  onQuickApply,
  onHoverEnter,
  onHoverLeave,
}: WallpaperCardProps) {
  const [fallback, setFallback] = useState(false);
  const rawSrc = fallback
    ? wp.thumbs.large || wp.path
    : wp.thumbs.original || wp.thumbs.large || wp.path;
  const src = proxyImageUrl(rawSrc);
  const ratio = getAspectRatio(wp);
  const placeholderBg = wp.colors[0] ? `#${wp.colors[0].replace(/^#/, "")}` : undefined;
  const purityClass =
    settings.showNsfwBorder && wp.purity === "nsfw"
      ? "border-nsfw"
      : settings.showNsfwBorder && wp.purity === "sketchy"
        ? "border-sketchy"
        : "";

  return (
    <article
      className={`wp-card ${purityClass} ${isSelected ? "selected" : ""}`}
      style={{ aspectRatio: String(ratio), backgroundColor: placeholderBg }}
      onClick={onOpen}
      onContextMenu={onContextMenu}
      onMouseEnter={onHoverEnter}
      onMouseLeave={onHoverLeave}
    >
      <img
        src={src}
        alt={wp.id}
        loading="lazy"
        decoding="async"
        onError={() => {
          if (!fallback && wp.thumbs.large) setFallback(true);
        }}
      />

      {(settings.showResolutionBadge || settings.showFileSizeBadge) && (
        <div className="card-badges">
          {settings.showResolutionBadge && wp.resolution && (
            <span className="pill-badge tabular">{wp.resolution}</span>
          )}
          {settings.showFileSizeBadge && wp.file_size > 0 && (
            <span className="pill-badge tabular">{formatFileSize(wp.file_size)}</span>
          )}
        </div>
      )}

      <div className="card-top-right">
        <button
          className={`select-btn ${isSelected || selectionMode ? "visible" : ""} ${
            isSelected ? "checked" : ""
          }`}
          onClick={(e) => {
            e.stopPropagation();
            onToggleSelect();
          }}
          title={isSelected ? "取消选择" : "多选"}
        >
          {isSelected && <Check size={12} strokeWidth={3} />}
        </button>
        {isBookmarked && !selectionMode && (
          <span className="status-dot bookmark" title="已收藏">
            <BookmarkCheck size={12} />
          </span>
        )}
        {isDownloaded && !selectionMode && (
          <span className="status-dot downloaded" title="已下载">
            <Check size={12} />
          </span>
        )}
      </div>

      {!selectionMode && (
        <>
          <div className="card-bottom-vignette" aria-hidden="true" />
          <div className="card-hover-bar" onClick={(e) => e.stopPropagation()}>
            <button onClick={onQuickApply} title="设为壁纸">
              <Monitor size={14} />
            </button>
            <button onClick={onDownload} title="下载原图">
              <Download size={14} />
            </button>
            <button
              className={isBookmarked ? "active-bookmark" : ""}
              onClick={onToggleBookmark}
              title={isBookmarked ? "取消收藏" : "收藏"}
            >
              {isBookmarked ? <BookmarkCheck size={14} /> : <Bookmark size={14} />}
            </button>
          </div>
        </>
      )}
    </article>
  );
});
