-- =====================================================================
-- V4: Inventory management (Admin only).
--  * Ambulances and products belong to a health care center (facility).
--  * inventory_product.master_quantity = stock held at the center store.
--  * Assigning to an ambulance moves quantity master -> ambulance_stock.
--  * Every movement is written to inventory_txn (append-only ledger).
-- =====================================================================

CREATE TABLE ambulance (
    id              BIGSERIAL PRIMARY KEY,
    vehicle_no      VARCHAR(20)  NOT NULL UNIQUE,      -- registration number, e.g. CG04AB1234
    ambulance_type  VARCHAR(20)  NOT NULL,             -- BLS / ALS / PTV / NEONATAL
    facility_id     BIGINT       NOT NULL REFERENCES facility(id),
    driver_name     VARCHAR(120),
    driver_phone    VARCHAR(15),
    status          VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',  -- ACTIVE / MAINTENANCE / INACTIVE
    remarks         VARCHAR(300),
    created_at      TIMESTAMP    NOT NULL DEFAULT now(),
    updated_at      TIMESTAMP    NOT NULL DEFAULT now()
);
CREATE INDEX ix_ambulance_facility ON ambulance(facility_id);

CREATE TABLE inventory_product (
    id               BIGSERIAL PRIMARY KEY,
    code             VARCHAR(30)  NOT NULL,
    name             VARCHAR(150) NOT NULL,
    category         VARCHAR(30)  NOT NULL,            -- MEDICINE / CONSUMABLE / EQUIPMENT / OXYGEN / OTHER
    unit             VARCHAR(20)  NOT NULL,            -- e.g. Nos, Box, Strip, Vial, Cylinder
    facility_id      BIGINT       NOT NULL REFERENCES facility(id),
    master_quantity  INT          NOT NULL DEFAULT 0 CHECK (master_quantity >= 0),
    reorder_level    INT          NOT NULL DEFAULT 0 CHECK (reorder_level >= 0),
    active           BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at       TIMESTAMP    NOT NULL DEFAULT now(),
    updated_at       TIMESTAMP    NOT NULL DEFAULT now(),
    CONSTRAINT uq_product_facility_code UNIQUE (facility_id, code)
);
CREATE INDEX ix_product_facility ON inventory_product(facility_id);

CREATE TABLE ambulance_stock (
    id            BIGSERIAL PRIMARY KEY,
    ambulance_id  BIGINT    NOT NULL REFERENCES ambulance(id),
    product_id    BIGINT    NOT NULL REFERENCES inventory_product(id),
    quantity      INT       NOT NULL DEFAULT 0 CHECK (quantity >= 0),
    updated_at    TIMESTAMP NOT NULL DEFAULT now(),
    CONSTRAINT uq_ambulance_product UNIQUE (ambulance_id, product_id)
);
CREATE INDEX ix_stock_product ON ambulance_stock(product_id);

-- txn_type: STOCK_IN (+master), WRITE_OFF (-master), ASSIGN (master -> ambulance),
--           RETURN (ambulance -> master), CONSUME (-ambulance, used on patients)
CREATE TABLE inventory_txn (
    id               BIGSERIAL PRIMARY KEY,
    product_id       BIGINT      NOT NULL REFERENCES inventory_product(id),
    ambulance_id     BIGINT      REFERENCES ambulance(id),
    txn_type         VARCHAR(20) NOT NULL,
    quantity         INT         NOT NULL CHECK (quantity > 0),
    master_after     INT         NOT NULL,
    ambulance_after  INT,
    remarks          VARCHAR(300),
    created_by       VARCHAR(50) NOT NULL,
    created_at       TIMESTAMP   NOT NULL DEFAULT now()
);
CREATE INDEX ix_txn_product ON inventory_txn(product_id, created_at DESC);
CREATE INDEX ix_txn_ambulance ON inventory_txn(ambulance_id, created_at DESC);
CREATE INDEX ix_txn_created ON inventory_txn(created_at DESC);
