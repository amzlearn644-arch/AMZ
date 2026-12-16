CREATE OR REPLACE FUNCTION public.register_device(p_device_id text,p_device_name text,p_push_token text DEFAULT NULL,p_app_version text DEFAULT NULL)
RETURNS uuid LANGUAGE plpgsql SECURITY DEFINER SET search_path=''
AS $$
DECLARE v_uid uuid:=(SELECT auth.uid()); v_id uuid;
BEGIN
 IF v_uid IS NULL THEN RAISE EXCEPTION 'Authentication required'; END IF;
 IF p_device_id IS NULL OR length(p_device_id) NOT BETWEEN 8 AND 128 THEN RAISE EXCEPTION 'Invalid device id'; END IF;
 INSERT INTO public.device_registrations(user_id,device_id,device_name,push_token,app_version,last_active_at,revoked_at)
 VALUES(v_uid,p_device_id,left(coalesce(p_device_name,'Android device'),100),p_push_token,p_app_version,now(),NULL)
 ON CONFLICT(user_id,device_id) DO UPDATE SET device_name=excluded.device_name,
 push_token=coalesce(excluded.push_token,public.device_registrations.push_token),
 app_version=excluded.app_version,last_active_at=now()
 WHERE public.device_registrations.revoked_at IS NULL
 RETURNING id INTO v_id;
 RETURN v_id;
END $$;
