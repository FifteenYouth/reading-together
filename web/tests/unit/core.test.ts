import { describe, it, expect } from "vitest";
import { computeDaily } from "@/lib/sync/daily";
import { dedupeHighlights } from "@/lib/sync/dedupe";
import { addDays, diffDays, roman, cnNum } from "@/lib/time";

describe("time helpers", () => {
  it("computes calendar diff and adds days", () => {
    expect(addDays("2026-12-31", 1)).toBe("2027-01-01");
    expect(diffDays("2026-12-01", "2026-12-22")).toBe(21);
    expect(roman(7)).toBe("VII");
    expect(cnNum(7)).toBe("七");
  });
});

describe("daily stats", () => {
  it("prefers readinfo and derives progress deltas", () => {
    const rows = computeDaily({
      start: "2026-12-01",
      end: "2026-12-03",
      snapshots: [
        { fetchedAt: "2026-12-01T10:00:00Z", progress: 10, recordReadingTime: 600, chapterTitle: "一" },
        { fetchedAt: "2026-12-03T10:00:00Z", progress: 25, recordReadingTime: 2400, chapterTitle: "三" },
      ],
      readinfo: new Map([["2026-12-01", 900]]),
    });
    expect(rows).toHaveLength(3);
    expect(rows[0].readSeconds).toBe(900);
    expect(rows[0].readSecondsSource).toBe("readinfo");
    expect(rows[0].progressDelta).toBe(10);
    expect(rows[1].progressEnd).toBe(10);
    expect(rows[1].progressDelta).toBe(0);
    expect(rows[2].progressDelta).toBe(15);
  });
});

describe("dedupeHighlights", () => {
  it("hides highlights covered by a thought with same chapter and range", () => {
    const hidden = dedupeHighlights(
      [{ id: "h1", userId: 1, chapterUid: 5, range: "10-20", markText: "abc" }],
      [{ id: "t1", userId: 1, chapterUid: 5, range: "10-20", abstract: "abc" }],
    );
    expect(hidden.has("h1")).toBe(true);
  });
});
