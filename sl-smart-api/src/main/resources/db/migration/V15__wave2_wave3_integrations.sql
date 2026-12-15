-- Onda 2/3: PSP (external_ref), campanha com canal/status, resgate de fidelidade no delivery.

ALTER TABLE payment
    ADD COLUMN external_ref varchar(80),
    ADD COLUMN psp_provider varchar(32);

CREATE UNIQUE INDEX ux_payment_external_ref
    ON payment (tenant_id, external_ref)
    WHERE external_ref IS NOT NULL;

ALTER TABLE payment_transaction
    ADD COLUMN confirmed_by varchar(16);

ALTER TABLE payment_transaction
    ADD CONSTRAINT ck_payment_transaction_confirmed_by
        CHECK (confirmed_by IS NULL OR confirmed_by IN ('OPERATOR', 'WEBHOOK', 'DELIVERY'));

ALTER TABLE campaign_send
    ADD COLUMN channel varchar(16) NOT NULL DEFAULT 'WHATSAPP',
    ADD COLUMN status varchar(16) NOT NULL DEFAULT 'QUEUED',
    ADD COLUMN notification_log_id uuid,
    ADD COLUMN last_error varchar(500);

ALTER TABLE campaign_send
    ADD CONSTRAINT ck_campaign_send_channel CHECK (channel IN ('WHATSAPP', 'EMAIL', 'NONE')),
    ADD CONSTRAINT ck_campaign_send_status CHECK (status IN ('QUEUED', 'SENT', 'FAILED', 'SKIPPED'));

ALTER TABLE delivery_order
    ADD COLUMN loyalty_points_redeemed int NOT NULL DEFAULT 0;

ALTER TABLE delivery_order
    ADD CONSTRAINT ck_delivery_order_loyalty_redeem CHECK (loyalty_points_redeemed >= 0);

CREATE TABLE purchase_xml_import (
    id                 uuid PRIMARY KEY,
    tenant_id          uuid         NOT NULL,
    store_id           uuid         NOT NULL,
    access_key         varchar(44)  NOT NULL,
    supplier_document  varchar(14),
    supplier_name      varchar(200),
    xml_sha256         varchar(64)  NOT NULL,
    purchase_order_id  uuid,
    created_at         timestamptz  NOT NULL,
    created_by         uuid,
    CONSTRAINT ux_purchase_xml_import_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT ux_purchase_xml_access_key UNIQUE (tenant_id, access_key),
    CONSTRAINT fk_purchase_xml_order FOREIGN KEY (purchase_order_id, tenant_id)
        REFERENCES purchase_order (id, tenant_id)
);

CREATE INDEX ix_purchase_xml_store ON purchase_xml_import (store_id, created_at DESC);

ALTER TABLE purchase_xml_import ENABLE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON purchase_xml_import
    USING (app_rls_bypass() OR tenant_id = app_current_tenant())
    WITH CHECK (app_rls_bypass() OR tenant_id = app_current_tenant());
