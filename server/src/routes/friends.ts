import { asTrimmedString, HttpError, readJsonBody, requireAuth, sendEmpty, sendJson } from "../http.ts";
import type { RouteContext } from "../http.ts";

// One server is one reading room. A block ends friendship in both directions.
export const visiblePeers = `WITH excluded(id) AS (
  SELECT peer FROM friend_blocks WHERE owner=?
  UNION SELECT owner FROM friend_blocks WHERE peer=?
) `;

export function checkFriend(ctx: RouteContext, me: string, peer: string) {
  if (ctx.db.prepare(visiblePeers + "SELECT 1 FROM excluded WHERE id=?").get(me, me, peer)) {
    throw new HttpError(403, "not_friends", "仅书友可互动");
  }
}

function participants(ctx: RouteContext, allowBlocked = false) {
  const me = requireAuth(ctx).user.id;
  const peer = ctx.params.id ?? "";
  if (peer === me || !ctx.db.prepare("SELECT 1 FROM users WHERE id=?").get(peer)) {
    throw new HttpError(404, "not_found", "未找到书友");
  }
  if (!allowBlocked) checkFriend(ctx, me, peer);
  return { me, peer };
}

export async function setBlock(ctx: RouteContext) {
  const body = await readJsonBody(ctx.req);
  const { me, peer } = participants(ctx, true);
  if (typeof body.blocked !== "boolean") throw new HttpError(400, "invalid_block", "无效设置");
  ctx.db.prepare(body.blocked ? "INSERT OR IGNORE INTO friend_blocks(owner,peer) VALUES(?,?)" :
    "DELETE FROM friend_blocks WHERE owner=? AND peer=?").run(me, peer);
  sendEmpty(ctx.res, 204, ctx.config);
}

export async function sendMessage(ctx: RouteContext) {
  const body = await readJsonBody(ctx.req);
  const { me, peer } = participants(ctx);
  const content = asTrimmedString(body.content);
  if (!content || content.length > 2000) throw new HttpError(400, "invalid_message", "请输入 1 至 2000 字的私信");
  const createdAt = Date.now();
  const result = ctx.db.prepare("INSERT INTO direct_messages(sender,recipient,content,created_at) VALUES(?,?,?,?)")
    .run(me, peer, content, createdAt);
  sendJson(ctx.res, 201, { id: result.lastInsertRowid, createdAt }, ctx.config);
}

export function getConversation(ctx: RouteContext) {
  const { me, peer } = participants(ctx);
  const before = Number(ctx.url.searchParams.get("before") ?? Number.MAX_SAFE_INTEGER);
  if (!Number.isSafeInteger(before) || before < 1) throw new HttpError(400, "invalid_cursor", "无效页码");
  const messages = ctx.db.prepare(`SELECT id, sender, content, created_at AS createdAt FROM direct_messages
    WHERE id < ? AND ((sender=? AND recipient=?) OR (sender=? AND recipient=?)) ORDER BY id DESC LIMIT 50`)
    .all(before, me, peer, peer, me);
  if (messages.length) ctx.db.prepare("UPDATE direct_messages SET seen=1 WHERE sender=? AND recipient=? AND id>=? AND id<?")
    .run(peer, me, messages[messages.length - 1].id, before);
  ctx.res.setHeader("Cache-Control", "private, no-store");
  sendJson(ctx.res, 200, { messages: messages.reverse() }, ctx.config);
}
