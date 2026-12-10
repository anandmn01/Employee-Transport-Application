-- V6: Outbox worker lease & claim columns for short-transaction batch claiming and abandoned-lease recovery
ALTER TABLE public.outbox_events
    ADD COLUMN IF NOT EXISTS claimed_by varchar(128),
    ADD COLUMN IF NOT EXISTS claimed_until timestamp with time zone;

DROP INDEX IF EXISTS public.idx_outbox_events_pending;

CREATE INDEX IF NOT EXISTS idx_outbox_events_claimable
    ON public.outbox_events (service_name, status, next_attempt_at, claimed_until, created_at)
    WHERE status IN ('PENDING', 'FAILED', 'PROCESSING');
