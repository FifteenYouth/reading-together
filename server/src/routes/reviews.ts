import { randomId } from "../crypto.ts";
import { withTransaction } from "../db.ts";
import { HttpError, readJsonBody, requireAuth, sendEmpty, sendJson } from "../http.ts";
import type { RouteContext } from "../http.ts";

type ReviewKind = "short" | "long";
interface ReviewRow {
  id: string;
  book_id: string;
  user_id: string;
  kind: ReviewKind;
  title: string;
  content: string;
  created_at: number;
  updated_at: number;
  display_name: string;
  username: string;
  avatar_filename: string | null;
  accent_lamp: string;
}

const SHORT_MAX = 500;
const LONG_MAX = 12_000;
const TITLE_MAX = 120;
const DEFAULT_LIMIT = 30;
const MAX_LIMIT = 100;
const REVIEW_SELECT = `SELECT r.*, u.display_name, u.username, u.avatar_filename, u.accent_lamp
  FROM book_reviews r JOIN users u ON u.id = r.user_id`;

function requireBook(ctx: RouteContext): string {
  const bookId = ctx.params.id ?? "";
  if (!ctx.db.prepare("SELECT 1 FROM books WHERE id = ?").get(bookId)) {
    throw new HttpError(404, "book_not_found", "未找到该书籍");
  }
  return bookId;
}

function kindValue(raw: unknown): ReviewKind {
  if (raw === "short" || raw === "long") return raw;
  throw new HttpError(400, "invalid_review_kind", "请选择短评或长评");
}

function codePointLength(value: string): number {
  return Array.from(value).length;
}

function parseDraft(body: Record<string, unknown>) {
  const kind = kindValue(body.kind);
  if (typeof body.content !== "string") throw new HttpError(400, "invalid_review_content", "请填写点评正文");
  const content = body.content.trim();
  const max = kind === "short" ? SHORT_MAX : LONG_MAX;
  // Preserve intentional paragraph breaks, not NUL/control bytes or silently truncated text.
  if (!content || codePointLength(content) > max || /[\u0000-\u0008\u000b\u000c\u000e-\u001f\u007f-\u009f]/u.test(content)) {
    throw new HttpError(400, "invalid_review_content", `点评正文须为 1–${max} 字的有效文本`);
  }
  if (body.title !== undefined && typeof body.title !== "string") {
    throw new HttpError(400, "invalid_review_title", "点评标题格式不正确");
  }
  const title = typeof body.title === "string" ? body.title.trim() : "";
  if (kind === "short" && title) throw new HttpError(400, "invalid_review_title", "短评不需要标题");
  if (kind === "long" && (!title || codePointLength(title) > TITLE_MAX || /[\u0000-\u001f\u007f-\u009f\u2028\u2029]/u.test(title))) {
    throw new HttpError(400, "invalid_review_title", `长评标题须为 1–${TITLE_MAX} 字的单行文本`);
  }
  return { kind, title, content };
}

function queryInt(raw: string | null, fallback: number, min: number, max: number): number {
  if (raw === null) return fallback;
  const value = Number(raw);
  if (!/^\d+$/.test(raw) || !Number.isSafeInteger(value) || value < min || value > max) {
    throw new HttpError(400, "invalid_review_page", "点评分页参数超出范围");
  }
  return value;
}

function serializeReview(row: ReviewRow, viewerId: string) {
  const name = row.display_name.trim() || row.username.trim() || "书友";
  return {
    id: row.id,
    bookId: row.book_id,
    kind: row.kind,
    title: row.title,
    content: row.content,
    authorId: row.user_id,
    authorName: name,
    authorInitial: Array.from(name)[0]?.toUpperCase() ?? "书",
    authorAccentLamp: row.accent_lamp,
    authorAvatarUrl: row.avatar_filename ? `/api/avatars/${row.avatar_filename}` : null,
    isMine: row.user_id === viewerId,
    createdAt: row.created_at,
    updatedAt: row.updated_at,
  };
}

function getReview(ctx: RouteContext, bookId: string, reviewId: string): ReviewRow {
  const row = ctx.db.prepare(`${REVIEW_SELECT} WHERE r.book_id = ? AND r.id = ?`).get(bookId, reviewId) as ReviewRow | undefined;
  if (!row) throw new HttpError(404, "review_not_found", "未找到该条点评");
  return row;
}

export function handleListBookReviews(ctx: RouteContext): void {
  const auth = requireAuth(ctx);
  const bookId = requireBook(ctx);
  const filter = ctx.url.searchParams.get("kind");
  const kind = filter === null ? null : kindValue(filter);
  const offset = queryInt(ctx.url.searchParams.get("offset"), 0, 0, 1_000_000);
  const limit = queryInt(ctx.url.searchParams.get("limit"), DEFAULT_LIMIT, 1, MAX_LIMIT);
  const counts = ctx.db.prepare("SELECT kind, COUNT(*) AS count FROM book_reviews WHERE book_id = ? GROUP BY kind").all(bookId) as unknown as {kind:ReviewKind; count:number}[];
  const shortCount = counts.find((row) => row.kind === "short")?.count ?? 0;
  const longCount = counts.find((row) => row.kind === "long")?.count ?? 0;
  const ordered = " ORDER BY r.updated_at DESC, r.created_at DESC, r.id DESC LIMIT ? OFFSET ?";
  const rows = (kind === null
    ? ctx.db.prepare(`${REVIEW_SELECT} WHERE r.book_id = ?${ordered}`).all(bookId, limit, offset)
    : ctx.db.prepare(`${REVIEW_SELECT} WHERE r.book_id = ? AND r.kind = ?${ordered}`).all(bookId, kind, limit, offset)) as unknown as ReviewRow[];
  const total = kind === "short" ? shortCount : kind === "long" ? longCount : shortCount + longCount;
  const nextOffset = offset + rows.length < total ? offset + rows.length : null;
  sendJson(ctx.res, 200, { reviews: rows.map((row) => serializeReview(row, auth.user.id)), shortCount, longCount, nextOffset }, ctx.config);
}

export async function handleCreateBookReview(ctx: RouteContext): Promise<void> {
  const auth = requireAuth(ctx);
  const bookId = requireBook(ctx);
  const draft = parseDraft(await readJsonBody(ctx.req, 256 * 1024));
  const reviewId = randomId("rv");
  const now = Date.now();
  const row = withTransaction(ctx.db, () => {
    requireBook(ctx); // metadata may have been deleted while the request body was read
    ctx.db.prepare(`INSERT INTO book_reviews (id, book_id, user_id, kind, title, content, created_at, updated_at)
      VALUES (?, ?, ?, ?, ?, ?, ?, ?)`).run(reviewId, bookId, auth.user.id, draft.kind, draft.title, draft.content, now, now);
    return getReview(ctx, bookId, reviewId);
  });
  // Client-supplied author IDs, profile names, timestamps and review IDs are deliberately ignored.
  sendJson(ctx.res, 201, { review: serializeReview(row, auth.user.id) }, ctx.config);
}

export async function handleUpdateBookReview(ctx: RouteContext): Promise<void> {
  const auth = requireAuth(ctx);
  const bookId = requireBook(ctx);
  const reviewId = ctx.params.reviewId ?? "";
  const existing = getReview(ctx, bookId, reviewId);
  if (existing.user_id !== auth.user.id) throw new HttpError(403, "review_forbidden", "只能修改自己的点评");
  const draft = parseDraft(await readJsonBody(ctx.req, 256 * 1024));
  const row = withTransaction(ctx.db, () => {
    // Recheck scope/ownership in the write, not merely before awaiting the request body.
    const result = ctx.db.prepare(`UPDATE book_reviews SET kind = ?, title = ?, content = ?, updated_at = MAX(updated_at, ?)
      WHERE id = ? AND book_id = ? AND user_id = ?`).run(draft.kind, draft.title, draft.content, Date.now(), reviewId, bookId, auth.user.id);
    if (Number(result.changes) !== 1) throw new HttpError(404, "review_not_found", "该条点评已经不存在");
    return getReview(ctx, bookId, reviewId);
  });
  sendJson(ctx.res, 200, { review: serializeReview(row, auth.user.id) }, ctx.config);
}

export function handleDeleteBookReview(ctx: RouteContext): void {
  const auth = requireAuth(ctx);
  const bookId = requireBook(ctx);
  const reviewId = ctx.params.reviewId ?? "";
  withTransaction(ctx.db, () => {
    const existing = getReview(ctx, bookId, reviewId);
    if (existing.user_id !== auth.user.id) throw new HttpError(403, "review_forbidden", "只能删除自己的点评");
    ctx.db.prepare("DELETE FROM book_reviews WHERE id = ? AND book_id = ? AND user_id = ?").run(reviewId, bookId, auth.user.id);
  });
  sendEmpty(ctx.res, 204, ctx.config);
}
