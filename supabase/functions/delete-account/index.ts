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

  const token = (req.headers.get("authorization") ?? "").replace(/^Bearer\s+/i, "").trim();
  if (!token) return json({ message: "برای حذف حساب باید وارد شده باشی." }, 401);

  const url = Deno.env.get("SUPABASE_URL");
  const serviceKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  const publicKey = Deno.env.get("SUPABASE_ANON_KEY") ?? Deno.env.get("SUPABASE_PUBLISHABLE_KEY");
  if (!url || !serviceKey || !publicKey) {
    return json({ message: "تنظیمات امن حذف حساب روی سرور کامل نیست." }, 503);
  }

  const userClient = createClient(url, publicKey, {
    auth: { persistSession: false, autoRefreshToken: false },
    global: { headers: { Authorization: "Bearer " + token } },
  });
  const admin = createClient(url, serviceKey, {
    auth: { persistSession: false, autoRefreshToken: false },
  });

  const { data: authData, error: authError } = await userClient.auth.getUser(token);
  if (authError || !authData.user) {
    return json({ message: "نشست معتبر نیست؛ دوباره وارد حساب شو." }, 401);
  }
  const userId = authData.user.id;

  // Remove every object owned by this account before deleting the Auth user.
  // The SQL function is executable only by service_role and returns object paths,
  // never user data or credentials.
  const { data: objects, error: objectsError } = await admin.rpc(
    "account_deletion_storage_objects",
    { p_user_id: userId },
  );
  if (objectsError) {
    return json({ message: "دریافت فهرست فایل‌های حساب ناموفق بود؛ هیچ اطلاعات حساب حذف نشد." }, 503);
  }

  const byBucket = new Map<string, string[]>();
  for (const row of objects ?? []) {
    const bucket = String(row.bucket_id ?? "");
    const path = String(row.object_path ?? "");
    if (!bucket || !path) continue;
    const paths = byBucket.get(bucket) ?? [];
    paths.push(path);
    byBucket.set(bucket, paths);
  }

  for (const [bucket, paths] of byBucket.entries()) {
    for (let offset = 0; offset < paths.length; offset += 100) {
      const { error: removeError } = await admin.storage.from(bucket).remove(paths.slice(offset, offset + 100));
      if (removeError) {
        return json({ message: "پاک‌کردن فایل‌های حساب کامل نشد؛ حذف حساب متوقف شد. دوباره تلاش کن." }, 503);
      }
    }
  }

  // This transaction removes private account data, profile rows and memberships.
  // Shared text-message history is retained for the other conversation members.
  const { error: cleanupError } = await admin.rpc("delete_account_data", { p_user_id: userId });
  if (cleanupError) {
    return json({ message: "پاک‌سازی اطلاعات حساب ناموفق بود؛ حساب هنوز حذف نشده است." }, 503);
  }

  const { error: deleteError } = await admin.auth.admin.deleteUser(userId);
  if (deleteError) {
    return json({ message: "اطلاعات شخصی پاک شد، اما حذف نهایی حساب کامل نشد. با پشتیبانی تماس بگیر." }, 503);
  }

  return json({ deleted: true });
});
