import { Lock, Monitor, RotateCcw, X } from "lucide-react";
import {
  WALLHAVEN_COLORS,
  WALLHAVEN_RATIOS,
  DESKTOP_RESOLUTIONS,
  MOBILE_RESOLUTIONS,
  isLightSwatch,
} from "../lib/presets";
import type { MonitorInfo, SearchFilter } from "../types";

interface FilterSidebarProps {
  open: boolean;
  filter: SearchFilter;
  hasApiKey: boolean;
  monitors: MonitorInfo[];
  onChange: (next: SearchFilter) => void;
  onReset: () => void;
  onClose: () => void;
}

export function FilterSidebar({
  open,
  filter,
  hasApiKey,
  monitors,
  onChange,
  onReset,
  onClose,
}: FilterSidebarProps) {
  const exactMode = filter.resolutions.trim().length > 0;
  const resText = exactMode ? filter.resolutions : filter.atleast;

  const setResolution = (val: string, exact = exactMode) => {
    const clean = val.replace(/\s+/g, "");
    onChange(
      exact
        ? { ...filter, resolutions: clean, atleast: "" }
        : { ...filter, atleast: clean, resolutions: "" }
    );
  };

  const toggleRatio = (val: string) => {
    const next = filter.ratios.includes(val)
      ? filter.ratios.filter((r) => r !== val)
      : [...filter.ratios, val];
    onChange({ ...filter, ratios: next });
  };

  return (
    <>
      <div
        className={`filter-drawer-backdrop ${open ? "open" : ""}`}
        onClick={onClose}
        aria-hidden="true"
      />
      <aside className={`filter-sidebar ${open ? "open" : ""}`} aria-hidden={!open}>
        <div className="sidebar-header">
          <h2>筛选条件</h2>
          <div className="sidebar-header-actions">
            <button className="ghost-btn" onClick={onReset}>
              <RotateCcw size={13} />
              <span>重置</span>
            </button>
            <button
              className="icon-btn"
              onClick={onClose}
              title="收起 (S / Esc)"
              aria-label="收起筛选栏"
            >
              <X size={14} />
            </button>
          </div>
        </div>

      <div className="sidebar-scroll">
        <section className="filter-section">
          <h3>分类</h3>
          <div className="chip-row">
            <button
              className={`chip ${filter.general ? "active" : ""}`}
              onClick={() => onChange({ ...filter, general: !filter.general })}
            >
              常规
            </button>
            <button
              className={`chip ${filter.anime ? "active" : ""}`}
              onClick={() => onChange({ ...filter, anime: !filter.anime })}
            >
              动漫
            </button>
            <button
              className={`chip ${filter.people ? "active" : ""}`}
              onClick={() => onChange({ ...filter, people: !filter.people })}
            >
              人物
            </button>
          </div>
        </section>

        <section className="filter-section">
          <h3>内容分级</h3>
          <div className="chip-row">
            <button
              className={`chip purity-sfw ${filter.sfw ? "active" : ""}`}
              onClick={() => onChange({ ...filter, sfw: !filter.sfw })}
            >
              SFW
            </button>
            <button
              className={`chip purity-sketchy ${filter.sketchy ? "active" : ""}`}
              onClick={() => onChange({ ...filter, sketchy: !filter.sketchy })}
            >
              Sketchy
            </button>
            <button
              className={`chip purity-nsfw ${filter.nsfw && hasApiKey ? "active" : ""}`}
              disabled={!hasApiKey}
              onClick={() => onChange({ ...filter, nsfw: !filter.nsfw })}
              title={hasApiKey ? "NSFW" : "在设置中配置 API Key 后可用"}
            >
              {!hasApiKey && <Lock size={11} />}
              <span>NSFW</span>
            </button>
          </div>
          {!hasApiKey && (
            <p className="field-hint">在「设置」中配置 API Key 后可启用 NSFW</p>
          )}
        </section>

        <section className="filter-section">
          <label className="switch-card">
            <div>
              <div className="switch-title">过滤 AI 生成图片</div>
              <div className="switch-sub">隐藏标记为 AI 创作的壁纸</div>
            </div>
            <input
              type="checkbox"
              checked={filter.aiArtFilter}
              onChange={(e) => onChange({ ...filter, aiArtFilter: e.target.checked })}
            />
          </label>
        </section>

        <section className="filter-section">
          <h3>排序方向</h3>
          <div className="segmented">
            <button
              className={filter.order === "desc" ? "active" : ""}
              onClick={() => onChange({ ...filter, order: "desc" })}
            >
              降序
            </button>
            <button
              className={filter.order === "asc" ? "active" : ""}
              onClick={() => onChange({ ...filter, order: "asc" })}
            >
              升序
            </button>
          </div>
        </section>

        <section className="filter-section">
          <h3>长宽比</h3>
          <div className="chip-row">
            {WALLHAVEN_RATIOS.map((r) => (
              <button
                key={r.value}
                className={`chip ${filter.ratios.includes(r.value) ? "active" : ""}`}
                onClick={() => toggleRatio(r.value)}
              >
                {r.label}
              </button>
            ))}
          </div>
        </section>

        <section className="filter-section">
          <h3>分辨率</h3>
          <div className="segmented">
            <button
              className={!exactMode ? "active" : ""}
              onClick={() => setResolution(resText, false)}
            >
              最小 (≥)
            </button>
            <button
              className={exactMode ? "active" : ""}
              onClick={() => setResolution(resText, true)}
            >
              精确 (=)
            </button>
          </div>
          <div className="input-with-clear">
            <input
              type="text"
              className="text-input tabular"
              value={resText}
              onChange={(e) => setResolution(e.target.value, exactMode)}
              placeholder="如 2560x1440"
            />
            {resText && (
              <button
                className="clear-inline"
                onClick={() => setResolution("", exactMode)}
                aria-label="清除分辨率"
              >
                <X size={13} />
              </button>
            )}
          </div>

          {monitors.length > 0 && (
            <div className="monitor-match-list">
              {monitors.map((m) => {
                const res = `${m.width}x${m.height}`;
                return (
                  <button
                    key={m.id}
                    className={`chip chip-wide ${resText === res ? "active" : ""}`}
                    onClick={() => setResolution(resText === res ? "" : res, exactMode)}
                  >
                    <Monitor size={12} />
                    <span>{m.label}</span>
                    <span className="tabular muted">{res}</span>
                  </button>
                );
              })}
            </div>
          )}

          <div className="chip-row compact-top">
            {[...DESKTOP_RESOLUTIONS, ...MOBILE_RESOLUTIONS].map((res) => (
              <button
                key={res}
                className={`chip tabular ${resText === res ? "active" : ""}`}
                onClick={() => setResolution(resText === res ? "" : res, exactMode)}
              >
                {res}
              </button>
            ))}
          </div>
        </section>

        <section className="filter-section">
          <h3>主色调</h3>
          <div className="swatch-grid">
            <button
              className={`swatch clear-swatch ${!filter.colorHex ? "active" : ""}`}
              onClick={() => onChange({ ...filter, colorHex: null })}
              title="不限颜色"
            >
              <X size={12} />
            </button>
            {WALLHAVEN_COLORS.map((hex) => {
              const selected = filter.colorHex?.toLowerCase() === hex.toLowerCase();
              return (
                <button
                  key={hex}
                  className={`swatch ${selected ? "active" : ""}`}
                  style={{ backgroundColor: `#${hex}` }}
                  onClick={() => onChange({ ...filter, colorHex: selected ? null : hex })}
                  title={`#${hex.toUpperCase()}`}
                >
                  {selected && (
                    <span className={`swatch-check ${isLightSwatch(hex) ? "dark" : ""}`}>✓</span>
                  )}
                </button>
              );
            })}
          </div>
        </section>
      </div>
    </aside>
    </>
  );
}
