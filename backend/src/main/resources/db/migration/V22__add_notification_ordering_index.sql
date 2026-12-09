-- Stage 2.2 S2-08 evidence-driven read-path optimization.
-- On a disposable PostgreSQL 18 cluster with 50,000 notifications distributed
-- across 10 recipients (5,000 per recipient), recipient-scoped latest-first
-- listing required a full per-recipient scan plus top-N sort; this additive
-- ordering index removes that sort. The 90-day dashboard query likewise can
-- scan only matching rows in output order. No query, ordering, permission,
-- pagination, result shape or write contract changes.

CREATE INDEX idx_notifications_recipient_created_id
    ON notifications (recipient_id, created_at DESC, id DESC);
