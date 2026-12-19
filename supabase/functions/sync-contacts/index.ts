import { createClient } from "jsr:@supabase/supabase-js@2";

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: {
      "Access-Control-Allow-Origin": "*",
      "Access-Control-Allow-Headers": "authorization, apikey, content-type",
      "Access-Control-Allow-Methods": "POST, OPTIONS",
    } });
  }
  if (req.method !== "POST") return new Response("Method not allowed", { status: 405 });

  const authHeader = req.headers.get("Authorization") ?? "";
  const token = authHeader.replace(/^Bearer\s+/i, "");
  if (!token) return new Response("Unauthorized", { status: 401 });

  const url = Deno.env.get("SUPABASE_URL");
  const serviceKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  const anonKey = Deno.env.get("SUPABASE_ANON_KEY");
  if (!url || !serviceKey || !anonKey) return new Response("Service unavailable", { status: 503 });

  const admin = createClient(url, serviceKey);
  const userClient = createClient(url, anonKey, { global: { headers: { Authorization: "Bearer " + token } } });
  const { data: authData, error: authError } = await userClient.auth.getUser(token);
  if (authError || !authData.user) return new Response("Unauthorized", { status: 401 });

  let payload: { phones?: unknown };
  try { payload = await req.json(); }
  catch { return Response.json({ error: "Invalid request" }, { status: 400 }); }
  if (!Array.isArray(payload.phones) || payload.phones.length > 2000) {
    return Response.json({ error: "Invalid contact list" }, { status: 400 });
  }

  const normalize = (value: string): string => {
    const latin = value.replace(/[۰-۹]/g, (digit) => String("۰۱۲۳۴۵۶۷۸۹".indexOf(digit)));
    let digits = latin.replace(/[^0-9]/g, "");
    if (digits.startsWith("0098")) digits = "0" + digits.slice(4);
    else if (digits.startsWith("98") && digits.length === 12) digits = "0" + digits.slice(2);
    else if (digits.startsWith("9") && digits.length === 10) digits = "0" + digits;
    return /^09[0-9]{9}$/.test(digits) ? digits : "";
  };

  const requested = [...new Set(
    (payload.phones as unknown[])
      .filter((value): value is string => typeof value === "string")
      .map(normalize)
      .filter(Boolean),
  )];
  if (!requested.length) return Response.json({ matches: [] });

  const { data: profiles, error } = await admin
    .from("profiles")
    .select("id,username,display_name,avatar_url,profile_photo_visibility")
.in("phone_number", requested)
    .eq("is_searchable", true)
    .neq("id", authData.user.id);

  if (error) return Response.json({ error: "Contact lookup temporarily unavailable" }, { status: 503 });
  const matches = (profiles ?? [])
    .map(({ id, username, display_name, avatar_url, profile_photo_visibility }) => ({
      id,
      username,
      display_name,
      // A matched phone number is a contact; "nobody" must never expose an avatar path.
      avatar_url: profile_photo_visibility === "everyone" || profile_photo_visibility === "contacts"
        ? avatar_url
        : null,
    }));

  return Response.json({ matches });
});
