import {
  HttpError,
  readJsonBody,
  requireAuth,
  sendEmpty,
  sendJson,
  asTrimmedString,
} from "../http.ts";
import type { RouteContext } from "../http.ts";
import { randomId } from "../crypto.ts";

import { checkFriend, visiblePeers } from "./friends.ts";

interface CoReadJoinedRow {
  id: string;
  book_id: string;
  user_id: string;
  chapter_index: number;
  chapter_title: string;
  start_offset: number;
  end_offset: number;
  quote_text: string;
  thought_text: string;
  is_spoiler: number;
  created_at: number;
  display_name: string;
  avatar_filename: string | null;
  accent_lamp: string;
}

interface ReplyJoinedRow {
  id: string;
  annotation_id: string;
  user_id: string;
  content: string;
  created_at: number;
  display_name: string;
  avatar_filename: string | null;
  accent_lamp: string;
}

export async function handleListCoRead(ctx: RouteContext): Promise<void> {
  const auth = requireAuth(ctx);
  const bookId = ctx.params.id ?? "";
  const exists = ctx.db.prepare("SELECT id FROM books WHERE id = ?").get(bookId);
  if (!exists) throw new HttpError(404, "not_found", "未找到该书籍");

  const rows = ctx.db
    .prepare(
      visiblePeers + `SELECT ca.*, u.display_name, u.avatar_filename, u.accent_lamp
       FROM coread_annotations ca
       JOIN users u ON u.id = ca.user_id
       WHERE ca.book_id = ? AND u.id NOT IN excluded
       ORDER BY ca.chapter_index ASC, ca.start_offset ASC`
    )
    .all(auth.user.id, auth.user.id, bookId) as unknown as CoReadJoinedRow[];

  if (rows.length === 0) {
    sendJson(ctx.res, 200, { items: [] }, ctx.config);
    return;
  }

  const ids = rows.map((r) => r.id);
  const placeholders = ids.map(() => "?").join(",");
  const replyRows = ctx.db
    .prepare(
      visiblePeers + `SELECT r.*, u.display_name, u.avatar_filename, u.accent_lamp
       FROM coread_replies r
       JOIN users u ON u.id = r.user_id
       WHERE u.id NOT IN excluded AND r.annotation_id IN (${placeholders})
       ORDER BY r.created_at ASC`
    )
    .all(auth.user.id, auth.user.id, ...ids) as unknown as ReplyJoinedRow[];

  const repliesByAnn = new Map<string, ReturnType<typeof serializeReply>[]>();
  for (const r of replyRows) {
    const list = repliesByAnn.get(r.annotation_id) ?? [];
    list.push(serializeReply(r, auth.user.id));
    repliesByAnn.set(r.annotation_id, list);
  }

  sendJson(
    ctx.res,
    200,
    {
      items: rows.map((row) => ({
        id: row.id,
        bookId: row.book_id,
        authorId: row.user_id,
        authorName: row.display_name,
        authorInitial: row.display_name.trim().slice(0, 1).toUpperCase(),
        authorAvatarUrl: row.avatar_filename ? `/api/avatars/${row.avatar_filename}` : null,
        authorAccentLamp: row.accent_lamp,
        isMine: row.user_id === auth.user.id,
        chapterIndex: row.chapter_index,
        chapterTitle: row.chapter_title,
        startOffset: row.start_offset,
        endOffset: row.end_offset,
        quoteText: row.quote_text,
        thoughtText: row.thought_text,
        isSpoiler: row.is_spoiler !== 0,
        createdAt: row.created_at,
        replies: repliesByAnn.get(row.id) ?? [],
      })),
    },
    ctx.config
  );
}

function serializeReply(r: ReplyJoinedRow, myUserId: string) {
  return {
    id: r.id,
    annotationId: r.annotation_id,
    authorId: r.user_id,
    authorName: r.display_name,
    authorInitial: r.display_name.trim().slice(0, 1).toUpperCase(),
    authorAvatarUrl: r.avatar_filename ? `/api/avatars/${r.avatar_filename}` : null,
    authorAccentLamp: r.accent_lamp,
    isMe: r.user_id === myUserId,
    content: r.content,
    createdAt: r.created_at,
  };
}

export async function handleCreateCoRead(ctx: RouteContext): Promise<void> {
  const auth = requireAuth(ctx);
  const bookId = ctx.params.id ?? "";
  const exists = ctx.db.prepare("SELECT id FROM books WHERE id = ?").get(bookId);
  if (!exists) throw new HttpError(404, "not_found", "未找到该书籍");
  const body = await readJsonBody(ctx.req);
  const quoteText = asTrimmedString(body.quoteText);
  const thoughtText = asTrimmedString(body.thoughtText);
  if (!quoteText || !thoughtText) {
    throw new HttpError(400, "missing_fields", "请提供原文摘录与共读想法内容");
  }

  const chapterIndex = typeof body.chapterIndex === "number" ? Math.max(0, Math.floor(body.chapterIndex)) : 0;
  const chapterTitle = asTrimmedString(body.chapterTitle);
  const startOffset = typeof body.startOffset === "number" ? Math.floor(body.startOffset) : 0;
  const endOffset = typeof body.endOffset === "number" ? Math.floor(body.endOffset) : startOffset + quoteText.length;
  const isSpoiler = body.isSpoiler === true ? 1 : 0;
  const id = asTrimmedString(body.id) || randomId("cr");
  const now = Date.now();

  ctx.db
    .prepare(
      `INSERT INTO coread_annotations (
         id, book_id, user_id, chapter_index, chapter_title, start_offset, end_offset,
         quote_text, thought_text, is_spoiler, created_at
       ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)`
    )
    .run(id, bookId, auth.user.id, chapterIndex, chapterTitle, startOffset, endOffset, quoteText, thoughtText, isSpoiler, now);

  sendJson(
    ctx.res,
    201,
    {
      item: {
        id,
        bookId,
        authorId: auth.user.id,
        authorName: auth.user.display_name,
        authorInitial: auth.user.display_name.trim().slice(0, 1).toUpperCase(),
        authorAvatarUrl: auth.user.avatar_filename ? `/api/avatars/${auth.user.avatar_filename}` : null,
        authorAccentLamp: auth.user.accent_lamp,
        isMine: true,
        chapterIndex,
        chapterTitle,
        startOffset,
        endOffset,
        quoteText,
        thoughtText,
        isSpoiler: isSpoiler === 1,
        createdAt: now,
        replies: [],
      },
    },
    ctx.config
  );
}

export async function handleDeleteCoRead(ctx: RouteContext): Promise<void> {
  const auth = requireAuth(ctx);
  const bookId = ctx.params.id ?? "";
  const crId = ctx.params.crId ?? "";
  const existing = ctx.db
    .prepare("SELECT user_id FROM coread_annotations WHERE id = ? AND book_id = ?")
    .get(crId, bookId) as { user_id: string } | undefined;
  if (!existing) throw new HttpError(404, "not_found", "未找到该共读想法");
  if (existing.user_id !== auth.user.id && auth.user.is_admin !== 2) {
    throw new HttpError(403, "forbidden", "只能删除自己的共读想法");
  }
  ctx.db.prepare("DELETE FROM coread_annotations WHERE id = ?").run(crId);
  sendEmpty(ctx.res, 204, ctx.config);
}

export async function handleCreateReply(ctx: RouteContext): Promise<void> {
  const auth = requireAuth(ctx);
  const crId = ctx.params.crId ?? "";
  const exists = ctx.db.prepare("SELECT user_id FROM coread_annotations WHERE id = ?").get(crId) as { user_id: string } | undefined;
  if (!exists) throw new HttpError(404, "not_found", "未找到该共读想法");

  const body = await readJsonBody(ctx.req);
  checkFriend(ctx, auth.user.id, String(exists.user_id));
  const content = asTrimmedString(body.content);
  if (!content) throw new HttpError(400, "missing_content", "请输入回复内容");

  const id = randomId("crr");
  const now = Date.now();
  ctx.db
    .prepare("INSERT INTO coread_replies (id, annotation_id, user_id, content, created_at) VALUES (?, ?, ?, ?, ?)")
    .run(id, crId, auth.user.id, content.slice(0, 1000), now);

  sendJson(
    ctx.res,
    201,
    {
      reply: {
        id,
        annotationId: crId,
        authorId: auth.user.id,
        authorName: auth.user.display_name,
        authorInitial: auth.user.display_name.trim().slice(0, 1).toUpperCase(),
        authorAvatarUrl: auth.user.avatar_filename ? `/api/avatars/${auth.user.avatar_filename}` : null,
        authorAccentLamp: auth.user.accent_lamp,
        isMe: true,
        content: content.slice(0, 1000),
        createdAt: now,
      },
    },
    ctx.config
  );
}

export async function handleDeleteReply(ctx: RouteContext): Promise<void> {
  const auth = requireAuth(ctx);
  const replyId = ctx.params.replyId ?? "";
  const existing = ctx.db
    .prepare("SELECT user_id FROM coread_replies WHERE id = ?")
    .get(replyId) as { user_id: string } | undefined;
  if (!existing) throw new HttpError(404, "not_found", "未找到该回复");
  if (existing.user_id !== auth.user.id && auth.user.is_admin !== 2) {
    throw new HttpError(403, "forbidden", "只能删除自己的回复");
  }
  ctx.db.prepare("DELETE FROM coread_replies WHERE id = ?").run(replyId);
  sendEmpty(ctx.res, 204, ctx.config);
}

interface CoReadRoundRow {
  id: string;
  book_id: string;
  round_number: number;
  title: string;
  initiator_id: string;
  initiator_name: string;
  status: string;
  started_at: number;
  finished_at: number | null;
  note_count: number;
}

interface RoundParticipantRow {
  round_id: string;
  user_id: string;
  display_name: string;
  accent_lamp: string;
  avatar_filename: string | null;
  progress: number;
}

function serializeRound(
  r: CoReadRoundRow,
  participants: RoundParticipantRow[],
  myUserId: string
) {
  return {
    id: r.id,
    bookId: r.book_id,
    roundNumber: r.round_number,
    title: r.title,
    initiatorId: r.initiator_id,
    initiatorName: r.initiator_name,
    initiatorInitial: r.initiator_name.trim().slice(0, 1).toUpperCase(),
    status: r.status,
    startedAt: r.started_at,
    finishedAt: r.finished_at,
    noteCount: r.note_count ?? 0,
    participants: participants.map((p) => ({
      userId: p.user_id,
      name: p.display_name,
      initial: p.display_name.trim().slice(0, 1).toUpperCase(),
      accentLamp: p.accent_lamp,
      avatarUrl: p.avatar_filename ? `/api/avatars/${p.avatar_filename}` : null,
      progress: p.progress ?? 0,
      isMe: p.user_id === myUserId,
    })),
  };
}

export async function handleListCoReadRounds(ctx: RouteContext): Promise<void> {
  const auth = requireAuth(ctx);
  const rows = ctx.db
    .prepare(
      visiblePeers + `SELECT r.id, r.book_id, r.round_number, r.title, r.initiator_id,
              u.display_name AS initiator_name, r.status, r.started_at, r.finished_at,
              (SELECT COUNT(*) FROM coread_annotations ca WHERE ca.book_id = r.book_id AND ca.user_id NOT IN excluded) AS note_count
       FROM coread_rounds r
       JOIN users u ON u.id = r.initiator_id
       WHERE u.id NOT IN excluded
       ORDER BY r.started_at DESC, r.round_number DESC`
    )
    .all(auth.user.id, auth.user.id) as unknown as CoReadRoundRow[];

  if (rows.length === 0) {
    sendJson(ctx.res, 200, { rounds: [] }, ctx.config);
    return;
  }

  const partRows = ctx.db
    .prepare(
      visiblePeers + `SELECT p.round_id, p.user_id, u.display_name, u.accent_lamp, u.avatar_filename,
              COALESCE(ub.progress, 0) AS progress
       FROM coread_round_participants p
       JOIN coread_rounds r ON r.id = p.round_id
       JOIN users u ON u.id = p.user_id
       LEFT JOIN user_books ub ON ub.user_id = p.user_id AND ub.book_id = r.book_id
       WHERE u.id NOT IN excluded
       ORDER BY p.joined_at ASC`
    )
    .all(auth.user.id, auth.user.id) as unknown as RoundParticipantRow[];

  const partMap = new Map<string, RoundParticipantRow[]>();
  for (const p of partRows) {
    const list = partMap.get(p.round_id) ?? [];
    list.push(p);
    partMap.set(p.round_id, list);
  }

  sendJson(
    ctx.res,
    200,
    { rounds: rows.map((r) => serializeRound(r, partMap.get(r.id) ?? [], auth.user.id)) },
    ctx.config
  );
}

export async function handleCreateCoReadRound(ctx: RouteContext): Promise<void> {
  const auth = requireAuth(ctx);
  const bookId = ctx.params.id ?? "";
  const exists = ctx.db.prepare("SELECT id FROM books WHERE id = ?").get(bookId);
  if (!exists) throw new HttpError(404, "not_found", "未找到该书籍");
  // Sharing a room with any other member makes members friends by default.

  const body = await readJsonBody(ctx.req);
  const maxRow = ctx.db
    .prepare("SELECT COALESCE(MAX(round_number), 0) AS max_num FROM coread_rounds WHERE book_id = ?")
    .get(bookId) as { max_num: number };
  const roundNumber = (maxRow.max_num ?? 0) + 1;
  const title = asTrimmedString(body.title).slice(0, 80) || `第 ${roundNumber} 次共读`;
  const id = randomId("rd");
  const now = Date.now();

  ctx.db
    .prepare(
      `INSERT INTO coread_rounds (id, book_id, round_number, title, initiator_id, status, started_at, finished_at)
       VALUES (?, ?, ?, ?, ?, 'ACTIVE', ?, NULL)`
    )
    .run(id, bookId, roundNumber, title, auth.user.id, now);

  ctx.db
    .prepare(
      `INSERT INTO coread_round_participants (round_id, user_id, joined_at)
       VALUES (?, ?, ?)
       ON CONFLICT(round_id, user_id) DO NOTHING`
    )
    .run(id, auth.user.id, now);

  ctx.db
    .prepare("UPDATE books SET coread_featured = 1, updated_at = ? WHERE id = ?")
    .run(now, bookId);

  const created = ctx.db
    .prepare(visiblePeers +
      `SELECT r.id, r.book_id, r.round_number, r.title, r.initiator_id,
              u.display_name AS initiator_name, r.status, r.started_at, r.finished_at,
              (SELECT COUNT(*) FROM coread_annotations ca WHERE ca.book_id = r.book_id AND ca.user_id NOT IN excluded) AS note_count
       FROM coread_rounds r
       JOIN users u ON u.id = r.initiator_id
       WHERE r.id = ?`
    )
    .get(auth.user.id, auth.user.id, id) as unknown as CoReadRoundRow;

  const parts = ctx.db
    .prepare(
      `SELECT p.round_id, p.user_id, u.display_name, u.accent_lamp, u.avatar_filename,
              COALESCE(ub.progress, 0) AS progress
       FROM coread_round_participants p
       JOIN coread_rounds r ON r.id = p.round_id
       JOIN users u ON u.id = p.user_id
       LEFT JOIN user_books ub ON ub.user_id = p.user_id AND ub.book_id = r.book_id
       WHERE p.round_id = ?`
    )
    .all(id) as unknown as RoundParticipantRow[];

  sendJson(ctx.res, 201, { round: serializeRound(created, parts, auth.user.id) }, ctx.config);
}

export async function handleJoinCoReadRound(ctx: RouteContext): Promise<void> {
  const auth = requireAuth(ctx);
  const roundId = ctx.params.roundId ?? "";
  const round = ctx.db
    .prepare("SELECT id, status, initiator_id FROM coread_rounds WHERE id = ?")
    .get(roundId) as { id: string; status: string; initiator_id: string } | undefined;
  if (!round) throw new HttpError(404, "not_found", "未找到该共读轮次");
  checkFriend(ctx, auth.user.id, round.initiator_id);
  if (round.status !== "ACTIVE") {
    throw new HttpError(400, "round_finished", "本轮共读已结营归档");
  }
  const now = Date.now();
  ctx.db
    .prepare(
      `INSERT INTO coread_round_participants (round_id, user_id, joined_at)
       VALUES (?, ?, ?)
       ON CONFLICT(round_id, user_id) DO NOTHING`
    )
    .run(roundId, auth.user.id, now);
  sendJson(ctx.res, 200, { ok: true, roundId }, ctx.config);
}

export async function handleLeaveCoReadRound(ctx: RouteContext): Promise<void> {
  const auth = requireAuth(ctx);
  const roundId = ctx.params.roundId ?? "";
  const round = ctx.db
    .prepare("SELECT id FROM coread_rounds WHERE id = ?")
    .get(roundId) as { id: string } | undefined;
  if (!round) throw new HttpError(404, "not_found", "未找到该共读轮次");
  ctx.db
    .prepare("DELETE FROM coread_round_participants WHERE round_id = ? AND user_id = ?")
    .run(roundId, auth.user.id);
  sendJson(ctx.res, 200, { ok: true, roundId }, ctx.config);
}

export async function handleFinishCoReadRound(ctx: RouteContext): Promise<void> {
  const auth = requireAuth(ctx);
  const roundId = ctx.params.roundId ?? "";
  const round = ctx.db
    .prepare("SELECT id, initiator_id FROM coread_rounds WHERE id = ?")
    .get(roundId) as { id: string; initiator_id: string } | undefined;
  if (!round) throw new HttpError(404, "not_found", "未找到该共读轮次");
  if (round.initiator_id !== auth.user.id && auth.user.is_admin !== 2) {
    throw new HttpError(403, "forbidden", "仅发起人或超级管理员可结营归档");
  }
  const now = Date.now();
  ctx.db
    .prepare("UPDATE coread_rounds SET status = 'FINISHED', finished_at = ? WHERE id = ?")
    .run(now, roundId);
  sendJson(ctx.res, 200, { ok: true, roundId, finishedAt: now }, ctx.config);
}
