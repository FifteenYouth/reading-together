import { createApp } from "./app.ts";

const app = createApp();

app.server.listen(app.config.port, app.config.host, () => {
  console.log(
    `[dengye-server] listening on http://${app.config.host}:${app.config.port} (dataDir=${app.config.dataDir})`
  );
});

const shutdown = async (signal: string) => {
  console.log(`[dengye-server] received ${signal}, shutting down cleanly...`);
  await app.close();
  process.exit(0);
};

process.on("SIGINT", () => void shutdown("SIGINT"));
process.on("SIGTERM", () => void shutdown("SIGTERM"));
