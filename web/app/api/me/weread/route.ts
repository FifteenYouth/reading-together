import { z } from "zod";
import { eq } from "drizzle-orm";
import { db } from "@/lib/db";
import { wereadConnections, wereadHighlights, wereadThoughts } from "@/lib/db/schema";
import { ApiError, authed, parseBody } from "@/lib/api";
import { encryptSecret, hasEncryptionKey } from "@/lib/crypto/keyVault";
import { WereadClient } from "@/lib/weread/client";
import { WereadError, friendlyMessage } from "@/lib/weread/errors";
import { nowIso } from "@/lib/time";

const PutBody = z.object({
  apiKey: z.string().trim().min(8, "请粘贴完整的 API Key").max(200),
});

/** 连接微信读书：先调 /user 校验，再加密保存 */
export const PUT = authed(async ({ req, user }) => {
  if (!hasEncryptionKey()) {
    throw new ApiError(500, "no_enc_key", "服务器还没配置加密主密钥，请联系维护者");
  }
  const { apiKey } = await parseBody(req, PutBody);
  if (!apiKey.startsWith("wrk-")) {
    throw new ApiError(400, "bad_key", "API Key 应以 wrk- 开头，请在微信读书里重新复制");
  }
  const client = new WereadClient(apiKey);
  let info: { userVid?: string | null; name?: string | null; avatar?: string | null };
  try {
    info = await client.user();
  } catch (e) {
    const kind = e instanceof WereadError ? e.kind : "api";
    throw new ApiError(400, kind, kind === "auth" ? "这个 Key 没法通过验证，请确认是否复制完整或已重置" : friendlyMessage(kind));
  }
  const { ciphertext, iv, tag } = encryptSecret(apiKey);
  const now = nowIso();
  const vals = {
    mode: "server_key" as const,
    keyCiphertext: ciphertext,
    keyIv: iv,
    keyTag: tag,
    keyLast4: apiKey.slice(-4),
    wereadVid: info.userVid ?? null,
    wereadName: info.name ?? "微信读书用户",
    wereadAvatar: info.avatar ?? null,
    status: "active" as const,
    lastOkAt: now,
    lastErrorAt: null,
    lastError: null,
    connectedAt: now,
  };
  db.insert(wereadConnections)
    .values({ userId: user.id, ...vals })
    .onConflictDoUpdate({ target: wereadConnections.userId, set: vals })
    .run();
  return {
    connected: true,
    wereadName: vals.wereadName,
    keyLast4: vals.keyLast4,
    status: vals.status,
  };
});

/** 断开连接（删除加密 Key），可选同时删除已导入数据 */
export const DELETE = authed(async ({ req, user }) => {
  const deleteData = req.nextUrl.searchParams.get("deleteData") === "1";
  db.update(wereadConnections)
    .set({
      keyCiphertext: null,
      keyIv: null,
      keyTag: null,
      keyLast4: null,
      status: "disconnected",
    })
    .where(eq(wereadConnections.userId, user.id))
    .run();
  if (deleteData) {
    db.delete(wereadHighlights).where(eq(wereadHighlights.userId, user.id)).run();
    db.delete(wereadThoughts).where(eq(wereadThoughts.userId, user.id)).run();
  }
  return { ok: true, deletedData: deleteData };
});
