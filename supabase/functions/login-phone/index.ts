const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
  "Content-Type": "application/json",
};

const attempts = new Map<string, { count: number; resetAt: number }>();

function json(body: unknown, status = 200) {
  return new Response(JSON.stringify(body), { status, headers: corsHeaders });
}

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: corsHeaders });
  if (req.method !== "POST") return json({ message: "درخواست نامعتبر است." }, 405);

  const ip = (req.headers.get("x-forwarded-for") ?? "unknown").split(",")[0].trim();
  const now = Date.now();
  const current = attempts.get(ip);
  if (current && current.resetAt > now && current.count >= 8) {
    return json({ message: "تعداد تلاش‌ها زیاد است. کمی بعد دوباره امتحان کن." }, 429);
  }
  if (!current || current.resetAt <= now) attempts.set(ip, { count: 1, resetAt: now + 15 * 60 * 1000 });
  else attempts.set(ip, { ...current, count: current.count + 1 });

  let input: { phone_number?: string };
  try { input = await req.json(); } catch { return json({ message: "شماره موبایل یا رمز عبور اشتباه است." }, 400); }
  const phone = (input.phone_number ?? "").trim();
  if (!/^09[0-9]{9}$/.test(phone)) {
    return json({ message: "شماره موبایل باید ۱۱ رقم و با 09 شروع شود." }, 400);
  }

  const url = Deno.env.get("SUPABASE_URL");
  const serviceKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  if (!url || !serviceKey) return json({ message: "ورود با شماره موبایل فعلاً در دسترس نیست." }, 503);

  const lookup = await fetch(
    url + "/rest/v1/profiles?phone_number=eq." + encodeURIComponent(phone) + "&select=username&limit=1",
    { headers: { apikey: serviceKey, Authorization: "Bearer " + serviceKey } }
  );
  if (!lookup.ok) return json({ message: "شماره موبایل یا رمز عبور اشتباه است." }, 401);
  const rows = await lookup.json().catch(() => []);
  const username = Array.isArray(rows) ? rows[0]?.username : null;
  if (typeof username !== "string" || !/^[a-z0-9_]{3,24}$/.test(username)) {
    return json({ message: "شماره موبایل یا رمز عبور اشتباه است." }, 401);
  }
  return json({ username });
});
