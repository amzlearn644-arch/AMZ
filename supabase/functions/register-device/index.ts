import { createClient } from "jsr:@supabase/supabase-js@2";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
  "Content-Type": "application/json",
};

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), { status, headers: corsHeaders });
}

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });
  if (req.method !== "POST") return json({ message: "Method not allowed" }, 405);

  const authorization = req.headers.get("Authorization") ?? "";
  const accessToken = authorization.replace(/^Bearer\s+/i, "").trim();
  if (!accessToken) return json({ message: "Unauthorized" }, 401);

  const supabaseUrl = Deno.env.get("SUPABASE_URL");
  const serviceKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  const anonKey = Deno.env.get("SUPABASE_ANON_KEY");
  if (!supabaseUrl || !serviceKey || !anonKey) {
    console.error("register-device: server environment is incomplete");
    return json({ message: "Device registration is temporarily unavailable." }, 503);
  }

  let input: {
    device_id?: string;
    device_name?: string;
    platform?: string;
    push_token?: string;
    app_version?: string;
  };
  try {
    input = await req.json();
  } catch {
    return json({ message: "Invalid JSON body." }, 400);
  }

  const deviceId = String(input.device_id ?? "").trim();
  const deviceName = String(input.device_name ?? "Android device").trim().slice(0, 120) || "Android device";
  const platform = String(input.platform ?? "android").trim().toLowerCase();
  const pushToken = String(input.push_token ?? "").trim();
  const appVersion = String(input.app_version ?? "").trim().slice(0, 40);

  if (!/^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i.test(deviceId)) {
    return json({ message: "Invalid device identifier." }, 400);
  }
  if (platform !== "android") return json({ message: "Unsupported platform." }, 400);
  if (pushToken.length < 16 || pushToken.length > 512) {
    return json({ message: "Invalid Pushy device token." }, 400);
  }

  const userClient = createClient(supabaseUrl, anonKey, {
    global: { headers: { Authorization: `Bearer ${accessToken}` } },
  });
  const { data: userData, error: authError } = await userClient.auth.getUser(accessToken);
  if (authError || !userData.user) return json({ message: "Unauthorized" }, 401);

  const admin = createClient(supabaseUrl, serviceKey);
  const registration = {
    user_id: userData.user.id,
    device_id: deviceId,
    device_name: deviceName,
    platform,
    push_token: pushToken,
    app_version: appVersion || null,
    last_active_at: new Date().toISOString(),
    revoked_at: null,
  };

  // Pushy tokens are globally unique. Reattach a token that already belongs to
  // this physical installation (for example after signing into another account).
  const { data: tokenOwner, error: tokenLookupError } = await admin
    .from("device_registrations")
    .select("id")
    .eq("push_token", pushToken)
    .maybeSingle();

  if (tokenLookupError) {
    console.error("register-device: token lookup failed", tokenLookupError);
    return json({ message: "Could not register this device." }, 500);
  }

  let writeError: unknown = null;
  if (tokenOwner?.id) {
    const result = await admin.from("device_registrations")
      .update(registration)
      .eq("id", tokenOwner.id);
    writeError = result.error;
  } else {
    const result = await admin.from("device_registrations")
      .upsert(registration, { onConflict: "user_id,device_id" });
    writeError = result.error;
  }

  if (writeError) {
    console.error("register-device: database write failed", writeError);
    return json({ message: "Could not register this device." }, 500);
  }

  return json({ registered: true });
});
