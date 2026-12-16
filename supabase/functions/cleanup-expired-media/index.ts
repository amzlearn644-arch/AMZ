import { createClient } from "jsr:@supabase/supabase-js@2";

Deno.serve(async (req) => {
  if (req.method !== "POST") return new Response("Method not allowed", { status: 405 });
  const authHeader = req.headers.get("Authorization") ?? "";
  const token = authHeader.replace(/^Bearer\s+/i, "");
  const url = Deno.env.get("SUPABASE_URL")!;
  const serviceKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!;
  const admin = createClient(url, serviceKey);
  const userClient = createClient(url, Deno.env.get("SUPABASE_ANON_KEY") ?? "", { global: { headers: { Authorization: `Bearer ${token}` } } });
  const { data: user, error } = await userClient.auth.getUser(token);
  if (error || !user.user) return new Response("Unauthorized", { status: 401 });
  const { data: rows, error: queueError } = await admin.from("expired_media_cleanup_queue")
    .select("id,bucket_id,object_path").is("processed_at", null).order("queued_at").limit(100);
  if (queueError) return Response.json({ error: queueError.message }, { status: 500 });
  let removed = 0;
  for (const bucket of [...new Set((rows ?? []).map((r) => r.bucket_id))]) {
    const batch = (rows ?? []).filter((r) => r.bucket_id === bucket);
    const { error: removeError } = await admin.storage.from(bucket).remove(batch.map((r) => r.object_path));
    if (removeError) continue;
    const ids = batch.map((r) => r.id);
    await admin.from("expired_media_cleanup_queue").update({ processed_at: new Date().toISOString() }).in("id", ids);
    removed += batch.length;
  }
  return Response.json({ processed: removed });
});
