import http from "node:http";
import type { DatabaseSync } from "node:sqlite";
import { loadConfig } from "./config.ts";
import type { ConfigOverrides, ServerConfig } from "./config.ts";
import { openDatabase } from "./db.ts";
import { HttpError, authenticateRequest, sendEmpty, sendJson } from "./http.ts";
import type { RouteContext } from "./http.ts";
import { handleGetMe, handleLogin, handleLogout, handleRegister } from "./routes/auth.ts";
import {
  handleChangePassword,
  handleDeleteAvatar,
  handleDeleteWeReadConfig,
  handleGetAvatar,
  handleGetWeReadConfig,
  handleSaveWeReadConfig,
  handleUpdateProfile,
  handleUploadAvatar,
} from "./routes/profile.ts";
import {
  handleGetInviteCode,
  handleListMembers,
  handleUpdateInviteCode,
  handleUpdateMemberRole,
  handleDeleteMember,
} from "./routes/members.ts";
import {
  handleCreateBook,
  handleDeleteBook,
  handleDownloadBookFile,
  handleGetBookCover,
  handleGetBookDetail,
  handleListBooks,
  handleUpdateBook,
} from "./routes/books.ts";
import { handleListBookReviews, handleCreateBookReview, handleUpdateBookReview, handleDeleteBookReview } from "./routes/reviews.ts";
import {
  handleCreateBookmark,
  handleDeleteAnnotation,
  handleDeleteBookmark,
  handleGetBookReadingStats,
  handleGetProfileStats,
  handleListAnnotations,
  handleListBookmarks,
  handleRecordReadingStats,
  handleUpdateProgress,
  handleUpdateShelf,
  handleUpsertAnnotations,
} from "./routes/reading.ts";
import {
  handleCreateCoRead,
  handleCreateCoReadRound,
  handleCreateReply,
  handleDeleteCoRead,
  handleDeleteReply,
  handleFinishCoReadRound,
  handleJoinCoReadRound,
  handleLeaveCoReadRound,
  handleListCoRead,
  handleListCoReadRounds,
} from "./routes/coread.ts";

interface RouteEntry {
  method: string;
  regex: RegExp;
  keys: string[];
  handler: (ctx: RouteContext) => Promise<void> | void;
}

function compileRoute(
  method: string,
  pattern: string,
  handler: (ctx: RouteContext) => Promise<void> | void
): RouteEntry {
  const keys: string[] = [];
  const escaped = pattern
    .split("/")
    .map((seg) => {
      if (seg.startsWith(":")) {
        keys.push(seg.slice(1));
        return "([^/]+)";
      }
      return seg.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
    })
    .join("/");
  return { method, regex: new RegExp(`^${escaped}$`), keys, handler };
}

import { getConversation, sendMessage, setBlock } from "./routes/friends.ts";

function buildRoutes(): RouteEntry[] {
  return [
    compileRoute("GET", "/api/health", (ctx) => {
      const usersRow = ctx.db.prepare("SELECT COUNT(*) AS cnt FROM users").get() as { cnt: number };
      const booksRow = ctx.db.prepare("SELECT COUNT(*) AS cnt FROM books").get() as { cnt: number };
      sendJson(
        ctx.res,
        200,
        {
          ok: true,
          service: "dengye-server",
          version: "1.0.0",
          time: new Date().toISOString(),
          usersCount: usersRow.cnt,
          booksCount: booksRow.cnt,
        },
        ctx.config
      );
    }),

    // Auth
    compileRoute("POST", "/api/auth/register", handleRegister),
    compileRoute("POST", "/api/auth/login", handleLogin),
    compileRoute("POST", "/api/auth/logout", handleLogout),
    compileRoute("GET", "/api/auth/me", handleGetMe),

    // Profile, Avatar, Settings & WeRead Key Vault
    compileRoute("PATCH", "/api/me/profile", handleUpdateProfile),
    compileRoute("PUT", "/api/me/password", handleChangePassword),
    compileRoute("POST", "/api/me/avatar", handleUploadAvatar),
    compileRoute("DELETE", "/api/me/avatar", handleDeleteAvatar),
    compileRoute("GET", "/api/avatars/:filename", handleGetAvatar),
    compileRoute("GET", "/api/me/weread", handleGetWeReadConfig),
    compileRoute("DELETE", "/api/members/:id", handleDeleteMember),
    compileRoute("GET", "/api/friends/:id/messages", getConversation),
    compileRoute("POST", "/api/friends/:id/messages", sendMessage),
    compileRoute("PUT", "/api/friends/:id/block", setBlock),
    compileRoute("PUT", "/api/me/weread", handleSaveWeReadConfig),
    compileRoute("DELETE", "/api/me/weread", handleDeleteWeReadConfig),

    // Members & Admin Invite
    compileRoute("GET", "/api/members", handleListMembers),
    compileRoute("PATCH", "/api/members/:id/role", handleUpdateMemberRole),
    compileRoute("GET", "/api/admin/invite", handleGetInviteCode),
    compileRoute("PUT", "/api/admin/invite", handleUpdateInviteCode),

    // Shared Library
    compileRoute("GET", "/api/books", handleListBooks),
    compileRoute("POST", "/api/books", handleCreateBook),
    compileRoute("GET", "/api/books/:id", handleGetBookDetail),
    compileRoute("PATCH", "/api/books/:id", handleUpdateBook),
    compileRoute("DELETE", "/api/books/:id", handleDeleteBook),
    compileRoute("GET", "/api/books/:id/file", handleDownloadBookFile),
    compileRoute("GET", "/api/books/:id/cover", handleGetBookCover),

    // Book-level short and long reviews; not chapter annotations or co-reading replies.
    compileRoute("GET", "/api/books/:id/reviews", handleListBookReviews),
    compileRoute("POST", "/api/books/:id/reviews", handleCreateBookReview),
    compileRoute("PUT", "/api/books/:id/reviews/:reviewId", handleUpdateBookReview),
    compileRoute("PATCH", "/api/books/:id/reviews/:reviewId", handleUpdateBookReview),
    compileRoute("DELETE", "/api/books/:id/reviews/:reviewId", handleDeleteBookReview),

    // Shelf, Progress, Annotations, Bookmarks & Dual-Source Reading Stats
    compileRoute("PUT", "/api/books/:id/shelf", handleUpdateShelf),
    compileRoute("PUT", "/api/books/:id/progress", handleUpdateProgress),
    compileRoute("GET", "/api/books/:id/annotations", handleListAnnotations),
    compileRoute("PUT", "/api/books/:id/annotations", handleUpsertAnnotations),
    compileRoute("DELETE", "/api/books/:id/annotations/:annId", handleDeleteAnnotation),
    compileRoute("GET", "/api/books/:id/bookmarks", handleListBookmarks),
    compileRoute("POST", "/api/books/:id/bookmarks", handleCreateBookmark),
    compileRoute("DELETE", "/api/books/:id/bookmarks/:bmId", handleDeleteBookmark),
    compileRoute("POST", "/api/stats/reading", handleRecordReadingStats),
    compileRoute("GET", "/api/books/:id/reading-stats", handleGetBookReadingStats),
    compileRoute("GET", "/api/stats/profile", handleGetProfileStats),

    // Multi-User Co-Reading & Replies
    compileRoute("GET", "/api/coread/rounds", handleListCoReadRounds),
    compileRoute("POST", "/api/books/:id/rounds", handleCreateCoReadRound),
    compileRoute("POST", "/api/rounds/:roundId/join", handleJoinCoReadRound),
    compileRoute("POST", "/api/rounds/:roundId/leave", handleLeaveCoReadRound),
    compileRoute("POST", "/api/rounds/:roundId/finish", handleFinishCoReadRound),
    compileRoute("GET", "/api/books/:id/coread", handleListCoRead),
    compileRoute("POST", "/api/books/:id/coread", handleCreateCoRead),
    compileRoute("DELETE", "/api/books/:id/coread/:crId", handleDeleteCoRead),
    compileRoute("POST", "/api/coread/:crId/replies", handleCreateReply),
    compileRoute("DELETE", "/api/coread/replies/:replyId", handleDeleteReply),
  ];
}

export interface RunningApp {
  server: http.Server;
  db: DatabaseSync;
  config: ServerConfig;
  close: () => Promise<void>;
}

export function createApp(overrides: ConfigOverrides = {}): RunningApp {
  const config = loadConfig(overrides);
  const db = openDatabase(config.dbPath);
  const routes = buildRoutes();

  const server = http.createServer(async (req, res) => {
    if (req.method === "OPTIONS") {
      sendEmpty(res, 204, config);
      return;
    }

    const rawUrl = req.url ?? "/";
    const url = new URL(rawUrl, `http://${req.headers.host ?? "localhost"}`);
    const pathname = url.pathname.replace(/\/+$/, "") || "/";
    const method = (req.method ?? "GET").toUpperCase();

    try {
      for (const route of routes) {
        if (route.method !== method) continue;
        const match = route.regex.exec(pathname);
        if (!match) continue;
        const params: Record<string, string> = {};
        for (let i = 0; i < route.keys.length; i++) {
          params[route.keys[i]] = decodeURIComponent(match[i + 1]);
        }
        const auth = authenticateRequest(req, db);
        await route.handler({ req, res, url, db, config, auth, params });
        return;
      }
      sendJson(res, 404, { error: "not_found", message: `未找到接口：${method} ${pathname}` }, config);
    } catch (err) {
      if (res.headersSent) {
        res.end();
        return;
      }
      if (err instanceof HttpError) {
        sendJson(res, err.status, { error: err.code, message: err.message }, config);
        return;
      }
      console.error("[dengye-server] unhandled error:", err);
      sendJson(res, 500, { error: "internal_error", message: "服务器内部错误，请稍后重试" }, config);
    }
  });

  const close = () =>
    new Promise<void>((resolve) => {
      server.close(() => {
        try {
          db.exec("PRAGMA wal_checkpoint(TRUNCATE);");
          db.close();
        } catch {
          // ignore close errors
        }
        resolve();
      });
    });

  return { server, db, config, close };
}
