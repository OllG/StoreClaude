-- Complete schema for the web store (see CLAUDE.md "Data model").

CREATE TABLE users (
    id                        BIGSERIAL PRIMARY KEY,
    email                     VARCHAR(255) NOT NULL,
    password_hash             VARCHAR(100) NOT NULL,
    first_name                VARCHAR(100) NOT NULL,
    last_name                 VARCHAR(100) NOT NULL,
    phone                     VARCHAR(50)  NOT NULL DEFAULT '',
    role                      VARCHAR(20)  NOT NULL CHECK (role IN ('CUSTOMER', 'EMPLOYEE', 'MANAGER', 'ADMIN')),
    active                    BOOLEAN      NOT NULL DEFAULT TRUE,
    preferred_shipment_method VARCHAR(20)  CHECK (preferred_shipment_method IN ('COURIER', 'PARCEL_LOCKER', 'STORE_PICKUP')),
    last_parcel_locker_code   VARCHAR(100),
    created_at                TIMESTAMPTZ  NOT NULL
);
CREATE UNIQUE INDEX uq_users_email_lower ON users (LOWER(email));
CREATE INDEX idx_users_role ON users (role);

CREATE TABLE addresses (
    id          BIGSERIAL PRIMARY KEY,
    user_id     BIGINT       NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    label       VARCHAR(100) NOT NULL DEFAULT '',
    street      VARCHAR(255) NOT NULL,
    city        VARCHAR(100) NOT NULL,
    postal_code VARCHAR(20)  NOT NULL,
    country     VARCHAR(100) NOT NULL,
    is_default  BOOLEAN      NOT NULL DEFAULT FALSE
);
CREATE INDEX idx_addresses_user ON addresses (user_id);

CREATE TABLE products (
    id                  BIGSERIAL PRIMARY KEY,
    name                VARCHAR(200)  NOT NULL,
    description         VARCHAR(4000) NOT NULL DEFAULT '',
    image_url           VARCHAR(500),
    category            VARCHAR(100)  NOT NULL,
    regular_price       NUMERIC(12, 2) NOT NULL CHECK (regular_price > 0),
    cost_price          NUMERIC(12, 2) NOT NULL CHECK (cost_price >= 0),
    stock               INTEGER       NOT NULL CHECK (stock >= 0),
    low_stock_threshold INTEGER       NOT NULL DEFAULT 5 CHECK (low_stock_threshold >= 0),
    status              VARCHAR(20)   NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'PHASING_OUT', 'INACTIVE')),
    sold_count          INTEGER       NOT NULL DEFAULT 0 CHECK (sold_count >= 0),
    version             BIGINT        NOT NULL DEFAULT 0,
    created_at          TIMESTAMPTZ   NOT NULL
);
CREATE INDEX idx_products_status ON products (status);
CREATE INDEX idx_products_category ON products (category);

CREATE TABLE discounts (
    id         BIGSERIAL PRIMARY KEY,
    product_id BIGINT         NOT NULL REFERENCES products (id),
    type       VARCHAR(10)    NOT NULL CHECK (type IN ('PERCENT', 'PRICE')),
    value      NUMERIC(12, 2) NOT NULL CHECK (value > 0),
    starts_at  TIMESTAMPTZ    NOT NULL,
    ends_at    TIMESTAMPTZ    NOT NULL,
    created_by BIGINT         REFERENCES users (id),
    CHECK (ends_at > starts_at)
);
CREATE INDEX idx_discounts_product_period ON discounts (product_id, starts_at, ends_at);

CREATE SEQUENCE order_number_seq START WITH 1 INCREMENT BY 1;

CREATE TABLE orders (
    id                     BIGSERIAL PRIMARY KEY,
    order_number           VARCHAR(30)    NOT NULL UNIQUE,
    user_id                BIGINT         REFERENCES users (id),
    contact_first_name     VARCHAR(100)   NOT NULL,
    contact_last_name      VARCHAR(100)   NOT NULL,
    contact_email          VARCHAR(255)   NOT NULL,
    contact_phone          VARCHAR(50)    NOT NULL DEFAULT '',
    ship_street            VARCHAR(255),
    ship_city              VARCHAR(100),
    ship_postal_code       VARCHAR(20),
    ship_country           VARCHAR(100),
    shipment_method        VARCHAR(20)    NOT NULL CHECK (shipment_method IN ('COURIER', 'PARCEL_LOCKER', 'STORE_PICKUP')),
    parcel_locker_code     VARCHAR(100),
    carrier                VARCHAR(100),
    tracking_number        VARCHAR(100),
    status                 VARCHAR(30)    NOT NULL CHECK (status IN ('AWAITING_PAYMENT', 'IN_REALIZATION', 'AWAITING_COURIER',
                               'SHIPPED', 'DELIVERED', 'CANCELLED_AWAITING_REFUND', 'RETURN_IN_TRANSIT', 'CANCELLED')),
    total_amount           NUMERIC(12, 2) NOT NULL,
    total_cost             NUMERIC(12, 2) NOT NULL,
    created_at             TIMESTAMPTZ    NOT NULL,
    updated_at             TIMESTAMPTZ    NOT NULL,
    paid_at                TIMESTAMPTZ,
    cancellation_reason    VARCHAR(1000),
    cancelled_at           TIMESTAMPTZ,
    return_tracking_number VARCHAR(100),
    return_received_at     TIMESTAMPTZ,
    refund_amount          NUMERIC(12, 2),
    refund_reference       VARCHAR(255),
    refunded_at            TIMESTAMPTZ
);
CREATE INDEX idx_orders_status ON orders (status);
CREATE INDEX idx_orders_created_at ON orders (created_at);
CREATE INDEX idx_orders_user ON orders (user_id);
CREATE INDEX idx_orders_contact_email ON orders (LOWER(contact_email));

CREATE TABLE order_items (
    id                BIGSERIAL PRIMARY KEY,
    order_id          BIGINT         NOT NULL REFERENCES orders (id) ON DELETE CASCADE,
    product_id        BIGINT         NOT NULL REFERENCES products (id),
    product_name      VARCHAR(200)   NOT NULL,
    quantity          INTEGER        NOT NULL CHECK (quantity > 0),
    unit_price        NUMERIC(12, 2) NOT NULL,
    unit_cost         NUMERIC(12, 2) NOT NULL,
    returned_quantity INTEGER        NOT NULL DEFAULT 0 CHECK (returned_quantity >= 0),
    restocked_quantity INTEGER       NOT NULL DEFAULT 0 CHECK (restocked_quantity >= 0)
);
CREATE INDEX idx_order_items_order ON order_items (order_id);
CREATE INDEX idx_order_items_product ON order_items (product_id);

CREATE TABLE order_status_history (
    id            BIGSERIAL PRIMARY KEY,
    order_id      BIGINT       NOT NULL REFERENCES orders (id) ON DELETE CASCADE,
    status        VARCHAR(30)  NOT NULL,
    changed_at    TIMESTAMPTZ  NOT NULL,
    changed_by_id BIGINT       REFERENCES users (id),
    note          VARCHAR(1000)
);
CREATE INDEX idx_order_history_order ON order_status_history (order_id);

CREATE TABLE stock_deliveries (
    id         BIGSERIAL PRIMARY KEY,
    product_id BIGINT       NOT NULL REFERENCES products (id),
    quantity   INTEGER      NOT NULL CHECK (quantity > 0),
    source     VARCHAR(20)  NOT NULL CHECK (source IN ('DELIVERY', 'RETURN')),
    order_id   BIGINT       REFERENCES orders (id),
    note       VARCHAR(1000),
    created_by BIGINT       REFERENCES users (id),
    created_at TIMESTAMPTZ  NOT NULL
);
CREATE INDEX idx_stock_deliveries_product ON stock_deliveries (product_id);
