import { ApiError, authed } from "@/lib/api";
import { activeRound, cooldownLeft, isRoundSyncing, syncRound } from "@/lib/sync/SyncService";

/** 手动同步：同步两个人的数据；全站冷却 5 分钟 */
export const POST = authed(async () => {
  const r = activeRound();
  if (!r) throw new ApiError(400, "no_round", "现在没有进行中的轮次");
  if (isRoundSyncing(r.id)) return { started: false, running: true };
  const left = cooldownLeft();
  if (left > 0) throw new ApiError(429, "cooldown", `同步太频繁了，${Math.ceil(left / 60)} 分钟后再试`);
  void syncRound(r.id, "manual").catch(() => {});
  return { started: true, running: true };
});
