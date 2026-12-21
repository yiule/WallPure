import { describe, expect, it } from "vitest";
import { applySuggestion, suggestTags, translateIfExact } from "../lib/tagDictionary";
import { buildQueryParams, defaultFilter, formatCount, formatFileSize } from "../lib/presets";
import { proxyImageUrl } from "../lib/tauri";
import type { BookmarkEntry } from "../types";

describe("shared Chinese tag dictionary", () => {
  it("suggests, translates, and applies tags identically to Android", () => {
    const suggestions = suggestTags("赛博");
    expect(suggestions.some((s) => s.en === "cyberpunk")).toBe(true);
    expect(translateIfExact("极简")).toBe("minimalism");
    expect(translateIfExact("unknown-word")).toBeNull();
    expect(applySuggestion("dark 赛博", "cyberpunk")).toBe("dark cyberpunk");
    expect(applySuggestion("-动漫", "anime")).toBe("-anime");
    expect(applySuggestion("国风", "chinese style")).toBe('"chinese style"');
  });
});

describe("Wallhaven query builder", () => {
  it("forces NSFW off when no API key is configured", () => {
    const filter = {
      ...defaultFilter(true),
      query: "cyberpunk",
      sketchy: true,
      nsfw: true,
      anime: false,
      colorHex: "#38BDF8",
      atleast: "1920x1080",
      resolutions: "2560x1440",
      ratios: ["16x9"],
    };
    const withoutKey = buildQueryParams(filter, 2, false);
    expect(withoutKey.purity).toBe("110");
    expect(withoutKey.categories).toBe("101");
    expect(withoutKey.colors).toBe("38bdf8");
    expect(withoutKey.ai_art_filter).toBe("1");
    expect(withoutKey.resolutions).toBe("2560x1440");
    expect(withoutKey.atleast).toBeUndefined();
    expect(withoutKey.page).toBe("2");

    const withKey = buildQueryParams(filter, 1, true);
    expect(withKey.purity).toBe("111");
  });
});

describe("formatters & bookmark interop", () => {
  it("formats sizes and counts", () => {
    expect(formatFileSize(512)).toBe("512 B");
    expect(formatFileSize(2048)).toBe("2.0 KB");
    expect(formatFileSize(5 * 1024 * 1024)).toBe("5.00 MB");
    expect(formatCount(1500)).toBe("1.5k");
    expect(formatCount(23000)).toBe("2.3w");
  });

  it("parses Android BookmarkEntry JSON shape", () => {
    const sample: BookmarkEntry[] = JSON.parse(
      JSON.stringify([
        {
          wallpaper: {
            id: "zm6qmw",
            url: "",
            short_url: "",
            views: 100,
            favorites: 20,
            source: "",
            purity: "sfw",
            category: "anime",
            dimension_x: 3840,
            dimension_y: 2160,
            resolution: "3840x2160",
            ratio: "1.78",
            file_size: 4200000,
            file_type: "image/png",
            created_at: "",
            colors: ["0066cc"],
            path: "",
            thumbs: { large: "", original: "", small: "" },
            tags: [],
          },
          folder: "桌面",
          addedAt: 1734768000000,
        },
      ])
    );
    expect(sample[0].wallpaper.id).toBe("zm6qmw");
    expect(sample[0].folder).toBe("桌面");
  });

  it("passes image URLs through in non-Tauri environments", () => {
    const raw = "https://th.wallhaven.cc/orig/ab/ab12cd.jpg";
    expect(proxyImageUrl(raw)).toBe(raw);
    expect(proxyImageUrl("")).toBe("");
  });
});
