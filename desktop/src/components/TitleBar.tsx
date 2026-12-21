import { useState, useRef, useEffect } from "react";
import { getCurrentWindow } from "@tauri-apps/api/window";
import {
  Search,
  PanelLeftClose,
  PanelLeft,
  Compass,
  Bookmark,
  Settings,
  X,
  Monitor,
  Languages,
  Minus,
  Square,
  Copy,
  ChevronDown,
} from "lucide-react";
import { suggestTags } from "../lib/tagDictionary";
import { SORTING_TABS, TOP_RANGES } from "../lib/presets";
import appIcon from "../assets/app-icon.png";
import type { MonitorInfo, SearchFilter, WallpaperSorting, TopRange } from "../types";

export type ActiveView = "explore" | "library" | "settings";

interface TitleBarProps {
  view: ActiveView;
  onViewChange: (v: ActiveView) => void;
  query: string;
  onQueryChange: (q: string) => void;
  onSubmitSearch: (q?: string) => void;
  filter: SearchFilter;
  onSortingChange: (sorting: WallpaperSorting) => void;
  onTopRangeChange: (range: TopRange) => void;
  sidebarOpen: boolean;
  onToggleSidebar: () => void;
  activeFilterCount: number;
  monitors: MonitorInfo[];
  onMatchMonitor: (resolution: string) => void;
  searchHistory: string[];
  onRemoveHistory: (q: string) => void;
  zenMode: boolean;
  zenRevealed: boolean;
  onEngagedChange?: (engaged: boolean) => void;
}

const SYNTAX_SNIPPETS = [
  { label: "-排除", snippet: "-" },
  { label: "+必含", snippet: "+" },
  { label: "@作者", snippet: "@" },
  { label: "PNG", snippet: "type:png" },
  { label: "JPG", snippet: "type:jpg" },
  { label: "相似", snippet: "like:" },
];

export function TitleBar({
  view,
  onViewChange,
  query,
  onQueryChange,
  onSubmitSearch,
  filter,
  onSortingChange,
  onTopRangeChange,
  sidebarOpen,
  onToggleSidebar,
  activeFilterCount,
  monitors,
  onMatchMonitor,
  searchHistory,
  onRemoveHistory,
  zenMode,
  zenRevealed,
  onEngagedChange,
}: TitleBarProps) {
  const [focused, setFocused] = useState(false);
  const [showRangeMenu, setShowRangeMenu] = useState(false);
  const [maximized, setMaximized] = useState(false);
  const wrapRef = useRef<HTMLDivElement>(null);
  const rangeRef = useRef<HTMLDivElement>(null);
  const inputRef = useRef<HTMLInputElement>(null);
  const suggestions = suggestTags(query, 8);
  const primaryMonitor = monitors.find((m) => m.isPrimary) ?? monitors[0];
  const isTauri = typeof window !== "undefined" && "__TAURI_INTERNALS__" in window;

  useEffect(() => {
    if (!isTauri) return;
    const win = getCurrentWindow();
    win.isMaximized().then(setMaximized).catch(() => {});
    const unlistenPromise = win.onResized(() => {
      win.isMaximized().then(setMaximized).catch(() => {});
    });
    return () => {
      unlistenPromise.then((fn) => fn()).catch(() => {});
    };
  }, [isTauri]);

  useEffect(() => {
    const onDocClick = (e: MouseEvent) => {
      if (wrapRef.current && !wrapRef.current.contains(e.target as Node)) {
        setFocused(false);
      }
      if (rangeRef.current && !rangeRef.current.contains(e.target as Node)) {
        setShowRangeMenu(false);
      }
    };
    const onKey = (e: KeyboardEvent) => {
      if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === "k") {
        e.preventDefault();
        onViewChange("explore");
        inputRef.current?.focus();
      }
    };
    document.addEventListener("mousedown", onDocClick);
    document.addEventListener("keydown", onKey);
    return () => {
      document.removeEventListener("mousedown", onDocClick);
      document.removeEventListener("keydown", onKey);
    };
  }, [onViewChange]);

  const applyTag = (en: string) => {
    const trimmedEnd = query.trimEnd();
    const lastSpace = trimmedEnd.lastIndexOf(" ");
    const prefix = lastSpace >= 0 ? trimmedEnd.slice(0, lastSpace + 1) : "";
    const lastToken = lastSpace >= 0 ? trimmedEnd.slice(lastSpace + 1) : trimmedEnd;
    const sign = lastToken.startsWith("-") ? "-" : lastToken.startsWith("+") ? "+" : "";
    const formatted = en.includes(" ") ? `"${en}"` : en;
    const next = `${prefix}${sign}${formatted}`.trim();
    onQueryChange(next);
    setFocused(false);
    onSubmitSearch(next);
  };

  const appendSnippet = (snippet: string) => {
    const next = query.trim() ? `${query.trimEnd()} ${snippet}` : snippet;
    onQueryChange(next);
    inputRef.current?.focus();
  };

  const engaged = focused || showRangeMenu || sidebarOpen;

  useEffect(() => {
    onEngagedChange?.(engaged);
  }, [engaged, onEngagedChange]);

  const showDropdown =
    focused && (suggestions.length > 0 || (!query.trim() && searchHistory.length > 0));
  const currentRangeLabel =
    TOP_RANGES.find((r) => r.value === filter.topRange)?.label ?? filter.topRange;
  const exploreSortTabs = SORTING_TABS.filter((t) => t.value !== "favorites");
  const isMonitorMatched =
    primaryMonitor != null &&
    (filter.resolutions === `${primaryMonitor.width}x${primaryMonitor.height}` ||
      filter.atleast === `${primaryMonitor.width}x${primaryMonitor.height}`);

  return (
    <header
      className={`topbar ${engaged ? "engaged" : ""} ${
        zenMode ? (zenRevealed ? "zen-revealed" : "zen-hidden") : ""
      }`}
      data-tauri-drag-region
    >
      <div className="topbar-left" data-tauri-drag-region>
        {view === "explore" && (
          <button
            className={`icon-btn ${sidebarOpen ? "active" : ""}`}
            onClick={onToggleSidebar}
            title={
              sidebarOpen
                ? "收起筛选栏 (S)"
                : activeFilterCount > 0
                  ? `展开筛选栏 · 已启用 ${activeFilterCount} 项筛选 (S)`
                  : "展开筛选栏 (S)"
            }
            aria-label="切换筛选栏"
          >
            {sidebarOpen ? <PanelLeftClose size={16} /> : <PanelLeft size={16} />}
            {!sidebarOpen && activeFilterCount > 0 && (
              <span
                className="filter-dot-mini"
                aria-label={`已启用 ${activeFilterCount} 项筛选`}
              />
            )}
          </button>
        )}

        <div className="brand" onClick={() => onViewChange("explore")} title="WallPure">
          <img
            src={appIcon}
            alt="WallPure"
            width={19}
            height={19}
            style={{ borderRadius: 5, display: "block" }}
          />
        </div>

        <nav className="nav-switch" aria-label="主导航">
          <button
            className={`nav-pill ${view === "explore" ? "active" : ""}`}
            onClick={() => onViewChange("explore")}
            title="探索"
          >
            <Compass size={14} />
            <span>探索</span>
          </button>
          <button
            className={`nav-pill ${view === "library" ? "active" : ""}`}
            onClick={() => onViewChange("library")}
            title="收藏"
          >
            <Bookmark size={14} />
            <span>收藏</span>
          </button>
        </nav>

        {view === "explore" && (
          <>
            <span className="bar-divider" aria-hidden="true" />
            <div className="sort-tabs inline">
              {exploreSortTabs.map((t) => (
                <button
                  key={t.value}
                  className={`sort-tab compact ${filter.sorting === t.value ? "active" : ""}`}
                  onClick={() => onSortingChange(t.value)}
                >
                  {t.label}
                </button>
              ))}
            </div>

            {filter.sorting === "toplist" && (
              <div className="range-dropdown-wrap" ref={rangeRef}>
                <button
                  className="chip-btn compact"
                  onClick={() => setShowRangeMenu((v) => !v)}
                  title="榜单时间范围"
                >
                  <span>{currentRangeLabel}</span>
                  <ChevronDown size={13} />
                </button>
                {showRangeMenu && (
                  <div className="range-menu">
                    {TOP_RANGES.map((r) => (
                      <button
                        key={r.value}
                        className={`menu-item ${filter.topRange === r.value ? "active" : ""}`}
                        onClick={() => {
                          setShowRangeMenu(false);
                          onTopRangeChange(r.value);
                        }}
                      >
                        {r.label}
                      </button>
                    ))}
                  </div>
                )}
              </div>
            )}
          </>
        )}
      </div>

      <div className="drag-spacer" data-tauri-drag-region />

      <div className="topbar-right">
        <div className="search-wrap" ref={wrapRef}>
          <form
            className="search-box"
            onSubmit={(e) => {
              e.preventDefault();
              setFocused(false);
              onViewChange("explore");
              onSubmitSearch();
            }}
          >
            <Search size={14} className="search-icon" />
            <input
              ref={inputRef}
              type="text"
              value={query}
              onFocus={() => setFocused(true)}
              onChange={(e) => onQueryChange(e.target.value)}
              onKeyDown={(e) => {
                if (e.key === "Escape") {
                  e.stopPropagation();
                  setFocused(false);
                  inputRef.current?.blur();
                }
              }}
              placeholder="搜标签 / 中文联想 (Ctrl+K)"
            />
            {query && (
              <button
                type="button"
                className="clear-inline"
                onClick={() => {
                  onQueryChange("");
                  onSubmitSearch("");
                }}
                aria-label="清空搜索"
              >
                <X size={13} />
              </button>
            )}
          </form>

          {showDropdown && (
            <div className="search-dropdown">
              {suggestions.length > 0 && (
                <div className="dropdown-section">
                  <div className="dropdown-label">
                    <Languages size={12} />
                    <span>标签联想</span>
                  </div>
                  <div className="suggestion-list">
                    {suggestions.map((s) => (
                      <button
                        key={`${s.zh}-${s.en}`}
                        type="button"
                        className="suggestion-item"
                        onClick={() => applyTag(s.en)}
                      >
                        <span className="zh">{s.zh}</span>
                        <span className="en">{s.en}</span>
                      </button>
                    ))}
                  </div>
                </div>
              )}

              {!query.trim() && searchHistory.length > 0 && (
                <div className="dropdown-section">
                  <div className="dropdown-label">最近搜索</div>
                  <div className="history-list">
                    {searchHistory.slice(0, 8).map((item) => (
                      <div key={item} className="history-row">
                        <button
                          type="button"
                          className="history-btn"
                          onClick={() => {
                            onQueryChange(item);
                            setFocused(false);
                            onViewChange("explore");
                            onSubmitSearch(item);
                          }}
                        >
                          {item}
                        </button>
                        <button
                          type="button"
                          className="history-del"
                          onClick={() => onRemoveHistory(item)}
                          aria-label="删除历史"
                        >
                          <X size={12} />
                        </button>
                      </div>
                    ))}
                  </div>
                </div>
              )}

              <div className="dropdown-snippets">
                {SYNTAX_SNIPPETS.map((s) => (
                  <button
                    key={s.label}
                    type="button"
                    className="snippet-btn"
                    onClick={() => appendSnippet(s.snippet)}
                  >
                    {s.label}
                  </button>
                ))}
              </div>
            </div>
          )}
        </div>

        {view === "explore" && primaryMonitor && (
          <button
            className={`icon-btn ${isMonitorMatched ? "active" : ""}`}
            onClick={() => onMatchMonitor(`${primaryMonitor.width}x${primaryMonitor.height}`)}
            title={`一键匹配主屏分辨率 ${primaryMonitor.width}x${primaryMonitor.height}`}
            aria-label={`一键匹配主屏分辨率 ${primaryMonitor.width}x${primaryMonitor.height}`}
          >
            <Monitor size={15} />
          </button>
        )}

        <button
          className={`icon-btn ${view === "settings" ? "active" : ""}`}
          onClick={() => onViewChange("settings")}
          title="设置"
          aria-label="设置"
        >
          <Settings size={15} />
        </button>

        {isTauri && (
          <div className="window-controls">
            <button
              className="win-btn"
              onClick={() => void getCurrentWindow().minimize()}
              title="最小化"
              aria-label="最小化"
            >
              <Minus size={14} />
            </button>
            <button
              className="win-btn"
              onClick={() => void getCurrentWindow().toggleMaximize()}
              title={maximized ? "还原" : "最大化"}
              aria-label={maximized ? "还原" : "最大化"}
            >
              {maximized ? <Copy size={11} /> : <Square size={11} />}
            </button>
            <button
              className="win-btn close"
              onClick={() => void getCurrentWindow().close()}
              title="关闭"
              aria-label="关闭"
            >
              <X size={14} />
            </button>
          </div>
        )}
      </div>
    </header>
  );
}
