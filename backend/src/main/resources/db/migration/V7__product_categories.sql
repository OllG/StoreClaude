-- A product can have several categories; managers create new ones.
CREATE TABLE categories (
    id   BIGSERIAL PRIMARY KEY,
    name VARCHAR(100) NOT NULL
);
CREATE UNIQUE INDEX uq_categories_name ON categories (lower(name));

CREATE TABLE product_categories (
    product_id  BIGINT NOT NULL REFERENCES products (id),
    category_id BIGINT NOT NULL REFERENCES categories (id),
    PRIMARY KEY (product_id, category_id)
);
CREATE INDEX idx_product_categories_category ON product_categories (category_id);

INSERT INTO categories (name)
SELECT min(trim(category)) FROM products GROUP BY lower(trim(category));

INSERT INTO product_categories (product_id, category_id)
SELECT p.id, c.id FROM products p JOIN categories c ON lower(c.name) = lower(trim(p.category));

ALTER TABLE products DROP COLUMN category;
