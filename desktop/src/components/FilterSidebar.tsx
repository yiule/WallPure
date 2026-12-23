import { useState } from "react";
import { Ban, BookmarkPlus, Lock, Monitor, Plus, RotateCcw, X } from "lucide-react";
import {
  WALLHAVEN_COLORS,
  WALLHAVEN_RATIOS,
  DESKTOP_RESOLUTIONS,
  MOBILE_RESOLUTIONS,
  isLightSwatch,
} from "../lib/presets";
import type { FilterPreset, MonitorInfo, SearchFilter } from "../types";

interface FilterSidebarProps {
  open: boolean;
  filter: SearchFilter;
  hasApiKey: boolean;
  monitors: MonitorInfo[];
  presets: FilterPreset[];
  blockedTerms: string[];
  onChange: (next: SearchFilter) => void;
  onReset: () => void;
  onClose: () => void;
  onApplyPreset: (preset: FilterPreset) => void;
  onSavePreset: (name: string) => void;
  onDeletePreset: (id: string) => void;
  onAddBlockedTerm: (term: string) => void;
  onRemoveBlockedTerm: (term: string) => void;
}

export function FilterSidebar({
  open,
  filter,
  hasApiKey,
  monitors,
  presets,
  blockedTerms,
  onChange,
  onReset,
  onClose,
  onApplyPreset,
  onSavePreset,
  onDeletePreset,
  onAddBlockedTerm,
  onRemoveBlockedTerm,
}: FilterSidebarProps) {
  const [savingPreset, setSavingPreset] = useState(false);
  const [presetName, setPresetName] = useState("");
  const [blockDraft, setBlockDraft] = useState("");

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
          <div className="section-head-row">
            <h3>常用预设</h3>
            <button
              className="mini-link-btn"
              onClick={() => setSavingPreset((v) => !v)}
              title="将当前筛选条件保存为预设"
            >
              <BookmarkPlus size={12} />
              <span>保存当前</span>
            </button>
          </div>
          {savingPreset && (
            <form
              className="inline-mini-form"
              onSubmit={(e) => {
                e.preventDefault();
                const name = presetName.trim();
                if (!name) return;
                onSavePreset(name);
                setPresetName("");
                setSavingPreset(false);
              }}
            >
              <input
                type="text"
                className="text-input"
                value={presetName}
                onChange={(e) => setPresetName(e.target.value)}
                placeholder="例如：主屏 4K / 纯动漫"
                autoFocus
              />
              <button type="submit" className="mini-save-btn">
                保存
              </button>
            </form>
          )}
          {presets.length === 0 ? (
            <p className="field-hint">保存常用筛选组合，随时一键切换</p>
          ) : (
            <div className="chip-row compact-top">
              {presets.map((p) => (
                <div key={p.id} className="removable-chip">
                  <button
                    className="removable-chip-main"
                    onClick={() => onApplyPreset(p)}
                    title={`套用预设：${p.name}`}
                  >
                    {p.name}
                  </button>
                  <button
                    className="removable-chip-del"
                    onClick={() => onDeletePreset(p.id)}
                    aria-label={`删除预设 ${p.name}`}
                  >
                    <X size={11} />
                  </button>
                </div>
              ))}
            </div>
          )}
        </section>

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

        <section className="filter-section">
          <h3>
            <Ban size={12} style={{ verticalAlign: "-2px", marginRight: 4 }} />
            全局屏蔽
          </h3>
          <form
            className="inline-mini-form"
            onSubmit={(e) => {
              e.preventDefault();
              const val = blockDraft.trim();
              if (!val) return;
              onAddBlockedTerm(val);
              setBlockDraft("");
            }}
          >
            <input
              type="text"
              className="text-input"
              value={blockDraft}
              onChange={(e) => setBlockDraft(e.target.value)}
              placeholder="标签或 @作者，回车添加"
            />
            <button type="submit" className="mini-save-btn" aria-label="添加屏蔽词">
              <Plus size={13} />
            </button>
          </form>
          {blockedTerms.length > 0 && (
            <div className="chip-row compact-top">
              {blockedTerms.map((term) => (
                <div key={term} className="removable-chip blocked">
                  <span className="removable-chip-main">{term}</span>
                  <button
                    className="removable-chip-del"
                    onClick={() => onRemoveBlockedTerm(term)}
                    aria-label={`移除屏蔽 ${term}`}
                  >
                    <X size={11} />
                  </button>
                </div>
              ))}
            </div>
          )}
        </section>
      </div>
    </aside>
    </>
  );
}
