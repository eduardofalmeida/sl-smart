-- Onda 4: billing stub ref, marketplace, push subscriptions.

CREATE UNIQUE INDEX ux_subscription_payment_reference
    ON subscription_payment (tenant_id, reference)
    WHERE reference IS NOT NULL;

CREATE TABLE marketplace_order (
    id                 uuid PRIMARY KEY,
    tenant_id          uuid         NOT NULL,
    store_id           uuid         NOT NULL,
    provider           varchar(32)  NOT NULL,
    external_order_id  varchar(80)  NOT NULL,
    delivery_order_id  uuid,
    payload_summary    varchar(500),
    status             varchar(16)  NOT NULL,
    created_at         timestamptz  NOT NULL,
    updated_at         timestamptz  NOT NULL,
    created_by         uuid,
    updated_by         uuid,
    version            bigint       NOT NULL DEFAULT 0,
    CONSTRAINT ux_marketplace_order_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT ux_marketplace_external UNIQUE (tenant_id, provider, external_order_id),
    CONSTRAINT fk_marketplace_delivery FOREIGN KEY (delivery_order_id, tenant_id)
        REFERENCES delivery_order (id, tenant_id),
    CONSTRAINT ck_marketplace_status CHECK (status IN ('IMPORTED', 'FAILED'))
);
CREATE INDEX ix_marketplace_store ON marketplace_order (store_id, created_at DESC);

ALTER TABLE marketplace_order ENABLE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON marketplace_order
    USING (app_rls_bypass() OR tenant_id = app_current_tenant())
    WITH CHECK (app_rls_bypass() OR tenant_id = app_current_tenant());

CREATE TABLE push_subscription (
    id           uuid PRIMARY KEY,
    tenant_id    uuid         NOT NULL,
    store_id     uuid         NOT NULL,
    user_id      uuid,
    endpoint     varchar(500) NOT NULL,
    p256dh       varchar(255) NOT NULL,
    auth         varchar(255) NOT NULL,
    user_agent   varchar(255),
    active       boolean      NOT NULL DEFAULT true,
    created_at   timestamptz  NOT NULL,
    updated_at   timestamptz  NOT NULL,
    created_by   uuid,
    updated_by   uuid,
    version      bigint       NOT NULL DEFAULT 0,
    CONSTRAINT ux_push_subscription_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT ux_push_endpoint UNIQUE (tenant_id, endpoint)
);
CREATE INDEX ix_push_store_active ON push_subscription (store_id, active);

ALTER TABLE push_subscription ENABLE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON push_subscription
    USING (app_rls_bypass() OR tenant_id = app_current_tenant())
    WITH CHECK (app_rls_bypass() OR tenant_id = app_current_tenant());
