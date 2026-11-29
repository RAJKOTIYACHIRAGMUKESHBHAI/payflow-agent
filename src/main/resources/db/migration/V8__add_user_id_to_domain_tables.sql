ALTER TABLE clients ADD COLUMN user_id BIGINT NULL;
ALTER TABLE invoices ADD COLUMN user_id BIGINT NULL;
ALTER TABLE merchant_settings ADD COLUMN user_id BIGINT NULL;
ALTER TABLE audit_logs ADD COLUMN user_id BIGINT NULL;
ALTER TABLE payments ADD COLUMN user_id BIGINT NULL;

SET @default_user_id = (SELECT MIN(id) FROM users);

UPDATE clients
SET user_id = @default_user_id
WHERE user_id IS NULL
  AND @default_user_id IS NOT NULL;

UPDATE invoices i
JOIN clients c ON i.client_id = c.id
SET i.user_id = c.user_id
WHERE i.user_id IS NULL
  AND c.user_id IS NOT NULL;

UPDATE invoices
SET user_id = @default_user_id
WHERE user_id IS NULL
  AND @default_user_id IS NOT NULL;

UPDATE merchant_settings
SET user_id = @default_user_id
WHERE user_id IS NULL
  AND @default_user_id IS NOT NULL;

UPDATE audit_logs
SET user_id = @default_user_id
WHERE user_id IS NULL
  AND @default_user_id IS NOT NULL;

UPDATE payments p
JOIN invoices i ON p.invoice_id = i.id
SET p.user_id = i.user_id
WHERE p.user_id IS NULL
  AND i.user_id IS NOT NULL;

UPDATE payments
SET user_id = @default_user_id
WHERE user_id IS NULL
  AND @default_user_id IS NOT NULL;

ALTER TABLE clients DROP INDEX uk_clients_email;
ALTER TABLE invoices DROP INDEX uk_invoices_invoice_number;

ALTER TABLE clients
    ADD CONSTRAINT fk_clients_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    ADD INDEX idx_clients_user_id (user_id),
    ADD UNIQUE INDEX uk_clients_user_email (user_id, email);

ALTER TABLE invoices
    ADD CONSTRAINT fk_invoices_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    ADD INDEX idx_invoices_user_id (user_id),
    ADD UNIQUE INDEX uk_invoices_user_number (user_id, invoice_number);

ALTER TABLE merchant_settings
    ADD CONSTRAINT fk_merchant_settings_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    ADD UNIQUE INDEX uk_merchant_settings_user (user_id);

ALTER TABLE audit_logs
    ADD CONSTRAINT fk_audit_logs_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    ADD INDEX idx_audit_logs_user_timestamp (user_id, timestamp);

ALTER TABLE payments
    ADD CONSTRAINT fk_payments_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    ADD INDEX idx_payments_user_id (user_id);
