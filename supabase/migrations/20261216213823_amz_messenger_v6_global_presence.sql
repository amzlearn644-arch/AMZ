-- Allow signed-in AMZ users to share only minimal global online presence.
-- The client tracks users globally only when their last-seen visibility is "everyone".
-- Users with "contacts" visibility remain visible only through existing member-scoped chat channels.
DROP POLICY IF EXISTS "amz global users can receive presence" ON realtime.messages;
CREATE POLICY "amz global users can receive presence"
  ON realtime.messages
  FOR SELECT
  TO authenticated
  USING (
    extension = 'presence'
    AND (SELECT realtime.topic()) = 'amz:presence:global'
  );

DROP POLICY IF EXISTS "amz global users can send presence" ON realtime.messages;
CREATE POLICY "amz global users can send presence"
  ON realtime.messages
  FOR INSERT
  TO authenticated
  WITH CHECK (
    extension = 'presence'
    AND (SELECT realtime.topic()) = 'amz:presence:global'
  );
