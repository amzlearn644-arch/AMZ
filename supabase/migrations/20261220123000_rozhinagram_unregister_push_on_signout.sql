-- A signed-out device must not continue receiving the previous account's private messages.
CREATE OR REPLACE FUNCTION public.unregister_my_device_push_token(p_device_id text)
RETURNS boolean
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path TO ''
AS $function$
DECLARE
  v_uid uuid := (SELECT auth.uid());
  v_updated integer;
BEGIN
  IF v_uid IS NULL THEN
    RAISE EXCEPTION 'Authentication required';
  END IF;
  IF p_device_id IS NULL OR length(p_device_id) NOT BETWEEN 8 AND 128 THEN
    RAISE EXCEPTION 'Invalid device id';
  END IF;

  UPDATE public.device_registrations
  SET push_token = NULL, last_active_at = now()
  WHERE user_id = v_uid
    AND device_id = p_device_id
    AND revoked_at IS NULL;

  GET DIAGNOSTICS v_updated = ROW_COUNT;
  RETURN v_updated > 0;
END;
$function$;

REVOKE ALL ON FUNCTION public.unregister_my_device_push_token(text) FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.unregister_my_device_push_token(text) TO authenticated;
