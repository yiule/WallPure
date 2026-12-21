import rawEntries from "../../../shared/tag-dictionary.json";

export interface TagSuggestion {
  zh: string;
  en: string;
}

const entries: TagSuggestion[] = rawEntries as TagSuggestion[];

export function suggestTags(rawQuery: string, limit = 8): TagSuggestion[] {
  const token = rawQuery
    .trim()
    .split(/\s+/)
    .pop()
    ?.replace(/^[-+]+/, "") ?? "";
  if (!token) return [];
  const hasCjk = /[\u4e00-\u9fff]/.test(token);
  if (!hasCjk && token.length < 2) return [];
  const lower = token.toLowerCase();

  const exact = entries.filter(
    (e) => e.zh.toLowerCase() === lower || e.en.toLowerCase() === lower
  );
  const exactSet = new Set(exact);
  const partial = entries.filter(
    (e) =>
      !exactSet.has(e) &&
      (e.zh.toLowerCase().includes(lower) || e.en.toLowerCase().includes(lower))
  );

  const seen = new Set<string>();
  const result: TagSuggestion[] = [];
  for (const item of [...exact, ...partial]) {
    if (seen.has(item.en)) continue;
    seen.add(item.en);
    result.push(item);
    if (result.length >= limit) break;
  }
  return result;
}

export function translateIfExact(query: string): string | null {
  const trimmed = query.trim().toLowerCase();
  if (!trimmed) return null;
  const hit = entries.find((e) => e.zh.toLowerCase() === trimmed);
  return hit ? hit.en : null;
}

export function applySuggestion(currentQuery: string, englishTag: string): string {
  const trimmedEnd = currentQuery.trimEnd();
  const lastSpace = trimmedEnd.lastIndexOf(" ");
  const prefix = lastSpace >= 0 ? trimmedEnd.slice(0, lastSpace + 1) : "";
  const lastToken = lastSpace >= 0 ? trimmedEnd.slice(lastSpace + 1) : trimmedEnd;
  const sign = lastToken.startsWith("-") ? "-" : lastToken.startsWith("+") ? "+" : "";
  const formatted = englishTag.includes(" ") ? `"${englishTag}"` : englishTag;
  return `${prefix}${sign}${formatted}`.trim();
}
