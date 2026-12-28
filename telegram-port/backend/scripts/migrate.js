import pg from "pg";
import { readFile } from "node:fs/promises";
import { resolve } from "node:path";
import { loadConfig } from "../src/config.js";

const config = loadConfig();
const pool = new pg.Pool({ connectionString: config.databaseUrl });
try {
  for (const name of ["001_auth.sql", "002_messaging.sql", "003_message_replies.sql", "004_push_devices.sql", "005_groups_channels_receipts.sql", "006_channel_invites.sql"]) {
    const sql = await readFile(resolve("migrations", name), "utf8");
    await pool.query(sql);
    console.log(`Applied migration: ${name}`);
  }
} finally {
  await pool.end();
}
