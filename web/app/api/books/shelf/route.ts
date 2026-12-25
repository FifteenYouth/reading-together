import { ApiError, authed } from "@/lib/api";
import { clientFor } from "@/lib/rounds";
import { WereadError, friendlyMessage } from "@/lib/weread/errors";

/** 只拉取当前登录用户自己的微信读书书架（使用本人 Key，不访问他人） */
export const GET = authed(async ({ user }) => {
  const c = clientFor(user.id);
  if (!c) {
    throw new ApiError(400, "not_connected", "先在设置里连接你的微信读书，才能从书架选书");
  }
  try {
    const r = await c.shelf();
    const books = r.books
      .filter((b) => b.title)
      .map((b) => ({
        bookId: b.bookId,
        title: b.title || "",
        author: b.author ?? null,
        cover: b.cover ?? null,
        category: b.category ?? null,
        readUpdateTime: b.readUpdateTime ?? 0,
        finished: b.finishReading === 1,
        isTop: b.isTop === 1,
      }))
      .sort((a, b) => (Number(b.isTop) - Number(a.isTop)) || (b.readUpdateTime - a.readUpdateTime));
    return { books };
  } catch (e) {
    if (e instanceof WereadError) throw new ApiError(502, e.kind, friendlyMessage(e.kind));
    throw e;
  }
});
