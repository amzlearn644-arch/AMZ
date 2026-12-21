import { createClient } from "jsr:@supabase/supabase-js@2";
import { GoogleAuth } from "npm:google-auth-library@9";

const cors = { "Access-Control-Allow-Origin": "*", "Access-Control-Allow-Headers": "authorization, apikey, content-type", "Access-Control-Allow-Methods": "POST, OPTIONS" };

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  if (req.method !== "POST") return new Response("Method not allowed", { status: 405, headers: cors });
  const url = Deno.env.get("SUPABASE_URL")!;
  const serviceKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!;
  const authHeader = req.headers.get("Authorization") ?? "";
  const token = authHeader.replace(/^Bearer\s+/i, "");
  const admin = createClient(url, serviceKey);
  const userClient = createClient(url, Deno.env.get("SUPABASE_ANON_KEY") ?? "", { global: { headers: { Authorization: `Bearer ${token}` } } });
  const { data: userData, error: authError } = await userClient.auth.getUser(token);
  if (authError || !userData.user) return new Response("Unauthorized", { status: 401, headers: cors });
  const { message_id } = await req.json();
  if (!message_id) return new Response("message_id required", { status: 400, headers: cors });

  // A freshly committed message can take a short moment to become visible
  // through a separate PostgREST request. Retry briefly before declaring it missing.
  let message: { id: string; conversation_id: string; sender_id: string; body: string; message_type: string; is_silent: boolean } | null = null;
  let messageError: unknown = null;
  for (let attempt = 0; attempt < 4; attempt++) {
    const result = await admin.from("messages")
      .select("id,conversation_id,sender_id,body,message_type,is_silent")
      .eq("id", message_id).maybeSingle();
    message = result.data;
    messageError = result.error;
    if (message || messageError) break;
    if (attempt < 3) await new Promise((resolve) => setTimeout(resolve, 180 * (attempt + 1)));
  }
  if (messageError) {
    console.error("notify-message: message lookup failed", messageError);
    return new Response("Message lookup failed", { status: 500, headers: cors });
  }
  if (!message) {
    console.warn("notify-message: committed message not visible yet", message_id);
    return new Response("Message not found", { status: 404, headers: cors });
  }
  if (message.sender_id !== userData.user.id) {
    console.warn("notify-message: sender does not match authenticated user", message_id);
    return new Response("Forbidden", { status: 403, headers: cors });
  }

  if (message.is_silent) return Response.json({ sent: 0, silent: true }, { headers: cors });
  const { data: members } = await admin.from("conversation_members").select("user_id")
    .eq("conversation_id", message.conversation_id).neq("user_id", message.sender_id);
  const recipientIds = (members ?? []).map((m) => m.user_id);
  if (!recipientIds.length) return Response.json({ sent: 0 }, { headers: cors });

  const { data: blocked } = await admin.from("user_blocks").select("blocker_id,blocked_id")
    .in("blocker_id", [message.sender_id, ...recipientIds]).in("blocked_id", [message.sender_id, ...recipientIds]);
  const blockedPairs = new Set((blocked ?? []).map((b) => `${b.blocker_id}:${b.blocked_id}`));
  const allowedRecipients = recipientIds.filter((id) => !blockedPairs.has(`${id}:${message.sender_id}`) && !blockedPairs.has(`${message.sender_id}:${id}`));
  if (!allowedRecipients.length) return Response.json({ sent: 0 }, { headers: cors });

  const [{ data: devices }, { data: prefs }] = await Promise.all([
    admin.from("device_registrations").select("user_id,push_token").in("user_id", allowedRecipients).is("revoked_at", null).not("push_token", "is", null),
    admin.from("push_notification_preferences").select("user_id,messages_enabled,groups_enabled,channels_enabled,preview_enabled").in("user_id", allowedRecipients),
  ]);
  const prefMap = new Map((prefs ?? []).map((p) => [p.user_id, p]));
  const [{ data: conversation }, { data: senderProfile }] = await Promise.all([
    admin.from("conversations").select("conversation_type,title").eq("id", message.conversation_id).maybeSingle(),
    admin.from("profiles").select("display_name,username").eq("id", message.sender_id).maybeSingle(),
  ]);
  const projectId = Deno.env.get("FCM_PROJECT_ID");
  const clientEmail = Deno.env.get("FCM_CLIENT_EMAIL");
  const privateKey = Deno.env.get("FCM_PRIVATE_KEY")?.replace(/\\n/g, "\n");
  if (!projectId || !clientEmail || !privateKey) return new Response("FCM service account secrets are not configured", { status: 503, headers: cors });

  const auth = new GoogleAuth({ credentials: { client_email: clientEmail, private_key: privateKey }, scopes: ["https://www.googleapis.com/auth/firebase.messaging"] });
  const accessToken = await auth.getAccessToken();
  const title = conversation?.conversation_type === "direct"
    ? (senderProfile?.display_name || senderProfile?.username || "Rozhinagram")
    : (conversation?.title || "Rozhinagram");
  const endpoint = `https://fcm.googleapis.com/v1/projects/${projectId}/messages:send`;

  // Send to devices concurrently; sequential FCM calls made notification latency
  // grow linearly with the number of registered devices.
  const deliveries = await Promise.all((devices ?? []).map(async (device) => {
    const pref = prefMap.get(device.user_id);
    const type = conversation?.conversation_type;
    if (pref && ((type === "group" && !pref.groups_enabled) || (type === "channel" && !pref.channels_enabled) || (type === "direct" && !pref.messages_enabled))) {
      return { sent: false, skipped: true };
    }
    if (!device.push_token) return { sent: false, skipped: true };

    const payload = {
      message: {
        token: device.push_token,
        data: {
          title,
          body: pref?.preview_enabled === false ? "پیام جدید" : String(message.body).slice(0, 300),
          conversation_id: message.conversation_id,
          message_id: message.id,
        },
        // Data-only high-priority messages ensure the app can suppress alerts
        // for the chat currently open while still notifying in every other state.
        android: { priority: "high", ttl: "86400s" },
      },
    };

    for (let attempt = 0; attempt < 2; attempt++) {
      try {
        const response = await fetch(endpoint, {
          method: "POST",
          headers: { Authorization: `Bearer ${accessToken}`, "Content-Type": "application/json" },
          body: JSON.stringify(payload),
          signal: AbortSignal.timeout(8_000),
        });
        if (response.ok) return { sent: true, skipped: false };
        const details = await response.text().catch(() => "");
        // Retry transient quota/server errors once; invalid tokens and other
        // permanent 4xx responses are not retried.
        if (attempt === 0 && (response.status === 429 || response.status >= 500)) {
          await new Promise((resolve) => setTimeout(resolve, 180));
          continue;
        }
        console.error("notify-message: FCM rejected device", {
          status: response.status,
          user_id: device.user_id,
          details: details.slice(0, 240),
        });
        return { sent: false, skipped: false };
      } catch (error) {
        if (attempt === 0) {
          await new Promise((resolve) => setTimeout(resolve, 180));
          continue;
        }
        console.error("notify-message: FCM request failed", { user_id: device.user_id, error });
        return { sent: false, skipped: false };
      }
    }
    return { sent: false, skipped: false };
  }));

  const sent = deliveries.filter((result) => result.sent).length;
  const failed = deliveries.filter((result) => !result.sent && !result.skipped).length;
  return Response.json({ sent, failed }, { headers: cors });
});
