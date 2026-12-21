import { useEffect, useState } from "react";
import { Loader2 } from "lucide-react";
import { proxyImageUrl } from "../lib/tauri";
import type { WallpaperDto } from "../types";

interface QuickLookOverlayProps {
  wallpaper: WallpaperDto;
  onClose: () => void;
}

export function QuickLookOverlay({ wallpaper, onClose }: QuickLookOverlayProps) {
  const [fullLoaded, setFullLoaded] = useState(false);

  const thumbSrc = proxyImageUrl(wallpaper.thumbs.original || wallpaper.thumbs.large);
  const fullSrc = proxyImageUrl(
    wallpaper.path || wallpaper.thumbs.original || wallpaper.thumbs.large
  );

  useEffect(() => {
    setFullLoaded(false);
  }, [wallpaper.id]);

  return (
    <div
      className="quicklook-backdrop"
      onClick={onClose}
      role="dialog"
      aria-modal="true"
      aria-label="壁纸快速预览"
    >
      <div className="quicklook-stage">
        {!fullLoaded && thumbSrc && (
          <img
            className="quicklook-img placeholder"
            src={thumbSrc}
            alt=""
            draggable={false}
            onClick={(e) => e.stopPropagation()}
          />
        )}
        <img
          className="quicklook-img"
          src={fullSrc}
          alt={wallpaper.id}
          draggable={false}
          onLoad={() => setFullLoaded(true)}
          onClick={(e) => e.stopPropagation()}
          style={{ opacity: fullLoaded ? 1 : 0 }}
        />
        {!fullLoaded && (
          <div className="quicklook-loader" aria-hidden="true">
            <Loader2 size={18} className="spin" />
          </div>
        )}
      </div>
    </div>
  );
}
