import argon2 from "argon2";
import { normalizeIdentifier, normalizePhone, normalizeUsername, validatePassword } from "./validation.js";
import { createAccessToken, hashRefreshToken, newRefreshToken, verifyAccessToken } from "./tokens.js";

function publicUser(row) {
  return { id: row.id, phone: row.phone, username: row.username, createdAt: row.created_at };
}

function refreshExpiry(days) {
  return new Date(Date.now() + days * 24 * 60 * 60 * 1000);
}

export async function registerAuthRoutes(app, { pool, config }) {
  app.post("/v1/auth/register", { config: { rateLimit: { max: 5, timeWindow: "15 minutes" } } }, async (request, reply) => {
    let phone, username, password;
    try {
      phone = normalizePhone(request.body?.phone);
      username = normalizeUsername(request.body?.username);
      password = validatePassword(request.body?.password);
    } catch (error) {
      return reply.code(400).send({ error: "VALIDATION_ERROR", message: error.message });
    }

    const passwordHash = await argon2.hash(password, { type: argon2.argon2id, memoryCost: 19456, timeCost: 2, parallelism: 1 });
    const client = await pool.connect();
    try {
      await client.query("BEGIN");
      const inserted = await client.query(
        "INSERT INTO users(phone, username, username_normalized, password_hash) VALUES($1,$2,$3,$4) RETURNING id, phone, username, created_at",
        [phone, username, username, passwordHash]
      );
      const user = inserted.rows[0];
      const refreshToken = newRefreshToken();
      await client.query(
        "INSERT INTO auth_sessions(user_id, refresh_token_hash, expires_at) VALUES($1,$2,$3)",
        [user.id, hashRefreshToken(refreshToken), refreshExpiry(config.refreshDays)]
      );
      await client.query("COMMIT");
      const accessToken = await createAccessToken(user, config);
      return reply.code(201).send({
        user: publicUser(user),
        accessToken,
        refreshToken,
        tokenType: "Bearer",
        expiresIn: config.accessTtl
      });
    } catch (error) {
      await client.query("ROLLBACK");
      if (error.code === "23505") return reply.code(409).send({ error: "ACCOUNT_EXISTS", message: "این شماره تلفن یا نام کاربری قبلاً ثبت شده است." });
      request.log.error(error);
      return reply.code(500).send({ error: "INTERNAL_ERROR", message: "خطای داخلی سرور." });
    } finally {
      client.release();
    }
  });

  app.post("/v1/auth/login", { config: { rateLimit: { max: 10, timeWindow: "15 minutes" } } }, async (request, reply) => {
    let identifier, password;
    try {
      identifier = normalizeIdentifier(request.body?.identifier);
      password = validatePassword(request.body?.password);
    } catch (error) {
      return reply.code(400).send({ error: "VALIDATION_ERROR", message: error.message });
    }
    const column = identifier.kind === "phone" ? "phone" : "username_normalized";
    const result = await pool.query(
      `SELECT id, phone, username, password_hash, created_at FROM users WHERE ${column} = $1 LIMIT 1`,
      [identifier.value]
    );
    const user = result.rows[0];
    const valid = user ? await argon2.verify(user.password_hash, password) : false;
    if (!valid) return reply.code(401).send({ error: "INVALID_CREDENTIALS", message: "شماره/نام کاربری یا رمز عبور اشتباه است." });

    const refreshToken = newRefreshToken();
    await pool.query(
      "INSERT INTO auth_sessions(user_id, refresh_token_hash, expires_at) VALUES($1,$2,$3)",
      [user.id, hashRefreshToken(refreshToken), refreshExpiry(config.refreshDays)]
    );
    return reply.send({
      user: publicUser(user),
      accessToken: await createAccessToken(user, config),
      refreshToken,
      tokenType: "Bearer",
      expiresIn: config.accessTtl
    });
  });

  app.post("/v1/auth/refresh", { config: { rateLimit: { max: 20, timeWindow: "15 minutes" } } }, async (request, reply) => {
    const oldToken = request.body?.refreshToken;
    if (typeof oldToken !== "string" || oldToken.length < 40) {
      return reply.code(400).send({ error: "INVALID_REFRESH_TOKEN", message: "توکن تمدید معتبر نیست." });
    }
    const client = await pool.connect();
    try {
      await client.query("BEGIN");
      const found = await client.query(
        "SELECT s.id AS session_id, s.user_id, u.id, u.phone, u.username, u.created_at FROM auth_sessions s JOIN users u ON u.id=s.user_id WHERE s.refresh_token_hash=$1 AND s.revoked_at IS NULL AND s.expires_at > NOW() FOR UPDATE",
        [hashRefreshToken(oldToken)]
      );
      const row = found.rows[0];
      if (!row) {
        await client.query("ROLLBACK");
        return reply.code(401).send({ error: "INVALID_REFRESH_TOKEN", message: "نشست منقضی یا لغو شده است." });
      }
      const nextToken = newRefreshToken();
      await client.query("UPDATE auth_sessions SET revoked_at=NOW() WHERE id=$1", [row.session_id]);
      await client.query(
        "INSERT INTO auth_sessions(user_id, refresh_token_hash, expires_at) VALUES($1,$2,$3)",
        [row.user_id, hashRefreshToken(nextToken), refreshExpiry(config.refreshDays)]
      );
      await client.query("COMMIT");
      return reply.send({
        user: publicUser(row),
        accessToken: await createAccessToken(row, config),
        refreshToken: nextToken,
        tokenType: "Bearer",
        expiresIn: config.accessTtl
      });
    } catch (error) {
      await client.query("ROLLBACK");
      request.log.error(error);
      return reply.code(500).send({ error: "INTERNAL_ERROR", message: "خطای داخلی سرور." });
    } finally {
      client.release();
    }
  });

  app.post("/v1/auth/logout", async (request, reply) => {
    const token = request.body?.refreshToken;
    if (typeof token === "string") {
      await pool.query("UPDATE auth_sessions SET revoked_at=NOW() WHERE refresh_token_hash=$1 AND revoked_at IS NULL", [hashRefreshToken(token)]);
    }
    return reply.code(204).send();
  });

  app.get("/v1/auth/me", async (request, reply) => {
    const header = request.headers.authorization || "";
    const token = header.startsWith("Bearer ") ? header.slice(7) : "";
    if (!token) return reply.code(401).send({ error: "UNAUTHORIZED", message: "ابتدا وارد حساب شو." });
    try {
      const payload = await verifyAccessToken(token, config);
      const result = await pool.query("SELECT id, phone, username, created_at FROM users WHERE id=$1", [payload.sub]);
      if (!result.rows[0]) return reply.code(401).send({ error: "UNAUTHORIZED", message: "حساب پیدا نشد." });
      return reply.send({ user: publicUser(result.rows[0]) });
    } catch {
      return reply.code(401).send({ error: "UNAUTHORIZED", message: "نشست معتبر نیست یا منقضی شده است." });
    }
  });
}
