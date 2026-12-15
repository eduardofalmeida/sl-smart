-- =====================================================================
-- Fase 4 — Caixa e PDV.
-- Terminais, sessões (abertura, sangria, suprimento, fechamento cego),
-- formas de pagamento, vendas, pagamentos, idempotência e favoritos.
-- PIX sem PSP: pendente até confirmação do operador (D-033).
-- Limite de desconto e PIN no usuário (D-037). Motivo SALE_RETURN no ledger.
-- =====================================================================

ALTER TABLE app_user
    ADD COLUMN max_discount_percent numeric(5,2),
    ADD COLUMN operation_pin_hash   varchar(255);
ALTER TABLE app_user
    ADD CONSTRAINT ck_app_user_max_discount CHECK (
        max_discount_percent IS NULL OR (max_discount_percent >= 0 AND max_discount_percent <= 100));

ALTER TABLE stock_movement DROP CONSTRAINT ck_stock_movement_reason;
ALTER TABLE stock_movement ADD CONSTRAINT ck_stock_movement_reason CHECK (reason IN (
    'PURCHASE', 'BONUS', 'ADJUSTMENT_IN', 'TRANSFER_IN', 'COUNT_IN',
    'LOSS', 'CONSUMPTION', 'ADJUSTMENT_OUT', 'TRANSFER_OUT', 'COUNT_OUT',
    'SALE', 'SALE_RETURN'));

-- ---------------------------------------------------------------------
-- Terminais e sessões de caixa
-- ---------------------------------------------------------------------
CREATE TABLE cash_register (
    id         uuid PRIMARY KEY,
    tenant_id  uuid         NOT NULL REFERENCES tenant (id),
    store_id   uuid         NOT NULL,
    name       varchar(80)  NOT NULL,
    active     boolean      NOT NULL,
    created_at timestamptz  NOT NULL,
    updated_at timestamptz  NOT NULL,
    created_by uuid,
    updated_by uuid,
    version    bigint       NOT NULL DEFAULT 0,
    CONSTRAINT ux_cash_register_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT fk_cash_register_store FOREIGN KEY (store_id, tenant_id) REFERENCES store (id, tenant_id)
);
CREATE UNIQUE INDEX ux_cash_register_name ON cash_register (tenant_id, store_id, lower(name));
CREATE INDEX ix_cash_register_store ON cash_register (tenant_id, store_id);

CREATE TABLE cash_session (
    id            uuid PRIMARY KEY,
    tenant_id     uuid           NOT NULL,
    store_id      uuid           NOT NULL,
    register_id   uuid           NOT NULL,
    opened_by     uuid           NOT NULL,
    opened_at     timestamptz    NOT NULL,
    closed_at     timestamptz,
    closed_by     uuid,
    status        varchar(16)    NOT NULL,
    opening_fund  numeric(14,2)  NOT NULL,
    expected_cash numeric(14,2)  NOT NULL,
    counted_cash  numeric(14,2),
    difference    numeric(14,2),
    notes         varchar(255),
    created_at    timestamptz    NOT NULL,
    updated_at    timestamptz    NOT NULL,
    created_by    uuid,
    updated_by    uuid,
    version       bigint         NOT NULL DEFAULT 0,
    CONSTRAINT ux_cash_session_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT fk_cash_session_register FOREIGN KEY (register_id, tenant_id)
        REFERENCES cash_register (id, tenant_id),
    CONSTRAINT fk_cash_session_store FOREIGN KEY (store_id, tenant_id) REFERENCES store (id, tenant_id),
    CONSTRAINT ck_cash_session_status CHECK (status IN ('OPEN', 'CLOSED')),
    CONSTRAINT ck_cash_session_opening CHECK (opening_fund >= 0),
    CONSTRAINT ck_cash_session_expected CHECK (expected_cash >= 0)
);
CREATE UNIQUE INDEX ux_cash_session_register_open ON cash_session (register_id) WHERE status = 'OPEN';
CREATE INDEX ix_cash_session_store ON cash_session (tenant_id, store_id, opened_at DESC);
CREATE INDEX ix_cash_session_operator ON cash_session (tenant_id, opened_by, status);

CREATE TABLE cash_movement (
    id         uuid PRIMARY KEY,
    tenant_id  uuid           NOT NULL,
    store_id   uuid           NOT NULL,
    session_id uuid           NOT NULL,
    type       varchar(16)    NOT NULL,
    amount     numeric(14,2)  NOT NULL,
    notes      varchar(255),
    sale_id    uuid,
    created_at timestamptz    NOT NULL,
    created_by uuid,
    CONSTRAINT ux_cash_movement_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT fk_cash_movement_session FOREIGN KEY (session_id, tenant_id)
        REFERENCES cash_session (id, tenant_id),
    CONSTRAINT fk_cash_movement_store FOREIGN KEY (store_id, tenant_id) REFERENCES store (id, tenant_id),
    CONSTRAINT ck_cash_movement_type CHECK (type IN (
        'OPENING', 'SUPPLY', 'WITHDRAW', 'SALE_CASH', 'SALE_REFUND')),
    CONSTRAINT ck_cash_movement_amount CHECK (amount > 0)
);
CREATE INDEX ix_cash_movement_session ON cash_movement (tenant_id, session_id, created_at);
REVOKE UPDATE, DELETE, TRUNCATE ON cash_movement FROM PUBLIC;

-- ---------------------------------------------------------------------
-- Formas de pagamento (da empresa)
-- ---------------------------------------------------------------------
CREATE TABLE payment_method (
    id                     uuid PRIMARY KEY,
    tenant_id              uuid         NOT NULL REFERENCES tenant (id),
    name                   varchar(80)  NOT NULL,
    kind                   varchar(20)  NOT NULL,
    opens_drawer           boolean      NOT NULL,
    requires_confirmation  boolean      NOT NULL,
    active                 boolean      NOT NULL,
    sort_order             int          NOT NULL,
    created_at             timestamptz  NOT NULL,
    updated_at             timestamptz  NOT NULL,
    created_by             uuid,
    updated_by             uuid,
    version                bigint       NOT NULL DEFAULT 0,
    CONSTRAINT ux_payment_method_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT ck_payment_method_kind CHECK (kind IN (
        'CASH', 'PIX', 'DEBIT', 'CREDIT', 'MEAL_VOUCHER'))
);
CREATE UNIQUE INDEX ux_payment_method_name ON payment_method (tenant_id, lower(name));
CREATE INDEX ix_payment_method_tenant ON payment_method (tenant_id, sort_order);

-- ---------------------------------------------------------------------
-- Vendas e pagamentos
-- ---------------------------------------------------------------------
CREATE TABLE sale (
    id                uuid PRIMARY KEY,
    tenant_id         uuid           NOT NULL,
    store_id          uuid           NOT NULL,
    session_id        uuid           NOT NULL,
    number            varchar(24)    NOT NULL,
    status            varchar(20)    NOT NULL,
    operator_id       uuid           NOT NULL,
    customer_document varchar(20),
    notes             varchar(255),
    subtotal          numeric(14,2)  NOT NULL,
    discount_amount   numeric(14,2)  NOT NULL,
    surcharge_amount  numeric(14,2)  NOT NULL,
    total             numeric(14,2)  NOT NULL,
    change_amount     numeric(14,2)  NOT NULL,
    stock_applied     boolean        NOT NULL,
    cancelled_at      timestamptz,
    cancelled_by      uuid,
    cancel_reason     varchar(255),
    created_at        timestamptz    NOT NULL,
    updated_at        timestamptz    NOT NULL,
    created_by        uuid,
    updated_by        uuid,
    version           bigint         NOT NULL DEFAULT 0,
    CONSTRAINT ux_sale_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT ux_sale_number UNIQUE (tenant_id, number),
    CONSTRAINT fk_sale_session FOREIGN KEY (session_id, tenant_id) REFERENCES cash_session (id, tenant_id),
    CONSTRAINT fk_sale_store FOREIGN KEY (store_id, tenant_id) REFERENCES store (id, tenant_id),
    CONSTRAINT ck_sale_status CHECK (status IN ('SUSPENDED', 'AWAITING_PAYMENT', 'COMPLETED', 'CANCELLED')),
    CONSTRAINT ck_sale_amounts CHECK (
        subtotal >= 0 AND discount_amount >= 0 AND surcharge_amount >= 0
        AND total >= 0 AND change_amount >= 0)
);
CREATE INDEX ix_sale_store ON sale (tenant_id, store_id, created_at DESC);
CREATE INDEX ix_sale_session ON sale (tenant_id, session_id);
CREATE INDEX ix_sale_status ON sale (tenant_id, store_id, status);

CREATE TABLE sale_item (
    id           uuid PRIMARY KEY,
    tenant_id    uuid           NOT NULL,
    sale_id      uuid           NOT NULL,
    variant_id   uuid           NOT NULL,
    product_id   uuid           NOT NULL,
    display_name varchar(200)   NOT NULL,
    quantity     numeric(14,3)  NOT NULL,
    unit_price   numeric(14,2)  NOT NULL,
    addon_total  numeric(14,2)  NOT NULL,
    line_total   numeric(14,2)  NOT NULL,
    notes        varchar(255),
    sort_order   int            NOT NULL,
    CONSTRAINT ux_sale_item_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT fk_sale_item_sale FOREIGN KEY (sale_id, tenant_id) REFERENCES sale (id, tenant_id) ON DELETE CASCADE,
    CONSTRAINT fk_sale_item_variant FOREIGN KEY (variant_id, tenant_id)
        REFERENCES product_variant (id, tenant_id),
    CONSTRAINT ck_sale_item_qty CHECK (quantity > 0),
    CONSTRAINT ck_sale_item_price CHECK (unit_price >= 0 AND addon_total >= 0 AND line_total >= 0)
);
CREATE INDEX ix_sale_item_sale ON sale_item (sale_id, sort_order);
CREATE INDEX ix_sale_item_tenant ON sale_item (tenant_id);

CREATE TABLE sale_item_addon (
    id           uuid PRIMARY KEY,
    tenant_id    uuid          NOT NULL,
    sale_item_id uuid          NOT NULL,
    addon_id     uuid          NOT NULL,
    name         varchar(120)  NOT NULL,
    price        numeric(14,2) NOT NULL,
    sort_order   int           NOT NULL,
    CONSTRAINT ux_sale_item_addon_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT fk_sale_item_addon_item FOREIGN KEY (sale_item_id, tenant_id)
        REFERENCES sale_item (id, tenant_id) ON DELETE CASCADE,
    CONSTRAINT ck_sale_item_addon_price CHECK (price >= 0)
);
CREATE INDEX ix_sale_item_addon_item ON sale_item_addon (sale_item_id, sort_order);

CREATE TABLE payment (
    id                uuid PRIMARY KEY,
    tenant_id         uuid           NOT NULL,
    sale_id           uuid           NOT NULL,
    payment_method_id uuid           NOT NULL,
    kind              varchar(20)    NOT NULL,
    amount            numeric(14,2)  NOT NULL,
    received_amount   numeric(14,2),
    change_amount     numeric(14,2)  NOT NULL,
    status            varchar(16)    NOT NULL,
    created_at        timestamptz    NOT NULL,
    updated_at        timestamptz    NOT NULL,
    created_by        uuid,
    updated_by        uuid,
    version           bigint         NOT NULL DEFAULT 0,
    CONSTRAINT ux_payment_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT fk_payment_sale FOREIGN KEY (sale_id, tenant_id) REFERENCES sale (id, tenant_id) ON DELETE CASCADE,
    CONSTRAINT fk_payment_method FOREIGN KEY (payment_method_id, tenant_id)
        REFERENCES payment_method (id, tenant_id),
    CONSTRAINT ck_payment_kind CHECK (kind IN ('CASH', 'PIX', 'DEBIT', 'CREDIT', 'MEAL_VOUCHER')),
    CONSTRAINT ck_payment_status CHECK (status IN ('PENDING', 'CONFIRMED', 'CANCELLED')),
    CONSTRAINT ck_payment_amount CHECK (amount > 0 AND change_amount >= 0)
);
CREATE INDEX ix_payment_sale ON payment (sale_id);
CREATE INDEX ix_payment_tenant ON payment (tenant_id, status);

CREATE TABLE payment_transaction (
    id          uuid PRIMARY KEY,
    tenant_id   uuid         NOT NULL,
    payment_id  uuid         NOT NULL,
    type        varchar(16)  NOT NULL,
    notes       varchar(255),
    created_at  timestamptz  NOT NULL,
    created_by  uuid,
    CONSTRAINT ux_payment_transaction_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT fk_payment_transaction_payment FOREIGN KEY (payment_id, tenant_id)
        REFERENCES payment (id, tenant_id) ON DELETE CASCADE,
    CONSTRAINT ck_payment_transaction_type CHECK (type IN ('CONFIRM', 'CANCEL'))
);
CREATE INDEX ix_payment_transaction_payment ON payment_transaction (payment_id, created_at);
REVOKE UPDATE, DELETE, TRUNCATE ON payment_transaction FROM PUBLIC;

ALTER TABLE cash_movement
    ADD CONSTRAINT fk_cash_movement_sale FOREIGN KEY (sale_id, tenant_id) REFERENCES sale (id, tenant_id);

-- ---------------------------------------------------------------------
-- Idempotência e favoritos do PDV
-- ---------------------------------------------------------------------
CREATE TABLE idempotency_key (
    id              uuid PRIMARY KEY,
    tenant_id       uuid          NOT NULL REFERENCES tenant (id),
    key             varchar(64)   NOT NULL,
    method          varchar(10)   NOT NULL,
    path            varchar(200)  NOT NULL,
    request_hash    varchar(64)   NOT NULL,
    response_status int           NOT NULL,
    response_body   text          NOT NULL,
    created_at      timestamptz   NOT NULL,
    CONSTRAINT ux_idempotency_key_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT ux_idempotency_key UNIQUE (tenant_id, key)
);
CREATE INDEX ix_idempotency_key_created ON idempotency_key (tenant_id, created_at);

CREATE TABLE pos_favorite (
    tenant_id   uuid NOT NULL,
    user_id     uuid NOT NULL,
    variant_id  uuid NOT NULL,
    sort_order  int  NOT NULL,
    created_at  timestamptz NOT NULL,
    PRIMARY KEY (user_id, variant_id),
    CONSTRAINT fk_pos_favorite_user FOREIGN KEY (user_id, tenant_id) REFERENCES app_user (id, tenant_id) ON DELETE CASCADE,
    CONSTRAINT fk_pos_favorite_variant FOREIGN KEY (variant_id, tenant_id)
        REFERENCES product_variant (id, tenant_id)
);
CREATE INDEX ix_pos_favorite_user ON pos_favorite (tenant_id, user_id, sort_order);

-- ---------------------------------------------------------------------
-- Auditoria de acesso entre tenants
-- ---------------------------------------------------------------------
CREATE OR REPLACE FUNCTION app_record_tenant(p_entity text, p_id uuid) RETURNS uuid
    LANGUAGE sql STABLE SECURITY DEFINER
    SET search_path = public, pg_temp
AS $$
    SELECT CASE p_entity
        WHEN 'USER'            THEN (SELECT tenant_id FROM app_user WHERE id = p_id)
        WHEN 'STORE'           THEN (SELECT tenant_id FROM store WHERE id = p_id)
        WHEN 'CATEGORY'        THEN (SELECT tenant_id FROM category WHERE id = p_id)
        WHEN 'PRODUCT'         THEN (SELECT tenant_id FROM product WHERE id = p_id)
        WHEN 'VARIANT'         THEN (SELECT tenant_id FROM product_variant WHERE id = p_id)
        WHEN 'ADDON_GROUP'     THEN (SELECT tenant_id FROM product_addon_group WHERE id = p_id)
        WHEN 'PRICE_RULE'      THEN (SELECT tenant_id FROM price_rule WHERE id = p_id)
        WHEN 'SUPPLIER'        THEN (SELECT tenant_id FROM supplier WHERE id = p_id)
        WHEN 'PURCHASE_ORDER'  THEN (SELECT tenant_id FROM purchase_order WHERE id = p_id)
        WHEN 'STOCK_TRANSFER'  THEN (SELECT tenant_id FROM stock_transfer WHERE id = p_id)
        WHEN 'STOCK_COUNT'     THEN (SELECT tenant_id FROM stock_count WHERE id = p_id)
        WHEN 'STOCK_MOVEMENT'  THEN (SELECT tenant_id FROM stock_movement WHERE id = p_id)
        WHEN 'CASH_REGISTER'   THEN (SELECT tenant_id FROM cash_register WHERE id = p_id)
        WHEN 'CASH_SESSION'    THEN (SELECT tenant_id FROM cash_session WHERE id = p_id)
        WHEN 'PAYMENT_METHOD'  THEN (SELECT tenant_id FROM payment_method WHERE id = p_id)
        WHEN 'SALE'            THEN (SELECT tenant_id FROM sale WHERE id = p_id)
        WHEN 'PAYMENT'         THEN (SELECT tenant_id FROM payment WHERE id = p_id)
    END
$$;

-- ---------------------------------------------------------------------
-- Row Level Security
-- ---------------------------------------------------------------------
DO $rls$
DECLARE
    t text;
BEGIN
    FOREACH t IN ARRAY ARRAY['cash_register', 'cash_session', 'cash_movement', 'payment_method',
                             'sale', 'sale_item', 'sale_item_addon', 'payment', 'payment_transaction',
                             'idempotency_key', 'pos_favorite']
    LOOP
        EXECUTE format('ALTER TABLE %I ENABLE ROW LEVEL SECURITY', t);
        EXECUTE format('CREATE POLICY tenant_isolation ON %I '
                       'USING (app_rls_bypass() OR tenant_id = app_current_tenant()) '
                       'WITH CHECK (app_rls_bypass() OR tenant_id = app_current_tenant())', t);
    END LOOP;
END
$rls$;
