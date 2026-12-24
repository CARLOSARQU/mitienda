-- MiTienda barcode support and global master catalog (PostgreSQL 16)

ALTER TABLE product ADD COLUMN barcode TEXT;
ALTER TABLE product
    ADD CONSTRAINT ck_product_barcode_format CHECK (barcode IS NULL OR barcode ~ '^[0-9]{8,14}$');
CREATE UNIQUE INDEX ux_product_shop_id_barcode ON product (shop_id, barcode) WHERE barcode IS NOT NULL;

CREATE TABLE catalog_product (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    barcode TEXT NOT NULL,
    name TEXT NOT NULL,
    category TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_catalog_product_barcode UNIQUE (barcode),
    CONSTRAINT ck_catalog_product_barcode_format CHECK (barcode ~ '^[0-9]{8,14}$'),
    CONSTRAINT ck_catalog_product_name_not_blank CHECK (btrim(name) <> '')
);
COMMENT ON TABLE catalog_product IS 'Global master catalog of products shared across shops.';
