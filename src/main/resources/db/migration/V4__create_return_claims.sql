-- Lets a claim point to a batch and its shop together (see fk_claims_batch below).
ALTER TABLE stock_batches ADD CONSTRAINT uk_batches_id_shop UNIQUE (id, shop_id);

CREATE TABLE return_claims (
    id              BIGINT         NOT NULL AUTO_INCREMENT,
    shop_id         BIGINT         NOT NULL,
    batch_id        BIGINT         NOT NULL,
    quantity        INT            NOT NULL,
    -- Quantity x cost on the day the claim was made. It never changes after that.
    claim_amount    DECIMAL(16, 2) NOT NULL,
    received_amount DECIMAL(16, 2) NULL,
    status          VARCHAR(10)    NOT NULL,
    claim_date      DATE           NOT NULL,
    settled_date    DATE           NULL,
    note            VARCHAR(255)   NULL,
    version         BIGINT         NOT NULL DEFAULT 0,
    created_at      DATETIME(6)    NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    KEY ix_claims_shop_status (shop_id, status),
    CONSTRAINT fk_claims_shop FOREIGN KEY (shop_id) REFERENCES shops (id),
    -- The database itself refuses a batch that belongs to a different shop.
    CONSTRAINT fk_claims_batch FOREIGN KEY (batch_id, shop_id) REFERENCES stock_batches (id, shop_id),
    CONSTRAINT ck_claims_quantity CHECK (quantity > 0),
    CONSTRAINT ck_claims_received CHECK (received_amount > 0 AND received_amount <= claim_amount),
    -- Money received and a settled date must fit the status.
    CONSTRAINT ck_claims_status CHECK (
        (status = 'PENDING' AND received_amount IS NULL AND settled_date IS NULL)
        OR (status = 'PAID' AND received_amount IS NOT NULL AND settled_date IS NOT NULL)
        OR (status = 'REJECTED' AND received_amount IS NULL AND settled_date IS NOT NULL))
);
