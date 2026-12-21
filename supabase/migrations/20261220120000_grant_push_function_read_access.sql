-- Keep the notify-message Edge Function's service_role read access reproducible.
-- The function validates the caller's JWT before using service_role for recipient lookup.
GRANT SELECT ON TABLE
  public.messages,
  public.conversation_members,
  public.user_blocks,
  public.device_registrations,
  public.push_notification_preferences,
  public.conversations
TO service_role;
