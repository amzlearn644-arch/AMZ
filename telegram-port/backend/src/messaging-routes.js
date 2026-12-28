import { verifyAccessToken } from "./tokens.js";

async function sendPushyMessage(pool, config, chatId, senderId, messageId, messageText) {
  if (!config.pushySecretApiKey) return;
  const recipients = await pool.query(
    `SELECT devices.device_token, sender.username AS sender_name
       FROM chat_members members
       JOIN push_devices devices ON devices.user_id=members.user_id
       JOIN users sender ON sender.id=$2
      WHERE members.chat_id=$1 AND members.user_id<>$2
        AND (devices.active_chat_id IS DISTINCT FROM $1 OR devices.last_active_at IS NULL OR devices.last_active_at <= NOW() - INTERVAL '10 seconds')`,
    [chatId, senderId]
  );
  if (recipients.rows.length === 0) return;
  const tokens = recipients.rows.map(row => row.device_token);
  const senderName = recipients.rows[0].sender_name;
  const endpoint = new URL("https://api.pushy.me/push");
  endpoint.searchParams.set("api_key", config.pushySecretApiKey);
  const response = await fetch(endpoint, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({
      to: tokens,
      data: { title: "Rozhinagram", senderName, message: String(messageText).slice(0, 1500), chatId, messageId },
      time_to_live: 86400,
      collapse_key: `chat_${chatId.slice(0, 20)}`
    })
  });
  if (!response.ok) {
    const details = await response.text().catch(() => "");
    throw new Error(`Pushy API returned HTTP ${response.status}: ${details.slice(0, 300)}`);
  }
}

async function authenticatedUser(request, reply, config, pool) {
  const header = request.headers.authorization || "";
  const token = header.startsWith("Bearer ") ? header.slice(7) : "";
  if (!token) {
    reply.code(401).send({ error: "UNAUTHORIZED", message: "ابتدا وارد حساب شو." });
    return null;
  }
  try {
    const payload = await verifyAccessToken(token, config);
    const result = await pool.query("SELECT id FROM users WHERE id=$1", [payload.sub]);
    if (!result.rows[0]) {
      reply.code(401).send({ error: "UNAUTHORIZED", message: "حساب پیدا نشد." });
      return null;
    }
    return result.rows[0].id;
  } catch {
    reply.code(401).send({ error: "UNAUTHORIZED", message: "نشست معتبر نیست یا منقضی شده است." });
    return null;
  }
}

export async function registerMessagingRoutes(app, { pool, config }) {
  app.get("/v1/push/status", async (request, reply) => {
    const userId = await authenticatedUser(request, reply, config, pool);
    if (!userId) return;
    return reply.send({ enabled: Boolean(config.pushySecretApiKey) });
  });

  app.post("/v1/push/devices", async (request, reply) => {
    const userId = await authenticatedUser(request, reply, config, pool);
    if (!userId) return;
    const token = typeof request.body?.token === "string" ? request.body.token.trim() : "";
    if (token.length < 10 || token.length > 256) return reply.code(400).send({ error: "INVALID_DEVICE_TOKEN", message: "توکن دستگاه معتبر نیست." });
    await pool.query(`INSERT INTO push_devices(device_token,user_id) VALUES($1,$2)
      ON CONFLICT(device_token) DO UPDATE SET user_id=EXCLUDED.user_id, active_chat_id=NULL,last_active_at=NULL,updated_at=NOW()`, [token,userId]);
    return reply.code(204).send();
  });
  app.delete("/v1/push/devices", async (request, reply) => {
    const userId = await authenticatedUser(request, reply, config, pool);
    if (!userId) return;
    const token = typeof request.body?.token === "string" ? request.body.token.trim() : "";
    if (!token) return reply.code(400).send({ error: "INVALID_DEVICE_TOKEN", message: "توکن دستگاه معتبر نیست." });
    await pool.query("DELETE FROM push_devices WHERE device_token=$1 AND user_id=$2", [token,userId]);
    return reply.code(204).send();
  });
  app.post("/v1/push/presence", async (request, reply) => {
    const userId = await authenticatedUser(request, reply, config, pool);
    if (!userId) return;
    const token = typeof request.body?.token === "string" ? request.body.token.trim() : "";
    const activeChatId = request.body?.activeChatId == null ? null : String(request.body.activeChatId);
    if (!token) return reply.code(400).send({ error: "INVALID_DEVICE_TOKEN", message: "توکن دستگاه معتبر نیست." });
    if (activeChatId) {
      const member = await pool.query("SELECT 1 FROM chat_members WHERE chat_id=$1 AND user_id=$2", [activeChatId,userId]);
      if (!member.rows[0]) return reply.code(404).send({ error: "CHAT_NOT_FOUND", message: "گفتگو پیدا نشد." });
    }
    const updated = await pool.query("UPDATE push_devices SET active_chat_id=$3,last_active_at=NOW(),updated_at=NOW() WHERE device_token=$1 AND user_id=$2 RETURNING device_token", [token,userId,activeChatId]);
    if (!updated.rows[0]) return reply.code(404).send({ error: "DEVICE_NOT_FOUND", message: "دستگاه ثبت‌شده پیدا نشد." });
    return reply.code(204).send();
  });
  app.get("/v1/contacts", async (request, reply) => {
    const userId = await authenticatedUser(request, reply, config, pool);
    if (!userId) return;
    const q = String(request.query?.q || "").trim().replace(/^@/, "").toLowerCase();
    if (q.length < 3) return reply.send({ contacts: [] });
    const result = await pool.query(
      "SELECT id, username, phone FROM users WHERE id <> $1 AND username_normalized LIKE $2 ORDER BY username_normalized LIMIT 30",
      [userId, `%${q.replace(/[\\%_]/g, "\\$&")}%`]
    );
    return reply.send({ contacts: result.rows.map(row => ({ id: row.id, username: row.username, phone: row.phone, displayName: row.username })) });
  });

  app.get("/v1/chats", async (request, reply) => {
    const userId = await authenticatedUser(request, reply, config, pool);
    if (!userId) return;
    const result = await pool.query(
      `SELECT c.id, other.id AS peer_id, other.username AS title,
        COALESCE(last.body, '') AS last_message,
        COALESCE(last.created_at, c.created_at) AS activity_at,
        (SELECT COUNT(*)::int FROM messages unread WHERE unread.chat_id=c.id AND unread.sender_id<>$1
          AND unread.created_at > COALESCE(mine.last_read_at, to_timestamp(0))) AS unread_count
       FROM chat_members mine
       JOIN chats c ON c.id=mine.chat_id
       JOIN chat_members theirs ON theirs.chat_id=c.id AND theirs.user_id<>$1
       JOIN users other ON other.id=theirs.user_id
       LEFT JOIN LATERAL (SELECT body, created_at FROM messages WHERE chat_id=c.id ORDER BY created_at DESC LIMIT 1) last ON TRUE
       WHERE mine.user_id=$1 ORDER BY activity_at DESC LIMIT 100`,
      [userId]
    );
    return reply.send({ chats: result.rows.map(row => ({
      id: row.id, title: row.title, peerId: row.peer_id, lastMessage: row.last_message,
      unreadCount: row.unread_count, isChannel: false, updatedAt: row.activity_at
    })) });
  });

  app.post("/v1/chats/direct", { config: { rateLimit: { max: 30, timeWindow: "1 minute" } } }, async (request, reply) => {
    const userId = await authenticatedUser(request, reply, config, pool);
    if (!userId) return;
    const peerId = request.body?.userId;
    if (typeof peerId !== "string" || peerId === userId) {
      return reply.code(400).send({ error: "INVALID_USER", message: "مخاطب معتبر نیست." });
    }
    const peer = await pool.query("SELECT id FROM users WHERE id=$1", [peerId]);
    if (!peer.rows[0]) return reply.code(404).send({ error: "USER_NOT_FOUND", message: "کاربر پیدا نشد." });
    const [low, high] = [userId, peerId].sort();
    const client = await pool.connect();
    try {
      await client.query("BEGIN");
      let found = await client.query("SELECT chat_id FROM direct_chat_pairs WHERE user_low=$1 AND user_high=$2 FOR UPDATE", [low, high]);
      let chatId = found.rows[0]?.chat_id;
      if (!chatId) {
        const created = await client.query("INSERT INTO chats(kind) VALUES('direct') RETURNING id");
        chatId = created.rows[0].id;
        await client.query("INSERT INTO direct_chat_pairs(chat_id,user_low,user_high) VALUES($1,$2,$3)", [chatId, low, high]);
        await client.query("INSERT INTO chat_members(chat_id,user_id) VALUES($1,$2),($1,$3)", [chatId, low, high]);
      }
      await client.query("COMMIT");
      return reply.code(200).send({ chatId });
    } catch (error) {
      await client.query("ROLLBACK");
      if (error.code === "23505") {
        const retry = await pool.query("SELECT chat_id FROM direct_chat_pairs WHERE user_low=$1 AND user_high=$2", [low, high]);
        if (retry.rows[0]) return reply.send({ chatId: retry.rows[0].chat_id });
      }
      request.log.error(error);
      return reply.code(500).send({ error: "INTERNAL_ERROR", message: "ساخت گفتگو ناموفق بود." });
    } finally { client.release(); }
  });

  app.get("/v1/chats/:chatId/messages", async (request, reply) => {
    const userId = await authenticatedUser(request, reply, config, pool);
    if (!userId) return;
    const limit = Math.min(100, Math.max(1, Number.parseInt(request.query?.limit || "50", 10) || 50));
    const member = await pool.query("SELECT 1 FROM chat_members WHERE chat_id=$1 AND user_id=$2", [request.params.chatId, userId]);
    if (!member.rows[0]) return reply.code(404).send({ error: "CHAT_NOT_FOUND", message: "گفتگو پیدا نشد." });
    const result = await pool.query(
      "SELECT id, chat_id, sender_id, body, created_at, reply_to_message_id FROM (SELECT * FROM messages WHERE chat_id=$1 ORDER BY created_at DESC LIMIT $2) recent ORDER BY created_at ASC",
      [request.params.chatId, limit]
    );
    return reply.send({ messages: result.rows.map(row => ({
      id: row.id, chatId: row.chat_id, senderId: row.sender_id, text: row.body,
      sentAtEpochMillis: new Date(row.created_at).getTime(), outgoing: row.sender_id === userId,
      replyToMessageId: row.reply_to_message_id
    })) });
  });

  app.post("/v1/chats/:chatId/messages", { config: { rateLimit: { max: 60, timeWindow: "1 minute" } } }, async (request, reply) => {
    const userId = await authenticatedUser(request, reply, config, pool);
    if (!userId) return;
    const body = typeof request.body?.text === "string" ? request.body.text.trim() : "";
    if (!body || body.length > 10000) return reply.code(400).send({ error: "INVALID_MESSAGE", message: "متن پیام باید بین ۱ تا ۱۰۰۰۰ نویسه باشد." });
    const member = await pool.query("SELECT 1 FROM chat_members WHERE chat_id=$1 AND user_id=$2", [request.params.chatId, userId]);
    if (!member.rows[0]) return reply.code(404).send({ error: "CHAT_NOT_FOUND", message: "گفتگو پیدا نشد." });
    const replyToMessageId = request.body?.replyToMessageId == null ? null : String(request.body.replyToMessageId);
    if (replyToMessageId) {
      const replied = await pool.query("SELECT 1 FROM messages WHERE id=$1 AND chat_id=$2", [replyToMessageId, request.params.chatId]);
      if (!replied.rows[0]) return reply.code(400).send({ error: "INVALID_REPLY", message: "پیام پاسخ‌داده‌شده در این گفتگو وجود ندارد." });
    }
    const result = await pool.query(
      "INSERT INTO messages(chat_id,sender_id,body,reply_to_message_id) VALUES($1,$2,$3,$4) RETURNING id,chat_id,sender_id,body,created_at,reply_to_message_id",
      [request.params.chatId, userId, body, replyToMessageId]
    );
    const row = result.rows[0];
    void sendPushyMessage(pool, config, row.chat_id, userId, row.id, row.body)
      .catch(error => request.log.warn({ err: error }, "Pushy notification delivery failed"));
    return reply.code(201).send({ message: {
      id: row.id, chatId: row.chat_id, senderId: row.sender_id, text: row.body,
      sentAtEpochMillis: new Date(row.created_at).getTime(), outgoing: true,
      replyToMessageId: row.reply_to_message_id
    } });
  });

  app.post("/v1/chats/:chatId/read", async (request, reply) => {
    const userId = await authenticatedUser(request, reply, config, pool);
    if (!userId) return;
    const result = await pool.query(
      "UPDATE chat_members SET last_read_at=NOW() WHERE chat_id=$1 AND user_id=$2 RETURNING chat_id",
      [request.params.chatId, userId]
    );
    if (!result.rows[0]) return reply.code(404).send({ error: "CHAT_NOT_FOUND", message: "گفتگو پیدا نشد." });
    return reply.code(204).send();
  });
}
