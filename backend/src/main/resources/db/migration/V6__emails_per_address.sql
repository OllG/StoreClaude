-- How many different email addresses one IP address may use to register or order as a guest within 24 hours.
ALTER TABLE order_limits ADD COLUMN max_emails_per_ip INTEGER NOT NULL DEFAULT 3 CHECK (max_emails_per_ip > 0);

-- The addresses used in the last 24 hours; older rows are deleted.
CREATE TABLE ip_emails (
    ip      VARCHAR(45)  NOT NULL,   -- IPv4, or IPv6 /64
    email   VARCHAR(255) NOT NULL,
    used_at TIMESTAMPTZ  NOT NULL,
    PRIMARY KEY (ip, email)
);
