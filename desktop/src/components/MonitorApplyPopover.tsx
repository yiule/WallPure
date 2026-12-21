import { useState } from "react";
import { Monitor, Loader2, X } from "lucide-react";
import type { FitMode, MonitorInfo, WallpaperDto } from "../types";

interface MonitorApplyPopoverProps {
  wallpaper: WallpaperDto;
  monitors: MonitorInfo[];
  defaultFitMode: FitMode;
  onApply: (monitorId: string | null, fitMode: FitMode) => Promise<void>;
  onClose: () => void;
}

const FIT_OPTIONS: { value: FitMode; label: string }[] = [
  { value: "fill", label: "填充" },
  { value: "fit", label: "适应" },
  { value: "center", label: "居中" },
  { value: "span", label: "跨屏" },
];

export function MonitorApplyPopover({
  wallpaper,
  monitors,
  defaultFitMode,
  onApply,
  onClose,
}: MonitorApplyPopoverProps) {
  const [selectedId, setSelectedId] = useState<string | null>(null); // null = all monitors
  const [fitMode, setFitMode] = useState<FitMode>(defaultFitMode);
  const [applying, setApplying] = useState(false);

  // Calculate proportional canvas bounds for visual multi-monitor layout
  const layout = (() => {
    if (monitors.length === 0) return null;
    const minX = Math.min(...monitors.map((m) => m.x));
    const minY = Math.min(...monitors.map((m) => m.y));
    const maxX = Math.max(...monitors.map((m) => m.x + m.width));
    const maxY = Math.max(...monitors.map((m) => m.y + m.height));
    const totalW = Math.max(1, maxX - minX);
    const totalH = Math.max(1, maxY - minY);
    return { minX, minY, totalW, totalH };
  })();

  const handleConfirm = async () => {
    setApplying(true);
    try {
      await onApply(selectedId, fitMode);
      onClose();
    } finally {
      setApplying(false);
    }
  };

  return (
    <div className="modal-backdrop" onClick={onClose}>
      <div className="apply-dialog" onClick={(e) => e.stopPropagation()}>
        <div className="dialog-header">
          <div>
            <h3>应用为桌面壁纸</h3>
            <p className="muted tabular">
              {wallpaper.resolution || wallpaper.id} · {wallpaper.file_type.replace("image/", "").toUpperCase()}
            </p>
          </div>
          <button className="icon-btn" onClick={onClose} aria-label="关闭">
            <X size={16} />
          </button>
        </div>

        <div className="monitor-stage">
          {layout && monitors.length > 0 ? (
            <div className="monitor-canvas">
              {monitors.map((m) => {
                const left = ((m.x - layout.minX) / layout.totalW) * 100;
                const top = ((m.y - layout.minY) / layout.totalH) * 100;
                const width = (m.width / layout.totalW) * 100;
                const height = (m.height / layout.totalH) * 100;
                const isTarget = selectedId === null || selectedId === m.id;
                return (
                  <button
                    key={m.id}
                    className={`monitor-tile ${isTarget ? "active" : ""}`}
                    style={{
                      left: `${left}%`,
                      top: `${top}%`,
                      width: `${width}%`,
                      height: `${height}%`,
                      backgroundImage: isTarget
                        ? `linear-gradient(rgba(11,15,23,0.45), rgba(11,15,23,0.55)), url(${
                            wallpaper.thumbs.original || wallpaper.thumbs.large
                          })`
                        : undefined,
                    }}
                    onClick={() => setSelectedId(m.id)}
                  >
                    <span className="mon-title">{m.index}</span>
                    <span className="mon-res tabular">
                      {m.width}x{m.height}
                    </span>
                  </button>
                );
              })}
            </div>
          ) : (
            <div className="state-inline">
              <Monitor size={18} />
              <span>将应用到当前系统桌面</span>
            </div>
          )}
        </div>

        <div className="apply-row">
          <span className="apply-label">目标屏幕</span>
          <div className="chip-row">
            <button
              className={`chip ${selectedId === null ? "active" : ""}`}
              onClick={() => setSelectedId(null)}
            >
              全部屏幕
            </button>
            {monitors.map((m) => (
              <button
                key={m.id}
                className={`chip ${selectedId === m.id ? "active" : ""}`}
                onClick={() => setSelectedId(m.id)}
              >
                {m.label}
              </button>
            ))}
          </div>
        </div>

        <div className="apply-row">
          <span className="apply-label">缩放模式</span>
          <div className="segmented">
            {FIT_OPTIONS.map((opt) => (
              <button
                key={opt.value}
                className={fitMode === opt.value ? "active" : ""}
                onClick={() => setFitMode(opt.value)}
              >
                {opt.label}
              </button>
            ))}
          </div>
        </div>

        <div className="dialog-footer">
          <button className="ghost-btn" onClick={onClose} disabled={applying}>
            取消
          </button>
          <button className="primary-btn" onClick={handleConfirm} disabled={applying}>
            {applying && <Loader2 size={14} className="spin" />}
            <span>{applying ? "正在下载并应用…" : "立即应用"}</span>
          </button>
        </div>
      </div>
    </div>
  );
}
