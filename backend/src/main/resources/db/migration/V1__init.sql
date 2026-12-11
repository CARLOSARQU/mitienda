-- MiTienda initial schema (PostgreSQL 16)

CREATE TABLE shop (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name TEXT NOT NULL,
    address TEXT,
    phone TEXT,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    uses_cash_drawer BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_shop_phone_e164 CHECK (phone IS NULL OR phone ~ '^\+[1-9][0-9]{7,14}$')
);
COMMENT ON TABLE shop IS 'Physical shop managed by the application.';

CREATE TABLE app_user (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    phone TEXT NOT NULL,
    email TEXT,
    full_name TEXT NOT NULL,
    password_hash TEXT NOT NULL,
    is_superadmin BOOLEAN NOT NULL DEFAULT FALSE,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_app_user_phone UNIQUE (phone),
    CONSTRAINT ck_app_user_phone_e164 CHECK (phone ~ '^\+[1-9][0-9]{7,14}$')
);
CREATE UNIQUE INDEX ux_app_user_email ON app_user (email) WHERE email IS NOT NULL;
COMMENT ON TABLE app_user IS 'Application users; phone is the login identifier.';

CREATE TABLE shop_membership (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    shop_id BIGINT NOT NULL REFERENCES shop (id),
    user_id BIGINT NOT NULL REFERENCES app_user (id),
    role TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_shop_membership_shop_user UNIQUE (shop_id, user_id),
    CONSTRAINT ck_shop_membership_role CHECK (role IN ('OWNER', 'SELLER'))
);
CREATE INDEX ix_shop_membership_user_id ON shop_membership (user_id);
COMMENT ON TABLE shop_membership IS 'Links users to shops with their role.';

CREATE TABLE customer (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    shop_id BIGINT NOT NULL REFERENCES shop (id),
    name TEXT NOT NULL,
    phone TEXT,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_customer_id_shop UNIQUE (id, shop_id),
    CONSTRAINT ck_customer_phone_e164 CHECK (phone IS NULL OR phone ~ '^\+[1-9][0-9]{7,14}$')
);
CREATE INDEX ix_customer_shop_id_name ON customer (shop_id, name);
COMMENT ON TABLE customer IS 'Shop customers, including credit (fiado) buyers.';

CREATE TABLE product (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    shop_id BIGINT NOT NULL REFERENCES shop (id),
    name TEXT NOT NULL,
    category TEXT,
    sale_price NUMERIC(12, 2) NOT NULL,
    cost_price NUMERIC(12, 2),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_product_id_shop UNIQUE (id, shop_id),
    CONSTRAINT ck_product_sale_price_non_negative CHECK (sale_price >= 0),
    CONSTRAINT ck_product_cost_price_non_negative CHECK (cost_price IS NULL OR cost_price >= 0)
);
CREATE INDEX ix_product_shop_id_active ON product (shop_id) WHERE active;
COMMENT ON TABLE product IS 'Shop products with sale and cost prices.';

CREATE TABLE cash_session (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    shop_id BIGINT NOT NULL REFERENCES shop (id),
    opened_by BIGINT NOT NULL REFERENCES app_user (id),
    opened_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    opening_amount NUMERIC(12, 2) NOT NULL,
    closed_by BIGINT REFERENCES app_user (id),
    closed_at TIMESTAMPTZ,
    counted_amount NUMERIC(12, 2),
    expected_amount NUMERIC(12, 2),
    difference NUMERIC(12, 2),
    CONSTRAINT uq_cash_session_id_shop UNIQUE (id, shop_id),
    CONSTRAINT ck_cash_session_opening_amount_non_negative CHECK (opening_amount >= 0),
    CONSTRAINT ck_cash_session_counted_amount_non_negative CHECK (counted_amount IS NULL OR counted_amount >= 0),
    CONSTRAINT ck_cash_session_closure CHECK (
        (closed_at IS NULL
            AND closed_by IS NULL
            AND counted_amount IS NULL
            AND expected_amount IS NULL
            AND difference IS NULL)
        OR (closed_at IS NOT NULL
            AND closed_by IS NOT NULL
            AND counted_amount IS NOT NULL
            AND expected_amount IS NOT NULL
            AND difference IS NOT NULL
            AND closed_at >= opened_at
            AND difference = counted_amount - expected_amount)
    )
);
CREATE UNIQUE INDEX ux_cash_session_open ON cash_session (shop_id) WHERE closed_at IS NULL;
CREATE INDEX ix_cash_session_shop_id_opened_at ON cash_session (shop_id, opened_at);
COMMENT ON TABLE cash_session IS 'Cash drawer sessions; at most one open session per shop.';

CREATE TABLE sale (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    shop_id BIGINT NOT NULL REFERENCES shop (id),
    customer_id BIGINT,
    sold_by BIGINT NOT NULL REFERENCES app_user (id),
    cash_session_id BIGINT,
    payment_type TEXT NOT NULL,
    payment_method TEXT,
    total NUMERIC(12, 2) NOT NULL,
    note TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_sale_id_shop UNIQUE (id, shop_id),
    CONSTRAINT ck_sale_payment_type CHECK (payment_type IN ('CASH', 'CREDIT')),
    CONSTRAINT ck_sale_total_non_negative CHECK (total >= 0),
    CONSTRAINT ck_sale_credit_requires_customer CHECK (payment_type = 'CASH' OR customer_id IS NOT NULL),
    CONSTRAINT ck_sale_payment_method CHECK (
        (payment_type = 'CASH' AND payment_method IS NOT NULL AND payment_method IN ('CASH', 'YAPE', 'PLIN', 'OTHER'))
        OR (payment_type = 'CREDIT' AND payment_method IS NULL)
    ),
    CONSTRAINT fk_sale_customer_shop FOREIGN KEY (customer_id, shop_id) REFERENCES customer (id, shop_id),
    CONSTRAINT fk_sale_cash_session_shop FOREIGN KEY (cash_session_id, shop_id) REFERENCES cash_session (id, shop_id)
);
CREATE INDEX ix_sale_shop_id_created_at ON sale (shop_id, created_at);
CREATE INDEX ix_sale_customer_id ON sale (customer_id);
CREATE INDEX ix_sale_cash_session_id ON sale (cash_session_id);
COMMENT ON TABLE sale IS 'Sales; cash sales (with payment method) or credit sales linked to a customer.';

CREATE TABLE sale_item (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    sale_id BIGINT NOT NULL,
    shop_id BIGINT NOT NULL,
    product_id BIGINT NOT NULL,
    product_name TEXT NOT NULL,
    unit_price NUMERIC(12, 2) NOT NULL,
    quantity NUMERIC(12, 3) NOT NULL,
    subtotal NUMERIC(12, 2) NOT NULL,
    CONSTRAINT ck_sale_item_unit_price_non_negative CHECK (unit_price >= 0),
    CONSTRAINT ck_sale_item_quantity_positive CHECK (quantity > 0),
    CONSTRAINT ck_sale_item_subtotal_non_negative CHECK (subtotal >= 0),
    CONSTRAINT fk_sale_item_sale_shop FOREIGN KEY (sale_id, shop_id) REFERENCES sale (id, shop_id) ON DELETE CASCADE,
    CONSTRAINT fk_sale_item_product_shop FOREIGN KEY (product_id, shop_id) REFERENCES product (id, shop_id)
);
CREATE INDEX ix_sale_item_sale_id ON sale_item (sale_id);
CREATE INDEX ix_sale_item_product_shop ON sale_item (product_id, shop_id);
COMMENT ON TABLE sale_item IS 'Sale line items; product name and prices are snapshots at sale time.';

CREATE TABLE stock_movement (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    shop_id BIGINT NOT NULL REFERENCES shop (id),
    product_id BIGINT NOT NULL,
    quantity NUMERIC(12, 3) NOT NULL,
    movement_type TEXT NOT NULL,
    sale_id BIGINT,
    note TEXT,
    created_by BIGINT NOT NULL REFERENCES app_user (id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_stock_movement_quantity_non_zero CHECK (quantity <> 0),
    CONSTRAINT ck_stock_movement_type CHECK (movement_type IN ('INITIAL', 'PURCHASE', 'SALE', 'ADJUSTMENT')),
    CONSTRAINT ck_stock_movement_sale_link CHECK (
        (movement_type = 'SALE' AND sale_id IS NOT NULL)
        OR (movement_type <> 'SALE' AND sale_id IS NULL)
    ),
    CONSTRAINT ck_stock_movement_sign CHECK (
        (movement_type IN ('INITIAL', 'PURCHASE') AND quantity > 0)
        OR (movement_type = 'SALE' AND quantity < 0)
        OR (movement_type = 'ADJUSTMENT')
    ),
    CONSTRAINT fk_stock_movement_product_shop FOREIGN KEY (product_id, shop_id) REFERENCES product (id, shop_id),
    CONSTRAINT fk_stock_movement_sale_shop FOREIGN KEY (sale_id, shop_id) REFERENCES sale (id, shop_id)
);
CREATE INDEX ix_stock_movement_product_id_created_at ON stock_movement (product_id, created_at);
CREATE INDEX ix_stock_movement_shop_id ON stock_movement (shop_id);
COMMENT ON TABLE stock_movement IS 'Stock ledger; signed quantity, positive is stock in and negative is stock out.';

CREATE TABLE credit_movement (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    shop_id BIGINT NOT NULL,
    customer_id BIGINT NOT NULL,
    movement_type TEXT NOT NULL,
    amount NUMERIC(12, 2) NOT NULL,
    payment_method TEXT,
    sale_id BIGINT,
    note TEXT,
    created_by BIGINT NOT NULL REFERENCES app_user (id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_credit_movement_type CHECK (movement_type IN ('CHARGE', 'PAYMENT')),
    CONSTRAINT ck_credit_movement_payment_method CHECK (
        payment_method IS NULL OR payment_method IN ('CASH', 'YAPE', 'PLIN', 'OTHER')
    ),
    CONSTRAINT ck_credit_movement_sign CHECK (
        (movement_type = 'CHARGE' AND amount > 0 AND payment_method IS NULL)
        OR (movement_type = 'PAYMENT' AND amount < 0 AND payment_method IS NOT NULL AND sale_id IS NULL)
    ),
    CONSTRAINT fk_credit_movement_customer_shop FOREIGN KEY (customer_id, shop_id) REFERENCES customer (id, shop_id),
    CONSTRAINT fk_credit_movement_sale_shop FOREIGN KEY (sale_id, shop_id) REFERENCES sale (id, shop_id)
);
CREATE INDEX ix_credit_movement_customer_id_created_at ON credit_movement (customer_id, created_at);
CREATE INDEX ix_credit_movement_sale_id ON credit_movement (sale_id);
CREATE INDEX ix_credit_movement_shop_id ON credit_movement (shop_id);
COMMENT ON TABLE credit_movement IS 'Customer credit ledger (fiado); CHARGE increases debt and PAYMENT reduces it.';

CREATE TABLE bottle_movement (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    shop_id BIGINT NOT NULL,
    customer_id BIGINT NOT NULL,
    movement_type TEXT NOT NULL,
    bottle_qty INTEGER NOT NULL,
    deposit_amount NUMERIC(12, 2) NOT NULL DEFAULT 0,
    note TEXT,
    created_by BIGINT NOT NULL REFERENCES app_user (id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_bottle_movement_type CHECK (movement_type IN ('OUT', 'RETURNED')),
    CONSTRAINT ck_bottle_movement_qty_non_zero CHECK (bottle_qty <> 0),
    CONSTRAINT ck_bottle_movement_sign CHECK (
        (movement_type = 'OUT' AND bottle_qty > 0 AND deposit_amount >= 0)
        OR (movement_type = 'RETURNED' AND bottle_qty < 0 AND deposit_amount <= 0)
    ),
    CONSTRAINT fk_bottle_movement_customer_shop FOREIGN KEY (customer_id, shop_id) REFERENCES customer (id, shop_id)
);
CREATE INDEX ix_bottle_movement_customer_id_created_at ON bottle_movement (customer_id, created_at);
CREATE INDEX ix_bottle_movement_shop_id ON bottle_movement (shop_id);
COMMENT ON TABLE bottle_movement IS 'Bottle deposit ledger; OUT holds deposits and RETURNED releases them.';
