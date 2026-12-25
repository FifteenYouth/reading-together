import { NextResponse, type NextRequest } from "next/server";
import { z } from "zod";
import { sql } from "drizzle-orm";
import { db } from "@/lib/db";
import { users } from "@/lib/db/schema";
import { hashPassword } from "@/lib/auth/password";
import { createSession } from "@/lib/auth/session";
import { jsonError } from "@/lib/api";
import { nowIso } from "@/lib/time";
import { LAMP_COLORS, resolveColorHex } from "@/lib/colors";

const Body = z.object({
  username: z.string().trim().min(2, "账号至少 2 个字符").max(32, "账号最长 32 个字符").regex(/^[a-zA-Z0-9_-]+$/, "账号只能包含字母、数字、下划线或短横线"),
  displayName: z.string().trim().min(1, "请填写昵称").max(20, "昵称最长 20 个字"),
  initial: z.string().trim().max(2).optional(),
  password: z.string().min(6, "密码至少 6 位").max(200),
  color: z.string().optional(),
  remember: z.boolean().optional().default(true),
});

export async function POST(req: NextRequest) {
  let body: z.infer<typeof Body>;
  try {
    const raw = await req.json();
    const r = Body.safeParse(raw);
    if (!r.success) return jsonError(400, "invalid", r.error.issues[0]?.message || "填写的信息不完整");
    body = r.data;
  } catch {
    return jsonError(400, "bad_json", "内容格式不对");
  }

  const all = db.select().from(users).all();
  const maxUsers = Number(process.env.MAX_USERS || 0);
  if (maxUsers > 0 && all.length >= maxUsers) {
    return jsonError(403, "closed", "这座书房已住满，暂不开放新账号注册");
  }

  const lower = body.username.toLowerCase();
  const dup = db.select().from(users).where(sql`lower(${users.username}) = ${lower}`).get();
  if (dup) return jsonError(409, "exists", "这个账号已经有人用了");

  const takenMaple = all.some((u) => u.color === "maple");
  const pickedPreset = LAMP_COLORS.find((c) => c.id === body.color || c.hex.toLowerCase() === (body.color || "").toLowerCase());
  const color: "maple" | "lamp" = pickedPreset?.id === "lamp" ? "lamp" : pickedPreset?.id === "maple" ? "maple" : (takenMaple ? "lamp" : "maple");
  const accentColor = pickedPreset ? pickedPreset.hex : resolveColorHex(color);
  const initial = body.initial?.trim() || [...body.displayName][0] || "读";
  const passwordHash = await hashPassword(body.password);

  const created = db.insert(users).values({
    username: lower,
    passwordHash,
    displayName: body.displayName,
    initial,
    color,
    accentColor,
    motto: pickedPreset ? `${pickedPreset.label}那一盏` : (color === "maple" ? "红枫那一盏" : "河对岸那一盏"),
    createdAt: nowIso(),
  }).returning().get();

  await createSession(created.id, body.remember);
  return NextResponse.json({
    ok: true,
    user: { id: created.id, username: created.username, displayName: created.displayName },
  });
}
