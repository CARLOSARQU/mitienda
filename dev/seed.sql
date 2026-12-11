-- Development seed for MiTienda. Do not use in production.
-- Login: phone +51987654321, password "secret" (BCrypt hash below).
-- Run: docker compose exec -T db psql -U mitienda -d mitienda < dev/seed.sql
-- Safe to re-run: idempotent inserts.

INSERT INTO app_user (phone, full_name, password_hash, is_superadmin, active)
VALUES ('+51987654321', 'Dev Owner', '$2a$10$Wnj56tfgQjk./ka7r6MIzeoDZJJ5RcBCT.FkMUBlkELFFwl4.kisu', true, true)
ON CONFLICT (phone) DO UPDATE SET password_hash = EXCLUDED.password_hash;

INSERT INTO shop (name, uses_cash_drawer)
SELECT 'Bodega de Prueba', true
WHERE NOT EXISTS (SELECT 1 FROM shop WHERE name = 'Bodega de Prueba');

INSERT INTO shop_membership (shop_id, user_id, role)
SELECT s.id, u.id, 'OWNER'
FROM shop s, app_user u
WHERE s.name = 'Bodega de Prueba' AND u.phone = '+51987654321'
ON CONFLICT (shop_id, user_id) DO NOTHING;

INSERT INTO product (shop_id, name, sale_price, cost_price, active)
SELECT s.id, p.name, p.sale_price, p.cost_price, true
FROM shop s
CROSS JOIN (VALUES ('Leche Gloria 400g', 3.50::numeric, 2.80::numeric),
                   ('Pan frances', 0.50, 0.30),
                   ('Inca Kola 500ml', 3.00, 2.20)) AS p(name, sale_price, cost_price)
WHERE s.name = 'Bodega de Prueba'
AND NOT EXISTS (SELECT 1 FROM product x WHERE x.shop_id = s.id AND x.name = p.name);
