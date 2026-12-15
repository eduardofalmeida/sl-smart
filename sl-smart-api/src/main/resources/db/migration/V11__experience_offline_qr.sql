-- Fase 10: token QR da mesa, comanda aberta pelo cliente (opened_by nulo) e índices de insight.

ALTER TABLE dining_table ADD COLUMN qr_token varchar(16);

UPDATE dining_table
SET qr_token = substr(replace(gen_random_uuid()::text, '-', ''), 1, 16)
WHERE qr_token IS NULL;

ALTER TABLE dining_table ALTER COLUMN qr_token SET NOT NULL;
CREATE UNIQUE INDEX ux_dining_table_qr_token ON dining_table (qr_token);

ALTER TABLE tab ALTER COLUMN opened_by DROP NOT NULL;
