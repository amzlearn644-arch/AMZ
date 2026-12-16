-- AMZ Messenger v0.7.0: indexes for high-frequency membership, unread and story queries.
-- Keep indexes narrow and aligned with the filters used by the Android client.
CREATE INDEX IF NOT EXISTS conversation_members_user_conversation_idx
    ON public.conversation_members (user_id, conversation_id);

CREATE INDEX IF NOT EXISTS conversation_members_conversation_user_idx
    ON public.conversation_members (conversation_id, user_id);

CREATE INDEX IF NOT EXISTS message_deletions_user_message_idx
    ON public.message_deletions (user_id, message_id);

CREATE INDEX IF NOT EXISTS story_views_viewer_story_idx
    ON public.story_views (viewer_id, story_id);

ANALYZE public.conversation_members;
ANALYZE public.message_deletions;
ANALYZE public.story_views;
