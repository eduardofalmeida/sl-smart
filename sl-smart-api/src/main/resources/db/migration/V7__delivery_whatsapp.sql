-- Fase 6: delivery, cardápio público, zonas, cupons, reserva de estoque e WhatsApp.

ALTER TABLE stock_movement DROP CONSTRAINT ck_stock_movement_reason;
ALTER TABLE stock_movement ADD CONSTRAINT ck_stock_movement_reason CHECK (reason IN (
    'PURCHASE', 'BONUS', 'ADJUSTMENT_IN', 'TRANSFER_IN', 'COUNT_IN',
    'LOSS', 'CONSUMPTION', 'ADJUSTMENT_OUT', 'TRANSFER_OUT', 'COUNT_OUT',
    'SALE', 'SALE_RETURN', 'RESERVE', 'RELEASE'));

CREATE TABLE store_hours (
    id         uuid PRIMARY KEY,
    tenant_id  uuid        NOT NULL,
    store_id   uuid        NOT NULL,
    weekday    smallint    NOT NULL,
    open_time  time,
    close_time time,
    closed     boolean     NOT NULL DEFAULT false,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    created_by uuid,
    updated_by uuid,
    version    bigint      NOT NULL DEFAULT 0,
    CONSTRAINT ux_store_hours_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT ux_store_hours_day UNIQUE (tenant_id, store_id, weekday),
    CONSTRAINT fk_store_hours_store FOREIGN KEY (store_id, tenant_id) REFERENCES store (id, tenant_id),
    CONSTRAINT ck_store_hours_weekday CHECK (weekday BETWEEN 1 AND 7)
);
CREATE INDEX ix_store_hours_store ON store_hours (tenant_id, store_id);

CREATE TABLE store_settings (
    id                 uuid PRIMARY KEY,
    tenant_id          uuid           NOT NULL,
    store_id           uuid           NOT NULL,
    delivery_enabled   boolean        NOT NULL DEFAULT true,
    pickup_enabled     boolean        NOT NULL DEFAULT true,
    min_order_amount   numeric(14,2)  NOT NULL DEFAULT 0,
    prep_minutes       int            NOT NULL DEFAULT 30,
    service_fee        numeric(14,2)  NOT NULL DEFAULT 0,
    stock_deduct_on    varchar(16)    NOT NULL DEFAULT 'DELIVER',
    require_adult      boolean        NOT NULL DEFAULT true,
    created_at         timestamptz    NOT NULL,
    updated_at         timestamptz    NOT NULL,
    created_by         uuid,
    updated_by         uuid,
    version            bigint         NOT NULL DEFAULT 0,
    CONSTRAINT ux_store_settings_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT ux_store_settings_store UNIQUE (tenant_id, store_id),
    CONSTRAINT fk_store_settings_store FOREIGN KEY (store_id, tenant_id) REFERENCES store (id, tenant_id),
    CONSTRAINT ck_store_settings_min CHECK (min_order_amount >= 0 AND service_fee >= 0 AND prep_minutes >= 0),
    CONSTRAINT ck_store_settings_deduct CHECK (stock_deduct_on IN ('ACCEPT', 'DELIVER'))
);

CREATE TABLE delivery_zone (
    id                 uuid PRIMARY KEY,
    tenant_id          uuid           NOT NULL,
    store_id           uuid           NOT NULL,
    name               varchar(80)    NOT NULL,
    fee                numeric(14,2)  NOT NULL DEFAULT 0,
    min_order_amount   numeric(14,2)  NOT NULL DEFAULT 0,
    eta_minutes        int            NOT NULL DEFAULT 40,
    postal_prefixes    varchar(255)   NOT NULL,
    active             boolean        NOT NULL DEFAULT true,
    sort_order         int            NOT NULL DEFAULT 0,
    created_at         timestamptz    NOT NULL,
    updated_at         timestamptz    NOT NULL,
    created_by         uuid,
    updated_by         uuid,
    version            bigint         NOT NULL DEFAULT 0,
    CONSTRAINT ux_delivery_zone_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT ux_delivery_zone_name UNIQUE (tenant_id, store_id, name),
    CONSTRAINT fk_delivery_zone_store FOREIGN KEY (store_id, tenant_id) REFERENCES store (id, tenant_id),
    CONSTRAINT ck_delivery_zone_amounts CHECK (fee >= 0 AND min_order_amount >= 0 AND eta_minutes >= 0)
);
CREATE INDEX ix_delivery_zone_store ON delivery_zone (tenant_id, store_id, active);

CREATE TABLE courier (
    id         uuid PRIMARY KEY,
    tenant_id  uuid         NOT NULL,
    store_id   uuid         NOT NULL,
    name       varchar(120) NOT NULL,
    phone      varchar(20),
    active     boolean      NOT NULL DEFAULT true,
    created_at timestamptz  NOT NULL,
    updated_at timestamptz  NOT NULL,
    created_by uuid,
    updated_by uuid,
    version    bigint       NOT NULL DEFAULT 0,
    CONSTRAINT ux_courier_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT ux_courier_name UNIQUE (tenant_id, store_id, name),
    CONSTRAINT fk_courier_store FOREIGN KEY (store_id, tenant_id) REFERENCES store (id, tenant_id)
);
CREATE INDEX ix_courier_store ON courier (tenant_id, store_id, active);

CREATE TABLE coupon (
    id         uuid PRIMARY KEY,
    tenant_id  uuid           NOT NULL,
    store_id   uuid           NOT NULL,
    code       varchar(40)    NOT NULL,
    kind       varchar(16)    NOT NULL,
    amount     numeric(14,2)  NOT NULL,
    min_order  numeric(14,2)  NOT NULL DEFAULT 0,
    active     boolean        NOT NULL DEFAULT true,
    starts_at  timestamptz,
    ends_at    timestamptz,
    created_at timestamptz    NOT NULL,
    updated_at timestamptz    NOT NULL,
    created_by uuid,
    updated_by uuid,
    version    bigint         NOT NULL DEFAULT 0,
    CONSTRAINT ux_coupon_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT ux_coupon_code UNIQUE (tenant_id, store_id, code),
    CONSTRAINT fk_coupon_store FOREIGN KEY (store_id, tenant_id) REFERENCES store (id, tenant_id),
    CONSTRAINT ck_coupon_kind CHECK (kind IN ('PERCENT', 'FIXED')),
    CONSTRAINT ck_coupon_amount CHECK (amount > 0 AND min_order >= 0)
);
CREATE INDEX ix_coupon_store ON coupon (tenant_id, store_id, active);

CREATE TABLE delivery_order (
    id                 uuid PRIMARY KEY,
    tenant_id          uuid           NOT NULL,
    store_id           uuid           NOT NULL,
    tab_id             uuid           NOT NULL,
    number             varchar(24)    NOT NULL,
    tracking_code      varchar(16)    NOT NULL,
    status             varchar(20)    NOT NULL,
    fulfillment        varchar(16)    NOT NULL,
    customer_name      varchar(120)   NOT NULL,
    customer_phone     varchar(20)    NOT NULL,
    customer_document  varchar(20),
    zip_code           varchar(10),
    street             varchar(160),
    address_number     varchar(20),
    complement         varchar(80),
    district           varchar(80),
    city               varchar(80),
    state              varchar(2),
    zone_id            uuid,
    courier_id         uuid,
    coupon_id          uuid,
    subtotal           numeric(14,2)  NOT NULL,
    discount_amount    numeric(14,2)  NOT NULL DEFAULT 0,
    delivery_fee       numeric(14,2)  NOT NULL DEFAULT 0,
    service_fee        numeric(14,2)  NOT NULL DEFAULT 0,
    total              numeric(14,2)  NOT NULL,
    payment_kind       varchar(20)    NOT NULL,
    notes              varchar(255),
    adult_confirmed    boolean        NOT NULL DEFAULT false,
    stock_state        varchar(16)    NOT NULL,
    sale_id            uuid,
    reject_reason      varchar(255),
    accepted_at        timestamptz,
    dispatched_at      timestamptz,
    delivered_at       timestamptz,
    cancelled_at       timestamptz,
    created_at         timestamptz    NOT NULL,
    updated_at         timestamptz    NOT NULL,
    created_by         uuid,
    updated_by         uuid,
    version            bigint         NOT NULL DEFAULT 0,
    CONSTRAINT ux_delivery_order_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT ux_delivery_order_number UNIQUE (tenant_id, number),
    CONSTRAINT ux_delivery_order_tracking UNIQUE (tenant_id, store_id, tracking_code),
    CONSTRAINT ux_delivery_order_tab UNIQUE (tab_id),
    CONSTRAINT fk_delivery_order_store FOREIGN KEY (store_id, tenant_id) REFERENCES store (id, tenant_id),
    CONSTRAINT fk_delivery_order_tab FOREIGN KEY (tab_id, tenant_id) REFERENCES tab (id, tenant_id),
    CONSTRAINT fk_delivery_order_zone FOREIGN KEY (zone_id, tenant_id) REFERENCES delivery_zone (id, tenant_id),
    CONSTRAINT fk_delivery_order_courier FOREIGN KEY (courier_id, tenant_id) REFERENCES courier (id, tenant_id),
    CONSTRAINT fk_delivery_order_coupon FOREIGN KEY (coupon_id, tenant_id) REFERENCES coupon (id, tenant_id),
    CONSTRAINT ck_delivery_order_status CHECK (status IN (
        'NEW', 'ACCEPTED', 'PREPARING', 'READY', 'DISPATCHED', 'DELIVERED', 'REJECTED', 'CANCELLED')),
    CONSTRAINT ck_delivery_order_fulfillment CHECK (fulfillment IN ('DELIVERY', 'PICKUP')),
    CONSTRAINT ck_delivery_order_payment CHECK (payment_kind IN ('CASH', 'PIX', 'DEBIT', 'CREDIT', 'MEAL_VOUCHER')),
    CONSTRAINT ck_delivery_order_stock CHECK (stock_state IN ('RESERVED', 'CONSUMED', 'RELEASED')),
    CONSTRAINT ck_delivery_order_amounts CHECK (
        subtotal >= 0 AND discount_amount >= 0 AND delivery_fee >= 0 AND service_fee >= 0 AND total >= 0)
);
CREATE INDEX ix_delivery_order_store_status ON delivery_order (tenant_id, store_id, status, created_at DESC);
CREATE INDEX ix_delivery_order_tracking ON delivery_order (store_id, tracking_code);

CREATE TABLE delivery_order_item (
    id              uuid PRIMARY KEY,
    tenant_id       uuid           NOT NULL,
    order_id        uuid           NOT NULL,
    tab_item_id     uuid,
    variant_id      uuid           NOT NULL,
    product_id      uuid           NOT NULL,
    display_name    varchar(200)   NOT NULL,
    quantity        numeric(14,3)  NOT NULL,
    unit_price      numeric(14,2)  NOT NULL,
    addon_total     numeric(14,2)  NOT NULL,
    line_total      numeric(14,2)  NOT NULL,
    notes           varchar(255),
    send_to_kitchen boolean        NOT NULL,
    sort_order      int            NOT NULL,
    CONSTRAINT ux_delivery_order_item_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT fk_delivery_order_item_order FOREIGN KEY (order_id, tenant_id)
        REFERENCES delivery_order (id, tenant_id) ON DELETE CASCADE,
    CONSTRAINT ck_delivery_order_item_qty CHECK (quantity > 0),
    CONSTRAINT ck_delivery_order_item_price CHECK (unit_price >= 0 AND addon_total >= 0 AND line_total >= 0)
);
CREATE INDEX ix_delivery_order_item_order ON delivery_order_item (order_id, sort_order);

CREATE TABLE delivery_order_item_addon (
    id       uuid PRIMARY KEY,
    tenant_id uuid          NOT NULL,
    item_id  uuid          NOT NULL,
    addon_id uuid          NOT NULL,
    name     varchar(120)  NOT NULL,
    price    numeric(14,2) NOT NULL,
    sort_order int         NOT NULL,
    CONSTRAINT ux_delivery_item_addon_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT fk_delivery_item_addon_item FOREIGN KEY (item_id, tenant_id)
        REFERENCES delivery_order_item (id, tenant_id) ON DELETE CASCADE,
    CONSTRAINT ck_delivery_item_addon_price CHECK (price >= 0)
);
CREATE INDEX ix_delivery_item_addon_item ON delivery_order_item_addon (item_id, sort_order);

CREATE TABLE delivery_status_history (
    id         uuid PRIMARY KEY,
    tenant_id  uuid         NOT NULL,
    order_id   uuid         NOT NULL,
    from_status varchar(20),
    to_status  varchar(20)  NOT NULL,
    notes      varchar(255),
    created_at timestamptz  NOT NULL,
    created_by uuid,
    CONSTRAINT ux_delivery_history_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT fk_delivery_history_order FOREIGN KEY (order_id, tenant_id)
        REFERENCES delivery_order (id, tenant_id) ON DELETE CASCADE
);
CREATE INDEX ix_delivery_history_order ON delivery_status_history (order_id, created_at);

CREATE TABLE whatsapp_template (
    id         uuid PRIMARY KEY,
    tenant_id  uuid         NOT NULL,
    store_id   uuid         NOT NULL,
    code       varchar(40)  NOT NULL,
    name       varchar(80)  NOT NULL,
    body       varchar(1000) NOT NULL,
    active     boolean      NOT NULL DEFAULT true,
    created_at timestamptz  NOT NULL,
    updated_at timestamptz  NOT NULL,
    created_by uuid,
    updated_by uuid,
    version    bigint       NOT NULL DEFAULT 0,
    CONSTRAINT ux_whatsapp_template_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT ux_whatsapp_template_code UNIQUE (tenant_id, store_id, code),
    CONSTRAINT fk_whatsapp_template_store FOREIGN KEY (store_id, tenant_id) REFERENCES store (id, tenant_id)
);

CREATE TABLE notification_log (
    id              uuid PRIMARY KEY,
    tenant_id       uuid         NOT NULL,
    store_id        uuid         NOT NULL,
    order_id        uuid,
    channel         varchar(16)  NOT NULL,
    template_code   varchar(40)  NOT NULL,
    destination     varchar(40)  NOT NULL,
    body            varchar(2000) NOT NULL,
    status          varchar(16)  NOT NULL,
    attempts        int          NOT NULL DEFAULT 0,
    next_retry_at   timestamptz,
    last_error      varchar(500),
    provider        varchar(20),
    fallback_url    varchar(500),
    created_at      timestamptz  NOT NULL,
    updated_at      timestamptz  NOT NULL,
    CONSTRAINT ux_notification_log_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT fk_notification_log_store FOREIGN KEY (store_id, tenant_id) REFERENCES store (id, tenant_id),
    CONSTRAINT ck_notification_log_channel CHECK (channel IN ('WHATSAPP')),
    CONSTRAINT ck_notification_log_status CHECK (status IN ('PENDING', 'SENT', 'FAILED', 'FALLBACK'))
);
CREATE INDEX ix_notification_log_retry ON notification_log (status, next_retry_at);
CREATE INDEX ix_notification_log_store ON notification_log (tenant_id, store_id, created_at DESC);

CREATE TABLE integration_config (
    id         uuid PRIMARY KEY,
    tenant_id  uuid         NOT NULL,
    store_id   uuid         NOT NULL,
    kind       varchar(20)  NOT NULL,
    provider   varchar(20)  NOT NULL,
    enabled    boolean      NOT NULL DEFAULT false,
    extra      varchar(500),
    created_at timestamptz  NOT NULL,
    updated_at timestamptz  NOT NULL,
    created_by uuid,
    updated_by uuid,
    version    bigint       NOT NULL DEFAULT 0,
    CONSTRAINT ux_integration_config_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT ux_integration_config_kind UNIQUE (tenant_id, store_id, kind),
    CONSTRAINT fk_integration_config_store FOREIGN KEY (store_id, tenant_id) REFERENCES store (id, tenant_id),
    CONSTRAINT ck_integration_kind CHECK (kind IN ('WHATSAPP')),
    CONSTRAINT ck_integration_provider CHECK (provider IN ('NONE', 'META', 'EVOLUTION', 'ZAPI'))
);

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
    END
$$;

DO $rls$
DECLARE
    t text;
BEGIN
    FOREACH t IN ARRAY ARRAY['store_hours', 'store_settings', 'delivery_zone', 'courier', 'coupon',
                             'delivery_order', 'delivery_order_item', 'delivery_order_item_addon',
                             'delivery_status_history', 'whatsapp_template', 'notification_log',
                             'integration_config']
    LOOP
        EXECUTE format('ALTER TABLE %I ENABLE ROW LEVEL SECURITY', t);
        EXECUTE format('CREATE POLICY tenant_isolation ON %I '
                       'USING (app_rls_bypass() OR tenant_id = app_current_tenant()) '
                       'WITH CHECK (app_rls_bypass() OR tenant_id = app_current_tenant())', t);
    END LOOP;
END
$rls$;
