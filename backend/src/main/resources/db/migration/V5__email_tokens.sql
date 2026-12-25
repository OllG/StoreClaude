-- Email confirmation of new accounts and password reset by email. Existing accounts count as confirmed.
ALTER TABLE users ADD COLUMN email_verified BOOLEAN NOT NULL DEFAULT TRUE;
-- Set when staff change the login email; no reset link goes to the new address for a few days.
ALTER TABLE users ADD COLUMN email_changed_at TIMESTAMPTZ;

CREATE TABLE email_tokens (
    id         BIGSERIAL PRIMARY KEY,
    user_id    BIGINT       NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    purpose    VARCHAR(20)  NOT NULL CHECK (purpose IN ('CONFIRM_EMAIL', 'RESET_PASSWORD')),
    token_hash VARCHAR(64)  NOT NULL UNIQUE,   -- SHA-256; the token itself is only in the email
    created_at TIMESTAMPTZ  NOT NULL,
    expires_at TIMESTAMPTZ  NOT NULL,
    UNIQUE (user_id, purpose)
);
