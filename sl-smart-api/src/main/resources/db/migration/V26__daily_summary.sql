-- Fase 12.9 (D-128): resumo do fechamento do dia por WhatsApp.
-- Destinatários por loja, com consentimento registrado e os modelos que cada um recebe.
CREATE TABLE daily_summary_recipient (
    id              uuid PRIMARY KEY,
    tenant_id       uuid          NOT NULL REFERENCES tenant (id),
    store_id        uuid          NOT NULL,
    name            varchar(120)  NOT NULL,
    phone           varchar(20)   NOT NULL,
    financial       boolean       NOT NULL DEFAULT true,
    stock           boolean       NOT NULL DEFAULT false,
    operations      boolean       NOT NULL DEFAULT false,
    active          boolean       NOT NULL DEFAULT true,
    -- Quem declarou o consentimento do destinatário e quando; renovado a cada troca de telefone.
    consent_at      timestamptz   NOT NULL,
    consent_by      uuid          NOT NULL,
    created_at      timestamptz   NOT NULL,
    updated_at      timestamptz   NOT NULL,
    version         bigint        NOT NULL DEFAULT 0,
    CONSTRAINT ux_daily_summary_recipient_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT ux_daily_summary_recipient_phone UNIQUE (tenant_id, store_id, phone),
    CONSTRAINT fk_daily_summary_recipient_store FOREIGN KEY (store_id, tenant_id) REFERENCES store (id, tenant_id),
    CONSTRAINT ck_daily_summary_recipient_models CHECK (financial OR stock OR operations)
);

ALTER TABLE daily_summary_recipient ENABLE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON daily_summary_recipient
    USING (app_rls_bypass() OR tenant_id = app_current_tenant())
    WITH CHECK (app_rls_bypass() OR tenant_id = app_current_tenant());

-- Cada envio do resumo. O envio automático é único por loja, dia, modelo e destinatário;
-- o reenvio manual é sempre um registro novo (e auditado).
CREATE TABLE daily_summary_dispatch (
    id              uuid PRIMARY KEY,
    tenant_id       uuid          NOT NULL REFERENCES tenant (id),
    store_id        uuid          NOT NULL,
    business_date   date          NOT NULL,
    model           varchar(16)   NOT NULL,
    recipient_id    uuid,
    destination     varchar(20)   NOT NULL,
    trigger_kind    varchar(10)   NOT NULL,
    notification_id uuid,
    created_by      uuid,
    created_at      timestamptz   NOT NULL,
    CONSTRAINT fk_daily_summary_dispatch_store FOREIGN KEY (store_id, tenant_id) REFERENCES store (id, tenant_id),
    CONSTRAINT fk_daily_summary_dispatch_recipient FOREIGN KEY (recipient_id)
        REFERENCES daily_summary_recipient (id) ON DELETE SET NULL,
    CONSTRAINT ck_daily_summary_dispatch_model CHECK (model IN ('FINANCIAL', 'STOCK', 'OPERATIONS')),
    CONSTRAINT ck_daily_summary_dispatch_trigger CHECK (trigger_kind IN ('AUTO', 'MANUAL'))
);
CREATE UNIQUE INDEX ux_daily_summary_dispatch_auto
    ON daily_summary_dispatch (tenant_id, store_id, business_date, model, recipient_id)
    WHERE trigger_kind = 'AUTO';
CREATE INDEX ix_daily_summary_dispatch_day ON daily_summary_dispatch (tenant_id, store_id, business_date);

ALTER TABLE daily_summary_dispatch ENABLE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON daily_summary_dispatch
    USING (app_rls_bypass() OR tenant_id = app_current_tenant())
    WITH CHECK (app_rls_bypass() OR tenant_id = app_current_tenant());
