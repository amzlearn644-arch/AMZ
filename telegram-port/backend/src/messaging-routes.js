import { verifyAccessToken } from "./tokens.js";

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
