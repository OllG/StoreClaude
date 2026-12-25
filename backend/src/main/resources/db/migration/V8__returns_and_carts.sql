-- A return by the buyer has its own steps: created, shipped (RETURN_IN_TRANSIT), received, refund sent.
ALTER TABLE orders DROP CONSTRAINT orders_status_check;
ALTER TABLE orders ADD CONSTRAINT orders_status_check CHECK (status IN ('AWAITING_PAYMENT', 'IN_REALIZATION',
    'AWAITING_COURIER', 'SHIPPED', 'DELIVERED', 'CANCELLED_AWAITING_REFUND', 'RETURN_CREATED', 'RETURN_IN_TRANSIT',
    'RETURN_RECEIVED', 'REFUNDED', 'CANCELLED'));

-- The cart of an account. Guests keep theirs in the browser.
CREATE TABLE cart_items (
    user_id    BIGINT  NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    product_id BIGINT  NOT NULL REFERENCES products (id),
    quantity   INTEGER NOT NULL CHECK (quantity > 0),
    position   INTEGER NOT NULL,
    PRIMARY KEY (user_id, product_id)
);
