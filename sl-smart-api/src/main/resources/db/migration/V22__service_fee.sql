-- Taxa de serviço da comanda (D-124).
-- Lojas existentes começam com a taxa desligada para nenhuma conta mudar de valor sem aviso;
-- lojas novas seguem o padrão por tipo (10%, desligada para ADEGA) definido na aplicação.
ALTER TABLE store ADD COLUMN service_fee_enabled boolean NOT NULL DEFAULT false;
ALTER TABLE store ADD COLUMN service_fee_percent numeric(5,2) NOT NULL DEFAULT 10.00;
ALTER TABLE store ADD CONSTRAINT ck_store_service_fee CHECK (service_fee_percent >= 0 AND service_fee_percent <= 30);

ALTER TABLE category ADD COLUMN service_fee_exempt boolean NOT NULL DEFAULT false;
ALTER TABLE product ADD COLUMN service_fee_exempt boolean NOT NULL DEFAULT false;

-- Percentual gravado na abertura da comanda; nulo = comanda sem taxa de serviço.
ALTER TABLE tab ADD COLUMN service_fee_percent numeric(5,2);
ALTER TABLE tab ADD COLUMN service_fee_waived boolean NOT NULL DEFAULT false;
ALTER TABLE tab ADD COLUMN service_fee_reason varchar(255);
ALTER TABLE tab ADD CONSTRAINT ck_tab_service_fee CHECK (service_fee_percent IS NULL OR (service_fee_percent >= 0 AND service_fee_percent <= 30));

-- Isenção copiada do catálogo no lançamento, como o preço.
ALTER TABLE tab_item ADD COLUMN service_fee_exempt boolean NOT NULL DEFAULT false;

-- Taxa registrada separada do acréscimo; garçom = quem abriu a comanda.
ALTER TABLE sale ADD COLUMN service_fee_amount numeric(14,2) NOT NULL DEFAULT 0;
ALTER TABLE sale ADD COLUMN waiter_id uuid;
ALTER TABLE sale ADD CONSTRAINT ck_sale_service_fee CHECK (service_fee_amount >= 0);
CREATE INDEX ix_sale_service_fee ON sale (tenant_id, store_id, created_at) WHERE service_fee_amount > 0;
