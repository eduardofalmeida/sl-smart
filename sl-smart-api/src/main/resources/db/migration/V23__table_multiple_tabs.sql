-- Fase 12.6 (D-125): a mesa passa a ter várias comandas abertas ao mesmo tempo (modelo A).

-- Sai a unicidade de comanda aberta por mesa; fica um índice comum para listar as comandas da mesa.
DROP INDEX ux_tab_table_open;
CREATE INDEX ix_tab_table_open ON tab (tenant_id, dining_table_id, created_at)
    WHERE status IN ('OPEN', 'AWAITING_PAYMENT') AND dining_table_id IS NOT NULL;

-- A comanda só aponta para mesa da mesma loja: a chave estrangeira passa a incluir store_id.
ALTER TABLE dining_table ADD CONSTRAINT ux_dining_table_id_tenant_store UNIQUE (id, tenant_id, store_id);
ALTER TABLE tab DROP CONSTRAINT fk_tab_table;
ALTER TABLE tab ADD CONSTRAINT fk_tab_table FOREIGN KEY (dining_table_id, tenant_id, store_id)
    REFERENCES dining_table (id, tenant_id, store_id);
