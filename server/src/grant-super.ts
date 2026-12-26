import { existsSync } from "node:fs";
import { resolve } from "node:path";
import { openDatabase } from "./db.ts";

const username = process.argv[2]?.trim();
if (!username) throw new Error("用法 node src/grant-super.ts 登录账号");
const dbPath = resolve(process.env.DATA_DIR ?? "./data", "db", "dengye.db");
if (!existsSync(dbPath)) throw new Error("找不到现有数据库，请检查 DATA_DIR");
const db = openDatabase(dbPath);
try {
  const result = db.prepare("UPDATE users SET is_admin=2, updated_at=? WHERE username=?").run(Date.now(), username);
  if (!result.changes) throw new Error("账号不存在，请检查登录账号与数据目录");
  console.log("已授予超级管理员权限，请重新登录");
} finally {
  db.close();
}
