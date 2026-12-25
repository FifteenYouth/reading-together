export interface ChapterLite {
  chapterUid: number;
  chapterIdx: number | null;
  title: string | null;
  wordCount: number | null;
  level: number | null;
}

/** 数据来源无关的同步载荷。字段为 null 表示这一部分本次没拿到（partial），不能当成空。 */
export interface SyncPayload {
  fetchedAt?: string;
  progress: {
    progress: number;
    chapterUid?: number | null;
    chapterOffset?: number | null;
    chapterTitle?: string | null;
    recordReadingTime: number;
    updateTime?: number | null;
    finishTime?: number | null;
    isStartReading?: boolean;
  } | null;
  /** 官方逐日明细；null = 不可用（showDetail≠1 或请求失败） */
  readDetail?: { readDate: number; readTime: number }[] | null;
  highlights: { bookmarkId: string; chapterUid?: number | null; chapterTitle?: string | null; markText: string; range?: string | null; createTime: number }[] | null;
  thoughts: { reviewId: string; content: string; abstract?: string | null; range?: string | null; chapterUid?: number | null; chapterName?: string | null; star?: number | null; createTime: number }[] | null;
  chapters?: ChapterLite[] | null;
  chaptersSynckey?: number | null;
  readerLink?: string | null;
}

/** 数据来源抽象：方案 A（服务器托管 Key）与方案 B（本地推送）只是两种实现 */
export interface SyncSource {
  fetch(bookId: string, opts: { needChapters: boolean; knownChapterUids: Set<number> }): Promise<{ payload: SyncPayload; requestCount: number; partialErrors: string[] }>;
}
