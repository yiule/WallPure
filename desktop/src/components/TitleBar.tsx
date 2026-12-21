import { useState, useRef, useEffect } from "react";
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
}: TitleBarProps) {
  const [focused, setFocused] = useState(false);
  const wrapRef = useRef<HTMLDivElement>(null);
  const inputRef = useRef<HTMLInputElement>(null);
  const suggestions = suggestTags(query, 8);
  const primaryMonitor = monitors.find((m) => m.isPrimary) ?? monitors[0];

  useEffect(() => {
    const onDocClick = (e: MouseEvent) => {
      if (wrapRef.current && !wrapRef.current.contains(e.target as Node)) {
        setFocused(false);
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

  const showDropdown = focused && (suggestions.length > 0 || (!query.trim() && searchHistory.length > 0));

  return (
    <header className="topbar">
      <div className="topbar-main">
        <div className="brand-group">
          {view === "explore" && (
            <button
              className="icon-btn"
              onClick={onToggleSidebar}
              title={sidebarOpen ? "收起筛选栏" : "展开筛选栏"}
              aria-label="切换筛选栏"
            >
              {sidebarOpen ? <PanelLeftClose size={17} /> : <PanelLeft size={17} />}
              {!sidebarOpen && activeFilterCount > 0 && (
                <span className="filter-dot">{activeFilterCount}</span>
              )}
            </button>
          )}
          <div className="brand" onClick={() => onViewChange("explore")}>
            <span className="brand-mark" aria-hidden="true">
              <img
                src={appIcon}
                alt="WallPure"
                width={20}
                height={20}
                style={{ borderRadius: 5, display: "block" }}
              />
            </span>
            <span className="brand-name">WallPure</span>
          </div>
        </div>

        <nav className="nav-switch" aria-label="主导航">
          <button
            className={`nav-pill ${view === "explore" ? "active" : ""}`}
            onClick={() => onViewChange("explore")}
          >
            <Compass size={15} />
            <span>探索</span>
          </button>
          <button
            className={`nav-pill ${view === "library" ? "active" : ""}`}
            onClick={() => onViewChange("library")}
          >
            <Bookmark size={15} />
            <span>收藏</span>
          </button>
          <button
            className={`nav-pill ${view === "settings" ? "active" : ""}`}
            onClick={() => onViewChange("settings")}
          >
            <Settings size={15} />
            <span>设置</span>
          </button>
        </nav>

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
            <Search size={15} className="search-icon" />
            <input
              ref={inputRef}
              type="text"
              value={query}
              onFocus={() => setFocused(true)}
              onChange={(e) => onQueryChange(e.target.value)}
              placeholder="搜索英文标签或中文联想词（Ctrl+K）"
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
                <X size={14} />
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
      </div>

      {view === "explore" && (
        <div className="subbar">
          <div className="sort-tabs">
            {SORTING_TABS.map((t) => (
              <button
                key={t.value}
                className={`sort-tab ${filter.sorting === t.value ? "active" : ""}`}
                onClick={() => onSortingChange(t.value)}
              >
                {t.label}
              </button>
            ))}
          </div>

          <div className="subbar-actions">
            {filter.sorting === "toplist" && (
              <div className="range-group" role="group" aria-label="榜单时间">
                {TOP_RANGES.map((r) => (
                  <button
                    key={r.value}
                    className={`range-chip ${filter.topRange === r.value ? "active" : ""}`}
                    onClick={() => onTopRangeChange(r.value)}
                  >
                    {r.label}
                  </button>
                ))}
              </div>
            )}

            {primaryMonitor && (
              <button
                className={`chip-btn ${
                  filter.resolutions === `${primaryMonitor.width}x${primaryMonitor.height}` ||
                  filter.atleast === `${primaryMonitor.width}x${primaryMonitor.height}`
                    ? "active"
                    : ""
                }`}
                onClick={() => onMatchMonitor(`${primaryMonitor.width}x${primaryMonitor.height}`)}
                title={`一键筛选匹配主屏分辨率 ${primaryMonitor.width}x${primaryMonitor.height}`}
              >
                <Monitor size={13} />
                <span className="tabular">
                  {primaryMonitor.width}x{primaryMonitor.height}
                </span>
              </button>
            )}
          </div>
        </div>
      )}
    </header>
  );
}
