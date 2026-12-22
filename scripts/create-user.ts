import { eq } from "drizzle-orm";
import { db } from "../lib/db";
import { users } from "../lib/db/schema";
import { hashPassword } from "../lib/auth/password";
import { nowIso } from "../lib/time";

/** 用法：npm run user:create -- <username> <password> [displayName] [initial] [maple|lamp] */
async function main() {
  const [username, password, displayName, initial, color] = process.argv.slice(2);
  if (!username || !password) {
    console.error("Usage: npm run user:create -- <username> <password> [displayName] [initial] [maple|lamp]");
    process.exit(1);
  }
  const passwordHash = await hashPassword(password);
  const existing = db.select().from(users).where(eq(users.username, username)).get();
  if (existing) {
    db.update(users).set({ passwordHash, failedLogins: 0, lockedUntil: null }).where(eq(users.id, existing.id)).run();
    console.log(`Updated password for ${username}`);
    return;
  }
  db.insert(users).values({
    username, passwordHash,
    displayName: displayName || username,
    initial: initial || [...username][0] || "读",
    color: color === "lamp" ? "lamp" : "maple",
    createdAt: nowIso(),
  }).run();
  console.log(`Created user ${username}`);
}

main().catch((e) => { console.error(e); process.exit(1); });
