-- =====================================================================
-- Fase 3 — Estoque e compras.
-- Saldos por loja, lotes opcionais, movimentações imutáveis, transferências
-- (origem → trânsito → recebimento), inventário, fornecedores e pedidos de
-- compra. XML de NF-e, curva ABC e sugestão de reposição ficam para fases
-- posteriores (D-029). Permissões INVENTORY_VIEW / INVENTORY_ADJUST já
-- existem na V2 (D-028).
-- =====================================================================

-- ---------------------------------------------------------------------
-- Saldos e lotes
-- ---------------------------------------------------------------------
CREATE TABLE stock_balance (
    id                 uuid PRIMARY KEY,
    tenant_id          uuid           NOT NULL REFERENCES tenant (id),
    store_id           uuid           NOT NULL,
    variant_id         uuid           NOT NULL,
    quantity           numeric(14,3)  NOT NULL,
    reserved_quantity  numeric(14,3)  NOT NULL DEFAULT 0,
    avg_cost           numeric(14,2)  NOT NULL,
    created_at         timestamptz    NOT NULL,
    updated_at         timestamptz    NOT NULL,
    created_by         uuid,
    updated_by         uuid,
    version            bigint         NOT NULL DEFAULT 0,
    CONSTRAINT ux_stock_balance_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT ux_stock_balance_variant UNIQUE (tenant_id, store_id, variant_id),
    CONSTRAINT fk_stock_balance_store FOREIGN KEY (store_id, tenant_id) REFERENCES store (id, tenant_id),
    CONSTRAINT fk_stock_balance_variant FOREIGN KEY (variant_id, tenant_id)
        REFERENCES product_variant (id, tenant_id),
    CONSTRAINT ck_stock_balance_qty CHECK (quantity >= 0 AND reserved_quantity >= 0 AND reserved_quantity <= quantity),
    CONSTRAINT ck_stock_balance_avg CHECK (avg_cost >= 0)
);
CREATE INDEX ix_stock_balance_store ON stock_balance (tenant_id, store_id);

CREATE TABLE stock_lot (
    id          uuid PRIMARY KEY,
    tenant_id   uuid           NOT NULL,
    store_id    uuid           NOT NULL,
    variant_id  uuid           NOT NULL,
    lot_code    varchar(40)    NOT NULL,
    expiry_date date,
    quantity    numeric(14,3)  NOT NULL,
    created_at  timestamptz    NOT NULL,
    updated_at  timestamptz    NOT NULL,
    created_by  uuid,
    updated_by  uuid,
    version     bigint         NOT NULL DEFAULT 0,
    CONSTRAINT ux_stock_lot_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT fk_stock_lot_store FOREIGN KEY (store_id, tenant_id) REFERENCES store (id, tenant_id),
    CONSTRAINT fk_stock_lot_variant FOREIGN KEY (variant_id, tenant_id)
        REFERENCES product_variant (id, tenant_id),
    CONSTRAINT ck_stock_lot_qty CHECK (quantity >= 0),
    CONSTRAINT ck_stock_lot_code CHECK (length(trim(lot_code)) > 0)
);
CREATE UNIQUE INDEX ux_stock_lot ON stock_lot
    (tenant_id, store_id, variant_id, lower(lot_code), coalesce(expiry_date, '9999-12-31'::date));
CREATE INDEX ix_stock_lot_store_variant ON stock_lot (tenant_id, store_id, variant_id);
CREATE INDEX ix_stock_lot_expiry ON stock_lot (tenant_id, store_id, expiry_date)
    WHERE quantity > 0 AND expiry_date IS NOT NULL;

-- ---------------------------------------------------------------------
-- Movimentações (imutáveis: sem updated_at / version)
-- ---------------------------------------------------------------------
CREATE TABLE stock_movement (
    id             uuid PRIMARY KEY,
    tenant_id      uuid           NOT NULL,
    store_id       uuid           NOT NULL,
    variant_id     uuid           NOT NULL,
    direction      varchar(8)     NOT NULL,
    reason         varchar(20)    NOT NULL,
    quantity       numeric(14,3)  NOT NULL,
    unit_cost      numeric(14,2),
    balance_after  numeric(14,3)  NOT NULL,
    avg_cost_after numeric(14,2)  NOT NULL,
    lot_id         uuid,
    lot_code       varchar(40),
    expiry_date    date,
    reference_type varchar(24),
    reference_id   uuid,
    notes          varchar(255),
    created_at     timestamptz    NOT NULL,
    created_by     uuid,
    CONSTRAINT ux_stock_movement_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT fk_stock_movement_store FOREIGN KEY (store_id, tenant_id) REFERENCES store (id, tenant_id),
    CONSTRAINT fk_stock_movement_variant FOREIGN KEY (variant_id, tenant_id)
        REFERENCES product_variant (id, tenant_id),
    CONSTRAINT ck_stock_movement_direction CHECK (direction IN ('IN', 'OUT')),
    CONSTRAINT ck_stock_movement_reason CHECK (reason IN (
        'PURCHASE', 'BONUS', 'ADJUSTMENT_IN', 'TRANSFER_IN', 'COUNT_IN',
        'LOSS', 'CONSUMPTION', 'ADJUSTMENT_OUT', 'TRANSFER_OUT', 'COUNT_OUT', 'SALE')),
    CONSTRAINT ck_stock_movement_qty CHECK (quantity > 0),
    CONSTRAINT ck_stock_movement_cost CHECK (unit_cost IS NULL OR unit_cost >= 0)
);
CREATE INDEX ix_stock_movement_store ON stock_movement (tenant_id, store_id, created_at DESC);
CREATE INDEX ix_stock_movement_variant ON stock_movement (tenant_id, store_id, variant_id, created_at DESC);
CREATE INDEX ix_stock_movement_reference ON stock_movement (tenant_id, reference_type, reference_id)
    WHERE reference_id IS NOT NULL;

REVOKE UPDATE, DELETE, TRUNCATE ON stock_movement FROM PUBLIC;

-- ---------------------------------------------------------------------
-- Transferências
-- ---------------------------------------------------------------------
CREATE TABLE stock_transfer (
    id                   uuid PRIMARY KEY,
    tenant_id            uuid          NOT NULL,
    number               varchar(24)   NOT NULL,
    origin_store_id      uuid          NOT NULL,
    destination_store_id uuid          NOT NULL,
    status               varchar(16)   NOT NULL,
    notes                varchar(255),
    created_at           timestamptz   NOT NULL,
    updated_at           timestamptz   NOT NULL,
    created_by           uuid,
    updated_by           uuid,
    version              bigint        NOT NULL DEFAULT 0,
    CONSTRAINT ux_stock_transfer_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT ux_stock_transfer_number UNIQUE (tenant_id, number),
    CONSTRAINT fk_stock_transfer_origin FOREIGN KEY (origin_store_id, tenant_id)
        REFERENCES store (id, tenant_id),
    CONSTRAINT fk_stock_transfer_destination FOREIGN KEY (destination_store_id, tenant_id)
        REFERENCES store (id, tenant_id),
    CONSTRAINT ck_stock_transfer_stores CHECK (origin_store_id <> destination_store_id),
    CONSTRAINT ck_stock_transfer_status CHECK (status IN ('IN_TRANSIT', 'RECEIVED', 'CANCELLED'))
);
CREATE INDEX ix_stock_transfer_origin ON stock_transfer (tenant_id, origin_store_id, created_at DESC);
CREATE INDEX ix_stock_transfer_destination ON stock_transfer (tenant_id, destination_store_id, created_at DESC);

CREATE TABLE stock_transfer_item (
    id          uuid PRIMARY KEY,
    tenant_id   uuid           NOT NULL,
    transfer_id uuid           NOT NULL,
    variant_id  uuid           NOT NULL,
    quantity    numeric(14,3)  NOT NULL,
    lot_id      uuid,
    CONSTRAINT ux_stock_transfer_item_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT fk_stock_transfer_item_transfer FOREIGN KEY (transfer_id, tenant_id)
        REFERENCES stock_transfer (id, tenant_id) ON DELETE CASCADE,
    CONSTRAINT fk_stock_transfer_item_variant FOREIGN KEY (variant_id, tenant_id)
        REFERENCES product_variant (id, tenant_id),
    CONSTRAINT ck_stock_transfer_item_qty CHECK (quantity > 0)
);
CREATE UNIQUE INDEX ux_stock_transfer_item ON stock_transfer_item (transfer_id, variant_id);
CREATE INDEX ix_stock_transfer_item_tenant ON stock_transfer_item (tenant_id);

-- ---------------------------------------------------------------------
-- Inventário
-- ---------------------------------------------------------------------
CREATE TABLE stock_count (
    id          uuid PRIMARY KEY,
    tenant_id   uuid          NOT NULL,
    store_id    uuid          NOT NULL,
    number      varchar(24)   NOT NULL,
    status      varchar(16)   NOT NULL,
    notes       varchar(255),
    counted_at  timestamptz,
    created_at  timestamptz   NOT NULL,
    updated_at  timestamptz   NOT NULL,
    created_by  uuid,
    updated_by  uuid,
    version     bigint        NOT NULL DEFAULT 0,
    CONSTRAINT ux_stock_count_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT ux_stock_count_number UNIQUE (tenant_id, number),
    CONSTRAINT fk_stock_count_store FOREIGN KEY (store_id, tenant_id) REFERENCES store (id, tenant_id),
    CONSTRAINT ck_stock_count_status CHECK (status IN ('DRAFT', 'APPLIED', 'CANCELLED'))
);
CREATE INDEX ix_stock_count_store ON stock_count (tenant_id, store_id, created_at DESC);

CREATE TABLE stock_count_item (
    id                 uuid PRIMARY KEY,
    tenant_id          uuid           NOT NULL,
    count_id           uuid           NOT NULL,
    variant_id         uuid           NOT NULL,
    expected_quantity  numeric(14,3)  NOT NULL,
    counted_quantity   numeric(14,3),
    CONSTRAINT ux_stock_count_item_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT fk_stock_count_item_count FOREIGN KEY (count_id, tenant_id)
        REFERENCES stock_count (id, tenant_id) ON DELETE CASCADE,
    CONSTRAINT fk_stock_count_item_variant FOREIGN KEY (variant_id, tenant_id)
        REFERENCES product_variant (id, tenant_id),
    CONSTRAINT ck_stock_count_item_expected CHECK (expected_quantity >= 0),
    CONSTRAINT ck_stock_count_item_counted CHECK (counted_quantity IS NULL OR counted_quantity >= 0)
);
CREATE UNIQUE INDEX ux_stock_count_item ON stock_count_item (count_id, variant_id);
CREATE INDEX ix_stock_count_item_tenant ON stock_count_item (tenant_id);

-- ---------------------------------------------------------------------
-- Fornecedores (empresa) e pedidos de compra (loja)
-- ---------------------------------------------------------------------
CREATE TABLE supplier (
    id          uuid PRIMARY KEY,
    tenant_id   uuid         NOT NULL REFERENCES tenant (id),
    name        varchar(120) NOT NULL,
    trade_name  varchar(120),
    document    varchar(14),
    email       varchar(254),
    phone       varchar(20),
    notes       varchar(255),
    address_street     varchar(160),
    address_number     varchar(20),
    address_complement varchar(80),
    address_district   varchar(80),
    address_city       varchar(80),
    address_state      varchar(2),
    address_zip_code   varchar(8),
    active      boolean      NOT NULL,
    created_at  timestamptz  NOT NULL,
    updated_at  timestamptz  NOT NULL,
    created_by  uuid,
    updated_by  uuid,
    version     bigint       NOT NULL DEFAULT 0,
    CONSTRAINT ux_supplier_id_tenant UNIQUE (id, tenant_id)
);
CREATE UNIQUE INDEX ux_supplier_name ON supplier (tenant_id, lower(name));
CREATE UNIQUE INDEX ux_supplier_document ON supplier (tenant_id, document) WHERE document IS NOT NULL;
CREATE INDEX ix_supplier_name_trgm ON supplier USING gin (lower(name) gin_trgm_ops);

CREATE TABLE purchase_order (
    id            uuid PRIMARY KEY,
    tenant_id     uuid          NOT NULL,
    store_id      uuid          NOT NULL,
    supplier_id   uuid          NOT NULL,
    number        varchar(24)   NOT NULL,
    status        varchar(24)   NOT NULL,
    expected_date date,
    notes         varchar(255),
    created_at    timestamptz   NOT NULL,
    updated_at    timestamptz   NOT NULL,
    created_by    uuid,
    updated_by    uuid,
    version       bigint        NOT NULL DEFAULT 0,
    CONSTRAINT ux_purchase_order_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT ux_purchase_order_number UNIQUE (tenant_id, number),
    CONSTRAINT fk_purchase_order_store FOREIGN KEY (store_id, tenant_id) REFERENCES store (id, tenant_id),
    CONSTRAINT fk_purchase_order_supplier FOREIGN KEY (supplier_id, tenant_id)
        REFERENCES supplier (id, tenant_id),
    CONSTRAINT ck_purchase_order_status CHECK (status IN (
        'DRAFT', 'SENT', 'PARTIALLY_RECEIVED', 'RECEIVED', 'CANCELLED'))
);
CREATE INDEX ix_purchase_order_store ON purchase_order (tenant_id, store_id, created_at DESC);
CREATE INDEX ix_purchase_order_supplier ON purchase_order (tenant_id, supplier_id);

CREATE TABLE purchase_order_item (
    id                 uuid PRIMARY KEY,
    tenant_id          uuid           NOT NULL,
    order_id           uuid           NOT NULL,
    variant_id         uuid           NOT NULL,
    quantity           numeric(14,3)  NOT NULL,
    unit_cost          numeric(14,2)  NOT NULL,
    received_quantity  numeric(14,3)  NOT NULL DEFAULT 0,
    CONSTRAINT ux_purchase_order_item_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT fk_purchase_order_item_order FOREIGN KEY (order_id, tenant_id)
        REFERENCES purchase_order (id, tenant_id) ON DELETE CASCADE,
    CONSTRAINT fk_purchase_order_item_variant FOREIGN KEY (variant_id, tenant_id)
        REFERENCES product_variant (id, tenant_id),
    CONSTRAINT ck_purchase_order_item_qty CHECK (quantity > 0 AND received_quantity >= 0
        AND received_quantity <= quantity),
    CONSTRAINT ck_purchase_order_item_cost CHECK (unit_cost >= 0)
);
CREATE UNIQUE INDEX ux_purchase_order_item ON purchase_order_item (order_id, variant_id);
CREATE INDEX ix_purchase_order_item_tenant ON purchase_order_item (tenant_id);

-- ---------------------------------------------------------------------
-- Auditoria de acesso entre tenants
-- ---------------------------------------------------------------------
CREATE OR REPLACE FUNCTION app_record_tenant(p_entity text, p_id uuid) RETURNS uuid
    LANGUAGE sql STABLE SECURITY DEFINER
    SET search_path = public, pg_temp
AS $$
    SELECT CASE p_entity
        WHEN 'USER'           THEN (SELECT tenant_id FROM app_user WHERE id = p_id)
        WHEN 'STORE'          THEN (SELECT tenant_id FROM store WHERE id = p_id)
        WHEN 'CATEGORY'       THEN (SELECT tenant_id FROM category WHERE id = p_id)
        WHEN 'PRODUCT'        THEN (SELECT tenant_id FROM product WHERE id = p_id)
        WHEN 'VARIANT'        THEN (SELECT tenant_id FROM product_variant WHERE id = p_id)
        WHEN 'ADDON_GROUP'    THEN (SELECT tenant_id FROM product_addon_group WHERE id = p_id)
        WHEN 'PRICE_RULE'     THEN (SELECT tenant_id FROM price_rule WHERE id = p_id)
        WHEN 'SUPPLIER'       THEN (SELECT tenant_id FROM supplier WHERE id = p_id)
        WHEN 'PURCHASE_ORDER' THEN (SELECT tenant_id FROM purchase_order WHERE id = p_id)
        WHEN 'STOCK_TRANSFER' THEN (SELECT tenant_id FROM stock_transfer WHERE id = p_id)
        WHEN 'STOCK_COUNT'    THEN (SELECT tenant_id FROM stock_count WHERE id = p_id)
        WHEN 'STOCK_MOVEMENT' THEN (SELECT tenant_id FROM stock_movement WHERE id = p_id)
    END
$$;

-- ---------------------------------------------------------------------
-- Row Level Security
-- ---------------------------------------------------------------------
DO $rls$
DECLARE
    t text;
BEGIN
    FOREACH t IN ARRAY ARRAY['stock_balance', 'stock_lot', 'stock_movement', 'stock_transfer',
                             'stock_transfer_item', 'stock_count', 'stock_count_item',
                             'supplier', 'purchase_order', 'purchase_order_item']
    LOOP
        EXECUTE format('ALTER TABLE %I ENABLE ROW LEVEL SECURITY', t);
        EXECUTE format('CREATE POLICY tenant_isolation ON %I '
                       'USING (app_rls_bypass() OR tenant_id = app_current_tenant()) '
                       'WITH CHECK (app_rls_bypass() OR tenant_id = app_current_tenant())', t);
    END LOOP;
END
$rls$;
