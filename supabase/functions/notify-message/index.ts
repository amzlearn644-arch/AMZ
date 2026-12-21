import { createClient } from "jsr:@supabase/supabase-js@2";

const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  if (req.method !== "POST") return new Response("Method not allowed", { status: 405, headers: cors });

  const url = Deno.env.get("SUPABASE_URL");
  const serviceKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  const anonKey = Deno.env.get("SUPABASE_ANON_KEY");
  const secretApiKey = Deno.env.get("PUSHY_SECRET_API_KEY");
  if (!url || !serviceKey || !anonKey) {
    console.error("notify-message: server environment is incomplete");
    return new Response("Notification service unavailable", { status: 503, headers: cors });
  }

  const authHeader = req.headers.get("Authorization") ?? "";
  const token = authHeader.replace(/^Bearer\s+/i, "").trim();
  if (!token) return new Response("Unauthorized", { status: 401, headers: cors });

  const userClient = createClient(url, anonKey, {
    global: { headers: { Authorization: `Bearer ${token}` } },
  });
  const { data: userData, error: authError } = await userClient.auth.getUser(token);
  if (authError || !userData.user) {
    return new Response("Unauthorized", { status: 401, headers: cors });
  }

  let requestBody: { message_id?: string };
  try {
    requestBody = await req.json();
  } catch {
    return new Response("Invalid JSON body", { status: 400, headers: cors });
  }
  const messageId = String(requestBody.message_id ?? "").trim();
  if (!messageId) return new Response("message_id required", { status: 400, headers: cors });

  const admin = createClient(url, serviceKey);
  const { data: message, error: messageError } = await admin.from("messages")
    .select("id,conversation_id,sender_id,body,is_silent")
    .eq("id", messageId)
    .maybeSingle();

  if (messageError) {
    console.error("notify-message: message lookup failed", messageError);
    return new Response("Message lookup failed", { status: 500, headers: cors });
  }
  if (!message) return new Response("Message not found", { status: 404, headers: cors });
  if (message.sender_id !== userData.user.id) return new Response("Forbidden", { status: 403, headers: cors });
  if (message.is_silent) return Response.json({ sent: 0, silent: true }, { headers: cors });
  if (!secretApiKey) {
    console.warn("notify-message: PUSHY_SECRET_API_KEY is not configured");
    return new Response("Pushy is not configured yet", { status: 503, headers: cors });
  }

  // Independent lookups run together to reduce the server-side notification path.
  const [
    { data: members, error: membersError },
    { data: conversation, error: conversationError },
    { data: senderProfile, error: senderProfileError },
  ] = await Promise.all([
    admin.from("conversation_members")
      .select("user_id,is_muted")
      .eq("conversation_id", message.conversation_id)
      .neq("user_id", message.sender_id),
    admin.from("conversations")
      .select("conversation_type,title")
      .eq("id", message.conversation_id)
      .maybeSingle(),
    admin.from("profiles")
      .select("display_name,username")
      .eq("id", message.sender_id)
      .maybeSingle(),
  ]);

  if (membersError || conversationError || senderProfileError) {
    console.error("notify-message: recipient metadata lookup failed",
      membersError ?? conversationError ?? senderProfileError);
    return new Response("Recipient lookup failed", { status: 500, headers: cors });
  }

  const recipientIds = (members ?? []).map((member) => member.user_id);
  if (!recipientIds.length) return Response.json({ sent: 0 }, { headers: cors });

  const [
    { data: blocked, error: blockedError },
    { data: devices, error: devicesError },
    { data: prefs, error: prefsError },
    { data: activeSessions, error: activeError },
  ] = await Promise.all([
    admin.from("user_blocks")
      .select("blocker_id,blocked_id")
      .in("blocker_id", [message.sender_id, ...recipientIds])
      .in("blocked_id", [message.sender_id, ...recipientIds]),
    admin.from("device_registrations")
      .select("user_id,device_id,push_token")
      .in("user_id", recipientIds)
      .is("revoked_at", null)
      .not("push_token", "is", null),
    admin.from("push_notification_preferences")
      .select("user_id,messages_enabled,groups_enabled,channels_enabled,preview_enabled")
      .in("user_id", recipientIds),
    admin.from("active_chat_sessions")
      .select("device_id")
      .eq("conversation_id", message.conversation_id)
      .gt("updated_at", new Date(Date.now() - 60_000).toISOString()),
  ]);

  if (blockedError || devicesError || prefsError) {
    console.error("notify-message: device/privacy lookup failed",
      blockedError ?? devicesError ?? prefsError);
    return new Response("Notification settings lookup failed", { status: 500, headers: cors });
  }
  if (activeError) {
    // This optimization is optional: the Android receiver also suppresses the
    // notification when that exact chat is visible in the foreground.
    console.warn("notify-message: active-chat lookup unavailable", activeError);
  }

  const blockedPairs = new Set((blocked ?? []).map((row) => `${row.blocker_id}:${row.blocked_id}`));
  const mutedRecipientIds = new Set(
    (members ?? []).filter((member) => member.is_muted === true).map((member) => member.user_id),
  );
  const activeDeviceIds = new Set((activeSessions ?? []).map((session) => session.device_id));
  const prefMap = new Map((prefs ?? []).map((pref) => [pref.user_id, pref]));
  const senderName = String(senderProfile?.display_name || senderProfile?.username || "کاربر").trim() || "کاربر";
  const type = conversation?.conversation_type;

  const groups = new Map<string, string[]>();
  for (const device of devices ?? []) {
    if (!device.push_token || activeDeviceIds.has(device.device_id) || mutedRecipientIds.has(device.user_id)) continue;
    if (
      blockedPairs.has(`${device.user_id}:${message.sender_id}`) ||
      blockedPairs.has(`${message.sender_id}:${device.user_id}`)
    ) continue;

    const pref = prefMap.get(device.user_id);
    if (pref && (
      (type === "group" && !pref.groups_enabled) ||
      (type === "channel" && !pref.channels_enabled) ||
      (type === "direct" && !pref.messages_enabled)
    )) continue;

    const body = pref?.preview_enabled === false
      ? "پیام جدید"
      : String(message.body ?? "").slice(0, 300);
    const tokens = groups.get(body) ?? [];
    tokens.push(device.push_token);
    groups.set(body, tokens);
  }

  if (!groups.size) return Response.json({ sent: 0 }, { headers: cors });

  const results = await Promise.all([...groups.entries()].map(async ([body, tokens]) => {
    let lastFailure: unknown = null;
    for (let attempt = 0; attempt < 2; attempt++) {
      try {
        const response = await fetch(
          `https://api.pushy.me/push?api_key=${encodeURIComponent(secretApiKey)}`,
          {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({
              to: tokens,
              data: {
                title: senderName,
                body,
                message: body,
                conversation_id: message.conversation_id,
                message_id: message.id,
              },
              time_to_live: 86400,
            }),
            signal: AbortSignal.timeout(8_000),
          },
        );
        const result = await response.json().catch(() => ({}));
        if (response.ok && result.success === true) {
          const deliveredTo = Number(result.info?.devices ?? tokens.length);
          return { sent: Number.isFinite(deliveredTo) ? deliveredTo : tokens.length, failed: false };
        }
        lastFailure = { status: response.status, code: result.code, error: result.error };
      } catch (error) {
        lastFailure = error;
      }
      if (attempt === 0) await new Promise((resolve) => setTimeout(resolve, 250));
    }
    console.error("notify-message: Pushy delivery failed after retry", lastFailure);
    return { sent: 0, failed: true };
  }));

  const sent = results.reduce((total, result) => total + result.sent, 0);
  const failedGroups = results.filter((result) => result.failed).length;
  return Response.json({ sent, failed_groups: failedGroups }, { headers: cors });
});
