-- Fase 12.8 (D-127): fornecedor do produto e reposição.
-- Vínculo da variação com os fornecedores que a vendem; um preferido por variação.
CREATE TABLE variant_supplier (
    id              uuid PRIMARY KEY,
    tenant_id       uuid          NOT NULL REFERENCES tenant (id),
    variant_id      uuid          NOT NULL,
    supplier_id     uuid          NOT NULL,
    preferred       boolean       NOT NULL DEFAULT false,
    supplier_code   varchar(60),
    -- Custo de uma unidade de estoque no último recebimento deste fornecedor.
    last_cost       numeric(14,2),
    last_received_at timestamptz,
    -- Embalagem em que este fornecedor vende: 1 purchase_unit = purchase_factor unidades de estoque.
    purchase_unit   varchar(3),
    purchase_factor numeric(12,3),
    lead_time_days  integer,
    created_at      timestamptz   NOT NULL,
    updated_at      timestamptz   NOT NULL,
    version         bigint        NOT NULL DEFAULT 0,
    CONSTRAINT ux_variant_supplier UNIQUE (tenant_id, variant_id, supplier_id),
    CONSTRAINT fk_variant_supplier_variant FOREIGN KEY (variant_id, tenant_id)
        REFERENCES product_variant (id, tenant_id) ON DELETE CASCADE,
    CONSTRAINT fk_variant_supplier_supplier FOREIGN KEY (supplier_id, tenant_id)
        REFERENCES supplier (id, tenant_id),
    CONSTRAINT ck_variant_supplier_packaging CHECK (
        (purchase_unit IS NULL AND purchase_factor IS NULL)
        OR (purchase_unit IN ('UN', 'CX', 'PCT', 'DZ', 'KG', 'G', 'L', 'ML') AND purchase_factor > 0)),
    CONSTRAINT ck_variant_supplier_lead_time CHECK (lead_time_days IS NULL OR lead_time_days BETWEEN 0 AND 365),
    CONSTRAINT ck_variant_supplier_cost CHECK (last_cost IS NULL OR last_cost >= 0)
);
CREATE UNIQUE INDEX ux_variant_supplier_preferred ON variant_supplier (tenant_id, variant_id) WHERE preferred;
CREATE INDEX ix_variant_supplier_supplier ON variant_supplier (tenant_id, supplier_id);

ALTER TABLE variant_supplier ENABLE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON variant_supplier
    USING (app_rls_bypass() OR tenant_id = app_current_tenant())
    WITH CHECK (app_rls_bypass() OR tenant_id = app_current_tenant());
