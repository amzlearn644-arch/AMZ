-- AMZ Messenger v0.6.2: distinguish online presence from typing presence.
-- Presence payloads expose only the signal allowed by the owner's privacy settings.

DROP POLICY IF EXISTS "amz chat members can send realtime" ON realtime.messages;

CREATE POLICY "amz chat members can send realtime"
ON realtime.messages
FOR INSERT TO authenticated
WITH CHECK (
    (
        extension = 'broadcast'
        AND EXISTS (
            SELECT 1
            FROM public.conversation_members cm
            WHERE cm.user_id = (SELECT auth.uid())
              AND ('amz:chat:' || cm.conversation_id::text) = (SELECT realtime.topic())
        )
    )
    OR
    (
        extension = 'presence'
        AND EXISTS (
            SELECT 1
            FROM public.profiles p
            JOIN public.conversation_members cm ON cm.user_id = p.id
            JOIN public.conversations c ON c.id = cm.conversation_id
            WHERE p.id = (SELECT auth.uid())
              AND ('amz:chat:' || cm.conversation_id::text) = (SELECT realtime.topic())
              AND (
                    CASE
                      WHEN COALESCE(
                          realtime.messages.payload ->> 'typing',
                          realtime.messages.payload #>> '{payload,typing}',
                          'false'
                      ) = 'true'
                      THEN (
                          p.typing_visibility = 'everyone'
                          OR (
                              p.typing_visibility = 'contacts'
                              AND c.conversation_type = 'direct'
                          )
                      )
                      ELSE (
                          p.last_seen_visibility = 'everyone'
                          OR (
                              p.last_seen_visibility = 'contacts'
                              AND c.conversation_type = 'direct'
                          )
                      )
                    END
              )
        )
    )
);

NOTIFY pgrst, 'reload schema';
