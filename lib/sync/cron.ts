import "server-only";
import cron from "node-cron";
import { log } from "@/lib/logger";
import { activeRound, syncRound } from "./SyncService";
import { TZ } from "@/lib/time";

const g = globalThis as unknown as { __rtCron?: boolean };

/** 定时同步：每天 04:00 / 12:00 / 18:00 / 22:30（可由 SYNC_CRON 覆盖，分号分隔） */
export function startCron() {
  if (g.__rtCron) return;
  g.__rtCron = true;
  const exprs = (process.env.SYNC_CRON || "0 4,12,18 * * *;30 22 * * *").split(";").map((s) => s.trim().replace(/^"|"$/g, "")).filter(Boolean);
  for (const expr of exprs) {
    if (!cron.validate(expr)) { log.warn("invalid SYNC_CRON entry", { expr }); continue; }
    cron.schedule(expr, async () => {
      const r = activeRound();
      if (!r) return;
      log.info("cron sync", { round: r.seq });
      try { await syncRound(r.id, "cron"); } catch (e) { log.error("cron sync crashed", { msg: String(e) }); }
    }, { timezone: TZ });
  }
  log.info("sync cron scheduled", { exprs, tz: TZ });
}
