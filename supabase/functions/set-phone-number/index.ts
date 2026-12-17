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

  const authorization = req.headers.get("authorization") ?? "";
  const accessToken = authorization.replace(/^Bearer\s+/i, "").trim();
  if (!accessToken) return json({ message: "ورود معتبر لازم است." }, 401);

  let input: { phone_number?: string };
  try { input = await req.json(); }
  catch { return json({ message: "درخواست نامعتبر است." }, 400); }

  const phoneNumber = (input.phone_number ?? "").trim();
  if (!/^09[0-9]{9}$/.test(phoneNumber)) {
    return json({ message: "شماره تلفن باید دقیقاً ۱۱ رقم و با 09 شروع شود." }, 400);
  }

  const supabaseUrl = Deno.env.get("SUPABASE_URL");
  const serviceKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  if (!supabaseUrl || !serviceKey) return json({ message: "تنظیمات امن سرور کامل نیست." }, 500);

  const authResponse = await fetch(supabaseUrl + "/auth/v1/user", {
    headers: { "Authorization": "Bearer " + accessToken, "apikey": serviceKey },
  });
  if (!authResponse.ok) return json({ message: "نشست کاربری معتبر نیست؛ دوباره وارد شو." }, 401);
  const user = await authResponse.json();
  const userId = String(user.id ?? "");
  if (!userId) return json({ message: "شناسه حساب معتبر نیست." }, 401);

  const duplicateResponse = await fetch(
    supabaseUrl + "/rest/v1/profiles?phone_number=eq." + encodeURIComponent(phoneNumber) + "&select=id",
    { headers: { "Authorization": "Bearer " + serviceKey, "apikey": serviceKey } },
  );
  if (!duplicateResponse.ok) return json({ message: "بررسی شماره تلفن ناموفق بود." }, 503);
  const duplicates = await duplicateResponse.json().catch(() => []);
  if (Array.isArray(duplicates) && duplicates.some((row) => row.id !== userId)) {
    return json({ message: "این شماره تلفن قبلاً برای حساب دیگری ثبت شده است." }, 409);
  }

  const email = phoneNumber + "@phone.rozhinagram.app";
  const oldEmail = typeof user.email === "string" ? user.email : null;
  const updateAuth = await fetch(supabaseUrl + "/auth/v1/admin/users/" + encodeURIComponent(userId), {
    method: "PUT",
    headers: {
      "Authorization": "Bearer " + serviceKey,
      "apikey": serviceKey,
      "Content-Type": "application/json",
    },
    body: JSON.stringify({ email, email_confirm: true }),
  });
  if (!updateAuth.ok) {
    const detail = await updateAuth.text().catch(() => "");
    if (updateAuth.status === 422 || updateAuth.status === 409 || /already|exists/i.test(detail)) {
      return json({ message: "این شماره تلفن قبلاً به حساب دیگری متصل شده است." }, 409);
    }
    return json({ message: "به‌روزرسانی روش ورود ناموفق بود." }, 503);
  }

  const updateProfile = await fetch(supabaseUrl + "/rest/v1/profiles?id=eq." + encodeURIComponent(userId), {
    method: "PATCH",
    headers: {
      "Authorization": "Bearer " + serviceKey,
      "apikey": serviceKey,
      "Content-Type": "application/json",
      "Prefer": "return=minimal",
    },
    body: JSON.stringify({ phone_number: phoneNumber }),
  });
  if (!updateProfile.ok) {
    if (oldEmail) {
      await fetch(supabaseUrl + "/auth/v1/admin/users/" + encodeURIComponent(userId), {
        method: "PUT",
        headers: {
          "Authorization": "Bearer " + serviceKey,
          "apikey": serviceKey,
          "Content-Type": "application/json",
        },
        body: JSON.stringify({ email: oldEmail, email_confirm: true }),
      }).catch(() => undefined);
    }
    return json({ message: "ذخیره شماره تلفن در پروفایل ناموفق بود." }, 503);
  }

  return json({ updated: true, phone_number: phoneNumber });
});
