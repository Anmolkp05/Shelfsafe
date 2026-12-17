-- Lets a batch point to a supplier and its shop together (see fk_batches_supplier below).
ALTER TABLE suppliers ADD CONSTRAINT uk_suppliers_id_shop UNIQUE (id, shop_id);

CREATE TABLE stock_batches (
    id            BIGINT         NOT NULL AUTO_INCREMENT,
    shop_id       BIGINT         NOT NULL,
    supplier_id   BIGINT         NOT NULL,
    product_name  VARCHAR(100)   NOT NULL,
    -- How many are on the shelf now.
    quantity      INT            NOT NULL,
    unit_cost     DECIMAL(10, 2) NOT NULL,
    expiry_date   DATE           NOT NULL,
    -- Flags, refreshed when a batch or its supplier is saved and by the daily job.
    near_expiry   BOOLEAN        NOT NULL DEFAULT FALSE,
    return_due    BOOLEAN        NOT NULL DEFAULT FALSE,
    return_missed BOOLEAN        NOT NULL DEFAULT FALSE,
    disposed_on   DATE           NULL,
    version       BIGINT         NOT NULL DEFAULT 0,
    created_at    DATETIME(6)    NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    KEY ix_batches_shop_expiry (shop_id, expiry_date),
    CONSTRAINT fk_batches_shop FOREIGN KEY (shop_id) REFERENCES shops (id),
    -- The database itself refuses a supplier that belongs to a different shop.
    CONSTRAINT fk_batches_supplier FOREIGN KEY (supplier_id, shop_id) REFERENCES suppliers (id, shop_id),
    CONSTRAINT ck_batches_quantity CHECK (quantity >= 0),
    CONSTRAINT ck_batches_unit_cost CHECK (unit_cost >= 0)
);
