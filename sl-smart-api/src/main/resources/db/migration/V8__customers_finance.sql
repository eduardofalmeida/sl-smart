-- Fase 7: clientes, fidelidade, fiado, contas, DRE e campanhas com consentimento.

INSERT INTO permission (code, module, name, description, sort_order) VALUES
    ('CUSTOMERS_MANAGE', 'CLIENTES',    'Gerenciar clientes',     'Cadastrar clientes, fidelidade, crédito e campanhas.', 61),
    ('FINANCE_MANAGE',   'FINANCEIRO',  'Gerenciar financeiro',   'Lançar e baixar contas, conciliar e comissões.', 62);

INSERT INTO role_permission (role_code, permission_code)
SELECT 'OWNER', code FROM permission WHERE code IN ('CUSTOMERS_MANAGE', 'FINANCE_MANAGE');

INSERT INTO role_permission (role_code, permission_code) VALUES
    ('MANAGER', 'CUSTOMERS_MANAGE'),
    ('MANAGER', 'FINANCE_MANAGE'),
    ('FINANCE', 'FINANCE_MANAGE'),
    ('CASHIER', 'CUSTOMERS_MANAGE');

ALTER TABLE payment_method DROP CONSTRAINT ck_payment_method_kind;
ALTER TABLE payment_method ADD CONSTRAINT ck_payment_method_kind CHECK (kind IN (
    'CASH', 'PIX', 'DEBIT', 'CREDIT', 'MEAL_VOUCHER', 'STORE_CREDIT'));

ALTER TABLE payment DROP CONSTRAINT ck_payment_kind;
ALTER TABLE payment ADD CONSTRAINT ck_payment_kind CHECK (kind IN (
    'CASH', 'PIX', 'DEBIT', 'CREDIT', 'MEAL_VOUCHER', 'STORE_CREDIT'));

ALTER TABLE delivery_order DROP CONSTRAINT ck_delivery_order_payment;
ALTER TABLE delivery_order ADD CONSTRAINT ck_delivery_order_payment CHECK (payment_kind IN (
    'CASH', 'PIX', 'DEBIT', 'CREDIT', 'MEAL_VOUCHER', 'STORE_CREDIT'));

INSERT INTO payment_method (id, tenant_id, name, kind, opens_drawer, requires_confirmation, active, sort_order,
                            created_at, updated_at, version)
SELECT gen_random_uuid(), t.id, 'Fiado', 'STORE_CREDIT', false, false, true, 5, now(), now(), 0
FROM tenant t
WHERE NOT EXISTS (
    SELECT 1 FROM payment_method pm WHERE pm.tenant_id = t.id AND pm.kind = 'STORE_CREDIT');

ALTER TABLE store_settings ADD COLUMN commission_percent numeric(5,2) NOT NULL DEFAULT 0;
ALTER TABLE store_settings ADD CONSTRAINT ck_store_settings_commission
    CHECK (commission_percent >= 0 AND commission_percent <= 100);

-- ---------------------------------------------------------------------
-- Clientes
-- ---------------------------------------------------------------------
CREATE TABLE customer (
    id                  uuid PRIMARY KEY,
    tenant_id           uuid           NOT NULL REFERENCES tenant (id),
    name                varchar(120)   NOT NULL,
    document            varchar(14),
    email               varchar(254),
    phone               varchar(20),
    notes               varchar(255),
    credit_limit        numeric(14,2)  NOT NULL DEFAULT 0,
    marketing_consent   boolean        NOT NULL DEFAULT false,
    consent_at          timestamptz,
    active              boolean        NOT NULL DEFAULT true,
    created_at          timestamptz    NOT NULL,
    updated_at          timestamptz    NOT NULL,
    created_by          uuid,
    updated_by          uuid,
    version             bigint         NOT NULL DEFAULT 0,
    CONSTRAINT ux_customer_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT ck_customer_credit_limit CHECK (credit_limit >= 0)
);
CREATE UNIQUE INDEX ux_customer_document ON customer (tenant_id, document) WHERE document IS NOT NULL;
CREATE INDEX ix_customer_tenant ON customer (tenant_id, active, name);
CREATE INDEX ix_customer_trgm ON customer USING gin (lower(name) gin_trgm_ops);

CREATE TABLE customer_address (
    id                  uuid PRIMARY KEY,
    tenant_id           uuid         NOT NULL,
    customer_id         uuid         NOT NULL,
    label               varchar(40)  NOT NULL,
    is_default          boolean      NOT NULL DEFAULT false,
    address_street      varchar(160),
    address_number      varchar(20),
    address_complement  varchar(80),
    address_district    varchar(80),
    address_city        varchar(80),
    address_state       varchar(2),
    address_zip_code    varchar(8),
    created_at          timestamptz  NOT NULL,
    updated_at          timestamptz  NOT NULL,
    created_by          uuid,
    updated_by          uuid,
    version             bigint       NOT NULL DEFAULT 0,
    CONSTRAINT ux_customer_address_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT fk_customer_address_customer FOREIGN KEY (customer_id, tenant_id) REFERENCES customer (id, tenant_id)
);
CREATE INDEX ix_customer_address_customer ON customer_address (tenant_id, customer_id);

CREATE TABLE loyalty_account (
    id          uuid PRIMARY KEY,
    tenant_id   uuid        NOT NULL,
    customer_id uuid        NOT NULL,
    points      int         NOT NULL DEFAULT 0,
    created_at  timestamptz NOT NULL,
    updated_at  timestamptz NOT NULL,
    created_by  uuid,
    updated_by  uuid,
    version     bigint      NOT NULL DEFAULT 0,
    CONSTRAINT ux_loyalty_account_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT ux_loyalty_account_customer UNIQUE (tenant_id, customer_id),
    CONSTRAINT fk_loyalty_account_customer FOREIGN KEY (customer_id, tenant_id) REFERENCES customer (id, tenant_id),
    CONSTRAINT ck_loyalty_points CHECK (points >= 0)
);

CREATE TABLE loyalty_transaction (
    id          uuid PRIMARY KEY,
    tenant_id   uuid        NOT NULL,
    account_id  uuid        NOT NULL,
    customer_id uuid        NOT NULL,
    sale_id     uuid,
    kind        varchar(16) NOT NULL,
    points      int         NOT NULL,
    notes       varchar(255),
    created_at  timestamptz NOT NULL,
    created_by  uuid,
    CONSTRAINT ux_loyalty_tx_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT fk_loyalty_tx_account FOREIGN KEY (account_id, tenant_id) REFERENCES loyalty_account (id, tenant_id),
    CONSTRAINT fk_loyalty_tx_customer FOREIGN KEY (customer_id, tenant_id) REFERENCES customer (id, tenant_id),
    CONSTRAINT ck_loyalty_tx_kind CHECK (kind IN ('EARN', 'REDEEM', 'REVERSAL', 'ADJUST')),
    CONSTRAINT ck_loyalty_tx_points CHECK (points <> 0)
);
CREATE UNIQUE INDEX ux_loyalty_tx_sale_earn ON loyalty_transaction (tenant_id, sale_id, kind)
    WHERE sale_id IS NOT NULL AND kind IN ('EARN', 'REVERSAL');
CREATE INDEX ix_loyalty_tx_customer ON loyalty_transaction (tenant_id, customer_id, created_at DESC);

CREATE TABLE customer_credit (
    id          uuid PRIMARY KEY,
    tenant_id   uuid           NOT NULL,
    customer_id uuid           NOT NULL,
    sale_id     uuid,
    account_id  uuid,
    kind        varchar(16)    NOT NULL,
    amount      numeric(14,2)  NOT NULL,
    notes       varchar(255),
    created_at  timestamptz    NOT NULL,
    created_by  uuid,
    CONSTRAINT ux_customer_credit_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT fk_customer_credit_customer FOREIGN KEY (customer_id, tenant_id) REFERENCES customer (id, tenant_id),
    CONSTRAINT ck_customer_credit_kind CHECK (kind IN ('CHARGE', 'PAYMENT', 'REVERSAL', 'ADJUST')),
    CONSTRAINT ck_customer_credit_amount CHECK (amount <> 0)
);
CREATE UNIQUE INDEX ux_customer_credit_sale ON customer_credit (tenant_id, sale_id, kind)
    WHERE sale_id IS NOT NULL AND kind IN ('CHARGE', 'REVERSAL');
CREATE INDEX ix_customer_credit_customer ON customer_credit (tenant_id, customer_id, created_at DESC);

ALTER TABLE sale ADD COLUMN customer_id uuid;
ALTER TABLE sale ADD CONSTRAINT fk_sale_customer FOREIGN KEY (customer_id, tenant_id)
    REFERENCES customer (id, tenant_id);
CREATE INDEX ix_sale_customer ON sale (tenant_id, customer_id) WHERE customer_id IS NOT NULL;

-- ---------------------------------------------------------------------
-- Financeiro
-- ---------------------------------------------------------------------
CREATE TABLE financial_category (
    id         uuid PRIMARY KEY,
    tenant_id  uuid         NOT NULL REFERENCES tenant (id),
    code       varchar(30)  NOT NULL,
    name       varchar(80)  NOT NULL,
    kind       varchar(16)  NOT NULL,
    active     boolean      NOT NULL DEFAULT true,
    created_at timestamptz  NOT NULL,
    updated_at timestamptz  NOT NULL,
    created_by uuid,
    updated_by uuid,
    version    bigint       NOT NULL DEFAULT 0,
    CONSTRAINT ux_financial_category_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT ux_financial_category_code UNIQUE (tenant_id, code),
    CONSTRAINT ck_financial_category_kind CHECK (kind IN ('INCOME', 'COGS', 'EXPENSE'))
);
CREATE INDEX ix_financial_category_tenant ON financial_category (tenant_id, active, name);

CREATE TABLE cost_center (
    id         uuid PRIMARY KEY,
    tenant_id  uuid         NOT NULL REFERENCES tenant (id),
    code       varchar(30)  NOT NULL,
    name       varchar(80)  NOT NULL,
    active     boolean      NOT NULL DEFAULT true,
    created_at timestamptz  NOT NULL,
    updated_at timestamptz  NOT NULL,
    created_by uuid,
    updated_by uuid,
    version    bigint       NOT NULL DEFAULT 0,
    CONSTRAINT ux_cost_center_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT ux_cost_center_code UNIQUE (tenant_id, code)
);
CREATE INDEX ix_cost_center_tenant ON cost_center (tenant_id, active, name);

CREATE TABLE account_receivable (
    id                       uuid PRIMARY KEY,
    tenant_id                uuid           NOT NULL,
    store_id                 uuid           NOT NULL,
    customer_id              uuid           NOT NULL,
    category_id              uuid           NOT NULL,
    cost_center_id           uuid,
    sale_id                  uuid,
    description              varchar(160)   NOT NULL,
    amount                   numeric(14,2)  NOT NULL,
    paid_amount              numeric(14,2)  NOT NULL DEFAULT 0,
    due_date                 date           NOT NULL,
    status                   varchar(16)    NOT NULL,
    settled_at               timestamptz,
    reconciled_at            timestamptz,
    recurrence_interval_days int,
    attachment_name          varchar(160),
    notes                    varchar(255),
    created_at               timestamptz    NOT NULL,
    updated_at               timestamptz    NOT NULL,
    created_by               uuid,
    updated_by               uuid,
    version                  bigint         NOT NULL DEFAULT 0,
    CONSTRAINT ux_ar_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT fk_ar_customer FOREIGN KEY (customer_id, tenant_id) REFERENCES customer (id, tenant_id),
    CONSTRAINT fk_ar_category FOREIGN KEY (category_id, tenant_id) REFERENCES financial_category (id, tenant_id),
    CONSTRAINT fk_ar_cost_center FOREIGN KEY (cost_center_id, tenant_id) REFERENCES cost_center (id, tenant_id),
    CONSTRAINT fk_ar_store FOREIGN KEY (store_id, tenant_id) REFERENCES store (id, tenant_id),
    CONSTRAINT ck_ar_status CHECK (status IN ('OPEN', 'SETTLED', 'CANCELLED')),
    CONSTRAINT ck_ar_amount CHECK (amount > 0 AND paid_amount >= 0 AND paid_amount <= amount),
    CONSTRAINT ck_ar_recurrence CHECK (recurrence_interval_days IS NULL OR recurrence_interval_days > 0)
);
CREATE INDEX ix_ar_store_status ON account_receivable (tenant_id, store_id, status, due_date);
CREATE INDEX ix_ar_customer ON account_receivable (tenant_id, customer_id, status);
CREATE UNIQUE INDEX ux_ar_sale ON account_receivable (tenant_id, sale_id) WHERE sale_id IS NOT NULL;

CREATE TABLE account_payable (
    id                       uuid PRIMARY KEY,
    tenant_id                uuid           NOT NULL,
    store_id                 uuid           NOT NULL,
    supplier_id              uuid,
    category_id              uuid           NOT NULL,
    cost_center_id           uuid,
    purchase_order_id        uuid,
    description              varchar(160)   NOT NULL,
    amount                   numeric(14,2)  NOT NULL,
    paid_amount              numeric(14,2)  NOT NULL DEFAULT 0,
    due_date                 date           NOT NULL,
    status                   varchar(16)    NOT NULL,
    settled_at               timestamptz,
    reconciled_at            timestamptz,
    recurrence_interval_days int,
    attachment_name          varchar(160),
    notes                    varchar(255),
    created_at               timestamptz    NOT NULL,
    updated_at               timestamptz    NOT NULL,
    created_by               uuid,
    updated_by               uuid,
    version                  bigint         NOT NULL DEFAULT 0,
    CONSTRAINT ux_ap_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT fk_ap_category FOREIGN KEY (category_id, tenant_id) REFERENCES financial_category (id, tenant_id),
    CONSTRAINT fk_ap_cost_center FOREIGN KEY (cost_center_id, tenant_id) REFERENCES cost_center (id, tenant_id),
    CONSTRAINT fk_ap_store FOREIGN KEY (store_id, tenant_id) REFERENCES store (id, tenant_id),
    CONSTRAINT ck_ap_status CHECK (status IN ('OPEN', 'SETTLED', 'CANCELLED')),
    CONSTRAINT ck_ap_amount CHECK (amount > 0 AND paid_amount >= 0 AND paid_amount <= amount),
    CONSTRAINT ck_ap_recurrence CHECK (recurrence_interval_days IS NULL OR recurrence_interval_days > 0)
);
CREATE INDEX ix_ap_store_status ON account_payable (tenant_id, store_id, status, due_date);
CREATE INDEX ix_ap_supplier ON account_payable (tenant_id, supplier_id, status);

ALTER TABLE customer_credit ADD CONSTRAINT fk_customer_credit_account
    FOREIGN KEY (account_id, tenant_id) REFERENCES account_receivable (id, tenant_id);

CREATE TABLE commission (
    id          uuid PRIMARY KEY,
    tenant_id   uuid           NOT NULL,
    store_id    uuid           NOT NULL,
    sale_id     uuid           NOT NULL,
    operator_id uuid           NOT NULL,
    amount      numeric(14,2)  NOT NULL,
    status      varchar(16)    NOT NULL,
    settled_at  timestamptz,
    created_at  timestamptz    NOT NULL,
    updated_at  timestamptz    NOT NULL,
    created_by  uuid,
    updated_by  uuid,
    version     bigint         NOT NULL DEFAULT 0,
    CONSTRAINT ux_commission_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT ux_commission_sale UNIQUE (tenant_id, sale_id),
    CONSTRAINT fk_commission_store FOREIGN KEY (store_id, tenant_id) REFERENCES store (id, tenant_id),
    CONSTRAINT fk_commission_sale FOREIGN KEY (sale_id, tenant_id) REFERENCES sale (id, tenant_id),
    CONSTRAINT ck_commission_status CHECK (status IN ('OPEN', 'SETTLED', 'CANCELLED')),
    CONSTRAINT ck_commission_amount CHECK (amount > 0)
);
CREATE INDEX ix_commission_store ON commission (tenant_id, store_id, status);

CREATE TABLE campaign (
    id             uuid PRIMARY KEY,
    tenant_id      uuid         NOT NULL REFERENCES tenant (id),
    title          varchar(120) NOT NULL,
    body           varchar(500) NOT NULL,
    status         varchar(16)  NOT NULL,
    sent_at        timestamptz,
    recipient_count int         NOT NULL DEFAULT 0,
    created_at     timestamptz  NOT NULL,
    updated_at     timestamptz  NOT NULL,
    created_by     uuid,
    updated_by     uuid,
    version        bigint       NOT NULL DEFAULT 0,
    CONSTRAINT ux_campaign_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT ck_campaign_status CHECK (status IN ('DRAFT', 'SENT'))
);
CREATE INDEX ix_campaign_tenant ON campaign (tenant_id, created_at DESC);

CREATE TABLE campaign_send (
    id          uuid PRIMARY KEY,
    tenant_id   uuid        NOT NULL,
    campaign_id uuid        NOT NULL,
    customer_id uuid        NOT NULL,
    created_at  timestamptz NOT NULL,
    CONSTRAINT ux_campaign_send_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT ux_campaign_send_recipient UNIQUE (tenant_id, campaign_id, customer_id),
    CONSTRAINT fk_campaign_send_campaign FOREIGN KEY (campaign_id, tenant_id) REFERENCES campaign (id, tenant_id),
    CONSTRAINT fk_campaign_send_customer FOREIGN KEY (customer_id, tenant_id) REFERENCES customer (id, tenant_id)
);

INSERT INTO financial_category (id, tenant_id, code, name, kind, active, created_at, updated_at, version)
SELECT gen_random_uuid(), t.id, v.code, v.name, v.kind, true, now(), now(), 0
FROM tenant t
CROSS JOIN (VALUES
    ('VENDAS',     'Vendas',                 'INCOME'),
    ('OUTRAS',     'Outras receitas',        'INCOME'),
    ('CMV',        'Custo das mercadorias',  'COGS'),
    ('OPERACAO',   'Despesas operacionais',  'EXPENSE'),
    ('COMISSAO',   'Comissões',              'EXPENSE'),
    ('TAXAS',      'Taxas de operadoras',    'EXPENSE')
) AS v(code, name, kind);

INSERT INTO cost_center (id, tenant_id, code, name, active, created_at, updated_at, version)
SELECT gen_random_uuid(), t.id, v.code, v.name, true, now(), now(), 0
FROM tenant t
CROSS JOIN (VALUES
    ('OPERACAO',       'Operação'),
    ('ADMINISTRATIVO', 'Administrativo'),
    ('MARKETING',      'Marketing')
) AS v(code, name);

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
        WHEN 'DINING_TABLE'    THEN (SELECT tenant_id FROM dining_table WHERE id = p_id)
        WHEN 'TAB'             THEN (SELECT tenant_id FROM tab WHERE id = p_id)
        WHEN 'KITCHEN_STATION' THEN (SELECT tenant_id FROM kitchen_station WHERE id = p_id)
        WHEN 'KITCHEN_TICKET'  THEN (SELECT tenant_id FROM kitchen_ticket WHERE id = p_id)
        WHEN 'DELIVERY_ORDER'  THEN (SELECT tenant_id FROM delivery_order WHERE id = p_id)
        WHEN 'DELIVERY_ZONE'   THEN (SELECT tenant_id FROM delivery_zone WHERE id = p_id)
        WHEN 'COURIER'         THEN (SELECT tenant_id FROM courier WHERE id = p_id)
        WHEN 'COUPON'          THEN (SELECT tenant_id FROM coupon WHERE id = p_id)
        WHEN 'CUSTOMER'        THEN (SELECT tenant_id FROM customer WHERE id = p_id)
        WHEN 'ACCOUNT_RECEIVABLE' THEN (SELECT tenant_id FROM account_receivable WHERE id = p_id)
        WHEN 'ACCOUNT_PAYABLE' THEN (SELECT tenant_id FROM account_payable WHERE id = p_id)
        WHEN 'COMMISSION'      THEN (SELECT tenant_id FROM commission WHERE id = p_id)
        WHEN 'CAMPAIGN'        THEN (SELECT tenant_id FROM campaign WHERE id = p_id)
    END
$$;

DO $rls$
DECLARE
    t text;
BEGIN
    FOREACH t IN ARRAY ARRAY['customer', 'customer_address', 'loyalty_account', 'loyalty_transaction',
                             'customer_credit', 'financial_category', 'cost_center', 'account_receivable',
                             'account_payable', 'commission', 'campaign', 'campaign_send']
    LOOP
        EXECUTE format('ALTER TABLE %I ENABLE ROW LEVEL SECURITY', t);
        EXECUTE format('CREATE POLICY tenant_isolation ON %I '
                       'USING (app_rls_bypass() OR tenant_id = app_current_tenant()) '
                       'WITH CHECK (app_rls_bypass() OR tenant_id = app_current_tenant())', t);
    END LOOP;
END
$rls$;
