import { addDays, diffDays, toDay } from "@/lib/time";

export interface SnapLite {
  fetchedAt: string;
  progress: number;
  recordReadingTime: number;
  chapterTitle: string | null;
}

export interface DailyRow {
  day: string;
  readSeconds: number;
  readSecondsSource: "readinfo" | "derived";
  progressEnd: number;
  progressDelta: number;
  chapterEndTitle: string | null;
}

export interface ComputeDailyInput {
  start: string; // 本轮开始日
  end: string; // 计算到哪一天（含）
  snapshots: SnapLite[]; // 该用户本轮全部快照（任意顺序）
  /** 官方逐日明细：day → 秒。null 表示这次没有可用的逐日明细 */
  readinfo: Map<string, number> | null;
  /** 既有行：用于保留之前已拿到的 readinfo 值 */
  existing?: Map<string, { readSeconds: number; readSecondsSource: string }>;
}

/**
 * 每日统计（第 10.3 / 10.4 节）：
 * - progress_end(day) = 当天最后一条快照的 progress；当天没有则沿用前一天
 * - progress_delta = end(day) − end(day−1)，第一天减去开始前最后一条快照（没有则 0）
 * - 时长首选 readinfo，降级为快照 record_reading_time 差值（derived）
 */
export function computeDaily({ start, end, snapshots, readinfo, existing }: ComputeDailyInput): DailyRow[] {
  if (diffDays(start, end) < 0) return [];
  const snaps = [...snapshots].sort((a, b) => a.fetchedAt.localeCompare(b.fetchedAt));
  // 每天最后一条快照
  const lastOfDay = new Map<string, SnapLite>();
  let before: SnapLite | null = null; // 开始日之前最后一条
  for (const s of snaps) {
    const d = toDay(s.fetchedAt);
    if (d < start) before = s;
    else lastOfDay.set(d, s);
  }
  const rows: DailyRow[] = [];
  let prevProgress = before?.progress ?? 0;
  let prevRecord = before?.recordReadingTime ?? 0;
  let prevChapter = before?.chapterTitle ?? null;
  for (let day = start; day <= end; day = addDays(day, 1)) {
    const s = lastOfDay.get(day);
    const progressEnd = s ? s.progress : prevProgress;
    const record = s ? s.recordReadingTime : prevRecord;
    const chapter = s?.chapterTitle ?? prevChapter;
    let readSeconds: number;
    let source: "readinfo" | "derived";
    if (readinfo && readinfo.has(day)) {
      readSeconds = readinfo.get(day)!;
      source = "readinfo";
    } else if (readinfo) {
      // 逐日明细可用但这天没有记录：这天没读
      readSeconds = 0;
      source = "readinfo";
    } else if (existing?.get(day)?.readSecondsSource === "readinfo") {
      readSeconds = existing.get(day)!.readSeconds;
      source = "readinfo";
    } else {
      readSeconds = Math.max(0, record - prevRecord);
      source = "derived";
    }
    rows.push({ day, readSeconds, readSecondsSource: source, progressEnd, progressDelta: progressEnd - prevProgress, chapterEndTitle: chapter });
    prevProgress = progressEnd;
    prevRecord = record;
    prevChapter = chapter;
  }
  return rows;
}

/** readDetail.data[] → day → 秒（同一天多条累加） */
export function readinfoToMap(data: { readDate: number; readTime: number }[] | null | undefined): Map<string, number> | null {
  if (!data) return null;
  const m = new Map<string, number>();
  for (const x of data) {
    const d = toDay(x.readDate);
    m.set(d, (m.get(d) ?? 0) + Math.max(0, Math.round(x.readTime)));
  }
  return m;
}
