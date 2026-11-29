ALTER TABLE merchant_settings
    ADD COLUMN gstin VARCHAR(50) NULL,
    ADD COLUMN business_address VARCHAR(255) NULL,
    ADD COLUMN payment_notes VARCHAR(255) NULL;