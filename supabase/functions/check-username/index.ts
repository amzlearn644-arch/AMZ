const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
  "Content-Type": "application/json",
  "Cache-Control": "no-store",
};

const attempts = new Map<string, { count: number; resetAt: number }>();

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), { status, headers: corsHeaders });
}

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });
  if (req.method !== "POST") return json({ message: "Method not allowed" }, 405);

  let input: { username?: string };
  try { input = await req.json(); } catch { return json({ message: "Invalid request" }, 400); }

  const username = (input.username ?? "").trim().replace(/^@/, "").toLowerCase();
  if (!/^[a-z0-9_]{3,24}$/.test(username)) {
    return json({ message: "Username must be 3–24 letters, numbers or underscores." }, 400);
  }

  const ip = (req.headers.get("cf-connecting-ip") ?? req.headers.get("x-forwarded-for") ?? "unknown").split(",")[0].trim();
  const now = Date.now();
  const previous = attempts.get(ip);
  if (previous && previous.resetAt > now && previous.count >= 30) {
    return json({ message: "Too many checks. Try again later." }, 429);
  }
  if (!previous || previous.resetAt <= now) attempts.set(ip, { count: 1, resetAt: now + 15 * 60_000 });
  else attempts.set(ip, { ...previous, count: previous.count + 1 });

  const url = Deno.env.get("SUPABASE_URL");
  const key = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  if (!url || !key) return json({ message: "Username availability is temporarily unavailable." }, 503);

  const lookup = new URL(url + "/rest/v1/profiles");
  lookup.searchParams.set("select", "id");
  lookup.searchParams.set("username", "eq." + username);
  lookup.searchParams.set("limit", "1");
  const response = await fetch(lookup, {
    headers: { apikey: key, Authorization: "Bearer " + key },
  });
  if (!response.ok) return json({ message: "Username availability is temporarily unavailable." }, 503);
  const rows = await response.json().catch(() => []);
  return json({ available: Array.isArray(rows) && rows.length === 0 });
});
