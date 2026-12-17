-- Allow the trusted set-phone-number Edge Function (service_role) to persist phone_number.
-- Keep the grant column-scoped; do not grant broad profile updates.
GRANT UPDATE (phone_number) ON TABLE public.profiles TO service_role;
