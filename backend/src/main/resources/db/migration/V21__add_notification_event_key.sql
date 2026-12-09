-- Stage 2.2 durable notification deduplication.
--
-- event_key identifies the logical source event independently of recipient,
-- notification text, created time or resource identifier. The uniqueness scope
-- is (recipient_id, event_key), preserving recipient isolation and legitimate
-- repeated business activity. Existing rows are preserved; each historical row
-- receives a distinct deterministic legacy key derived only from its immutable
-- notification id. No notification or other business record is deleted.
--
-- Before enforcing uniqueness in production, verify historical data:
--   select recipient_id, event_key, count(*)
--   from notifications group by recipient_id, event_key
--   having count(*) > 1;
-- This migration's per-id legacy backfill cannot create conflicts, and no
-- existing row is rewritten except for populating event_key.

ALTER TABLE notifications
    ADD COLUMN event_key VARCHAR(255);

UPDATE notifications
SET event_key = 'legacy:' || id::text
WHERE event_key IS NULL;

ALTER TABLE notifications
    ALTER COLUMN event_key SET NOT NULL;

ALTER TABLE notifications
    ADD CONSTRAINT uk_notifications_recipient_event
    UNIQUE (recipient_id, event_key);
