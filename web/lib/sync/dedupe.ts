export interface HlLite { id: string; userId: number; chapterUid: number | null; range: string | null; markText: string }
export interface ThLite { id: string; userId: number; chapterUid: number | null; range: string | null; abstract: string | null }

/**
 * 去重（第 10.5 节）：若某条想法有 abstract 和 range，且同一用户存在 chapterUid、range 都相同的划线，
 * 则时间线上只显示「原文 + 想法」这张卡片。返回应隐藏的划线 id 集合。
 */
export function dedupeHighlights(hls: HlLite[], ths: ThLite[]): Set<string> {
  const keys = new Set<string>();
  for (const t of ths) {
    if (t.abstract && t.range) keys.add(`${t.userId}|${t.chapterUid ?? ""}|${t.range}`);
  }
  const out = new Set<string>();
  for (const h of hls) {
    if (h.range && keys.has(`${h.userId}|${h.chapterUid ?? ""}|${h.range}`)) out.add(h.id);
  }
  return out;
}

function parseRange(r: string | null): [number, number] | null {
  if (!r) return null;
  const m = /^(\d+)-(\d+)$/.exec(r.trim());
  return m ? [+m[1], +m[2]] : null;
}

function bigrams(s: string): Set<string> {
  const t = s.replace(/\s+/g, "");
  const out = new Set<string>();
  for (let i = 0; i < t.length - 1; i++) out.add(t.slice(i, i + 2));
  return out;
}

export function textSimilarity(a: string, b: string): number {
  const A = bigrams(a), B = bigrams(b);
  if (!A.size || !B.size) return a.trim() === b.trim() ? 1 : 0;
  let inter = 0;
  for (const x of A) if (B.has(x)) inter++;
  return (2 * inter) / (A.size + B.size);
}

/**
 * 划线重合（P1）：两人同一章节 range 有重叠；不同版本 bookId 时用文本相似度判断。
 * 返回双方重合划线的 id 集合。
 */
export function overlappingHighlights(a: (HlLite & { bookId: string | null })[], b: (HlLite & { bookId: string | null })[]): Set<string> {
  const out = new Set<string>();
  for (const x of a) {
    for (const y of b) {
      let hit = false;
      if (x.bookId && x.bookId === y.bookId && x.chapterUid === y.chapterUid) {
        const rx = parseRange(x.range), ry = parseRange(y.range);
        hit = !!(rx && ry && rx[0] <= ry[1] && ry[0] <= rx[1]);
      } else {
        hit = textSimilarity(x.markText, y.markText) >= 0.6;
      }
      if (hit) { out.add(x.id); out.add(y.id); }
    }
  }
  return out;
}
