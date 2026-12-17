CREATE TABLE suppliers (
    id                 BIGINT       NOT NULL AUTO_INCREMENT,
    shop_id            BIGINT       NOT NULL,
    name               VARCHAR(100) NOT NULL,
    phone              VARCHAR(20)  NULL,
    -- Days before expiry by which stock must go back. NULL means the supplier takes no returns.
    return_window_days INT          NULL,
    active             BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at         DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    CONSTRAINT fk_suppliers_shop FOREIGN KEY (shop_id) REFERENCES shops (id),
    CONSTRAINT ck_suppliers_return_window CHECK (return_window_days >= 0)
);
