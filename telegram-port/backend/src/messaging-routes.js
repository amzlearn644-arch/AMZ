import { verifyAccessToken } from "./tokens.js";
import { randomBytes } from "node:crypto";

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
  const endpoint = new URL("https://api.pushy.me/push");
  endpoint.searchParams.set("api_key", config.pushySecretApiKey);
  const response = await fetch(endpoint, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({
      to: recipients.rows.map(row => row.device_token),
      data: { title: "Rozhinagram", senderName: recipients.rows[0].sender_name,
        message: String(messageText).slice(0, 1500), chatId, messageId },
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

async function requireMembership(pool, chatId, userId) {
  const result = await pool.query(
    "SELECT role FROM chat_members WHERE chat_id=$1 AND user_id=$2",
    [chatId, userId]
  );
  return result.rows[0] || null;
}

function publicMessage(row, userId) {
  return {
    id: row.id, chatId: row.chat_id, senderId: row.sender_id,
    text: row.deleted_at ? "" : row.body,
    sentAtEpochMillis: new Date(row.created_at).getTime(),
    outgoing: row.sender_id === userId,
    replyToMessageId: row.reply_to_message_id,
    edited: Boolean(row.edited_at),
    deleted: Boolean(row.deleted_at),
    deliveryStatus: row.sender_id !== userId ? "received" :
      (row.all_read ? "read" : row.any_delivered ? "delivered" : "sent")
  };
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
    if (activeChatId && !(await requireMembership(pool, activeChatId, userId))) {
      return reply.code(404).send({ error: "CHAT_NOT_FOUND", message: "گفتگو پیدا نشد." });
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

  app.get("/v1/discover", async (request, reply) => {
    const userId = await authenticatedUser(request, reply, config, pool);
    if (!userId) return;
    const q = String(request.query?.q || "").trim().replace(/^@/, "").toLowerCase();
    if (q.length < 2) return reply.send({ chats: [] });
    const result = await pool.query(
      `SELECT c.id,c.title,c.description,c.public_username,
        EXISTS(SELECT 1 FROM chat_members mine WHERE mine.chat_id=c.id AND mine.user_id=$1) AS joined,
        EXISTS(SELECT 1 FROM chat_members manager WHERE manager.chat_id=c.id AND manager.user_id=$1 AND manager.role IN ('owner','admin')) AS can_post,
        EXISTS(SELECT 1 FROM chat_members owner WHERE owner.chat_id=c.id AND owner.user_id=$1 AND owner.role='owner') AS is_owner,
        (SELECT COUNT(*)::int FROM chat_members members WHERE members.chat_id=c.id) AS member_count
       FROM chats c WHERE c.kind='channel' AND c.is_public=TRUE
        AND (LOWER(c.title) LIKE $2 OR LOWER(COALESCE(c.public_username,'')) LIKE $2)
       ORDER BY c.title LIMIT 30`,
      [userId, `%${q}%`]
    );
    return reply.send({ chats: result.rows.map(row => ({
      id: row.id, title: row.title, description: row.description || "",
      username: row.public_username, joined: row.joined, memberCount: row.member_count,
      isChannel: true, isPublic: true, canPost: row.can_post, isOwner: row.is_owner
    })) });
  });

  app.get("/v1/chats", async (request, reply) => {
    const userId = await authenticatedUser(request, reply, config, pool);
    if (!userId) return;
    const result = await pool.query(
      `SELECT c.id,c.kind,c.title,c.public_username,mine.role,
        CASE WHEN c.kind='direct' THEN other.username ELSE c.title END AS display_title,
        COALESCE(last.body,'') AS last_message,
        COALESCE(last.deleted_at IS NOT NULL,FALSE) AS last_deleted,
        COALESCE(last.created_at,c.created_at) AS activity_at,
        (SELECT COUNT(*)::int FROM messages unread WHERE unread.chat_id=c.id AND unread.sender_id<>$1
          AND unread.deleted_at IS NULL AND unread.created_at>COALESCE(mine.last_read_at,to_timestamp(0))) AS unread_count
       FROM chat_members mine JOIN chats c ON c.id=mine.chat_id
       LEFT JOIN chat_members theirs ON theirs.chat_id=c.id AND theirs.user_id<>$1
       LEFT JOIN users other ON other.id=theirs.user_id
       LEFT JOIN LATERAL (SELECT body,deleted_at,created_at FROM messages WHERE chat_id=c.id ORDER BY created_at DESC LIMIT 1) last ON TRUE
       WHERE mine.user_id=$1 ORDER BY activity_at DESC LIMIT 100`,
      [userId]
    );
    return reply.send({ chats: result.rows.map(row => ({
      id: row.id, title: row.display_title || "گفتگو",
      lastMessage: row.last_deleted ? "پیام حذف شد" : row.last_message,
      unreadCount: row.unread_count, isChannel: row.kind === "channel",
      isGroup: row.kind === "group", username: row.public_username,
      isJoined: true, canPost: row.kind === "direct" || ["owner","admin"].includes(row.role), isOwner: row.role === "owner"
    })) });
  });

  app.post("/v1/chats/direct", { config: { rateLimit: { max: 30, timeWindow: "1 minute" } } }, async (request, reply) => {
    const userId = await authenticatedUser(request, reply, config, pool);
    if (!userId) return;
    const peerId = request.body?.userId;
    if (typeof peerId !== "string" || peerId === userId) return reply.code(400).send({ error: "INVALID_USER", message: "مخاطب معتبر نیست." });
    const peer = await pool.query("SELECT id FROM users WHERE id=$1", [peerId]);
    if (!peer.rows[0]) return reply.code(404).send({ error: "USER_NOT_FOUND", message: "کاربر پیدا نشد." });
    const [low, high] = [userId, peerId].sort();
    const client = await pool.connect();
    try {
      await client.query("BEGIN");
      const found = await client.query("SELECT chat_id FROM direct_chat_pairs WHERE user_low=$1 AND user_high=$2 FOR UPDATE", [low, high]);
      let chatId = found.rows[0]?.chat_id;
      if (!chatId) {
        const created = await client.query("INSERT INTO chats(kind) VALUES('direct') RETURNING id");
        chatId = created.rows[0].id;
        await client.query("INSERT INTO direct_chat_pairs(chat_id,user_low,user_high) VALUES($1,$2,$3)", [chatId,low,high]);
        await client.query("INSERT INTO chat_members(chat_id,user_id,role) VALUES($1,$2,'member'),($1,$3,'member')", [chatId,low,high]);
      }
      await client.query("COMMIT");
      return reply.send({ chatId });
    } catch (error) {
      await client.query("ROLLBACK");
      if (error.code === "23505") {
        const retry = await pool.query("SELECT chat_id FROM direct_chat_pairs WHERE user_low=$1 AND user_high=$2", [low,high]);
        if (retry.rows[0]) return reply.send({ chatId: retry.rows[0].chat_id });
      }
      request.log.error(error);
      return reply.code(500).send({ error: "INTERNAL_ERROR", message: "ساخت گفتگو ناموفق بود." });
    } finally { client.release(); }
  });

  app.post("/v1/chats/group", async (request, reply) => {
    const userId = await authenticatedUser(request, reply, config, pool);
    if (!userId) return;
    const title = typeof request.body?.title === "string" ? request.body.title.trim() : "";
    const memberIds = Array.isArray(request.body?.memberIds) ? [...new Set(request.body.memberIds.map(String).filter(id => id !== userId))] : [];
    if (title.length < 2 || title.length > 128 || memberIds.length < 1 || memberIds.length > 199) {
      return reply.code(400).send({ error: "INVALID_GROUP", message: "نام گروه و حداقل یک عضو معتبر لازم است." });
    }
    const users = await pool.query("SELECT id FROM users WHERE id=ANY($1::uuid[])", [memberIds]);
    if (users.rows.length !== memberIds.length) return reply.code(400).send({ error: "INVALID_MEMBERS", message: "یکی از اعضا پیدا نشد." });
    const client = await pool.connect();
    try {
      await client.query("BEGIN");
      const created = await client.query("INSERT INTO chats(kind,title,owner_id) VALUES('group',$1,$2) RETURNING id", [title,userId]);
      const chatId = created.rows[0].id;
      await client.query("INSERT INTO chat_members(chat_id,user_id,role) VALUES($1,$2,'owner')", [chatId,userId]);
      for (const memberId of memberIds) await client.query("INSERT INTO chat_members(chat_id,user_id,role) VALUES($1,$2,'member')", [chatId,memberId]);
      await client.query("COMMIT");
      return reply.code(201).send({ chatId });
    } catch (error) {
      await client.query("ROLLBACK"); request.log.error(error);
      return reply.code(500).send({ error: "INTERNAL_ERROR", message: "ساخت گروه ناموفق بود." });
    } finally { client.release(); }
  });

  app.post("/v1/chats/channel", async (request, reply) => {
    const userId = await authenticatedUser(request, reply, config, pool);
    if (!userId) return;
    const title = typeof request.body?.title === "string" ? request.body.title.trim() : "";
    const description = typeof request.body?.description === "string" ? request.body.description.trim().slice(0,500) : "";
    const username = typeof request.body?.username === "string" ? request.body.username.trim().replace(/^@/,"").toLowerCase() : "";
    const isPublic = Boolean(request.body?.isPublic);
    if (title.length < 2 || title.length > 128 || (isPublic && !/^[a-z0-9_]{4,32}$/.test(username))) {
      return reply.code(400).send({ error: "INVALID_CHANNEL", message: "نام کانال یا شناسه عمومی معتبر نیست." });
    }
    const client = await pool.connect();
    try {
      await client.query("BEGIN");
      const created = await client.query(
        "INSERT INTO chats(kind,title,description,owner_id,is_public,public_username) VALUES('channel',$1,$2,$3,$4,$5) RETURNING id",
        [title,description,userId,isPublic,isPublic?username:null]
      );
      const chatId = created.rows[0].id;
      await client.query("INSERT INTO chat_members(chat_id,user_id,role) VALUES($1,$2,'owner')", [chatId,userId]);
      await client.query("COMMIT");
      return reply.code(201).send({ chatId });
    } catch (error) {
      await client.query("ROLLBACK");
      if (error.code === "23505") return reply.code(409).send({ error: "USERNAME_TAKEN", message: "این شناسه کانال قبلاً انتخاب شده است." });
      request.log.error(error);
      return reply.code(500).send({ error: "INTERNAL_ERROR", message: "ساخت کانال ناموفق بود." });
    } finally { client.release(); }
  });

  app.post("/v1/chats/:chatId/join", async (request, reply) => {
    const userId = await authenticatedUser(request, reply, config, pool);
    if (!userId) return;
    const chat = await pool.query("SELECT kind,is_public FROM chats WHERE id=$1", [request.params.chatId]);
    if (!chat.rows[0] || chat.rows[0].kind !== "channel" || !chat.rows[0].is_public) return reply.code(404).send({ error: "CHANNEL_NOT_FOUND", message: "کانال عمومی پیدا نشد." });
    await pool.query("INSERT INTO chat_members(chat_id,user_id,role) VALUES($1,$2,'subscriber') ON CONFLICT(chat_id,user_id) DO NOTHING", [request.params.chatId,userId]);
    return reply.code(204).send();
  });
  app.post("/v1/chats/:chatId/invites", async (request, reply) => {
    const userId = await authenticatedUser(request,reply,config,pool);
    if (!userId) return;
    const membership = await requireMembership(pool,request.params.chatId,userId);
    if (!membership || !["owner","admin"].includes(membership.role)) {
      return reply.code(403).send({error:"FORBIDDEN",message:"فقط مالک یا مدیر می‌تواند لینک دعوت بسازد."});
    }
    const code = randomBytes(18).toString("base64url");
    const maxUsesRaw = Number(request.body?.maxUses);
    const maxUses = Number.isInteger(maxUsesRaw) && maxUsesRaw > 0 ? Math.min(maxUsesRaw,10000) : null;
    const expiresAt = new Date(Date.now() + 7*24*60*60*1000);
    await pool.query(
      "INSERT INTO chat_invites(chat_id,invite_code,created_by,expires_at,max_uses) VALUES($1,$2,$3,$4,$5)",
      [request.params.chatId,code,userId,expiresAt,maxUses]
    );
    return reply.code(201).send({code,expiresAt:expiresAt.toISOString(),maxUses});
  });

  app.get("/v1/invites/:code", async (request,reply) => {
    const userId = await authenticatedUser(request,reply,config,pool);
    if (!userId) return;
    const result = await pool.query(
      `SELECT i.chat_id,i.expires_at,i.max_uses,i.uses_count,c.kind,c.title,c.description,c.public_username,
        EXISTS(SELECT 1 FROM chat_members m WHERE m.chat_id=c.id AND m.user_id=$2) AS joined,
        EXISTS(SELECT 1 FROM chat_members manager WHERE manager.chat_id=c.id AND manager.user_id=$2 AND manager.role IN ('owner','admin')) AS can_post,
        EXISTS(SELECT 1 FROM chat_members owner WHERE owner.chat_id=c.id AND owner.user_id=$2 AND owner.role='owner') AS is_owner
       FROM chat_invites i JOIN chats c ON c.id=i.chat_id
       WHERE i.invite_code=$1 AND (i.expires_at IS NULL OR i.expires_at>NOW())
         AND (i.max_uses IS NULL OR i.uses_count<i.max_uses)`,
      [request.params.code,userId]
    );
    if (!result.rows[0]) return reply.code(404).send({error:"INVITE_INVALID",message:"لینک دعوت نامعتبر یا منقضی شده است."});
    const invite = result.rows[0];
    const messages = await pool.query(
      "SELECT id,chat_id,sender_id,body,created_at,reply_to_message_id,edited_at,deleted_at FROM messages WHERE chat_id=$1 ORDER BY created_at DESC LIMIT 30",
      [invite.chat_id]
    );
    return reply.send({
      chatId:invite.chat_id,kind:invite.kind,title:invite.title,description:invite.description||"",
      username:invite.public_username,joined:invite.joined,canPost:invite.can_post,isOwner:invite.is_owner,
      messages:messages.rows.reverse().map(row=>publicMessage({...row,any_delivered:false,all_read:false},userId))
    });
  });

  app.post("/v1/invites/:code/join", async (request,reply) => {
    const userId = await authenticatedUser(request,reply,config,pool);
    if (!userId) return;
    const client = await pool.connect();
    try {
      await client.query("BEGIN");
      const found = await client.query(
        `SELECT i.chat_id,i.max_uses,i.uses_count,c.kind
         FROM chat_invites i JOIN chats c ON c.id=i.chat_id
         WHERE i.invite_code=$1 AND (i.expires_at IS NULL OR i.expires_at>NOW())
           AND (i.max_uses IS NULL OR i.uses_count<i.max_uses) FOR UPDATE OF i`,
        [request.params.code]
      );
      if (!found.rows[0]) {
        await client.query("ROLLBACK");
        return reply.code(404).send({error:"INVITE_INVALID",message:"لینک دعوت نامعتبر یا منقضی شده است."});
      }
      const invite = found.rows[0];
      const joined = await client.query(
        "INSERT INTO chat_members(chat_id,user_id,role) VALUES($1,$2,$3) ON CONFLICT(chat_id,user_id) DO NOTHING RETURNING user_id",
        [invite.chat_id,userId,invite.kind==="channel"?"subscriber":"member"]
      );
      if (joined.rows[0]) await client.query("UPDATE chat_invites SET uses_count=uses_count+1 WHERE invite_code=$1",[request.params.code]);
      await client.query("COMMIT");
      return reply.send({chatId:invite.chat_id,joined:Boolean(joined.rows[0])});
    } catch(error) {
      await client.query("ROLLBACK"); request.log.error(error);
      return reply.code(500).send({error:"INTERNAL_ERROR",message:"پیوستن با لینک دعوت ناموفق بود."});
    } finally { client.release(); }
  });


  app.get("/v1/chats/:chatId/members", async (request,reply) => {
    const userId = await authenticatedUser(request,reply,config,pool);
    if (!userId) return;
    if (!(await requireMembership(pool,request.params.chatId,userId))) {
      return reply.code(404).send({error:"CHAT_NOT_FOUND",message:"گفتگو پیدا نشد."});
    }
    const result = await pool.query(
      `SELECT users.id,users.username,chat_members.role
       FROM chat_members JOIN users ON users.id=chat_members.user_id
       WHERE chat_members.chat_id=$1 ORDER BY
         CASE chat_members.role WHEN 'owner' THEN 0 WHEN 'admin' THEN 1 ELSE 2 END,
         users.username_normalized`,
      [request.params.chatId]
    );
    return reply.send({members:result.rows});
  });

  app.post("/v1/chats/:chatId/members", async (request,reply) => {
    const userId = await authenticatedUser(request,reply,config,pool);
    if (!userId) return;
    const actor = await requireMembership(pool,request.params.chatId,userId);
    if (!actor || !["owner","admin"].includes(actor.role)) {
      return reply.code(403).send({error:"FORBIDDEN",message:"فقط مدیران می‌توانند عضو اضافه کنند."});
    }
    const ids = Array.isArray(request.body?.userIds)
      ? [...new Set(request.body.userIds.map(String).filter(id=>id!==userId))] : [];
    if (!ids.length || ids.length>100) return reply.code(400).send({error:"INVALID_MEMBERS",message:"فهرست اعضا معتبر نیست."});
    const users = await pool.query("SELECT id FROM users WHERE id=ANY($1::uuid[])",[ids]);
    if (users.rows.length!==ids.length) return reply.code(400).send({error:"USER_NOT_FOUND",message:"یکی از کاربران پیدا نشد."});
    const chat = await pool.query("SELECT kind FROM chats WHERE id=$1",[request.params.chatId]);
    const role = chat.rows[0]?.kind==="channel" ? "subscriber" : "member";
    for (const id of ids) await pool.query(
      "INSERT INTO chat_members(chat_id,user_id,role) VALUES($1,$2,$3) ON CONFLICT(chat_id,user_id) DO NOTHING",
      [request.params.chatId,id,role]
    );
    return reply.code(204).send();
  });

  app.patch("/v1/chats/:chatId/members/:memberId/role", async (request,reply) => {
    const userId = await authenticatedUser(request,reply,config,pool);
    if (!userId) return;
    const actor = await requireMembership(pool,request.params.chatId,userId);
    if (!actor || actor.role!=="owner") return reply.code(403).send({error:"FORBIDDEN",message:"فقط مالک گفتگو می‌تواند مدیر تعیین کند."});
    const role = request.body?.role;
    if (!["admin","member","subscriber"].includes(role)) return reply.code(400).send({error:"INVALID_ROLE",message:"سطح دسترسی معتبر نیست."});
    if (request.params.memberId===userId) return reply.code(400).send({error:"INVALID_ROLE",message:"نقش مالک قابل تغییر نیست."});
    const updated = await pool.query(
      "UPDATE chat_members SET role=$3 WHERE chat_id=$1 AND user_id=$2 AND role<>'owner' RETURNING user_id",
      [request.params.chatId,request.params.memberId,role]
    );
    if (!updated.rows[0]) return reply.code(404).send({error:"MEMBER_NOT_FOUND",message:"عضو پیدا نشد."});
    return reply.code(204).send();
  });

  app.delete("/v1/chats/:chatId/members/:memberId", async (request,reply) => {
    const userId = await authenticatedUser(request,reply,config,pool);
    if (!userId) return;
    const actor = await requireMembership(pool,request.params.chatId,userId);
    if (!actor) return reply.code(404).send({error:"CHAT_NOT_FOUND",message:"گفتگو پیدا نشد."});
    const selfLeave = request.params.memberId===userId;
    const target = await requireMembership(pool,request.params.chatId,request.params.memberId);
    if (!target) return reply.code(404).send({error:"MEMBER_NOT_FOUND",message:"عضو پیدا نشد."});
    if (target.role==="owner") return reply.code(403).send({error:"OWNER_PROTECTED",message:"مالک باید ابتدا مالکیت را منتقل کند."});
    if (!selfLeave && !(actor.role==="owner" || (actor.role==="admin" && target.role==="member"))) {
      return reply.code(403).send({error:"FORBIDDEN",message:"اجازه حذف این عضو را نداری."});
    }
    await pool.query("DELETE FROM chat_members WHERE chat_id=$1 AND user_id=$2",[request.params.chatId,request.params.memberId]);
    return reply.code(204).send();
  });

  app.get("/v1/chats/:chatId/messages", async (request, reply) => {
    const userId = await authenticatedUser(request, reply, config, pool);
    if (!userId) return;
    const chatId = request.params.chatId;
    const member = await requireMembership(pool,chatId,userId);
    if (!member) {
      const preview = await pool.query("SELECT 1 FROM chats WHERE id=$1 AND kind='channel' AND is_public=TRUE", [chatId]);
      if (!preview.rows[0]) return reply.code(404).send({ error: "CHAT_NOT_FOUND", message: "گفتگو پیدا نشد." });
    }
    const limit = Math.min(100,Math.max(1,Number.parseInt(request.query?.limit||"50",10)||50));
    if (member) await pool.query(
      "UPDATE message_receipts SET delivered_at=COALESCE(delivered_at,NOW()) WHERE user_id=$1 AND message_id IN (SELECT id FROM messages WHERE chat_id=$2 AND sender_id<>$1)",
      [userId,chatId]
    );
    const result = await pool.query(
      `SELECT m.id,m.chat_id,m.sender_id,m.body,m.created_at,m.reply_to_message_id,m.edited_at,m.deleted_at,
        EXISTS(SELECT 1 FROM message_receipts r WHERE r.message_id=m.id AND r.delivered_at IS NOT NULL) AS any_delivered,
        (SELECT COUNT(*) FROM message_receipts r WHERE r.message_id=m.id)>0
          AND NOT EXISTS(SELECT 1 FROM message_receipts r WHERE r.message_id=m.id AND r.read_at IS NULL) AS all_read
       FROM (SELECT * FROM messages WHERE chat_id=$1 ORDER BY created_at DESC LIMIT $2) m
       ORDER BY m.created_at ASC`,
      [chatId,limit]
    );
    return reply.send({ messages: result.rows.map(row => publicMessage(row,userId)) });
  });

  app.post("/v1/chats/:chatId/messages", { config: { rateLimit: { max: 60, timeWindow: "1 minute" } } }, async (request, reply) => {
    const userId = await authenticatedUser(request, reply, config, pool);
    if (!userId) return;
    const chatId = request.params.chatId;
    const membership = await requireMembership(pool,chatId,userId);
    if (!membership) return reply.code(404).send({ error: "CHAT_NOT_FOUND", message: "گفتگو پیدا نشد." });
    const chat = await pool.query("SELECT kind FROM chats WHERE id=$1", [chatId]);
    if (chat.rows[0]?.kind === "channel" && !["owner","admin"].includes(membership.role)) {
      return reply.code(403).send({ error: "CHANNEL_READ_ONLY", message: "فقط مدیران کانال می‌توانند پیام ارسال کنند." });
    }
    const body = typeof request.body?.text === "string" ? request.body.text.trim() : "";
    if (!body || body.length > 10000) return reply.code(400).send({ error: "INVALID_MESSAGE", message: "متن پیام باید بین ۱ تا ۱۰۰۰۰ نویسه باشد." });
    const replyToMessageId = request.body?.replyToMessageId == null ? null : String(request.body.replyToMessageId);
    if (replyToMessageId) {
      const replied = await pool.query("SELECT 1 FROM messages WHERE id=$1 AND chat_id=$2", [replyToMessageId,chatId]);
      if (!replied.rows[0]) return reply.code(400).send({ error: "INVALID_REPLY", message: "پیام پاسخ‌داده‌شده در این گفتگو وجود ندارد." });
    }
    const client = await pool.connect();
    try {
      await client.query("BEGIN");
      const rawNonce = request.body?.clientNonce;
      const clientNonce = typeof rawNonce === "string" && /^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i.test(rawNonce)
        ? rawNonce : null;
      let result = await client.query(
        `INSERT INTO messages(chat_id,sender_id,body,reply_to_message_id,client_nonce)
         VALUES($1,$2,$3,$4,$5)
         ON CONFLICT (sender_id,client_nonce) WHERE client_nonce IS NOT NULL DO NOTHING
         RETURNING id,chat_id,sender_id,body,created_at,reply_to_message_id,edited_at,deleted_at`,
        [chatId,userId,body,replyToMessageId,clientNonce]
      );
      let row = result.rows[0];
      const isNewMessage = Boolean(row);
      if (!row && clientNonce) {
        result = await client.query(
          "SELECT id,chat_id,sender_id,body,created_at,reply_to_message_id,edited_at,deleted_at FROM messages WHERE sender_id=$1 AND client_nonce=$2",
          [userId,clientNonce]
        );
        row = result.rows[0];
      }
      if (!row) throw new Error("Could not persist outgoing message");
      await client.query(
        "INSERT INTO message_receipts(message_id,user_id) SELECT $1,user_id FROM chat_members WHERE chat_id=$2 AND user_id<>$3 ON CONFLICT DO NOTHING",
        [row.id,chatId,userId]
      );
      await client.query("COMMIT");
      if (isNewMessage) void sendPushyMessage(pool,config,row.chat_id,userId,row.id,row.body)
        .catch(error => request.log.warn({err:error},"Pushy notification delivery failed"));
      return reply.code(201).send({ message: publicMessage({...row,any_delivered:false,all_read:false},userId) });
    } catch (error) {
      await client.query("ROLLBACK"); request.log.error(error);
      return reply.code(500).send({ error: "INTERNAL_ERROR", message: "ارسال پیام ناموفق بود." });
    } finally { client.release(); }
  });

  app.put("/v1/chats/:chatId/messages/:messageId", async (request, reply) => {
    const userId = await authenticatedUser(request,reply,config,pool);
    if (!userId) return;
    if (!(await requireMembership(pool,request.params.chatId,userId))) return reply.code(404).send({error:"CHAT_NOT_FOUND",message:"گفتگو پیدا نشد."});
    const text = typeof request.body?.text === "string" ? request.body.text.trim() : "";
    if (!text || text.length>10000) return reply.code(400).send({error:"INVALID_MESSAGE",message:"متن ویرایش‌شده معتبر نیست."});
    const updated = await pool.query(
      "UPDATE messages SET body=$3,edited_at=NOW() WHERE id=$1 AND chat_id=$2 AND sender_id=$4 AND deleted_at IS NULL RETURNING id",
      [request.params.messageId,request.params.chatId,text,userId]
    );
    if (!updated.rows[0]) return reply.code(404).send({error:"MESSAGE_NOT_FOUND",message:"پیام قابل ویرایش پیدا نشد."});
    return reply.code(204).send();
  });

  app.delete("/v1/chats/:chatId/messages/:messageId", async (request, reply) => {
    const userId = await authenticatedUser(request,reply,config,pool);
    if (!userId) return;
    if (!(await requireMembership(pool,request.params.chatId,userId))) return reply.code(404).send({error:"CHAT_NOT_FOUND",message:"گفتگو پیدا نشد."});
    const deleted = await pool.query(
      `UPDATE messages m SET body='',deleted_at=NOW()
         FROM chats c
        WHERE m.id=$1 AND m.chat_id=$2 AND c.id=m.chat_id AND m.deleted_at IS NULL
          AND (m.sender_id=$3 OR c.kind='direct' OR EXISTS(
            SELECT 1 FROM chat_members admin
             WHERE admin.chat_id=c.id AND admin.user_id=$3 AND admin.role IN ('owner','admin')
          ))
        RETURNING m.id`,
      [request.params.messageId,request.params.chatId,userId]
    );
    if (!deleted.rows[0]) return reply.code(404).send({error:"MESSAGE_NOT_FOUND",message:"پیام قابل حذف پیدا نشد."});
    return reply.code(204).send();
  });

  app.post("/v1/chats/:chatId/read", async (request, reply) => {
    const userId = await authenticatedUser(request,reply,config,pool);
    if (!userId) return;
    const result = await pool.query(
      "UPDATE chat_members SET last_read_at=NOW() WHERE chat_id=$1 AND user_id=$2 RETURNING chat_id",
      [request.params.chatId,userId]
    );
    if (!result.rows[0]) return reply.code(404).send({error:"CHAT_NOT_FOUND",message:"گفتگو پیدا نشد."});
    await pool.query(
      "UPDATE message_receipts SET delivered_at=COALESCE(delivered_at,NOW()),read_at=COALESCE(read_at,NOW()) WHERE user_id=$1 AND message_id IN (SELECT id FROM messages WHERE chat_id=$2 AND sender_id<>$1)",
      [userId,request.params.chatId]
    );
    return reply.code(204).send();
  });
}
