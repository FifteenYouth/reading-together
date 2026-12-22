import fs from "node:fs/promises";
import path from "node:path";
import crypto from "node:crypto";
import { eq } from "drizzle-orm";
import { db } from "@/lib/db";
import { users } from "@/lib/db/schema";
import { ApiError, authed } from "@/lib/api";

const ALLOWED: Record<string, string> = {
  "image/jpeg": "jpg",
  "image/png": "png",
  "image/webp": "webp",
  "image/gif": "gif",
};
const MAX_BYTES = 4 * 1024 * 1024;
const AVATAR_DIR = path.join(process.cwd(), "data", "uploads", "avatars");

export const POST = authed(async ({ req, user }) => {
  const form = await req.formData().catch(() => null);
  if (!form) throw new ApiError(400, "bad_form", "请选择一张图片");
  const file = form.get("file");
  if (!(file instanceof File)) throw new ApiError(400, "no_file", "请选择一张图片");
  const ext = ALLOWED[file.type];
  if (!ext) throw new ApiError(400, "bad_type", "仅支持 JPG、PNG、WebP 或 GIF 图片");
  if (file.size === 0 || file.size > MAX_BYTES) throw new ApiError(400, "bad_size", "图片大小不能超过 4 MB");

  await fs.mkdir(AVATAR_DIR, { recursive: true });
  const name = `u${user.id}-${crypto.randomBytes(6).toString("hex")}.${ext}`;
  const full = path.join(AVATAR_DIR, name);
  const buf = Buffer.from(await file.arrayBuffer());
  await fs.writeFile(full, buf);

  // 删除旧头像文件（如果是本地上传的）
  if (user.avatarUrl?.startsWith("/api/avatars/")) {
    const oldName = path.basename(user.avatarUrl);
    await fs.unlink(path.join(AVATAR_DIR, oldName)).catch(() => {});
  }

  const avatarUrl = `/api/avatars/${name}`;
  db.update(users).set({ avatarUrl }).where(eq(users.id, user.id)).run();
  return { avatarUrl };
});
