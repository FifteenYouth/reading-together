import "server-only";
import { and, asc, desc, eq, gte, inArray, isNotNull, isNull, lt, lte, or, sql } from "drizzle-orm";
import { db } from "@/lib/db";
import {
  comments, dailyStats, progressSnapshots, roundParticipants, rounds, users, wereadConnections,
  wereadHighlights, wereadThoughts, type Comment, type Round, type User,
} from "@/lib/db/schema";
import { addDays, cnNum, diffDays, dotted, roman, stampOf, today, toDay } from "@/lib/time";
import { parseChapters } from "@/lib/sync/ingest";
import { dedupeHighlights, overlappingHighlights } from "@/lib/sync/dedupe";
import type { DayView, DaysPage, GapView, ItemView, ReaderKey, ReaderView, ReplyView, RoundView, ShelfBook, SideView } from "@/lib/views";

const PALETTE = ["#4A3A2C", "#2F4A47", "#6B2F25", "#2A2E3B", "#7A6A45", "#3B2B3F", "#1F3247", "#4B2E2A", "#33402F", "#5A4632", "#2D3A4E", "#5B3A47"];

export const allowArchiveComments = () => process.env.ALLOW_ARCHIVE_COMMENTS !== "false";

function luminance(hex: string) {
  const m = /^#?([0-9a-f]{6})$/i.exec(hex);
  if (!m) return 0;
  const n = parseInt(m[1], 16);
  const [r, g, b] = [(n >> 16) & 255, (n >> 8) & 255, n & 255].map((v) => v / 255);
  return 0.2126 * r + 0.7152 * g + 0.0722 * b;
}

export function spineOf(r: Pick<Round, "seq" | "title" | "spineColor" | "status" | "plannedStart" | "coverUrl" | "wordCount" | "publisher" | "rating">): ShelfBook {
  const bg = r.spineColor || PALETTE[(r.seq - 1) % PALETTE.length];
  const hs = [300, 272, 292, 316, 312, 284, 306, 296, 278, 310];
  const ws = [64, 58, 70, 62, 74, 60, 72, 66, 68, 62];
  const len = [...r.title].length;
  // 按真实字数决定书脊厚度（5万字约48px，40万字+可达88px）
  const wFromWords = r.wordCount && r.wordCount > 0
    ? Math.max(46, Math.min(88, Math.round(42 + Math.sqrt(r.wordCount / 10000) * 6.5)))
    : ws[(r.seq - 1) % ws.length];
  return {
    seq: r.seq, roman: roman(r.seq), title: r.title, status: r.status, bg,
    coverUrl: r.coverUrl, wordCount: r.wordCount, publisher: r.publisher, rating: r.rating,
    fg: luminance(bg) > 0.42 ? "#1D1A14" : null,
    h: Math.min(330, hs[(r.seq - 1) % hs.length] + Math.max(0, len - 7) * 6),
    w: wFromWords,
    year: r.plannedStart.slice(2, 7).replace("-", "."),
  };
}

export function listShelf(viewerId?: number): ShelfBook[] {
  const rs = db.select().from(rounds).orderBy(asc(rounds.seq)).all();
  const parts = db.select({ roundId: roundParticipants.roundId, userId: roundParticipants.userId }).from(roundParticipants).all();
  return rs.map((r) => {
    const rp = parts.filter((p) => p.roundId === r.id);
    return {
      ...spineOf(r),
      author: r.author,
      plannedStart: dotted(r.plannedStart),
      plannedEnd: r.plannedEnd ? dotted(r.plannedEnd) : null,
      discussDay: r.discussDay ? dotted(r.discussDay) : null,
      participantCount: rp.length,
      joined: viewerId != null ? rp.some((p) => p.userId === viewerId) : false,
    };
  });
}

export function getRoundBySeq(seq: number) {
  return db.select().from(rounds).where(eq(rounds.seq, seq)).get();
}

export function allUsers(): User[] {
  return db.select().from(users).orderBy(asc(users.id)).all();
}

/** 枫红在左（a），灯黄在右（b） */
function readerKeyOf(color: string): ReaderKey {
  return color === "maple" ? "a" : "b";
}

function tagLabel(tag: string): string {
  if (tag === "thought") return "想法";
  if (tag === "highlight") return "划线";
  const m = /^chapter:(\d+)$/.exec(tag);
  if (m) return `第${cnNum(+m[1])}章`;
  return tag;
}

function latestSnapshot(roundId: number, userId: number) {
  return db.select().from(progressSnapshots)
    .where(and(eq(progressSnapshots.roundId, roundId), eq(progressSnapshots.userId, userId)))
    .orderBy(desc(progressSnapshots.fetchedAt)).limit(1).get();
}

export function roundEnd(r: Round): string {
  const t = today();
  if (r.status === "finished" && r.finishedAt) {
    const f = toDay(r.finishedAt);
    return f < t ? f : t;
  }
  return t;
}

function participantsOf(roundId: number) {
  return db.select({ p: roundParticipants, u: users }).from(roundParticipants)
    .innerJoin(users, eq(users.id, roundParticipants.userId))
    .where(eq(roundParticipants.roundId, roundId)).all();
}

export function buildReaders(r: Round, viewerId: number): ReaderView[] {
  const parts = participantsOf(r.id);
  const out: ReaderView[] = parts.map(({ p, u }) => {
    const snap = latestSnapshot(r.id, u.id);
    const conn = db.select().from(wereadConnections).where(eq(wereadConnections.userId, u.id)).get();
    const hl = db.select({ n: sql<number>`count(*)` }).from(wereadHighlights)
      .where(and(eq(wereadHighlights.roundId, r.id), eq(wereadHighlights.userId, u.id), isNull(wereadHighlights.removedAt))).get()?.n ?? 0;
    const th = db.select({ n: sql<number>`count(*)` }).from(wereadThoughts)
      .where(and(eq(wereadThoughts.roundId, r.id), eq(wereadThoughts.userId, u.id), isNull(wereadThoughts.removedAt))).get()?.n ?? 0;
    const frozen = r.status === "finished" && p.finalProgress != null;
    const progress = frozen ? p.finalProgress! : snap?.progress ?? 0;
    return {
      key: readerKeyOf(u.color),
      userId: u.id, username: u.username, name: u.displayName, initial: u.initial, color: u.color, accentColor: u.accentColor, motto: u.motto,
      avatarUrl: u.avatarUrl,
      isMe: u.id === viewerId,
      connection: !conn || conn.status === "disconnected" ? "none" : conn.status === "invalid" ? "invalid" : "active",
      progress,
      started: !!snap && (snap.isStartReading === 1 || snap.progress > 0),
      finished: progress === 100 && !!(snap?.finishTime || p.finishedAt),
      finishedAt: p.finishedAt,
      readSeconds: frozen ? p.finalReadSeconds ?? 0 : snap?.recordReadingTime ?? 0,
      notesCount: hl + th,
      lastRead: snap?.wereadUpdateTime ? new Date(snap.wereadUpdateTime * 1000).toISOString() : snap?.fetchedAt ?? null,
      chapterNow: snap?.chapterTitle ?? null,
      readerLink: p.readerLink,
      hasSnapshot: !!snap,
    };
  });
  return out.sort((x, y) => x.key.localeCompare(y.key));
}

function ticksFor(r: Round): { ticks: { label: string; pos: number }[]; options: string[] } {
  const parts = db.select().from(roundParticipants).where(eq(roundParticipants.roundId, r.id)).all();
  const withCh = parts.map((p) => parseChapters(p.chaptersJson)).find((c) => c.length > 0) ?? [];
  if (!withCh.length) {
    const n = 9;
    return { ticks: Array.from({ length: n }, (_, i) => ({ label: String(i + 1), pos: i / n })), options: Array.from({ length: n }, (_, i) => `第${cnNum(i + 1)}章`) };
  }
  const minLevel = Math.min(...withCh.map((c) => c.level ?? 1));
  const top = withCh.filter((c) => (c.level ?? 1) === minLevel);
  const totalWords = withCh.reduce((s, c) => s + (c.wordCount ?? 0), 0);
  // 每个顶层章节在全书中的起点（按字数累计）
  let acc = 0;
  const starts = new Map<number, number>();
  for (const c of withCh) { starts.set(c.chapterUid, acc); acc += c.wordCount ?? 0; }
  let ticks = top.map((c, i) => ({ label: String(i + 1), pos: totalWords > 0 ? (starts.get(c.chapterUid)! / totalWords) : i / top.length }));
  if (ticks.length > 14) {
    const step = Math.ceil(ticks.length / 12);
    ticks = ticks.filter((_, i) => i % step === 0);
  }
  return { ticks, options: top.slice(0, 40).map((_, i) => `第${cnNum(i + 1)}章`) };
}

export function buildRoundView(r: Round, viewerId: number): RoundView {
  const readers = buildReaders(r, viewerId);
  const start = r.plannedStart;
  const end = roundEnd(r);
  const td = today();
  const dayN = r.status === "planned" || td < start ? 0 : diffDays(start, end) + 1;
  const totalDays = r.plannedEnd ? diffDays(start, r.plannedEnd) + 1 : null;
  const ratio = r.status === "finished" ? 100 : totalDays ? Math.max(0, Math.min(100, (dayN / totalDays) * 100)) : 50;
  const { ticks, options } = ticksFor(r);

  const hlCount = db.select({ n: sql<number>`count(*)` }).from(wereadHighlights)
    .where(and(eq(wereadHighlights.roundId, r.id), isNull(wereadHighlights.removedAt), gte(wereadHighlights.day, start), or(eq(wereadHighlights.hidden, 0), eq(wereadHighlights.userId, viewerId)))).get()?.n ?? 0;
  const thCount = db.select({ n: sql<number>`count(*)` }).from(wereadThoughts)
    .where(and(eq(wereadThoughts.roundId, r.id), isNull(wereadThoughts.removedAt), gte(wereadThoughts.day, start), or(eq(wereadThoughts.hidden, 0), eq(wereadThoughts.userId, viewerId)))).get()?.n ?? 0;
  const cmCount = db.select({ n: sql<number>`count(*)` }).from(comments)
    .where(and(eq(comments.roundId, r.id), isNull(comments.deletedAt))).get()?.n ?? 0;
  const totalSec = readers.reduce((s, x) => s + x.readSeconds, 0);

  // 连续共读天数：两人当天都读了 ≥1 分钟
  const stats = db.select().from(dailyStats).where(eq(dailyStats.roundId, r.id)).all();
  const byDay = new Map<string, number>();
  for (const s of stats) if (s.readSeconds >= 60) byDay.set(s.day, (byDay.get(s.day) ?? 0) + 1);
  const need = Math.max(1, readers.length);
  let streak = 0;
  let d = end;
  if ((byDay.get(d) ?? 0) < need) d = addDays(d, -1); // 今天还没读完不打断
  while (d >= start && (byDay.get(d) ?? 0) >= need) { streak++; d = addDays(d, -1); }

  const viewerJoined = readers.some((x) => x.userId === viewerId);
  const allFinished = readers.length > 0 && readers.every((x) => x.finished);
  return {
    id: r.id, seq: r.seq, roman: roman(r.seq), cnSeq: cnNum(r.seq), title: r.title, author: r.author,
    translator: r.translator, titleOriginal: r.titleOriginal, intro: r.intro, heroImage: r.heroImage, status: r.status,
    plannedStart: dotted(r.plannedStart), plannedEnd: r.plannedEnd ? dotted(r.plannedEnd) : null,
    discussDay: r.discussDay ? dotted(r.discussDay) : null,
    endLabel: r.plannedEnd ? dotted(r.plannedEnd) : r.finishedAt ? dotted(toDay(r.finishedAt)) : "未完待续",
    dayN, totalDays, ratio, readers, ticks, chapterOptions: options,
    stats: { days: dayN, hours: Math.round((totalSec / 3600) * 10) / 10, highlights: hlCount, marginalia: hlCount + thCount + cmCount, streak },
    viewerJoined,
    suggestFinish: r.status === "active" && allFinished,
    canComment: r.status === "active" || (r.status === "finished" && allowArchiveComments()),
  };
}

/* ---------------- 每日边注 ---------------- */

type Ctx = {
  round: Round;
  viewerId: number;
  keyOf: Map<number, ReaderKey>;
  initialOf: Map<number, string>;
  avatarOf: Map<number, string | null>;
  accentOf: Map<number, string | null>;
  nameOf: Map<number, string>;
  viewerProgress: number;
  overlap: Set<string>;
  dupHidden: Set<string>;
};

function makeCtx(r: Round, viewerId: number): Ctx {
  const parts = participantsOf(r.id);
  const keyOf = new Map(parts.map(({ u }) => [u.id, readerKeyOf(u.color)] as const));
  const initialOf = new Map(parts.map(({ u }) => [u.id, u.initial] as const));
  const avatarOf = new Map(parts.map(({ u }) => [u.id, u.avatarUrl] as const));
  const accentOf = new Map(parts.map(({ u }) => [u.id, u.accentColor] as const));
  const nameOf = new Map(parts.map(({ u }) => [u.id, u.displayName] as const));
  const viewerProgress = latestSnapshot(r.id, viewerId)?.progress ?? 0;

  const hls = db.select().from(wereadHighlights).where(and(eq(wereadHighlights.roundId, r.id), isNull(wereadHighlights.removedAt))).all();
  const ths = db.select().from(wereadThoughts).where(and(eq(wereadThoughts.roundId, r.id), isNull(wereadThoughts.removedAt))).all();
  const ids = [...keyOf.keys()];
  const lite = (uid: number) => hls.filter((h) => h.userId === uid).map((h) => ({ id: h.bookmarkId, userId: h.userId, chapterUid: h.chapterUid, range: h.range, markText: h.markText, bookId: h.bookId }));
  const overlap = ids.length === 2 ? overlappingHighlights(lite(ids[0]), lite(ids[1])) : new Set<string>();
  const dupHidden = dedupeHighlights(
    hls.map((h) => ({ id: h.bookmarkId, userId: h.userId, chapterUid: h.chapterUid, range: h.range, markText: h.markText })),
    ths.map((t) => ({ id: t.reviewId, userId: t.userId, chapterUid: t.chapterUid, range: t.range, abstract: t.abstract })),
  );
  return { round: r, viewerId, keyOf, initialOf, avatarOf, accentOf, nameOf, viewerProgress, overlap, dupHidden };
}

function replyView(c: Comment, ctx: Ctx): ReplyView {
  return {
    id: c.id, userId: c.userId, side: ctx.keyOf.get(c.userId) ?? "a", initial: ctx.initialOf.get(c.userId) ?? "?",
    avatarUrl: ctx.avatarOf.get(c.userId) ?? null, accentColor: ctx.accentOf.get(c.userId) ?? null,
    text: c.deletedAt ? "" : c.body, at: c.createdAt, mine: c.userId === ctx.viewerId, deleted: !!c.deletedAt, edited: !!c.editedAt,
  };
}

function loadItems(ctx: Ctx, from: string, to: string): ItemView[] {
  const r = ctx.round;
  const vis = (hiddenCol: typeof wereadHighlights.hidden, userCol: typeof wereadHighlights.userId) => or(eq(hiddenCol, 0), eq(userCol, ctx.viewerId));
  const hls = db.select().from(wereadHighlights).where(and(
    eq(wereadHighlights.roundId, r.id), isNull(wereadHighlights.removedAt), gte(wereadHighlights.day, from), lte(wereadHighlights.day, to),
    vis(wereadHighlights.hidden, wereadHighlights.userId),
  )).all();
  const ths = db.select().from(wereadThoughts).where(and(
    eq(wereadThoughts.roundId, r.id), isNull(wereadThoughts.removedAt), gte(wereadThoughts.day, from), lte(wereadThoughts.day, to),
    or(eq(wereadThoughts.hidden, 0), eq(wereadThoughts.userId, ctx.viewerId)),
  )).all();
  const cms = db.select().from(comments).where(and(
    eq(comments.roundId, r.id), isNull(comments.parentId), gte(comments.day, from), lte(comments.day, to),
  )).all();
  return assemble(ctx, hls, ths, cms);
}

function assemble(ctx: Ctx, hls: (typeof wereadHighlights.$inferSelect)[], ths: (typeof wereadThoughts.$inferSelect)[], cms: Comment[]): ItemView[] {
  const r = ctx.round;
  const allReplies = db.select().from(comments).where(and(eq(comments.roundId, r.id), isNotNull(comments.parentId))).orderBy(asc(comments.createdAt)).all();
  const repliesFor = (type: string, id: string) =>
    allReplies.filter((c) => c.parentType === type && c.parentId === id && !(c.deletedAt && false)).map((c) => replyView(c, ctx));

  // 引用解析
  const quoteOf = (c: Comment): ItemView["quote"] => {
    if (!c.quoteType || !c.quoteId) return null;
    if (c.quoteType === "highlight") {
      const h = db.select().from(wereadHighlights).where(eq(wereadHighlights.bookmarkId, c.quoteId)).get();
      return h ? { kind: "highlight", text: h.markText, by: ctx.nameOf.get(h.userId) } : null;
    }
    if (c.quoteType === "thought") {
      const t = db.select().from(wereadThoughts).where(eq(wereadThoughts.reviewId, c.quoteId)).get();
      return t ? { kind: "thought", text: t.abstract || t.content, by: ctx.nameOf.get(t.userId) } : null;
    }
    const q = db.select().from(comments).where(eq(comments.id, Number(c.quoteId))).get();
    return q && !q.deletedAt ? { kind: "comment", text: q.body, by: ctx.nameOf.get(q.userId) } : null;
  };

  const items: ItemView[] = [];
  for (const h of hls) {
    if (ctx.dupHidden.has(h.bookmarkId)) continue;
    items.push({
      kind: "highlight", id: h.bookmarkId, userId: h.userId, side: ctx.keyOf.get(h.userId) ?? "a",
      text: h.markText, quote: null, tagLabel: h.chapterTitle ? `划线 · ${h.chapterTitle}` : "划线",
      at: new Date(h.createdAtWr * 1000).toISOString(), day: h.day, mine: h.userId === ctx.viewerId, hidden: !!h.hidden,
      overlap: ctx.overlap.has(h.bookmarkId), spoiler: false, deleted: false, edited: false,
      replies: repliesFor("highlight", h.bookmarkId),
    });
  }
  for (const t of ths) {
    items.push({
      kind: "thought", id: t.reviewId, userId: t.userId, side: ctx.keyOf.get(t.userId) ?? "a",
      text: t.content, quote: t.abstract ? { kind: "highlight", text: t.abstract } : null,
      tagLabel: t.chapterName ? `想法 · ${t.chapterName}` : "想法",
      at: new Date(t.createdAtWr * 1000).toISOString(), day: t.day, mine: t.userId === ctx.viewerId, hidden: !!t.hidden,
      overlap: false, spoiler: false, deleted: false, edited: false, replies: repliesFor("thought", t.reviewId),
    });
  }
  for (const c of cms) {
    const mine = c.userId === ctx.viewerId;
    const ch = /^chapter:\d+$/.test(c.tag);
    items.push({
      kind: "comment", id: String(c.id), userId: c.userId, side: ctx.keyOf.get(c.userId) ?? "a",
      text: c.deletedAt ? "" : c.body, quote: c.deletedAt ? null : quoteOf(c), tagLabel: tagLabel(c.tag), rawTag: c.tag,
      at: c.createdAt, day: c.day, mine, hidden: false, overlap: false,
      spoiler: !mine && ch && !c.deletedAt && (c.spoilerProgress ?? 0) > ctx.viewerProgress,
      deleted: !!c.deletedAt, edited: !!c.editedAt, replies: repliesFor("comment", String(c.id)),
    });
  }
  return items.sort((x, y) => x.at.localeCompare(y.at));
}

function emptySide(): SideView { return { progressDelta: 0, readSeconds: 0, source: null, items: [] }; }

export function loadDays(r: Round, viewerId: number, opts: { before?: string; limit?: number; only?: string } = {}): DaysPage {
  const start = r.plannedStart;
  const end = roundEnd(r);
  if (r.status === "planned" || end < start) return { days: [], nextBefore: null };
  const limit = opts.limit ?? 14;
  let to = opts.only ?? (opts.before ? addDays(opts.before, -1) : end);
  if (to > end) to = end;
  let from = opts.only ?? addDays(to, -(limit - 1));
  if (from < start) from = start;
  if (to < start) return { days: [], nextBefore: null };

  const ctx = makeCtx(r, viewerId);
  const items = loadItems(ctx, from, to);
  const stats = db.select().from(dailyStats).where(and(eq(dailyStats.roundId, r.id), gte(dailyStats.day, from), lte(dailyStats.day, to))).all();

  const views: DayView[] = [];
  for (let d = to; d >= from; d = addDays(d, -1)) {
    const sides: Record<ReaderKey, SideView> = { a: emptySide(), b: emptySide() };
    for (const s of stats.filter((x) => x.day === d)) {
      const k = ctx.keyOf.get(s.userId);
      if (!k) continue;
      sides[k].progressDelta = s.progressDelta;
      sides[k].readSeconds = s.readSeconds;
      sides[k].source = s.readSecondsSource;
    }
    for (const it of items.filter((x) => x.day === d)) sides[it.side].items.push(it);
    const n = diffDays(start, d) + 1;
    const isLast = r.status === "finished" && d === end;
    views.push({ kind: "day", day: d, n, label: isLast ? "终" : n === 1 ? "始 · 第1日" : `第${n}日`, stamp: stampOf(d), sides });
  }

  // 折叠连续的空白日子（≥2 天）
  const out: (DayView | GapView)[] = [];
  const isEmpty = (v: DayView) => (["a", "b"] as const).every((k) => v.sides[k].items.length === 0 && v.sides[k].readSeconds === 0 && v.sides[k].progressDelta === 0);
  let buf: DayView[] = [];
  const flush = () => {
    if (buf.length >= 2) out.push({ kind: "gap", from: buf[buf.length - 1].day, to: buf[0].day, days: buf });
    else out.push(...buf);
    buf = [];
  };
  for (const v of views) {
    if (isEmpty(v) && v.day !== today()) buf.push(v);
    else { flush(); out.push(v); }
  }
  flush();

  const page: DaysPage = { days: out, nextBefore: opts.only || from <= start ? null : from };
  if (!opts.before && !opts.only) page.earlier = loadEarlier(ctx);
  return page;
}

/** 本轮开始前的旧划线/想法（以前读过这本书留下的），默认折叠 */
function loadEarlier(ctx: Ctx): ItemView[] {
  const r = ctx.round;
  const hls = db.select().from(wereadHighlights).where(and(eq(wereadHighlights.roundId, r.id), isNull(wereadHighlights.removedAt), lt(wereadHighlights.day, r.plannedStart), or(eq(wereadHighlights.hidden, 0), eq(wereadHighlights.userId, ctx.viewerId)))).limit(100).all();
  const ths = db.select().from(wereadThoughts).where(and(eq(wereadThoughts.roundId, r.id), isNull(wereadThoughts.removedAt), lt(wereadThoughts.day, r.plannedStart), or(eq(wereadThoughts.hidden, 0), eq(wereadThoughts.userId, ctx.viewerId)))).limit(100).all();
  return assemble(ctx, hls, ths, []);
}

export function roundIdsForUser(userId: number) {
  return db.select({ id: roundParticipants.roundId }).from(roundParticipants).where(eq(roundParticipants.userId, userId)).all().map((x) => x.id);
}

export { inArray };
