import { ApiError, authed } from "@/lib/api";
import { getRoundBySeq, loadDays } from "@/lib/db/queries/rounds";
import { isValidDay } from "@/lib/time";

export const GET = authed<{ seq: string }>(async ({ req, user, params }) => {
  const r = getRoundBySeq(Number(params.seq));
  if (!r) throw new ApiError(404, "not_found", "没有这一轮");
  const sp = req.nextUrl.searchParams;
  const before = sp.get("before");
  const limit = Math.min(60, Math.max(1, Number(sp.get("limit") || 14)));
  if (before && !isValidDay(before)) throw new ApiError(400, "invalid", "日期格式不对");
  return loadDays(r, user.id, { before: before || undefined, limit });
});
