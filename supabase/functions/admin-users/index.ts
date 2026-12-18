import { createClient } from "jsr:@supabase/supabase-js@2";
const headers = { "Access-Control-Allow-Origin": "*", "Access-Control-Allow-Headers": "authorization, apikey, content-type", "Access-Control-Allow-Methods": "POST, OPTIONS", "Content-Type": "application/json" };
const json = (body: unknown, status = 200) => new Response(JSON.stringify(body), { status, headers });
Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers });
  if (req.method !== "POST") return json({ message: "Method not allowed" }, 405);
  const token = (req.headers.get("authorization") ?? "").replace(/^Bearer\\s+/i, "").trim();
  if (!token) return json({ message: "ابتدا وارد حساب مدیر شو." }, 401);
  const url = Deno.env.get("SUPABASE_URL"), serviceKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  const publicKey = Deno.env.get("SUPABASE_ANON_KEY") ?? Deno.env.get("SUPABASE_PUBLISHABLE_KEY");
  if (!url || !serviceKey || !publicKey) return json({ message: "تنظیمات امن سرور کامل نیست." }, 503);
  const userClient = createClient(url, publicKey, { auth: { persistSession: false, autoRefreshToken: false }, global: { headers: { Authorization: "Bearer " + token } } });
  const admin = createClient(url, serviceKey, { auth: { persistSession: false, autoRefreshToken: false } });
  const { data: authData, error: authError } = await userClient.auth.getUser(token);
  if (authError || !authData.user) return json({ message: "نشست معتبر نیست؛ دوباره وارد شو." }, 401);
  const meta = authData.user.app_metadata ?? {};
  if (!(meta.admin === true || meta.is_admin === true || meta.role === "admin")) return json({ message: "این حساب هنوز دسترسی مدیر ندارد." }, 403);
  let body: { action?: string; user_id?: string };
  try { body = await req.json(); } catch { return json({ message: "درخواست نامعتبر است." }, 400); }
  if (body.action === "list") {
    const { data, error } = await admin.from("profiles").select("id, username, display_name, phone_number").order("created_at", { ascending: false });
    if (error) return json({ message: "دریافت فهرست حساب‌ها ناموفق بود." }, 503);
    const users = (data ?? []).map(p => ({ id: p.id, username: p.username ?? "", display_name: p.display_name ?? "", phone_number: p.phone_number ?? "" }));
    return json({ users, count: users.length });
  }
  if (body.action === "delete") {
    const id = String(body.user_id ?? "");
    if (!/^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i.test(id)) return json({ message: "شناسه حساب نامعتبر است." }, 400);
    if (id === authData.user.id) return json({ message: "حساب مدیر را از این برنامه حذف نکن." }, 400);
    const { data: objects, error: objectsError } = await admin.rpc("account_deletion_storage_objects", { p_user_id: id });
    if (objectsError) return json({ message: "دریافت فایل‌های حساب ناموفق بود؛ هیچ حسابی حذف نشد." }, 503);
    const grouped = new Map<string, string[]>();
    for (const row of objects ?? []) { const b = String(row.bucket_id ?? ""), p = String(row.object_path ?? ""); if (b && p) grouped.set(b, [...(grouped.get(b) ?? []), p]); }
    for (const [bucket, paths] of grouped) for (let i = 0; i < paths.length; i += 100) {
      const { error } = await admin.storage.from(bucket).remove(paths.slice(i, i + 100));
      if (error) return json({ message: "پاک‌سازی فایل‌ها ناموفق بود؛ حذف حساب متوقف شد." }, 503);
    }
    const { error: cleanupError } = await admin.rpc("delete_account_data", { p_user_id: id });
    if (cleanupError) return json({ message: "پاک‌سازی داده‌های حساب ناموفق بود؛ حساب حذف نشد." }, 503);
    const { error: deleteError } = await admin.auth.admin.deleteUser(id);
    if (deleteError) return json({ message: "حذف نهایی حساب ناموفق بود." }, 503);
    return json({ deleted: true, user_id: id });
  }
  return json({ message: "عملیات ناشناخته است." }, 400);
});
