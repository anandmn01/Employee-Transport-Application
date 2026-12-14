-- V7: Durable revoked token JTIs so single-session logouts survive Redis restarts
CREATE TABLE IF NOT EXISTS public.revoked_tokens (
    jti varchar(64) PRIMARY KEY,
    expires_at timestamp with time zone NOT NULL,
    revoked_at timestamp with time zone NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_revoked_tokens_expires_at
    ON public.revoked_tokens (expires_at);
