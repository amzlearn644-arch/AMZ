import { createClient } from "jsr:@supabase/supabase-js@2";

const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  if (req.method !== "POST") return new Response("Method not allowed", { status: 405, headers: cors });

  const url = Deno.env.get("SUPABASE_URL")!;
  const serviceKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!;
  const authHeader = req.headers.get("Authorization") ?? "";
  const token = authHeader.replace(/^Bearer\s+/i, "");
  const admin = createClient(url, serviceKey);
  const userClient = createClient(url, Deno.env.get("SUPABASE_ANON_KEY") ?? "", {
    global: { headers: { Authorization: `Bearer ${token}` } },
  });
  const { data: userData, error: authError } = await userClient.auth.getUser(token);
  if (authError || !userData.user) return new Response("Unauthorized", { status: 401, headers: cors });

  let requestBody: { message_id?: string };
  try {
    requestBody = await req.json();
  } catch {
    return new Response("Invalid JSON body", { status: 400, headers: cors });
  }
  const messageId = requestBody.message_id;
  if (!messageId) return new Response("message_id required", { status: 400, headers: cors });

  let message: {
    id: string;
    conversation_id: string;
    sender_id: string;
    body: string;
    message_type: string;
    is_silent: boolean;
  } | null = null;
  let messageError: unknown = null;
  for (let attempt = 0; attempt < 4; attempt++) {
    const result = await admin.from("messages")
      .select("id,conversation_id,sender_id,body,message_type,is_silent")
      .eq("id", messageId).maybeSingle();
    message = result.data;
    messageError = result.error;
    if (message || messageError) break;
    if (attempt < 3) await new Promise((resolve) => setTimeout(resolve, 180 * (attempt + 1)));
  }
  if (messageError) {
    console.error("notify-message: message lookup failed", messageError);
    return new Response("Message lookup failed", { status: 500, headers: cors });
  }
  if (!message) return new Response("Message not found", { status: 404, headers: cors });
  if (message.sender_id !== userData.user.id) return new Response("Forbidden", { status: 403, headers: cors });
  if (message.is_silent) return Response.json({ sent: 0, silent: true }, { headers: cors });

  const { data: members, error: membersError } = await admin.from("conversation_members")
    .select("user_id,is_muted")
    .eq("conversation_id", message.conversation_id)
    .neq("user_id", message.sender_id);
  if (membersError) {
    console.error("notify-message: recipient lookup failed", membersError);
    return new Response("Recipient lookup failed", { status: 500, headers: cors });
  }
  const recipientIds = (members ?? []).map((member) => member.user_id);
  const mutedRecipientIds = new Set(
    (members ?? []).filter((member) => member.is_muted === true).map((member) => member.user_id),
  );
  if (!recipientIds.length) return Response.json({ sent: 0 }, { headers: cors });

  const { data: blocked, error: blockedError } = await admin.from("user_blocks")
    .select("blocker_id,blocked_id")
    .in("blocker_id", [message.sender_id, ...recipientIds])
    .in("blocked_id", [message.sender_id, ...recipientIds]);
  if (blockedError) {
    console.error("notify-message: block lookup failed", blockedError);
    return new Response("Block lookup failed", { status: 500, headers: cors });
  }
  const blockedPairs = new Set((blocked ?? []).map((row) => `${row.blocker_id}:${row.blocked_id}`));
  const allowedRecipients = recipientIds.filter((id) =>
    !blockedPairs.has(`${id}:${message.sender_id}`) &&
    !blockedPairs.has(`${message.sender_id}:${id}`)
  );
  if (!allowedRecipients.length) return Response.json({ sent: 0 }, { headers: cors });

  const [{ data: devices, error: devicesError }, { data: prefs, error: prefsError }] = await Promise.all([
    admin.from("device_registrations")
      .select("user_id,device_id,push_token")
      .in("user_id", allowedRecipients)
      .is("revoked_at", null)
      .not("push_token", "is", null),
    admin.from("push_notification_preferences")
      .select("user_id,messages_enabled,groups_enabled,channels_enabled,preview_enabled")
      .in("user_id", allowedRecipients),
  ]);
  if (devicesError || prefsError) {
    console.error("notify-message: device/preferences lookup failed", devicesError ?? prefsError);
    return new Response("Notification settings lookup failed", { status: 500, headers: cors });
  }

  const secretApiKey = Deno.env.get("PUSHY_SECRET_API_KEY");
  if (!secretApiKey) {
    console.warn("notify-message: PUSHY_SECRET_API_KEY is not configured");
    return new Response("Pushy is not configured yet", { status: 503, headers: cors });
  }

  // Suppress pushes only for installations actively viewing this exact chat.
  // A 60-second freshness window covers brief network hiccups; the app heartbeats every 20 seconds.
  const { data: activeSessions, error: activeError } = await admin.from("active_chat_sessions")
    .select("device_id")
    .eq("conversation_id", message.conversation_id)
    .gt("updated_at", new Date(Date.now() - 60_000).toISOString());
  if (activeError) {
    console.error("notify-message: active-chat lookup failed", activeError);
    return new Response("Active chat lookup failed", { status: 500, headers: cors });
  }
  const activeDeviceIds = new Set((activeSessions ?? []).map((session) => session.device_id));

  const prefMap = new Map((prefs ?? []).map((pref) => [pref.user_id, pref]));
  const [{ data: conversation }, { data: senderProfile, error: senderProfileError }] = await Promise.all([
    admin.from("conversations")
      .select("conversation_type,title")
      .eq("id", message.conversation_id)
      .maybeSingle(),
    admin.from("profiles")
      .select("display_name,username")
      .eq("id", message.sender_id)
      .maybeSingle(),
  ]);
  if (senderProfileError) {
    console.error("notify-message: sender profile lookup failed", senderProfileError);
    return new Response("Sender profile lookup failed", { status: 500, headers: cors });
  }
  const senderName = String(senderProfile?.display_name || senderProfile?.username || "کاربر").trim() || "کاربر";

  // Group devices with identical preview settings so each Pushy API call can
  // target multiple devices without leaking a recipient's private preview setting.
  const groups = new Map<string, string[]>();
  for (const device of devices ?? []) {
    if (!device.push_token || activeDeviceIds.has(device.device_id) || mutedRecipientIds.has(device.user_id)) continue;
    const pref = prefMap.get(device.user_id);
    const type = conversation?.conversation_type;
    if (pref && (
      (type === "group" && !pref.groups_enabled) ||
      (type === "channel" && !pref.channels_enabled) ||
      (type === "direct" && !pref.messages_enabled)
    )) continue;
    const body = pref?.preview_enabled === false
      ? "پیام جدید"
      : String(message.body ?? "").slice(0, 300);
    const groupKey = body;
    const tokens = groups.get(groupKey) ?? [];
    tokens.push(device.push_token);
    groups.set(groupKey, tokens);
  }
  if (!groups.size) return Response.json({ sent: 0 }, { headers: cors });

  let sent = 0;
  let failedGroups = 0;
  const title = senderName;
  const results = await Promise.all([...groups.entries()].map(async ([body, tokens]) => {
    const response = await fetch(`https://api.pushy.me/push?api_key=${encodeURIComponent(secretApiKey)}`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        to: tokens,
        data: {
          title,
          body,
          message: body,
          conversation_id: message.conversation_id,
          message_id: message.id,
        },
        time_to_live: 86400,
      }),
    });
    const result = await response.json().catch(() => ({}));
    if (!response.ok || result.success !== true) {
      console.error("notify-message: Pushy delivery failed", {
        status: response.status,
        code: result.code,
        error: result.error,
      });
      return { sent: 0, failed: true };
    }
    const deliveredTo = Number(result.info?.devices ?? tokens.length);
    return { sent: Number.isFinite(deliveredTo) ? deliveredTo : tokens.length, failed: false };
  }));
  for (const result of results) {
    sent += result.sent;
    if (result.failed) failedGroups++;
  }

  return Response.json({ sent, failed_groups: failedGroups }, { headers: cors });
});
