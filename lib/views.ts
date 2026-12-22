/** 服务端与客户端共享的视图类型（全部可序列化） */
export type ReaderKey = "a" | "b";

export interface ReaderView {
  key: ReaderKey;
  userId: number;
  username: string;
  name: string;
  initial: string;
  color: "maple" | "lamp";
  accentColor: string | null;
  motto: string | null;
  avatarUrl: string | null;
  isMe: boolean;
  connection: "active" | "invalid" | "none";
  progress: number;
  started: boolean;
  finished: boolean;
  finishedAt: string | null;
  readSeconds: number;
  notesCount: number;
  lastRead: string | null;
  chapterNow: string | null;
  readerLink: string | null;
  hasSnapshot: boolean;
}

export interface RoundView {
  id: number;
  seq: number;
  roman: string;
  cnSeq: string;
  title: string;
  author: string | null;
  translator: string | null;
  titleOriginal: string | null;
  intro: string | null;
  heroImage: string | null;
  status: "planned" | "active" | "finished";
  plannedStart: string;
  plannedEnd: string | null;
  discussDay: string | null;
  endLabel: string;
  dayN: number;
  totalDays: number | null;
  ratio: number; // 今天在整轮中的位置 0–100
  readers: ReaderView[];
  ticks: { label: string; pos: number }[];
  chapterOptions: string[];
  stats: { days: number; hours: number; highlights: number; marginalia: number; streak: number };
  viewerJoined: boolean;
  suggestFinish: boolean;
  canComment: boolean;
}

export interface ReplyView {
  id: number;
  userId: number;
  side: ReaderKey;
  initial: string;
  avatarUrl: string | null;
  accentColor: string | null;
  text: string;
  at: string;
  mine: boolean;
  deleted: boolean;
  edited: boolean;
}

export interface ItemView {
  kind: "highlight" | "thought" | "comment";
  id: string;
  userId: number;
  side: ReaderKey;
  text: string;
  quote: { kind: "highlight" | "thought" | "comment"; text: string; by?: string } | null;
  tagLabel: string;
  rawTag?: string;
  at: string;
  day: string;
  mine: boolean;
  hidden: boolean;
  overlap: boolean;
  spoiler: boolean;
  deleted: boolean;
  edited: boolean;
  replies: ReplyView[];
}

export interface SideView {
  progressDelta: number;
  readSeconds: number;
  source: "readinfo" | "derived" | null;
  items: ItemView[];
}

export interface DayView {
  kind: "day";
  day: string;
  n: number;
  label: string;
  stamp: { d: string; m: string };
  sides: Record<ReaderKey, SideView>;
}

export interface GapView {
  kind: "gap";
  from: string;
  to: string;
  days: DayView[];
}

export interface DaysPage {
  days: (DayView | GapView)[];
  nextBefore: string | null;
  earlier?: ItemView[];
}

export interface ShelfBook {
  seq: number;
  roman: string;
  title: string;
  author?: string | null;
  coverUrl?: string | null;
  wordCount?: number | null;
  publisher?: string | null;
  rating?: number | null;
  plannedStart?: string;
  plannedEnd?: string | null;
  discussDay?: string | null;
  participantCount?: number;
  joined?: boolean;
  status: "planned" | "active" | "finished";
  bg: string;
  fg: string | null;
  h: number;
  w: number;
  year: string;
}
