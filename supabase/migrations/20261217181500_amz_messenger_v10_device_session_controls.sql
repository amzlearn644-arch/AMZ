DROP FUNCTION IF EXISTS public.list_my_devices();
CREATE FUNCTION public.list_my_devices()
RETURNS TABLE(id uuid,device_id text,device_name text,platform text,app_version text,last_active_at timestamptz,created_at timestamptz,is_current boolean)
LANGUAGE sql SECURITY DEFINER SET search_path=''
AS $$
 SELECT d.id,d.device_id,d.device_name,d.platform,d.app_version,d.last_active_at,d.created_at,
        d.device_id=coalesce(current_setting('request.headers',true)::json->>'x-amz-device-id','') AS is_current
 FROM public.device_registrations d WHERE d.user_id=(SELECT auth.uid()) AND d.revoked_at IS NULL
 ORDER BY d.last_active_at DESC
$$;

CREATE OR REPLACE FUNCTION public.revoke_my_device(p_device_id text,p_current_device_id text)
RETURNS boolean LANGUAGE plpgsql SECURITY DEFINER SET search_path=''
AS $$
BEGIN
 IF p_device_id IS NULL OR p_device_id=p_current_device_id THEN RAISE EXCEPTION 'Cannot revoke this device from itself'; END IF;
 UPDATE public.device_registrations SET revoked_at=now(),push_token=NULL
 WHERE user_id=(SELECT auth.uid()) AND device_id=p_device_id AND revoked_at IS NULL;
 RETURN FOUND;
END $$;

CREATE OR REPLACE FUNCTION public.check_current_device(p_device_id text)
RETURNS boolean LANGUAGE plpgsql SECURITY DEFINER SET search_path=''
AS $$
DECLARE v_revoked timestamptz; v_found boolean;
BEGIN
 SELECT d.revoked_at INTO v_revoked FROM public.device_registrations d
 WHERE d.user_id=(SELECT auth.uid()) AND d.device_id=p_device_id;
 v_found := FOUND;
 RETURN (SELECT auth.uid()) IS NOT NULL AND v_found AND v_revoked IS NULL;
END $$;
GRANT EXECUTE ON FUNCTION public.list_my_devices() TO authenticated;
GRANT EXECUTE ON FUNCTION public.revoke_my_device(text,text) TO authenticated;
GRANT EXECUTE ON FUNCTION public.check_current_device(text) TO authenticated;
REVOKE ALL ON FUNCTION public.revoke_my_device(text,text) FROM PUBLIC,anon;
