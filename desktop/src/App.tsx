import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { api, proxyImageUrl } from "./lib/tauri";
import {
  composeTagQuery,
  countActiveFilters,
  defaultFilter,
  normalizeBlockedTerm,
} from "./lib/presets";
import { translateIfExact } from "./lib/tagDictionary";
import { shouldBlockShortcut } from "./lib/shortcuts";
import { TitleBar, type ActiveView } from "./components/TitleBar";
import { FilterSidebar } from "./components/FilterSidebar";
import { MasonryGrid } from "./components/MasonryGrid";
import { LightboxModal } from "./components/LightboxModal";
import { QuickLookOverlay } from "./components/QuickLookOverlay";
import { MonitorApplyPopover } from "./components/MonitorApplyPopover";
import { LibraryView } from "./components/LibraryView";
import { SettingsView } from "./components/SettingsView";
import type {
  AppSettings,
  BookmarkEntry,
  DownloadRecord,
  FilterPreset,
  FitMode,
  FollowedUser,
  MonitorInfo,
  SearchFilter,
  TopRange,
  WallpaperDto,
  WallpaperSorting,
} from "./types";

const DEFAULT_SETTINGS: AppSettings = {
  apiKey: "",
  themeMode: "dark",
  columns: "auto",
  showResolutionBadge: false,
  showFileSizeBadge: false,
  showNsfwBorder: true,
  aiArtFilterDefault: false,
  downloadDir: "",
  filenamePattern: "id",
  skipIfExists: true,
  proxyMode: "system",
  proxyType: "http",
  proxyHost: "",
  proxyPort: 7890,
  closeToTray: true,
  launchAtStartup: false,
  autoWallpaperEnabled: false,
  autoWallpaperIntervalMinutes: 60,
  autoWallpaperSource: "toplist",
  autoWallpaperQuery: "",
  autoWallpaperMonitorId: null,
  autoWallpaperFitMode: "fill",
  autoWallpaperPaused: false,
  blockedTerms: [],
  globalNextWallpaperHotkey: true,
  autoWallpaperPerMonitor: false,
  autoWallpaperMonitorRules: [],
  webdavUrl: "",
  webdavUsername: "",
  webdavPassword: "",
};

export function App() {
  const [ready, setReady] = useState(false);
  const [settings, setSettings] = useState<AppSettings>(DEFAULT_SETTINGS);
  const [defaultDownloadDir, setDefaultDownloadDir] = useState("");
  const [monitors, setMonitors] = useState<MonitorInfo[]>([]);
  const [view, setView] = useState<ActiveView>("explore");
  const [sidebarOpen, setSidebarOpen] = useState(false);
  const [zenMode, setZenMode] = useState(false);
  const [zenTopReveal, setZenTopReveal] = useState(false);
  const [topbarEngaged, setTopbarEngaged] = useState(false);
  const [quickLookWp, setQuickLookWp] = useState<WallpaperDto | null>(null);

  const [queryInput, setQueryInput] = useState("");
  const [filter, setFilter] = useState<SearchFilter>(() => defaultFilter(false));
  const [items, setItems] = useState<WallpaperDto[]>([]);
  const [page, setPage] = useState(1);
  const [lastPage, setLastPage] = useState(1);
  const [seed, setSeed] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);
  const [loadingMore, setLoadingMore] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const [bookmarks, setBookmarks] = useState<BookmarkEntry[]>([]);
  const [downloads, setDownloads] = useState<DownloadRecord[]>([]);
  const [searchHistory, setSearchHistory] = useState<string[]>([]);
  const [followedUsers, setFollowedUsers] = useState<FollowedUser[]>([]);
  const [presets, setPresets] = useState<FilterPreset[]>([]);
  const [selectedIds, setSelectedIds] = useState<Set<string>>(new Set());

  const [lightboxState, setLightboxState] = useState<{
    list: WallpaperDto[];
    index: number;
  } | null>(null);
  const [applyTarget, setApplyTarget] = useState<WallpaperDto | null>(null);
  const [batchDownload, setBatchDownload] = useState<{
    total: number;
    done: number;
    skipped: number;
    failed: number;
    currentName: string;
    cancelling: boolean;
  } | null>(null);
  const batchCancelRef = useRef(false);
  const [toast, setToast] = useState<string | null>(null);
  const toastTimer = useRef<number | null>(null);
  const fetchSeq = useRef(0);
  const firstFetchDone = useRef(false);
  const hoveredWpRef = useRef<WallpaperDto | null>(null);

  const showToast = useCallback((msg: string) => {
    setToast(msg);
    if (toastTimer.current) window.clearTimeout(toastTimer.current);
    toastTimer.current = window.setTimeout(() => setToast(null), 2800);
  }, []);

  const handleViewChange = useCallback((nextView: ActiveView) => {
    setView(nextView);
    if (nextView !== "explore") {
      setZenMode(false);
      setZenTopReveal(false);
      setSidebarOpen(false);
      hoveredWpRef.current = null;
    }
  }, []);

  const handleCardHoverEnter = useCallback((wp: WallpaperDto) => {
    hoveredWpRef.current = wp;
  }, []);

  const handleCardHoverLeave = useCallback((wp: WallpaperDto) => {
    if (hoveredWpRef.current?.id === wp.id) {
      hoveredWpRef.current = null;
    }
  }, []);

  // Theme & Windows DWM dark frame sync
  useEffect(() => {
    const mq = window.matchMedia("(prefers-color-scheme: dark)");
    const apply = () => {
      const dark =
        settings.themeMode === "dark" || (settings.themeMode === "system" && mq.matches);
      document.documentElement.dataset.theme = dark ? "dark" : "light";
      void api.setWindowTheme(dark).catch(() => {});
    };
    apply();
    mq.addEventListener("change", apply);
    return () => mq.removeEventListener("change", apply);
  }, [settings.themeMode]);

  // Zen mode top-edge hover reveal (<= 8px from top edge)
  useEffect(() => {
    if (!zenMode) {
      setZenTopReveal(false);
      return;
    }
    const onMove = (e: MouseEvent) => {
      if (e.clientY <= 8) {
        setZenTopReveal(true);
      } else if (e.clientY > 60 && !topbarEngaged && !sidebarOpen) {
        setZenTopReveal(false);
      }
    };
    window.addEventListener("mousemove", onMove, { passive: true });
    return () => window.removeEventListener("mousemove", onMove);
  }, [zenMode, topbarEngaged, sidebarOpen]);

  // Unified desktop shortcuts: S (filter drawer), Tab/F (zen mode), Space (quick look), Esc (layer close)
  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (lightboxState || applyTarget) return;

      if (e.key === "Escape") {
        if (quickLookWp) {
          e.preventDefault();
          setQuickLookWp(null);
          return;
        }
        if (sidebarOpen) {
          const active = document.activeElement as HTMLElement | null;
          if (active?.closest(".filter-sidebar")) {
            active.blur();
          }
          setSidebarOpen(false);
          return;
        }
        if (zenMode) {
          setZenMode(false);
          setZenTopReveal(false);
          return;
        }
        return;
      }

      if (e.code === "Space" || e.key === " ") {
        if (e.repeat || shouldBlockShortcut(e, "space")) return;
        if (quickLookWp) {
          e.preventDefault();
          setQuickLookWp(null);
        } else if (hoveredWpRef.current) {
          e.preventDefault();
          setQuickLookWp(hoveredWpRef.current);
        }
        return;
      }

      if (quickLookWp) return;

      const lower = e.key.toLowerCase();
      if (view === "explore" && lower === "s") {
        if (shouldBlockShortcut(e, "alpha")) return;
        e.preventDefault();
        setSidebarOpen((prev) => {
          const next = !prev;
          if (next && zenMode) {
            setZenMode(false);
            setZenTopReveal(false);
          }
          return next;
        });
        return;
      }

      if (view === "explore" && (e.key === "Tab" || lower === "f")) {
        const keyType = e.key === "Tab" ? "tab" : "alpha";
        if (shouldBlockShortcut(e, keyType)) return;
        e.preventDefault();
        setZenMode((prev) => {
          const next = !prev;
          if (next) {
            setSidebarOpen(false);
            setZenTopReveal(false);
            showToast("已进入纯享模式 · 按 Tab / F / Esc 退出");
          } else {
            setZenTopReveal(false);
          }
          return next;
        });
      }
    };
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [lightboxState, applyTarget, quickLookWp, sidebarOpen, zenMode, view, showToast]);

  // Initial load from Rust backend
  useEffect(() => {
    let active = true;
    Promise.all([
      api.getSettings(),
      api.getDefaultDownloadDir(),
      api.listMonitors(),
      api.getBookmarks(),
      api.getDownloads(),
      api.getSearchHistory(),
      api.getFollowedUsers(),
      api.getFilterPresets(),
    ])
      .then(([s, defDir, mons, bms, dls, hist, users, savedPresets]) => {
        if (!active) return;
        setSettings(s);
        setDefaultDownloadDir(defDir);
        setMonitors(mons);
        setBookmarks(bms);
        setDownloads(dls);
        setSearchHistory(hist);
        setFollowedUsers(users);
        setPresets(savedPresets);
        setFilter(defaultFilter(s.aiArtFilterDefault));
        setReady(true);
      })
      .catch((e) => {
        if (!active) return;
        setError(`初始化失败：${String(e)}`);
        setReady(true);
      });
    return () => {
      active = false;
    };
  }, []);

  const loadExplorePage = useCallback(
    async (nextPage: number, f: SearchFilter, activeSeed: string | null) => {
      const seq = ++fetchSeq.current;
      if (nextPage === 1) {
        setLoading(true);
        setError(null);
      } else {
        setLoadingMore(true);
      }
      try {
        const res = await api.searchWallpapers(f, nextPage, nextPage === 1 ? null : activeSeed);
        if (seq !== fetchSeq.current) return;
        setItems((prev) => (nextPage === 1 ? res.data : [...prev, ...res.data]));
        setPage(res.meta.current_page);
        setLastPage(res.meta.last_page);
        if (res.meta.seed) setSeed(res.meta.seed);
      } catch (e) {
        if (seq !== fetchSeq.current) return;
        setError(String(e));
      } finally {
        if (seq === fetchSeq.current) {
          setLoading(false);
          setLoadingMore(false);
        }
      }
    },
    []
  );

  // Debounced search fetch (250ms) to avoid 429 bursts when toggling multiple chips
  useEffect(() => {
    if (!ready) return;
    setSelectedIds(new Set());
    if (!firstFetchDone.current) {
      firstFetchDone.current = true;
      void loadExplorePage(1, filter, null);
      return;
    }
    const timer = window.setTimeout(() => {
      void loadExplorePage(1, filter, null);
    }, 250);
    return () => window.clearTimeout(timer);
  }, [ready, filter, loadExplorePage]);

  const bookmarkedIds = useMemo(
    () => new Set(bookmarks.map((b) => b.wallpaper.id)),
    [bookmarks]
  );
  const downloadedIds = useMemo(() => new Set(downloads.map((d) => d.id)), [downloads]);
  const hasApiKey = settings.apiKey.trim().length > 0;
  const activeFilters = useMemo(() => countActiveFilters(filter), [filter]);

  const refreshBookmarks = useCallback(async () => {
    setBookmarks(await api.getBookmarks());
  }, []);

  const refreshDownloads = useCallback(async () => {
    setDownloads(await api.getDownloads());
  }, []);

  const handleSaveSettings = useCallback(
    async (next: AppSettings) => {
      const apiKeyChanged = next.apiKey.trim() !== settings.apiKey.trim();
      const blockedChanged =
        next.blockedTerms.join("\0") !== settings.blockedTerms.join("\0");
      try {
        const saved = await api.saveSettings(next);
        setSettings(saved);
        if (apiKeyChanged || blockedChanged) {
          const nextFilter =
            !saved.apiKey.trim() && filter.nsfw ? { ...filter, nsfw: false } : filter;
          if (nextFilter !== filter) {
            setFilter(nextFilter);
          } else {
            void loadExplorePage(1, nextFilter, null);
          }
        }
      } catch (e) {
        showToast(`保存设置失败：${String(e)}`);
      }
    },
    [settings.apiKey, settings.blockedTerms, filter, loadExplorePage, showToast]
  );

  const handleApplyPreset = useCallback(
    (preset: FilterPreset) => {
      handleViewChange("explore");
      const merged: SearchFilter = {
        ...defaultFilter(settings.aiArtFilterDefault),
        ...preset.filter,
        ratios: Array.isArray(preset.filter.ratios) ? preset.filter.ratios : [],
        nsfw: Boolean(preset.filter.nsfw && hasApiKey),
      };
      setQueryInput(merged.query);
      setFilter(merged);
      showToast(`已套用预设：${preset.name}`);
    },
    [handleViewChange, settings.aiArtFilterDefault, hasApiKey, showToast]
  );

  const handleSavePreset = useCallback(
    async (name: string) => {
      try {
        const next = await api.saveFilterPreset(name, filter);
        setPresets(next);
        showToast(`已保存预设：${name}`);
      } catch (e) {
        showToast(`保存预设失败：${String(e)}`);
      }
    },
    [filter, showToast]
  );

  const handleDeletePreset = useCallback(
    async (id: string) => {
      try {
        const next = await api.deleteFilterPreset(id);
        setPresets(next);
        showToast("已删除预设");
      } catch (e) {
        showToast(`删除预设失败：${String(e)}`);
      }
    },
    [showToast]
  );

  const handleBlockTerm = useCallback(
    async (raw: string) => {
      const clean = normalizeBlockedTerm(raw);
      if (!clean) return;
      if (settings.blockedTerms.some((t) => t.toLowerCase() === clean.toLowerCase())) {
        showToast(`「${clean}」已在屏蔽列表中`);
        return;
      }
      await handleSaveSettings({
        ...settings,
        blockedTerms: [...settings.blockedTerms, clean],
      });
      showToast(`已全局屏蔽：${clean}`);
    },
    [settings, handleSaveSettings, showToast]
  );

  const handleRemoveBlockedTerm = useCallback(
    async (term: string) => {
      await handleSaveSettings({
        ...settings,
        blockedTerms: settings.blockedTerms.filter((t) => t !== term),
      });
      showToast(`已取消屏蔽：${term}`);
    },
    [settings, handleSaveSettings, showToast]
  );

  const handleSubmitSearch = useCallback(
    (raw?: string) => {
      const input = (raw ?? queryInput).trim();
      const translated = translateIfExact(input);
      const effective = translated ?? input;
      const hasPositiveTerm = effective
        .split(/\s+/)
        .some((tok) => tok.length > 0 && !tok.startsWith("-"));
      setQueryInput(effective);
      handleViewChange("explore");
      setFilter((prev) => ({
        ...prev,
        query: effective,
        sorting: hasPositiveTerm
          ? "relevance"
          : !effective && prev.sorting === "relevance"
            ? "toplist"
            : prev.sorting,
      }));
      if (effective) {
        void api.addSearchHistory(effective).then(setSearchHistory);
      }
    },
    [queryInput, handleViewChange]
  );

  const handleSearchTagWithMode = useCallback(
    (tag: string, mode: "replace" | "append" | "exclude" = "replace") => {
      const nextQuery = composeTagQuery(filter.query, tag, mode);
      handleSubmitSearch(nextQuery);
    },
    [filter.query, handleSubmitSearch]
  );

  const handleToggleBookmark = useCallback(
    async (wp: WallpaperDto) => {
      const saved = await api.toggleBookmark(wp, "默认");
      await refreshBookmarks();
      showToast(saved ? "已加入本地书签" : "已从书签移除");
    },
    [refreshBookmarks, showToast]
  );

  const handleDownload = useCallback(
    async (wp: WallpaperDto) => {
      try {
        const res = await api.downloadWallpaper(wp);
        await refreshDownloads();
        showToast(res.skipped ? `已存在，跳过 ${res.fileName}` : `已下载 ${res.fileName}`);
      } catch (e) {
        showToast(`下载失败：${String(e)}`);
      }
    },
    [refreshDownloads, showToast]
  );

  const handleCopyImage = useCallback(
    async (wp: WallpaperDto) => {
      showToast("正在准备原图复制到剪贴板…");
      try {
        const fileName = await api.copyWallpaperToClipboard(wp);
        await refreshDownloads();
        showToast(`已复制原图：${fileName}（可直接 Ctrl+V 粘贴）`);
      } catch (e) {
        showToast(`复制失败：${String(e)}`);
      }
    },
    [refreshDownloads, showToast]
  );

  const handleCopyLink = useCallback(
    async (wp: WallpaperDto) => {
      const link = wp.short_url || `https://wallhaven.cc/w/${wp.id}`;
      try {
        await navigator.clipboard.writeText(link);
        showToast(`已复制链接：${link}`);
      } catch {
        showToast(link);
      }
    },
    [showToast]
  );

  const handleApplyWallpaper = useCallback(
    async (wp: WallpaperDto, monitorId: string | null, fitMode: FitMode) => {
      try {
        const fileName = await api.applyWallpaper(wp, monitorId, fitMode);
        await refreshDownloads();
        showToast(`已设为桌面壁纸：${fileName}`);
      } catch (e) {
        showToast(`设置壁纸失败：${String(e)}`);
      }
    },
    [refreshDownloads, showToast]
  );

  const handleToggleSelect = useCallback((wp: WallpaperDto) => {
    setSelectedIds((prev) => {
      const next = new Set(prev);
      if (next.has(wp.id)) next.delete(wp.id);
      else next.add(wp.id);
      return next;
    });
  }, []);

  const handleBatchBookmark = useCallback(async () => {
    const selected = items.filter((w) => selectedIds.has(w.id));
    if (selected.length === 0) return;
    const added = await api.addBookmarks(selected, "默认");
    setSelectedIds(new Set());
    await refreshBookmarks();
    showToast(`已收藏 ${added} 张新壁纸`);
  }, [items, selectedIds, refreshBookmarks, showToast]);

  const handleBatchDownload = useCallback(async () => {
    const selected = items.filter((w) => selectedIds.has(w.id));
    setSelectedIds(new Set());
    if (selected.length === 0) return;

    batchCancelRef.current = false;
    let cursor = 0;
    let done = 0;
    let ok = 0;
    let skipped = 0;
    let failed = 0;

    setBatchDownload({
      total: selected.length,
      done: 0,
      skipped: 0,
      failed: 0,
      currentName: selected[0].id,
      cancelling: false,
    });

    const concurrency = Math.min(2, selected.length);
    const worker = async () => {
      while (!batchCancelRef.current) {
        const idx = cursor++;
        if (idx >= selected.length) break;
        const wp = selected[idx];
        setBatchDownload((prev) => (prev ? { ...prev, currentName: wp.id } : null));
        try {
          const res = await api.downloadWallpaper(wp);
          if (res.skipped) skipped++;
          else ok++;
        } catch {
          failed++;
        }
        done++;
        setBatchDownload((prev) => (prev ? { ...prev, done, skipped, failed } : null));
      }
    };

    await Promise.all(Array.from({ length: concurrency }, () => worker()));
    await refreshDownloads();
    setBatchDownload(null);
    if (batchCancelRef.current) {
      showToast(`批量下载已取消：成功 ${ok} · 跳过 ${skipped} · 失败 ${failed}`);
    } else {
      showToast(`批量下载完成：成功 ${ok} · 跳过 ${skipped}${failed > 0 ? ` · 失败 ${failed}` : ""}`);
    }
  }, [items, selectedIds, refreshDownloads, showToast]);

  const handleSyncComplete = useCallback(async () => {
    const [s, bms, savedPresets] = await Promise.all([
      api.getSettings(),
      api.getBookmarks(),
      api.getFilterPresets(),
    ]);
    setSettings(s);
    setBookmarks(bms);
    setPresets(savedPresets);
  }, []);

  void proxyImageUrl;

  return (
    <div className={`app-shell ${zenMode ? "zen-mode" : ""}`}>
      <TitleBar
        view={view}
        onViewChange={handleViewChange}
        query={queryInput}
        onQueryChange={setQueryInput}
        onSubmitSearch={handleSubmitSearch}
        filter={filter}
        onSortingChange={(sorting: WallpaperSorting) =>
          setFilter((prev) => ({ ...prev, sorting }))
        }
        onTopRangeChange={(topRange: TopRange) =>
          setFilter((prev) => ({ ...prev, topRange }))
        }
        sidebarOpen={sidebarOpen}
        onToggleSidebar={() =>
          setSidebarOpen((prev) => {
            const next = !prev;
            if (next && zenMode) {
              setZenMode(false);
              setZenTopReveal(false);
            }
            return next;
          })
        }
        activeFilterCount={activeFilters}
        monitors={monitors}
        onMatchMonitor={(res) => {
          handleViewChange("explore");
          setFilter((prev) => ({
            ...prev,
            atleast: prev.atleast === res ? "" : res,
            resolutions: "",
          }));
        }}
        searchHistory={searchHistory}
        onRemoveHistory={async (q) => setSearchHistory(await api.removeSearchHistory(q))}
        zenMode={zenMode}
        zenRevealed={zenTopReveal}
        onEngagedChange={setTopbarEngaged}
      />

      <main className="app-body">
        {view === "explore" && (
          <div className="explore-layout">
            <FilterSidebar
              open={sidebarOpen}
              filter={filter}
              hasApiKey={hasApiKey}
              monitors={monitors}
              presets={presets}
              blockedTerms={settings.blockedTerms}
              onChange={setFilter}
              onReset={() => {
                setQueryInput("");
                setFilter(defaultFilter(settings.aiArtFilterDefault));
              }}
              onClose={() => setSidebarOpen(false)}
              onApplyPreset={handleApplyPreset}
              onSavePreset={(name) => void handleSavePreset(name)}
              onDeletePreset={(id) => void handleDeletePreset(id)}
              onAddBlockedTerm={(term) => void handleBlockTerm(term)}
              onRemoveBlockedTerm={(term) => void handleRemoveBlockedTerm(term)}
            />
            <MasonryGrid
              items={items}
              settings={settings}
              monitors={monitors}
              loading={loading}
              loadingMore={loadingMore}
              hasMore={page < lastPage}
              error={error}
              bookmarkedIds={bookmarkedIds}
              downloadedIds={downloadedIds}
              selectedIds={selectedIds}
              immersiveTop
              scrollbarTopOffset={zenMode ? 4 : 54}
              onCardHoverEnter={handleCardHoverEnter}
              onCardHoverLeave={handleCardHoverLeave}
              onRetry={() => void loadExplorePage(items.length === 0 ? 1 : page + 1, filter, seed)}
              onLoadMore={() => void loadExplorePage(page + 1, filter, seed)}
              onOpen={(_, idx) => setLightboxState({ list: items, index: idx })}
              onToggleBookmark={handleToggleBookmark}
              onDownload={handleDownload}
              onQuickApply={(wp) => setApplyTarget(wp)}
              onApplyDirect={(wp, monitorId) =>
                void handleApplyWallpaper(wp, monitorId, settings.autoWallpaperFitMode)
              }
              onCopyImage={handleCopyImage}
              onCopyLink={handleCopyLink}
              onToggleSelect={handleToggleSelect}
              onClearSelection={() => setSelectedIds(new Set())}
              onBatchBookmark={handleBatchBookmark}
              onBatchDownload={handleBatchDownload}
            />
          </div>
        )}

        {view === "library" && (
          <LibraryView
            settings={settings}
            monitors={monitors}
            bookmarks={bookmarks}
            downloads={downloads}
            followedUsers={followedUsers}
            bookmarkedIds={bookmarkedIds}
            downloadedIds={downloadedIds}
            onOpenLightbox={(list, idx) => setLightboxState({ list, index: idx })}
            onToggleBookmark={handleToggleBookmark}
            onDownload={handleDownload}
            onQuickApply={(wp) => setApplyTarget(wp)}
            onApplyDirect={(wp, monitorId) =>
              void handleApplyWallpaper(wp, monitorId, settings.autoWallpaperFitMode)
            }
            onCopyImage={handleCopyImage}
            onCopyLink={handleCopyLink}
            onRefreshBookmarks={refreshBookmarks}
            onFollowedChange={setFollowedUsers}
            onToast={showToast}
            onCardHoverEnter={handleCardHoverEnter}
            onCardHoverLeave={handleCardHoverLeave}
          />
        )}

        {view === "settings" && (
          <SettingsView
            settings={settings}
            defaultDownloadDir={defaultDownloadDir}
            monitors={monitors}
            onSave={handleSaveSettings}
            onToast={showToast}
            onSyncComplete={handleSyncComplete}
          />
        )}
      </main>

      {lightboxState && (
        <LightboxModal
          items={lightboxState.list}
          index={lightboxState.index}
          bookmarkedIds={bookmarkedIds}
          downloadedIds={downloadedIds}
          onIndexChange={(idx) =>
            setLightboxState((prev) => (prev ? { ...prev, index: idx } : null))
          }
          onClose={() => setLightboxState(null)}
          onToggleBookmark={handleToggleBookmark}
          onDownload={handleDownload}
          onCopyImage={handleCopyImage}
          onOpenApply={(wp) => setApplyTarget(wp)}
          onSearchTag={handleSearchTagWithMode}
          onBlockTerm={(term) => void handleBlockTerm(term)}
          onSearchColor={(hex) => {
            setView("explore");
            setFilter((prev) => ({ ...prev, colorHex: hex.replace(/^#/, ""), sorting: "toplist" }));
          }}
        />
      )}

      {quickLookWp && (
        <QuickLookOverlay wallpaper={quickLookWp} onClose={() => setQuickLookWp(null)} />
      )}

      {applyTarget && (
        <MonitorApplyPopover
          wallpaper={applyTarget}
          monitors={monitors}
          defaultFitMode={settings.autoWallpaperFitMode}
          onApply={(monitorId, fitMode) => handleApplyWallpaper(applyTarget, monitorId, fitMode)}
          onClose={() => setApplyTarget(null)}
        />
      )}

      {batchDownload && (
        <div className="batch-progress-card" role="status" aria-live="polite">
          <div className="batch-progress-head">
            <strong>
              批量下载 {batchDownload.done} / {batchDownload.total}
            </strong>
            <button
              className="mini-link-btn"
              disabled={batchDownload.cancelling}
              onClick={() => {
                batchCancelRef.current = true;
                setBatchDownload((prev) => (prev ? { ...prev, cancelling: true } : null));
              }}
            >
              {batchDownload.cancelling ? "正在取消…" : "取消"}
            </button>
          </div>
          <div className="batch-progress-track">
            <div
              className="batch-progress-fill"
              style={{
                width: `${Math.min(100, (batchDownload.done / Math.max(1, batchDownload.total)) * 100)}%`,
              }}
            />
          </div>
          <div className="batch-progress-meta muted tabular">
            <span>当前：{batchDownload.currentName}</span>
            <span>
              跳过 {batchDownload.skipped}
              {batchDownload.failed > 0 ? ` · 失败 ${batchDownload.failed}` : ""}
            </span>
          </div>
        </div>
      )}

      {toast && <div className="toast">{toast}</div>}
    </div>
  );
}
