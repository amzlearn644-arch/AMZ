-- Persian-aware search for public profiles and public channels.
-- The functions remain SECURITY INVOKER so existing RLS policies are enforced.
CREATE OR REPLACE FUNCTION public.search_profiles_normalized(
  p_query text,
  p_limit integer DEFAULT 30
)
RETURNS TABLE (
  id uuid,
  username text,
  display_name text,
  avatar_url text,
  bio text,
  last_seen_visibility text,
  profile_photo_visibility text,
  typing_visibility text,
  read_receipts_enabled boolean,
  public_key text
)
LANGUAGE sql
STABLE
SECURITY INVOKER
SET search_path = ''
AS $function$
  WITH q AS (
    SELECT translate(
      replace(replace(lower(regexp_replace(btrim(coalesce(p_query, '')), '^@', '')), chr(8204), ''), chr(8205), ''),
      'يك',
      'یک'
    ) AS term
  )
  SELECT
    p.id,
    p.username,
    p.display_name,
    p.avatar_url,
    p.bio,
    p.last_seen_visibility,
    p.profile_photo_visibility,
    p.typing_visibility,
    p.read_receipts_enabled,
    p.public_key
  FROM public.profiles AS p
  CROSS JOIN q
  WHERE q.term <> ''
    AND (
      translate(replace(replace(lower(coalesce(p.username, '')), chr(8204), ''), chr(8205), ''), 'يك', 'یک') LIKE '%' || q.term || '%'
      OR translate(replace(replace(lower(coalesce(p.display_name, '')), chr(8204), ''), chr(8205), ''), 'يك', 'یک') LIKE '%' || q.term || '%'
    )
  ORDER BY
    (translate(replace(replace(lower(coalesce(p.username, '')), chr(8204), ''), chr(8205), ''), 'يك', 'یک') LIKE q.term || '%') DESC,
    p.display_name ASC
  LIMIT greatest(1, least(coalesce(p_limit, 30), 50));
$function$;

CREATE OR REPLACE FUNCTION public.search_public_channels_normalized(
  p_query text,
  p_limit integer DEFAULT 30
)
RETURNS TABLE (
  id uuid,
  title text,
  is_group boolean,
  created_by uuid,
  created_at timestamptz,
  updated_at timestamptz,
  conversation_type text,
  description text,
  is_public boolean,
  invite_code text,
  invite_expires_at timestamptz,
  slow_mode_seconds integer,
  is_verified boolean,
  requires_invite_approval boolean,
  avatar_path text
)
LANGUAGE sql
STABLE
SECURITY INVOKER
SET search_path = ''
AS $function$
  WITH q AS (
    SELECT translate(
      replace(replace(lower(btrim(coalesce(p_query, ''))), chr(8204), ''), chr(8205), ''),
      'يك',
      'یک'
    ) AS term
  )
  SELECT
    c.id,
    c.title,
    c.is_group,
    c.created_by,
    c.created_at,
    c.updated_at,
    c.conversation_type,
    c.description,
    c.is_public,
    c.invite_code,
    c.invite_expires_at,
    c.slow_mode_seconds,
    c.is_verified,
    c.requires_invite_approval,
    c.avatar_path
  FROM public.conversations AS c
  CROSS JOIN q
  WHERE c.conversation_type = 'channel'
    AND c.is_public = true
    AND q.term <> ''
    AND (
      translate(replace(replace(lower(coalesce(c.title, '')), chr(8204), ''), chr(8205), ''), 'يك', 'یک') LIKE '%' || q.term || '%'
      OR translate(replace(replace(lower(coalesce(c.description, '')), chr(8204), ''), chr(8205), ''), 'يك', 'یک') LIKE '%' || q.term || '%'
    )
  ORDER BY
    (translate(replace(replace(lower(coalesce(c.title, '')), chr(8204), ''), chr(8205), ''), 'يك', 'یک') LIKE q.term || '%') DESC,
    c.updated_at DESC
  LIMIT greatest(1, least(coalesce(p_limit, 30), 50));
$function$;

REVOKE ALL ON FUNCTION public.search_profiles_normalized(text, integer) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.search_public_channels_normalized(text, integer) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.search_profiles_normalized(text, integer) TO authenticated;
GRANT EXECUTE ON FUNCTION public.search_public_channels_normalized(text, integer) TO authenticated;
