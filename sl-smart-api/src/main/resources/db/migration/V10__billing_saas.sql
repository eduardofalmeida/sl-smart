-- Fase 9: catálogo de planos da plataforma e assinatura por empresa (D-067 a D-071).

CREATE TABLE plan (
    id                uuid PRIMARY KEY,
    code              varchar(40)  NOT NULL UNIQUE,
    name              varchar(80)  NOT NULL,
    description       varchar(255),
    monthly_price     numeric(14,2) NOT NULL,
    yearly_price      numeric(14,2) NOT NULL,
    max_stores        integer      NOT NULL,
    max_users         integer      NOT NULL,
    delivery_enabled  boolean      NOT NULL DEFAULT false,
    whatsapp_enabled  boolean      NOT NULL DEFAULT false,
    finance_enabled   boolean      NOT NULL DEFAULT false,
    advanced_reports  boolean      NOT NULL DEFAULT false,
    active            boolean      NOT NULL DEFAULT true,
    created_at        timestamptz  NOT NULL,
    updated_at        timestamptz  NOT NULL,
    created_by        uuid,
    updated_by        uuid,
    version           bigint       NOT NULL,
    CONSTRAINT ck_plan_prices CHECK (monthly_price >= 0 AND yearly_price >= 0),
    CONSTRAINT ck_plan_limits CHECK (max_stores >= 1 AND max_users >= 1)
);

CREATE TABLE subscription (
    id                   uuid PRIMARY KEY,
    tenant_id            uuid         NOT NULL UNIQUE,
    plan_id              uuid         NOT NULL REFERENCES plan (id),
    status               varchar(20)  NOT NULL,
    billing_cycle        varchar(20)  NOT NULL,
    trial_ends_at        timestamptz,
    current_period_start timestamptz  NOT NULL,
    current_period_end   timestamptz  NOT NULL,
    created_at           timestamptz  NOT NULL,
    updated_at           timestamptz  NOT NULL,
    created_by           uuid,
    updated_by           uuid,
    version              bigint       NOT NULL,
    CONSTRAINT ck_subscription_status CHECK (status IN ('TRIAL', 'ACTIVE', 'PAST_DUE', 'CANCELLED')),
    CONSTRAINT ck_subscription_cycle CHECK (billing_cycle IN ('MONTHLY', 'YEARLY')),
    CONSTRAINT ck_subscription_period CHECK (current_period_start < current_period_end)
);
CREATE INDEX ix_subscription_plan ON subscription (plan_id, status);

CREATE TABLE subscription_payment (
    id              uuid PRIMARY KEY,
    tenant_id       uuid         NOT NULL,
    subscription_id uuid         NOT NULL REFERENCES subscription (id),
    amount          numeric(14,2) NOT NULL,
    status          varchar(20)  NOT NULL,
    due_at          timestamptz  NOT NULL,
    paid_at         timestamptz,
    reference       varchar(80),
    created_at      timestamptz  NOT NULL,
    updated_at      timestamptz  NOT NULL,
    created_by      uuid,
    updated_by      uuid,
    version         bigint       NOT NULL,
    CONSTRAINT ux_subscription_payment_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT fk_subscription_payment_tenant FOREIGN KEY (tenant_id) REFERENCES tenant (id),
    CONSTRAINT ck_subscription_payment_amount CHECK (amount >= 0),
    CONSTRAINT ck_subscription_payment_status CHECK (status IN ('PENDING', 'PAID', 'FAILED', 'CANCELLED'))
);
CREATE INDEX ix_subscription_payment_due ON subscription_payment (tenant_id, status, due_at);

INSERT INTO plan (id, code, name, description, monthly_price, yearly_price, max_stores, max_users,
                  delivery_enabled, whatsapp_enabled, finance_enabled, advanced_reports,
                  active, created_at, updated_at, created_by, updated_by, version)
VALUES
    ('11111111-1111-4111-8111-111111111101', 'BASIC', 'Basic',
     '1 loja, PDV, estoque e caixa', 99.00, 990.00, 1, 5,
     false, false, false, false, true, now(), now(), null, null, 0),
    ('11111111-1111-4111-8111-111111111102', 'PRO', 'Pro',
     'Mais lojas, delivery, WhatsApp, financeiro e relatórios', 249.00, 2490.00, 3, 15,
     true, true, true, true, true, now(), now(), null, null, 0),
    ('11111111-1111-4111-8111-111111111103', 'ENTERPRISE', 'Enterprise',
     'Limites ampliados e recursos avançados', 799.00, 7990.00, 20, 80,
     true, true, true, true, true, now(), now(), null, null, 0);

INSERT INTO subscription (id, tenant_id, plan_id, status, billing_cycle, trial_ends_at,
                          current_period_start, current_period_end, created_at, updated_at, created_by, updated_by, version)
SELECT gen_random_uuid(), t.id, '11111111-1111-4111-8111-111111111101', 'TRIAL', 'MONTHLY',
       now() + interval '14 days', now(), now() + interval '14 days', now(), now(), null, null, 0
FROM tenant t
WHERE NOT EXISTS (SELECT 1 FROM subscription s WHERE s.tenant_id = t.id);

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
        WHEN 'SALE_REVIEW'     THEN (SELECT tenant_id FROM sale_review WHERE id = p_id)
        WHEN 'SUBSCRIPTION'    THEN (SELECT tenant_id FROM subscription WHERE id = p_id)
        WHEN 'SUBSCRIPTION_PAYMENT' THEN (SELECT tenant_id FROM subscription_payment WHERE id = p_id)
    END
$$;

ALTER TABLE subscription ENABLE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON subscription
    USING (app_rls_bypass() OR tenant_id = app_current_tenant())
    WITH CHECK (app_rls_bypass() OR tenant_id = app_current_tenant());

ALTER TABLE subscription_payment ENABLE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON subscription_payment
    USING (app_rls_bypass() OR tenant_id = app_current_tenant())
    WITH CHECK (app_rls_bypass() OR tenant_id = app_current_tenant());
