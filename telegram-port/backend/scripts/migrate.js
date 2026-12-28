import pg from "pg";
import { readFile } from "node:fs/promises";
import { resolve } from "node:path";
import { pathToFileURL } from "node:url";
import { loadConfig } from "../src/config.js";

const config = loadConfig();
const pool = new pg.Pool({ connectionString: config.databaseUrl });
try {
  const sql = await readFile(resolve("migrations/001_auth.sql"), "utf8");
  await pool.query(sql);
  console.log("Auth schema migration applied.");
} finally {
  await pool.end();
}
