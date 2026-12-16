UPDATE storage.buckets
SET allowed_mime_types = ARRAY(
 SELECT DISTINCT mime FROM unnest(coalesce(allowed_mime_types,ARRAY[]::text[]) || ARRAY['image/gif','audio/3gpp','audio/x-m4a','audio/m4a']) AS mime
)
WHERE id='amz-chat-files';
