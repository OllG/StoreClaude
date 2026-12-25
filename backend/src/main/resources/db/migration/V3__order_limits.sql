-- Fast payment only (24 h), and limits on unpaid orders that an admin can change.

-- Visitor address (IPv4, or IPv6 /64) of an order placed on the site; cleared once the order is no longer unpaid.
ALTER TABLE orders ADD COLUMN client_ip VARCHAR(45);
CREATE INDEX idx_orders_unpaid_ip ON orders (client_ip) WHERE status = 'AWAITING_PAYMENT';

-- Unpaid orders from the time of bank transfer (72 h) are due at once. The expiry job then cancels them the normal
-- way, which returns their stock and writes the history.
UPDATE orders SET payment_due_at = now() WHERE status = 'AWAITING_PAYMENT' AND payment_method = 'BANK_TRANSFER';

CREATE TABLE order_limits (
    id                         SMALLINT PRIMARY KEY CHECK (id = 1),
    max_unpaid_per_email       INTEGER NOT NULL CHECK (max_unpaid_per_email > 0),
    max_unpaid_per_user        INTEGER NOT NULL CHECK (max_unpaid_per_user > 0),
    max_unpaid_per_ip          INTEGER NOT NULL CHECK (max_unpaid_per_ip > 0),
    max_reserved_pieces_per_ip INTEGER NOT NULL CHECK (max_reserved_pieces_per_ip > 0)
);
INSERT INTO order_limits VALUES (1, 2, 2, 2, 50);
