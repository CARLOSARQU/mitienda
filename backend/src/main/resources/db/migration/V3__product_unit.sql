-- MiTienda product unit of measure (PostgreSQL 16)

ALTER TABLE product ADD COLUMN unit TEXT NOT NULL DEFAULT 'UNIT';
ALTER TABLE product
    ADD CONSTRAINT ck_product_unit CHECK (unit IN ('UNIT', 'KG', 'G', 'L', 'ML'));
