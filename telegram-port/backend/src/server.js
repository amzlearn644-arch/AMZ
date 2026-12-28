import Fastify from "fastify";
import rateLimit from "@fastify/rate-limit";
import pg from "pg";
import { loadConfig } from "./config.js";
import { registerAuthRoutes } from "./auth-routes.js";
import { registerMessagingRoutes } from "./messaging-routes.js";

const config = loadConfig();
const pool = new pg.Pool({
  connectionString: config.databaseUrl,
  max: 10,
  ssl: process.env.PGSSLMODE === "require" ? { rejectUnauthorized: true } : undefined
});
const app = Fastify({ logger: true, bodyLimit: 16 * 1024 });

await app.register(rateLimit, { global: true, max: 100, timeWindow: "1 minute" });
app.get("/health", async () => ({ status: "ok", service: "rozhinagram-auth" }));
await registerAuthRoutes(app, { pool, config });
await registerMessagingRoutes(app, { pool, config });

app.addHook("onClose", async () => pool.end());
try {
  await app.listen({ host: config.host, port: config.port });
} catch (error) {
  app.log.error(error);
  await app.close();
  process.exit(1);
}

for (const signal of ["SIGINT", "SIGTERM"]) {
  process.on(signal, async () => {
    await app.close();
    process.exit(0);
  });
}
