import "server-only";
import { and, asc, desc, eq, gte, isNull, sql } from "drizzle-orm";
import { db } from "@/lib/db";
import { comments, dailyStats, progressSnapshots, roundParticipants, rounds, users, wereadConnections, wereadHighlights, wereadThoughts } from "@/lib/db/schema";
import { addDays, cnNum, diffDays, roman, today } from "@/lib/time";
import { spineOf } from "./rounds";
import type { ShelfBook } from "@/lib/views";

export interface ProfileRound {
  book: ShelfBook;
  author: string | null;
  progress: number;
  readSeconds: number;
  notes: number;
  status: "planned" | "active" | "finished";
}

export interface ProfileNote {
  kind: "highlight" | "thought" | "comment";
  text: string;
  quote: string | null;
  at: string;
  day: string;
  roundSeq: number;
  roundTitle: string;
  tag: string;
}

export interface FriendLite {
  username: string;
  name: string;
  initial: string;
  color: "maple" | "lamp";
  accentColor: string | null;
  avatarUrl: string | null;
  motto: string | null;
}

export interface ProfileView {
  user: { id: number; username: string; name: string; initial: string; color: "maple" | "lamp"; accentColor: string | null; motto: string | null; avatarUrl: string | null; since: string };
  isMe: boolean;
  connection: { status: "active" | "invalid" | "none"; wereadName: string | null };
  friends: FriendLite[];
  totals: { rounds: number; finished: number; hours: number; highlights: number; thoughts: number; comments: number; longestStreak: number; readDays: number };
  rounds: ProfileRound[];
  heat: { day: string; sec: number }[];
  heatStart: string;
  notes: ProfileNote[];
}

const HEAT_WEEKS = 26;

export function getProfile(username: string, viewerId: number): ProfileView | null {
  const u = db.select().from(users).where(eq(users.username, username)).get();
  if (!u) return null;
  const friends: FriendLite[] = db.select().from(users).where(sql`${users.id} != ${u.id}`).orderBy(asc(users.id)).all().map((f) => ({
    username: f.username, name: f.displayName, initial: f.initial, color: f.color,
    accentColor: f.accentColor, avatarUrl: f.avatarUrl, motto: f.motto,
  }));
  const conn = db.select().from(wereadConnections).where(eq(wereadConnections.userId, u.id)).get();

  const parts = db.select({ p: roundParticipants, r: rounds }).from(roundParticipants)
    .innerJoin(rounds, eq(rounds.id, roundParticipants.roundId))
    .where(eq(roundParticipants.userId, u.id)).orderBy(asc(rounds.seq)).all();

  const rs: ProfileRound[] = parts.map(({ p, r }) => {
    const snap = db.select().from(progressSnapshots)
      .where(and(eq(progressSnapshots.roundId, r.id), eq(progressSnapshots.userId, u.id)))
      .orderBy(desc(progressSnapshots.fetchedAt)).limit(1).get();
    const frozen = r.status === "finished" && p.finalProgress != null;
    const hl = db.select({ n: sql<number>`count(*)` }).from(wereadHighlights).where(and(eq(wereadHighlights.roundId, r.id), eq(wereadHighlights.userId, u.id), isNull(wereadHighlights.removedAt))).get()?.n ?? 0;
    const th = db.select({ n: sql<number>`count(*)` }).from(wereadThoughts).where(and(eq(wereadThoughts.roundId, r.id), eq(wereadThoughts.userId, u.id), isNull(wereadThoughts.removedAt))).get()?.n ?? 0;
    return {
      book: spineOf(r), author: r.author, status: r.status,
      progress: frozen ? p.finalProgress! : snap?.progress ?? 0,
      readSeconds: frozen ? p.finalReadSeconds ?? 0 : snap?.recordReadingTime ?? 0,
      notes: hl + th,
    };
  });

  const count = (t: typeof wereadHighlights | typeof wereadThoughts) =>
    db.select({ n: sql<number>`count(*)` }).from(t).where(and(eq(t.userId, u.id), isNull(t.removedAt), viewerId === u.id ? sql`1=1` : eq(t.hidden, 0))).get()?.n ?? 0;
  const cmN = db.select({ n: sql<number>`count(*)` }).from(comments).where(and(eq(comments.userId, u.id), isNull(comments.deletedAt))).get()?.n ?? 0;

  // 灯火日历：最近 26 周每日阅读秒数（跨轮汇总）
  const td = today();
  const heatStart = addDays(td, -(HEAT_WEEKS * 7 - 1));
  const daily = db.select({ day: dailyStats.day, sec: sql<number>`sum(${dailyStats.readSeconds})` }).from(dailyStats)
    .where(and(eq(dailyStats.userId, u.id), gte(dailyStats.day, heatStart))).groupBy(dailyStats.day).all();
  const allDaily = db.select({ day: dailyStats.day, sec: sql<number>`sum(${dailyStats.readSeconds})` }).from(dailyStats)
    .where(eq(dailyStats.userId, u.id)).groupBy(dailyStats.day).orderBy(asc(dailyStats.day)).all();
  let longest = 0, cur = 0, prev: string | null = null, readDays = 0;
  for (const d of allDaily) {
    if (d.sec < 60) continue;
    readDays++;
    cur = prev && diffDays(prev, d.day) === 1 ? cur + 1 : 1;
    longest = Math.max(longest, cur);
    prev = d.day;
  }

  // 近来的边注
  const roundTitle = new Map(parts.map(({ r }) => [r.id, r] as const));
  const visHidden = viewerId === u.id ? sql`1=1` : sql`hidden = 0`;
  const hls = db.select().from(wereadHighlights).where(and(eq(wereadHighlights.userId, u.id), isNull(wereadHighlights.removedAt), visHidden)).orderBy(desc(wereadHighlights.createdAtWr)).limit(12).all();
  const ths = db.select().from(wereadThoughts).where(and(eq(wereadThoughts.userId, u.id), isNull(wereadThoughts.removedAt), visHidden)).orderBy(desc(wereadThoughts.createdAtWr)).limit(12).all();
  const cms = db.select().from(comments).where(and(eq(comments.userId, u.id), isNull(comments.deletedAt), isNull(comments.parentId))).orderBy(desc(comments.createdAt)).limit(12).all();
  const notes: ProfileNote[] = [
    ...hls.map((h) => ({ kind: "highlight" as const, text: h.markText, quote: null, at: new Date(h.createdAtWr * 1000).toISOString(), day: h.day, roundSeq: roundTitle.get(h.roundId)?.seq ?? 0, roundTitle: roundTitle.get(h.roundId)?.title ?? "", tag: h.chapterTitle ? `划线 · ${h.chapterTitle}` : "划线" })),
    ...ths.map((t) => ({ kind: "thought" as const, text: t.content, quote: t.abstract, at: new Date(t.createdAtWr * 1000).toISOString(), day: t.day, roundSeq: roundTitle.get(t.roundId)?.seq ?? 0, roundTitle: roundTitle.get(t.roundId)?.title ?? "", tag: t.chapterName ? `想法 · ${t.chapterName}` : "想法" })),
    ...cms.map((c) => ({ kind: "comment" as const, text: c.body, quote: null, at: c.createdAt, day: c.day, roundSeq: roundTitle.get(c.roundId)?.seq ?? 0, roundTitle: roundTitle.get(c.roundId)?.title ?? "", tag: c.tag === "thought" ? "边注" : c.tag === "highlight" ? "划线" : `第${cnNum(+c.tag.split(":")[1] || 0)}章` })),
  ].filter((n) => n.roundSeq > 0).sort((a, b) => b.at.localeCompare(a.at)).slice(0, 12);

  const finished = rs.filter((x) => x.status === "finished" && x.progress === 100).length;
  return {
    user: { id: u.id, username: u.username, name: u.displayName, initial: u.initial, color: u.color, accentColor: u.accentColor, motto: u.motto, avatarUrl: u.avatarUrl, since: u.createdAt },
    isMe: u.id === viewerId,
    connection: { status: !conn || conn.status === "disconnected" ? "none" : conn.status, wereadName: conn?.status === "disconnected" ? null : conn?.wereadName ?? null },
    friends,
    totals: {
      rounds: rs.filter((x) => x.status !== "planned").length, finished,
      hours: Math.round((rs.reduce((s, x) => s + x.readSeconds, 0) / 3600) * 10) / 10,
      highlights: count(wereadHighlights), thoughts: count(wereadThoughts), comments: cmN, longestStreak: longest, readDays,
    },
    rounds: rs,
    heat: daily,
    heatStart,
    notes,
  };
}

export { roman };
