import "server-only";
import type { ZodType } from "zod";
import { WereadError, mapWereadError } from "./errors";
import { log } from "@/lib/logger";
import * as S from "./schemas";

const GATEWAY = () => process.env.WEREAD_GATEWAY_URL || "https://i.weread.qq.com/api/agent/gateway";
const SKILL_VERSION = () => process.env.WEREAD_SKILL_VERSION || "1.0.7";

const sleep = (ms: number) => new Promise((r) => setTimeout(r, ms));
const RETRY_STATUS = new Set([429, 500, 502, 503, 504]);
const BACKOFF = [1000, 4000];

/** 每个 WereadClient 内的请求串行、间隔 ≥ 1 秒 */
export class WereadClient {
  requestCount = 0;
  private lastAt = 0;
  constructor(private apiKey: string) {}

  async call<T>(apiName: string, params: Record<string, unknown>, schema: ZodType<T>): Promise<T> {
    const body = JSON.stringify({ api_name: apiName, ...params, skill_version: SKILL_VERSION() }); // 参数平铺
    let lastErr: unknown;
    for (let attempt = 0; attempt <= BACKOFF.length; attempt++) {
      const wait = this.lastAt + 1000 - Date.now();
      if (wait > 0) await sleep(wait);
      this.lastAt = Date.now();
      this.requestCount++;
      let res: Response;
      try {
        res = await fetch(GATEWAY(), {
          method: "POST",
          headers: { Authorization: `Bearer ${this.apiKey}`, "Content-Type": "application/json" },
          body,
          signal: AbortSignal.timeout(10_000),
          cache: "no-store",
        });
      } catch (e) {
        lastErr = new WereadError("network", e instanceof Error ? e.message : "fetch failed");
        if (attempt < BACKOFF.length) { await sleep(BACKOFF[attempt]); continue; }
        throw lastErr;
      }
      if (res.status === 401 || res.status === 403) throw new WereadError("auth", `HTTP ${res.status}`, res.status);
      if (RETRY_STATUS.has(res.status)) {
        lastErr = new WereadError(res.status === 429 ? "rate_limit" : "network", `HTTP ${res.status}`, res.status);
        if (attempt < BACKOFF.length) { await sleep(BACKOFF[attempt]); continue; }
        throw lastErr;
      }
      let json: Record<string, unknown>;
      try { json = await res.json(); } catch { throw new WereadError("schema", "non-json response"); }
      if (json.upgrade_info) log.warn("weread skill upgrade available", { api: apiName, upgrade: json.upgrade_info });
      const errcode = json.errcode as number | undefined;
      if (errcode && errcode !== 0) throw mapWereadError(errcode, json.errmsg as string);
      const parsed = schema.safeParse(json);
      if (!parsed.success) {
        log.error("weread schema mismatch", { api: apiName, issues: parsed.error.issues.slice(0, 5), keys: Object.keys(json).slice(0, 20) });
        throw new WereadError("schema", "schema mismatch");
      }
      return parsed.data;
    }
    throw lastErr;
  }

  user() { return this.call("/user", {}, S.UserResp); }
  shelf() { return this.call("/shelf/sync", {}, S.ShelfSyncResp); }
  bookInfo(bookId: string) { return this.call("/book/info", { bookId }, S.BookInfoResp); }
  chapterInfo(bookId: string) { return this.call("/book/chapterinfo", { bookId }, S.ChapterInfoResp); }
  progress(bookId: string) { return this.call("/book/getprogress", { bookId }, S.ProgressResp); }
  readInfo(bookId: string) { return this.call("/book/readinfo", { bookId }, S.ReadInfoResp); }
  bookmarks(bookId: string) { return this.call("/book/bookmarklist", { bookId }, S.BookmarkListResp); }
  search(keyword: string, context: string) {
    return this.call("/store/search", { keyword, scope: 10, context }, S.SearchResp);
  }
  /** 想法分页：synckey 翻页至 hasMore=0（注意参数名 bookid 小写） */
  async allThoughts(bookId: string) {
    const all: S_Review[] = [];
    let synckey = 0;
    for (let page = 0; page < 40; page++) {
      const r = await this.call("/review/list/mine", { bookid: bookId, synckey, count: 50 }, S.ReviewListResp);
      all.push(...r.reviews.map((x) => x.review));
      if (!r.hasMore || r.synckey == null || r.synckey === synckey) break;
      synckey = r.synckey;
    }
    return all;
  }
}

type S_Review = import("zod").infer<typeof S.ReviewListResp>["reviews"][number]["review"];
