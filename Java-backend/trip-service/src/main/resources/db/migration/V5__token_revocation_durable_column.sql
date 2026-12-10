-- V5: Durable token revocation cutoff column on user_accounts (fallback when Redis is unavailable)
ALTER TABLE public.user_accounts
    ADD COLUMN IF NOT EXISTS token_valid_after timestamp with time zone;
