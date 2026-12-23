import { describe, expect, it } from "vitest";
import { applySuggestion, suggestTags, translateIfExact } from "../lib/tagDictionary";
import {
  buildQueryParams,
  composeTagQuery,
  countActiveFilters,
  defaultFilter,
  formatCount,
  formatFileSize,
  normalizeBlockedTerm,
} from "../lib/presets";
import { isTextInputTarget, shouldBlockShortcut } from "../lib/shortcuts";
import { proxyImageUrl } from "../lib/tauri";
import type { BookmarkEntry } from "../types";

describe("shared Chinese tag dictionary", () => {
  it("suggests, translates, and applies tags identically to Android", () => {
    const suggestions = suggestTags("赛博");
    expect(suggestions.some((s) => s.en === "cyberpunk")).toBe(true);
    expect(translateIfExact("极简")).toBe("minimalism");
    expect(translateIfExact("绝区零")).toBe("zenless zone zero");
    expect(translateIfExact("只狼")).toBe("sekiro");
    expect(translateIfExact("鬼刀")).toBe("wlop");
    expect(translateIfExact("胶片")).toBe("film photography");
    expect(translateIfExact("unknown-word")).toBeNull();
    expect(applySuggestion("dark 赛博", "cyberpunk")).toBe("dark cyberpunk");
    expect(applySuggestion("-动漫", "anime")).toBe("-anime");
    expect(applySuggestion("国风", "chinese style")).toBe('"chinese style"');
  });

  it("composes append/exclude tag queries and normalizes blocked terms", () => {
    expect(composeTagQuery("landscape", "anime", "replace")).toBe("anime");
    expect(composeTagQuery("landscape", "dark sky", "append")).toBe('landscape +"dark sky"');
    expect(composeTagQuery("-anime landscape", "anime", "append")).toBe("landscape +anime");
    expect(composeTagQuery("landscape", "ai art", "exclude")).toBe('landscape -"ai art"');
    expect(normalizeBlockedTerm('  -"gore" ')).toBe("gore");
    expect(normalizeBlockedTerm("+@User")).toBe("@User");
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

describe("immersive gallery helpers", () => {
  it("counts non-default filter conditions including purity and sort order", () => {
    const base = defaultFilter(false);
    expect(countActiveFilters(base)).toBe(0);
    expect(countActiveFilters({ ...base, sfw: false })).toBe(1);
    expect(countActiveFilters({ ...base, order: "asc" })).toBe(1);
    expect(
      countActiveFilters({
        ...base,
        aiArtFilter: true,
        ratios: ["16x9"],
        atleast: "2560x1440",
        colorHex: "38bdf8",
      })
    ).toBe(4);
  });

  it("blocks Space/S/F/Tab shortcuts while typing inside form controls", () => {
    const makeEl = (
      tagName: string,
      opts: { type?: string; isContentEditable?: boolean; ceAttr?: string | null } = {}
    ) =>
      ({
        tagName,
        type: opts.type ?? "",
        isContentEditable: opts.isContentEditable ?? false,
        getAttribute: (name: string) => (name === "contenteditable" ? opts.ceAttr ?? null : null),
        closest: () => null,
      }) as unknown as EventTarget;

    const textInput = makeEl("INPUT", { type: "text" });
    const textarea = makeEl("TEXTAREA");
    const select = makeEl("SELECT");
    const editable = makeEl("DIV", { isContentEditable: true, ceAttr: "true" });
    const checkbox = makeEl("INPUT", { type: "checkbox" });
    const body = makeEl("BODY");

    for (const el of [textInput, textarea, select, editable]) {
      expect(isTextInputTarget(el)).toBe(true);
      expect(
        shouldBlockShortcut({ ctrlKey: false, metaKey: false, altKey: false, target: el }, "alpha", el)
      ).toBe(true);
      expect(
        shouldBlockShortcut({ ctrlKey: false, metaKey: false, altKey: false, target: el }, "tab", el)
      ).toBe(true);
      expect(
        shouldBlockShortcut({ ctrlKey: false, metaKey: false, altKey: false, target: el }, "space", el)
      ).toBe(true);
    }

    expect(isTextInputTarget(checkbox)).toBe(false);
    expect(
      shouldBlockShortcut(
        { ctrlKey: false, metaKey: false, altKey: false, target: checkbox },
        "space",
        checkbox
      )
    ).toBe(true);
    expect(
      shouldBlockShortcut(
        { ctrlKey: false, metaKey: false, altKey: false, target: checkbox },
        "tab",
        checkbox
      )
    ).toBe(true);
    expect(
      shouldBlockShortcut(
        { ctrlKey: false, metaKey: false, altKey: false, target: checkbox },
        "alpha",
        checkbox
      )
    ).toBe(false);

    expect(
      shouldBlockShortcut({ ctrlKey: false, metaKey: false, altKey: false, target: body }, "space", body)
    ).toBe(false);
    expect(
      shouldBlockShortcut({ ctrlKey: true, metaKey: false, altKey: false, target: body }, "alpha", body)
    ).toBe(true);
  });
});
