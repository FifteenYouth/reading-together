import { ApiError, authed } from "@/lib/api";
import { clientFor } from "@/lib/rounds";
import { WereadError, friendlyMessage } from "@/lib/weread/errors";

/** 代理 /store/search（用当前用户的 Key，context 传用户原始搜索词） */
export const GET = authed(async ({ req, user }) => {
  const q = req.nextUrl.searchParams.get("q")?.trim();
  if (!q) throw new ApiError(400, "invalid", "输入书名再搜");
  const c = clientFor(user.id);
  if (!c) throw new ApiError(400, "not_connected", "先在设置里连接微信读书，才能搜书；也可以直接粘贴 bookId");
  try {
    const r = await c.search(q.slice(0, 60), `开启新一轮共读时搜索书目：${q.slice(0, 60)}`);
    const books = r.results.flatMap((g) => g.books ?? []).map((b) => ({
      bookId: b.bookInfo.bookId, title: b.bookInfo.title ?? "", author: b.bookInfo.author ?? null,
      cover: b.bookInfo.cover ?? null, publisher: b.bookInfo.publisher ?? null, translator: b.bookInfo.translator ?? null,
      intro: b.bookInfo.intro ?? null, rating: b.newRating ?? null, soldout: !!b.bookInfo.soldout,
    }));
    const seen = new Set<string>();
    return { books: books.filter((b) => (seen.has(b.bookId) ? false : (seen.add(b.bookId), true))).slice(0, 20) };
  } catch (e) {
    if (e instanceof WereadError) throw new ApiError(502, e.kind, friendlyMessage(e.kind));
    throw e;
  }
});
