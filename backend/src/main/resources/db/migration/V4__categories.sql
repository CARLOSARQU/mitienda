-- MiTienda shared product categories (PostgreSQL 16)

CREATE TABLE category (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_category_name_not_blank CHECK (btrim(name) <> '')
);
CREATE UNIQUE INDEX uq_category_name_ci ON category (lower(btrim(name)));
COMMENT ON TABLE category IS 'Product categories shared by shop products and the master catalog.';

INSERT INTO category (name)
SELECT DISTINCT ON (lower(btrim(category))) btrim(category)
FROM (
    SELECT category FROM product
    UNION ALL
    SELECT category FROM catalog_product
) AS legacy(category)
WHERE btrim(category) <> ''
ORDER BY lower(btrim(category)), btrim(category);

ALTER TABLE product ADD COLUMN category_id BIGINT REFERENCES category (id) ON DELETE RESTRICT;
UPDATE product p
SET category_id = c.id
FROM category c
WHERE lower(btrim(p.category)) = lower(c.name);
ALTER TABLE product DROP COLUMN category;
CREATE INDEX ix_product_category_id ON product (category_id);

ALTER TABLE catalog_product ADD COLUMN category_id BIGINT REFERENCES category (id) ON DELETE RESTRICT;
UPDATE catalog_product cp
SET category_id = c.id
FROM category c
WHERE lower(btrim(cp.category)) = lower(c.name);
ALTER TABLE catalog_product DROP COLUMN category;
CREATE INDEX ix_catalog_product_category_id ON catalog_product (category_id);
