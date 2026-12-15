-- Endurecimento: escopo de loja nas consultas agregadas, RLS forçado,
-- segredos de webhook por empresa, rastreio mais longo e índices de telefone.

CREATE OR REPLACE FUNCTION app_store_allowed(p_store uuid) RETURNS boolean
    LANGUAGE sql STABLE
AS $$
    SELECT CASE coalesce(current_setting('app.store_scope', true), '')
        WHEN '' THEN true
        WHEN '*' THEN true
        WHEN 'none' THEN false
        ELSE p_store::text = ANY (string_to_array(current_setting('app.store_scope', true), ','))
    END
$$;

ALTER TABLE delivery_order ALTER COLUMN tracking_code TYPE varchar(64);

ALTER TABLE tenant
    ADD COLUMN payment_webhook_secret varchar(64),
    ADD COLUMN billing_webhook_secret varchar(64),
    ADD COLUMN marketplace_webhook_secret varchar(64);

UPDATE tenant
SET payment_webhook_secret = encode(gen_random_bytes(32), 'hex'),
    billing_webhook_secret = encode(gen_random_bytes(32), 'hex'),
    marketplace_webhook_secret = encode(gen_random_bytes(32), 'hex')
WHERE payment_webhook_secret IS NULL;

ALTER TABLE tenant
    ALTER COLUMN payment_webhook_secret SET NOT NULL,
    ALTER COLUMN billing_webhook_secret SET NOT NULL,
    ALTER COLUMN marketplace_webhook_secret SET NOT NULL;

CREATE INDEX ix_customer_phone ON customer (tenant_id, phone);
CREATE INDEX ix_delivery_order_phone ON delivery_order (store_id, customer_phone, created_at DESC);

DO $$
DECLARE
    r record;
BEGIN
    FOR r IN
        SELECT c.relname
        FROM pg_class c
        JOIN pg_namespace n ON n.oid = c.relnamespace
        WHERE n.nspname = 'public'
          AND c.relkind = 'r'
          AND c.relrowsecurity
    LOOP
        EXECUTE format('ALTER TABLE %I FORCE ROW LEVEL SECURITY', r.relname);
    END LOOP;
END $$;
