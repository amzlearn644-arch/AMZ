import { createClient } from "jsr:@supabase/supabase-js@2";

Deno.serve(async (req) => {
  if (req.method !== "POST") return new Response("Method not allowed", { status: 405 });
  const authHeader = req.headers.get("Authorization") ?? "";
  const token = authHeader.replace(/^Bearer\s+/i, "");
  const url = Deno.env.get("SUPABASE_URL")!;
  const admin = createClient(url, Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!);
  const userClient = createClient(url, Deno.env.get("SUPABASE_ANON_KEY") ?? "", { global: { headers: { Authorization: `Bearer ${token}` } } });
  const { data: authData, error: authError } = await userClient.auth.getUser(token);
  if (authError || !authData.user) return new Response("Unauthorized", { status: 401 });
  const payload = await req.json();
  if (!Array.isArray(payload.phones) || payload.phones.length > 2000) return new Response("Invalid contact list", { status: 400 });
  const normalize = (value: string) => value.replace(/[^0-9]/g, "").replace(/^00/, "");
  const requested = new Set((payload.phones as string[]).filter((v) => typeof v === "string").map(normalize).filter((v) => v.length >= 7 && v.length <= 15));
  if (!requested.size) return Response.json({ matches: [] });
  const matchedIds: string[] = [];
  for (let page = 1; page <= 50; page++) {
    const { data, error } = await admin.auth.admin.listUsers({ page, perPage: 1000 });
    if (error) return Response.json({ error: "Contact lookup temporarily unavailable" }, { status: 503 });
    for (const user of data.users) {
      if (user.id !== authData.user.id && user.phone && user.phone_confirmed_at && requested.has(normalize(user.phone))) matchedIds.push(user.id);
    }
    if (data.users.length < 1000) break;
  }
  if (!matchedIds.length) return Response.json({ matches: [] });
  const { data: profiles } = await admin.from("profiles").select("id,username,display_name,avatar_url").in("id", matchedIds);
  return Response.json({ matches: profiles ?? [] });
});
