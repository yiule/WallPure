import rawPresets from "../../../shared/wallhaven-presets.json";
import type { SearchFilter, WallpaperDto, WallpaperSorting, TopRange } from "../types";

export const WALLHAVEN_COLORS: string[] = rawPresets.colors;
export const WALLHAVEN_RATIOS: { value: string; label: string }[] = rawPresets.ratios;
export const MOBILE_RESOLUTIONS: string[] = rawPresets.mobileResolutions;
export const DESKTOP_RESOLUTIONS: string[] = rawPresets.desktopResolutions;
export const BOOKMARK_SCHEMA_VERSION: number = rawPresets.bookmarkSchemaVersion;

export const SORTING_TABS: { value: WallpaperSorting; label: string }[] = [
  { value: "toplist", label: "热门" },
  { value: "date_added", label: "最新" },
  { value: "random", label: "随机" },
  { value: "favorites", label: "收藏" },
  { value: "views", label: "浏览" },
];

export const ALL_SORTINGS: { value: WallpaperSorting; label: string }[] = [
  ...SORTING_TABS,
  { value: "relevance", label: "相关度" },
];

export const TOP_RANGES: { value: TopRange; label: string }[] = [
  { value: "1d", label: "1天" },
  { value: "3d", label: "3天" },
  { value: "1w", label: "1周" },
  { value: "1M", label: "1月" },
  { value: "3M", label: "3月" },
  { value: "6M", label: "6月" },
  { value: "1y", label: "1年" },
];

export function defaultFilter(aiArtFilterDefault = false): SearchFilter {
  return {
    query: "",
    general: true,
    anime: true,
    people: true,
    sfw: true,
    sketchy: false,
    nsfw: false,
    sorting: "toplist",
    order: "desc",
    topRange: "1M",
    colorHex: null,
    aiArtFilter: aiArtFilterDefault,
    atleast: "",
    resolutions: "",
    ratios: [],
  };
}

export function buildQueryParams(
  filter: SearchFilter,
  page: number,
  hasApiKey: boolean,
  seed?: string | null
): Record<string, string> {
  const params: Record<string, string> = {};
  const q = filter.query.trim();
  if (q) params.q = q;

  const catMask = `${filter.general ? "1" : "0"}${filter.anime ? "1" : "0"}${filter.people ? "1" : "0"}`;
  params.categories = catMask === "000" ? "111" : catMask;

  const purityMask = `${filter.sfw ? "1" : "0"}${filter.sketchy ? "1" : "0"}${
    filter.nsfw && hasApiKey ? "1" : "0"
  }`;
  params.purity = purityMask === "000" ? "100" : purityMask;

  params.sorting = filter.sorting;
  params.order = filter.order;
  if (filter.sorting === "toplist") params.topRange = filter.topRange;

  if (filter.colorHex) {
    const clean = filter.colorHex.trim().replace(/^#/, "").toLowerCase();
    if (/^[0-9a-f]{6}$/.test(clean)) params.colors = clean;
  }
  if (filter.aiArtFilter) params.ai_art_filter = "1";
  if (filter.resolutions.trim()) {
    params.resolutions = filter.resolutions.trim();
  } else if (filter.atleast.trim()) {
    params.atleast = filter.atleast.trim();
  }
  if (filter.ratios.length > 0) params.ratios = filter.ratios.join(",");
  if (filter.sorting === "random" && seed) params.seed = seed;
  params.page = String(Math.max(1, page));
  return params;
}

export function formatFileSize(bytes: number): string {
  if (!bytes || bytes <= 0) return "0 B";
  if (bytes < 1024) return `${bytes} B`;
  const kb = bytes / 1024;
  if (kb < 1024) return `${kb.toFixed(1)} KB`;
  const mb = kb / 1024;
  if (mb < 1024) return `${mb.toFixed(2)} MB`;
  return `${(mb / 1024).toFixed(2)} GB`;
}

export function formatCount(count: number): string {
  if (count >= 10000) return `${(count / 10000).toFixed(1)}w`;
  if (count >= 1000) return `${(count / 1000).toFixed(1)}k`;
  return String(count);
}

export function getAspectRatio(wp: WallpaperDto): number {
  const fromRatio = Number.parseFloat(wp.ratio);
  const raw =
    Number.isFinite(fromRatio) && fromRatio > 0
      ? fromRatio
      : wp.dimension_x > 0 && wp.dimension_y > 0
        ? wp.dimension_x / wp.dimension_y
        : 1.5;
  return Math.min(2.4, Math.max(0.5, raw));
}

export function countActiveFilters(filter: SearchFilter): number {
  let count = 0;
  if (!(filter.general && filter.anime && filter.people)) count++;
  if (!filter.sfw || filter.sketchy || filter.nsfw) count++;
  if (filter.order !== "desc") count++;
  if (filter.colorHex) count++;
  if (filter.aiArtFilter) count++;
  if (filter.atleast.trim() || filter.resolutions.trim()) count++;
  if (filter.ratios.length > 0) count++;
  return count;
}

export function isLightSwatch(hex: string): boolean {
  return ["ffffff", "cccccc", "ffff00", "ffcc33", "cccc33"].includes(hex.toLowerCase());
}

export function normalizeBlockedTerm(raw: string): string {
  let clean = raw.trim().replace(/^[+-]+/, "").trim();
  if (clean.length >= 2 && clean.startsWith('"') && clean.endsWith('"')) {
    clean = clean.slice(1, -1).trim();
  }
  return clean;
}

function splitQueryTokens(input: string): string[] {
  const tokens: string[] = [];
  let current = "";
  let inQuotes = false;
  for (const ch of input) {
    if (ch === '"') {
      inQuotes = !inQuotes;
      current += ch;
    } else if (/\s/.test(ch) && !inQuotes) {
      if (current) {
        tokens.push(current);
        current = "";
      }
    } else {
      current += ch;
    }
  }
  if (current) tokens.push(current);
  return tokens;
}

export function composeTagQuery(
  currentQuery: string,
  tag: string,
  mode: "replace" | "append" | "exclude"
): string {
  const clean = normalizeBlockedTerm(tag);
  if (!clean) return currentQuery.trim();
  const formatted = /\s/.test(clean) ? `"${clean}"` : clean;
  if (mode === "replace") return formatted;

  const baseTokens = splitQueryTokens(currentQuery.trim());
  const normalizedTarget = clean.toLowerCase();
  const filtered = baseTokens.filter((tok) => {
    const raw = normalizeBlockedTerm(tok).toLowerCase();
    return raw !== normalizedTarget;
  });

  if (mode === "append") {
    filtered.push(filtered.length === 0 ? formatted : `+${formatted}`);
  } else {
    filtered.push(`-${formatted}`);
  }
  return filtered.join(" ").trim();
}
