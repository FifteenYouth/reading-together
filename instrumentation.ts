export async function register() {
  if (process.env.NEXT_RUNTIME === "nodejs" && process.env.DISABLE_CRON !== "true") {
    const { startCron } = await import("./lib/sync/cron");
    startCron();
  }
}
