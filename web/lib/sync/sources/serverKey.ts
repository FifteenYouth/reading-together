import "server-only";
import { WereadClient } from "@/lib/weread/client";
import { WereadError } from "@/lib/weread/errors";
import type { ChapterLite, SyncPayload, SyncSource } from "../types";

/** 方案 A：服务器用（解密后的）本人 Key 直接调用 Gateway */
export class ServerKeySource implements SyncSource {
  constructor(private apiKey: string) {}

  async fetch(bookId: string, opts: { needChapters: boolean; knownChapterUids: Set<number> }) {
    const c = new WereadClient(this.apiKey);
    const partialErrors: string[] = [];
    const soft = async <T>(name: string, fn: () => Promise<T>): Promise<T | null> => {
      try { return await fn(); } catch (e) {
        if (e instanceof WereadError && (e.kind === "auth" || e.kind === "rate_limit")) throw e;
        partialErrors.push(`${name}:${e instanceof WereadError ? e.kind : "error"}`);
        return null;
      }
    };

    // 第 3 步失败则整体失败
    const prog = await c.progress(bookId);
    const b = prog.book ?? {};
    const readinfo = await soft("readinfo", () => c.readInfo(bookId));
    const marks = await soft("bookmarks", () => c.bookmarks(bookId));
    const thoughts = await soft("thoughts", () => c.allThoughts(bookId));

    let chapters: ChapterLite[] | null = null;
    let chaptersSynckey: number | null = null;
    const uid = b.chapterUid ?? null;
    if (opts.needChapters || (uid != null && !opts.knownChapterUids.has(uid))) {
      const ci = await soft("chapterinfo", () => c.chapterInfo(bookId));
      if (ci) {
        chapters = ci.chapters.map((x) => ({
          chapterUid: x.chapterUid, chapterIdx: x.chapterIdx ?? null, title: x.title ?? null,
          wordCount: x.wordCount ?? null, level: x.level ?? null,
        }));
        chaptersSynckey = ci.synckey ?? null;
      }
    }
    const markChapters = new Map((marks?.chapters ?? []).map((x) => [x.chapterUid, x.title ?? null]));

    const totalReadSeconds = Math.round(
      Math.max(
        b.readingTime ?? 0,
        readinfo?.readDetail?.totalReadingTime ?? 0,
        readinfo?.readingTime ?? 0,
        b.recordReadingTime ?? 0,
      ),
    );
    const payload: SyncPayload = {
      progress: {
        progress: Math.max(0, Math.min(100, Math.round(b.progress ?? 0))),
        chapterUid: uid,
        chapterOffset: b.chapterOffset ?? null,
        recordReadingTime: totalReadSeconds,
        updateTime: b.updateTime ?? null,
        finishTime: b.finishTime ?? null,
        isStartReading: !!b.isStartReading,
      },
      readDetail: readinfo && readinfo.showDetail === 1 && readinfo.readDetail?.data ? readinfo.readDetail.data : null,
      highlights: marks ? marks.updated.filter((h) => h.markText).map((h) => ({
        bookmarkId: h.bookmarkId, chapterUid: h.chapterUid ?? null,
        chapterTitle: h.chapterUid != null ? markChapters.get(h.chapterUid) ?? null : null,
        markText: h.markText!, range: h.range ?? null, createTime: h.createTime,
      })) : null,
      thoughts: thoughts ? thoughts.filter((t) => t.content).map((t) => ({
        reviewId: t.reviewId, content: t.content!, abstract: t.abstract ?? null, range: t.range ?? null,
        chapterUid: t.chapterUid ?? null, chapterName: t.chapterName ?? null, star: t.star ?? null, createTime: t.createTime,
      })) : null,
      chapters,
      chaptersSynckey,
    };
    return { payload, requestCount: c.requestCount, partialErrors };
  }
}
