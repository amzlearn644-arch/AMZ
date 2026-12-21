-- The register-device Edge Function uses the service role to persist Pushy
-- device tokens. Keep write privileges server-only; authenticated clients must
-- not be able to insert or replace device registrations directly.
GRANT INSERT, UPDATE ON TABLE public.device_registrations TO service_role;
