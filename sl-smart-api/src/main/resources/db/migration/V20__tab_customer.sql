-- Fase 12.2 (D-121): cliente cadastrado vinculado à comanda.
-- Telefone e CPF ficam só em customer (LGPD); a comanda guarda apenas a referência.
ALTER TABLE tab ADD COLUMN customer_id uuid;
ALTER TABLE tab ADD CONSTRAINT fk_tab_customer
    FOREIGN KEY (customer_id, tenant_id) REFERENCES customer (id, tenant_id);
CREATE INDEX ix_tab_customer ON tab (tenant_id, customer_id) WHERE customer_id IS NOT NULL;
