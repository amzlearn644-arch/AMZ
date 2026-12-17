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
  if (req.method !== "POST") return json({ message: "Method not allowed" }, 405);

  const contentLength = Number(req.headers.get("content-length") ?? "0");
  if (contentLength > 4096) return json({ message: "درخواست بیش از حد بزرگ است." }, 413);

  const contentLength = Number(req.headers.get("content-length") ?? "0");
  if (contentLength > 4096) return json({ message: "درخواست بیش از حد بزرگ است." }, 413);

  let input: { username?: string; display_name?: string; phone_number?: string; password?: string };
  try { input = await req.json(); }
  catch { return json({ message: "درخواست نامعتبر است." }, 400); }

  const username = (input.username ?? "").trim().toLowerCase();
  const displayName = (input.display_name ?? username).trim().slice(0, 40);
  const phoneNumber = (input.phone_number ?? "").trim();
  const password = input.password ?? "";

  if (!/^[a-z0-9_]{3,24}$/.test(username)) {
    return json({ message: "نام کاربری باید ۳ تا ۲۴ حرف انگلیسی، عدد یا _ باشد." }, 400);
  }
  if (!/^09[0-9]{9}$/.test(phoneNumber)) {
    return json({ message: "شماره تلفن باید دقیقاً ۱۱ رقم و با 09 شروع شود." }, 400);
  }
  if (password.length < 8 || password.length > 128) {
    return json({ message: "رمز عبور باید بین ۸ تا ۱۲۸ کاراکتر باشد." }, 400);
  }

  const supabaseUrl = Deno.env.get("SUPABASE_URL");
  const serviceKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  if (!supabaseUrl || !serviceKey) return json({ message: "تنظیمات امن ثبت‌نام روی سرور کامل نیست." }, 500);

  const duplicatePhone = await fetch(
    supabaseUrl + "/rest/v1/profiles?phone_number=eq." + encodeURIComponent(phoneNumber) + "&select=id",
    { headers: { "Authorization": "Bearer " + serviceKey, "apikey": serviceKey } },
  );
  if (!duplicatePhone.ok) return json({ message: "بررسی شماره تلفن روی سرور ناموفق بود." }, 503);
  const duplicateRows = await duplicatePhone.json().catch(() => []);
  if (Array.isArray(duplicateRows) && duplicateRows.length > 0) {
    return json({ message: "این شماره تلفن قبلاً برای حساب دیگری ثبت شده است." }, 409);
  }

  // Rate-limit only valid requests after the database check; use Cloudflare's client IP.
  const ip = (req.headers.get("cf-connecting-ip") ??
    req.headers.get("x-forwarded-for") ?? "unknown").split(",")[0].trim();
  const now = Date.now();
  const current = attempts.get(ip);
  if (current && current.resetAt > now && current.count >= 8) {
    return json({ message: "تعداد تلاش‌ها زیاد است. ۱۵ دقیقه بعد دوباره امتحان کن." }, 429);
  }
  if (!current || current.resetAt <= now) attempts.set(ip, { count: 1, resetAt: now + 15 * 60 * 1000 });
  else attempts.set(ip, { ...current, count: current.count + 1 });

  const email = phoneNumber + "@phone.rozhinagram.app";
  const response = await fetch(supabaseUrl + "/auth/v1/admin/users", {
    method: "POST",
    headers: {
      "Authorization": "Bearer " + serviceKey,
      "apikey": serviceKey,
      "Content-Type": "application/json",
    },
    body: JSON.stringify({
      email,
      password,
      email_confirm: true,
      user_metadata: { username, display_name: displayName || username, phone_number: phoneNumber },
    }),
  });

  if (!response.ok) {
    const data = await response.json().catch(() => ({}));
    const message = String(data.msg ?? data.message ?? "");
    if (response.status === 422 || response.status === 409 || /already|exists|registered/i.test(message)) {
      return json({ message: "این نام کاربری قبلاً ثبت شده است." }, 409);
    }
    return json({ message: "ساخت حساب انجام نشد. دوباره تلاش کن." }, response.status >= 500 ? 503 : 400);
  }
  return json({ created: true });
});
