import { z } from "zod";

/**
 * 宽松校验：只校验用到的字段，允许缺失或多出（官方会裁剪字段且可能更新）。
 * 数字字段兼容字符串数字。
 */
const num = z.union([z.number(), z.string().regex(/^-?\d+(\.\d+)?$/).transform(Number)]);
const optNum = num.optional().nullable();
const optStr = z.union([z.string(), z.number().transform(String)]).optional().nullable();

export const UserResp = z.object({
  userVid: optStr,
  name: optStr,
  avatar: optStr,
  signature: optStr,
});

export const BookInfoResp = z.object({
  bookId: optStr,
  title: z.string().optional().nullable(),
  author: optStr,
  translator: optStr,
  cover: optStr,
  intro: optStr,
  readerLink: optStr,
  deepLink: optStr,
  publisher: optStr,
  newRating: optNum,
  wordCount: optNum,
});

export const Chapter = z.object({
  chapterUid: num,
  chapterIdx: optNum,
  title: z.string().optional().nullable(),
  wordCount: optNum,
  level: optNum,
});
export type ChapterT = z.infer<typeof Chapter>;

export const ChapterInfoResp = z.object({
  synckey: optNum,
  chapters: z.array(Chapter).optional().default([]),
});

export const ProgressResp = z.object({
  book: z.object({
    chapterUid: optNum,
    chapterOffset: optNum,
    progress: optNum,
    updateTime: optNum,
    readingTime: optNum,
    recordReadingTime: optNum,
    finishTime: optNum,
    isStartReading: z.union([z.number(), z.boolean()]).optional().nullable(),
  }).optional().nullable(),
});

export const ReadInfoResp = z.object({
  readingBookDate: optNum,
  finishedDate: optNum,
  readingTime: optNum,
  showDetail: optNum,
  readDetail: z.object({
    totalReadingTime: optNum,
    totalReadDay: optNum,
    data: z.array(z.object({ readDate: num, readTime: num })).optional().nullable(),
  }).optional().nullable(),
  reviewCount: optNum,
  underlineCount: optNum,
  markCount: optNum,
});

export const BookmarkListResp = z.object({
  updated: z.array(z.object({
    bookmarkId: z.union([z.string(), z.number().transform(String)]),
    chapterUid: optNum,
    markText: z.string().optional().nullable(),
    range: optStr,
    createTime: num,
  })).optional().default([]),
  chapters: z.array(z.object({ chapterUid: num, chapterIdx: optNum, title: z.string().optional().nullable() })).optional().default([]),
});

export const ReviewListResp = z.object({
  reviews: z.array(z.object({
    review: z.object({
      reviewId: z.union([z.string(), z.number().transform(String)]),
      content: z.string().optional().nullable(),
      abstract: z.string().optional().nullable(),
      range: optStr,
      chapterUid: optNum,
      chapterName: z.string().optional().nullable(),
      createTime: num,
      star: optNum,
    }),
  })).optional().default([]),
  hasMore: optNum,
  synckey: optNum,
});

export const SearchResp = z.object({
  hasMore: optNum,
  results: z.array(z.object({
    title: z.string().optional().nullable(),
    books: z.array(z.object({
      searchIdx: optNum,
      bookInfo: z.object({
        bookId: z.union([z.string(), z.number().transform(String)]),
        title: z.string().optional().nullable(),
        author: optStr,
        cover: optStr,
        intro: optStr,
        publisher: optStr,
        translator: optStr,
        soldout: optNum,
      }),
      newRating: optNum,
      readingCount: optNum,
    })).optional().nullable(),
  })).optional().default([]),
});

export const ShelfSyncResp = z.object({
  books: z.array(z.object({
    bookId: z.union([z.string(), z.number().transform(String)]),
    title: z.string().optional().nullable(),
    author: optStr,
    cover: optStr,
    category: optStr,
    readUpdateTime: optNum,
    finishReading: optNum,
    isTop: optNum,
    secret: optNum,
    readerLink: optStr,
    deepLink: optStr,
  })).optional().default([]),
});
