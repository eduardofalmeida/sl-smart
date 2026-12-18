-- Fase 12.10 (D-129): link de dispositivo do totem.
-- O totem abre sem login de usuário por um token aleatório; o banco guarda só o hash SHA-256.
CREATE TABLE kiosk_device (
    id              uuid PRIMARY KEY,
    tenant_id       uuid          NOT NULL REFERENCES tenant (id),
    store_id        uuid          NOT NULL,
    name            varchar(80)   NOT NULL,
    token_hash      varchar(64)   NOT NULL,
    created_by      uuid          NOT NULL,
    last_used_at    timestamptz,
    revoked_at      timestamptz,
    revoked_by      uuid,
    created_at      timestamptz   NOT NULL,
    updated_at      timestamptz   NOT NULL,
    version         bigint        NOT NULL DEFAULT 0,
    CONSTRAINT ux_kiosk_device_token UNIQUE (token_hash),
    CONSTRAINT fk_kiosk_device_store FOREIGN KEY (store_id, tenant_id) REFERENCES store (id, tenant_id),
    CONSTRAINT ck_kiosk_device_revoked CHECK ((revoked_at IS NULL) = (revoked_by IS NULL))
);
CREATE INDEX ix_kiosk_device_store ON kiosk_device (tenant_id, store_id);

ALTER TABLE kiosk_device ENABLE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON kiosk_device
    USING (app_rls_bypass() OR tenant_id = app_current_tenant())
    WITH CHECK (app_rls_bypass() OR tenant_id = app_current_tenant());

-- Comanda aberta pelo totem: sem mesa, sem garçom, paga no caixa.
ALTER TABLE tab DROP CONSTRAINT ck_tab_type;
ALTER TABLE tab ADD CONSTRAINT ck_tab_type
    CHECK (type IN ('TABLE', 'STANDALONE', 'NOMINAL', 'QR_CODE', 'ID_CARD', 'DELIVERY', 'KIOSK'));
