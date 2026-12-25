-- Pieces one account can hold in unpaid orders, next to the limit per IP address. An admin can change it.
ALTER TABLE order_limits ADD COLUMN max_reserved_pieces_per_user INTEGER NOT NULL DEFAULT 20
    CHECK (max_reserved_pieces_per_user > 0);
