-- Security hardening: payment deadline, automatic phase-out marker, password/token state, audit log.

ALTER TABLE orders ADD COLUMN payment_method VARCHAR(20) NOT NULL DEFAULT 'BANK_TRANSFER'
    CHECK (payment_method IN ('FAST', 'BANK_TRANSFER'));
-- The default only fills existing rows; new orders must state the method.
ALTER TABLE orders ALTER COLUMN payment_method DROP DEFAULT;
ALTER TABLE orders ADD COLUMN payment_due_at TIMESTAMPTZ;
-- Orders that were unpaid before this rule existed get a full new period instead of being cancelled at once.
UPDATE orders SET payment_due_at = now() + INTERVAL '72 hours' WHERE status = 'AWAITING_PAYMENT';
CREATE INDEX idx_orders_unpaid_due ON orders (payment_due_at) WHERE status = 'AWAITING_PAYMENT';

-- True when a PHASING_OUT product became INACTIVE only because it sold out.
ALTER TABLE products ADD COLUMN auto_deactivated BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE users ADD COLUMN must_change_password BOOLEAN NOT NULL DEFAULT FALSE;
-- Part of every JWT; raising it ends all sessions of the user.
ALTER TABLE users ADD COLUMN token_version INTEGER NOT NULL DEFAULT 0;

CREATE TABLE audit_log (
    id          BIGSERIAL PRIMARY KEY,
    created_at  TIMESTAMPTZ  NOT NULL,
    actor_id    BIGINT       REFERENCES users (id),
    action      VARCHAR(50)  NOT NULL,
    target_type VARCHAR(20)  NOT NULL,
    target_id   BIGINT,
    details     VARCHAR(2000)
);
CREATE INDEX idx_audit_log_target ON audit_log (target_type, target_id);
CREATE INDEX idx_audit_log_created_at ON audit_log (created_at);

-- Order numbers are random now (they were guessable as a sequence).
DROP SEQUENCE order_number_seq;
