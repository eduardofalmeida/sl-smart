-- =====================================================================
-- Fase 5 — Comandas, mesas e KDS.
-- Mapa de mesas, comandas (mesa/avulsa/nominal/QR/cartão), itens,
-- envio seletivo à cozinha, estações e tickets. Fechamento gera venda (V5).
-- Tipo DELIVERY entra no CHECK para a Fase 6, mas não é criado nesta fase.
-- =====================================================================

CREATE TABLE dining_table (
    id         uuid PRIMARY KEY,
    tenant_id  uuid         NOT NULL REFERENCES tenant (id),
    store_id   uuid         NOT NULL,
    name       varchar(40)  NOT NULL,
    seats      int          NOT NULL,
    status     varchar(24)  NOT NULL,
    pos_x      int          NOT NULL,
    pos_y      int          NOT NULL,
    active     boolean      NOT NULL,
    created_at timestamptz  NOT NULL,
    updated_at timestamptz  NOT NULL,
    created_by uuid,
    updated_by uuid,
    version    bigint       NOT NULL DEFAULT 0,
    CONSTRAINT ux_dining_table_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT fk_dining_table_store FOREIGN KEY (store_id, tenant_id) REFERENCES store (id, tenant_id),
    CONSTRAINT ck_dining_table_status CHECK (status IN ('FREE', 'OCCUPIED', 'AWAITING_PAYMENT', 'RESERVED')),
    CONSTRAINT ck_dining_table_seats CHECK (seats >= 1 AND seats <= 99),
    CONSTRAINT ck_dining_table_pos CHECK (pos_x >= 0 AND pos_y >= 0 AND pos_x <= 2000 AND pos_y <= 2000)
);
CREATE UNIQUE INDEX ux_dining_table_name ON dining_table (tenant_id, store_id, lower(name));
CREATE INDEX ix_dining_table_store ON dining_table (tenant_id, store_id, status);

CREATE TABLE tab (
    id                 uuid PRIMARY KEY,
    tenant_id          uuid           NOT NULL,
    store_id           uuid           NOT NULL,
    type               varchar(16)    NOT NULL,
    status             varchar(24)    NOT NULL,
    number             varchar(32)    NOT NULL,
    dining_table_id    uuid,
    opened_by          uuid           NOT NULL,
    guest_name         varchar(120),
    card_code          varchar(40),
    qr_token           varchar(32),
    covers             int            NOT NULL,
    notes              varchar(255),
    customer_document  varchar(20),
    discount_amount    numeric(14,2)  NOT NULL,
    surcharge_amount   numeric(14,2)  NOT NULL,
    closed_at          timestamptz,
    closed_by          uuid,
    created_at         timestamptz    NOT NULL,
    updated_at         timestamptz    NOT NULL,
    created_by         uuid,
    updated_by         uuid,
    version            bigint         NOT NULL DEFAULT 0,
    CONSTRAINT ux_tab_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT fk_tab_store FOREIGN KEY (store_id, tenant_id) REFERENCES store (id, tenant_id),
    CONSTRAINT fk_tab_table FOREIGN KEY (dining_table_id, tenant_id) REFERENCES dining_table (id, tenant_id),
    CONSTRAINT ck_tab_type CHECK (type IN ('TABLE', 'STANDALONE', 'NOMINAL', 'QR_CODE', 'ID_CARD', 'DELIVERY')),
    CONSTRAINT ck_tab_status CHECK (status IN ('OPEN', 'AWAITING_PAYMENT', 'CLOSED', 'CANCELLED')),
    CONSTRAINT ck_tab_covers CHECK (covers >= 1 AND covers <= 99),
    CONSTRAINT ck_tab_discount CHECK (discount_amount >= 0 AND surcharge_amount >= 0),
    CONSTRAINT ck_tab_table_required CHECK (
        (type = 'TABLE' AND dining_table_id IS NOT NULL) OR (type <> 'TABLE'))
);
CREATE UNIQUE INDEX ux_tab_number ON tab (tenant_id, store_id, number);
CREATE UNIQUE INDEX ux_tab_table_open ON tab (dining_table_id)
    WHERE status IN ('OPEN', 'AWAITING_PAYMENT') AND dining_table_id IS NOT NULL;
CREATE UNIQUE INDEX ux_tab_qr_token ON tab (tenant_id, qr_token) WHERE qr_token IS NOT NULL;
CREATE INDEX ix_tab_store_status ON tab (tenant_id, store_id, status, created_at DESC);

CREATE TABLE tab_item (
    id            uuid PRIMARY KEY,
    tenant_id     uuid           NOT NULL,
    tab_id        uuid           NOT NULL,
    variant_id    uuid           NOT NULL,
    product_id    uuid           NOT NULL,
    display_name  varchar(180)   NOT NULL,
    quantity      numeric(14,3)  NOT NULL,
    unit_price    numeric(14,2)  NOT NULL,
    addon_total   numeric(14,2)  NOT NULL,
    line_total    numeric(14,2)  NOT NULL,
    notes         varchar(255),
    status        varchar(16)    NOT NULL,
    send_to_kitchen boolean      NOT NULL,
    sent_at       timestamptz,
    alerted       boolean        NOT NULL,
    billed        boolean        NOT NULL,
    sale_id       uuid,
    sort_order    int            NOT NULL,
    CONSTRAINT ux_tab_item_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT fk_tab_item_tab FOREIGN KEY (tab_id, tenant_id) REFERENCES tab (id, tenant_id) ON DELETE CASCADE,
    CONSTRAINT fk_tab_item_variant FOREIGN KEY (variant_id, tenant_id) REFERENCES product_variant (id, tenant_id),
    CONSTRAINT ck_tab_item_qty CHECK (quantity > 0),
    CONSTRAINT ck_tab_item_price CHECK (unit_price >= 0 AND addon_total >= 0 AND line_total >= 0),
    CONSTRAINT ck_tab_item_status CHECK (status IN (
        'PENDING', 'SENT', 'PREPARING', 'READY', 'DELIVERED', 'CANCELLED', 'BILLED'))
);
CREATE INDEX ix_tab_item_tab ON tab_item (tab_id, sort_order);
CREATE INDEX ix_tab_item_tenant ON tab_item (tenant_id, status);

CREATE TABLE tab_item_addon (
    id           uuid PRIMARY KEY,
    tenant_id    uuid          NOT NULL,
    tab_item_id  uuid          NOT NULL,
    addon_id     uuid          NOT NULL,
    name         varchar(120)  NOT NULL,
    price        numeric(14,2) NOT NULL,
    sort_order   int           NOT NULL,
    CONSTRAINT ux_tab_item_addon_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT fk_tab_item_addon_item FOREIGN KEY (tab_item_id, tenant_id)
        REFERENCES tab_item (id, tenant_id) ON DELETE CASCADE,
    CONSTRAINT ck_tab_item_addon_price CHECK (price >= 0)
);
CREATE INDEX ix_tab_item_addon_item ON tab_item_addon (tab_item_id, sort_order);

CREATE TABLE kitchen_station (
    id                   uuid PRIMARY KEY,
    tenant_id            uuid         NOT NULL,
    store_id             uuid         NOT NULL,
    name                 varchar(80)  NOT NULL,
    code                 varchar(20)  NOT NULL,
    alert_after_minutes  int          NOT NULL,
    sort_order           int          NOT NULL,
    active               boolean      NOT NULL,
    created_at           timestamptz  NOT NULL,
    updated_at           timestamptz  NOT NULL,
    created_by           uuid,
    updated_by           uuid,
    version              bigint       NOT NULL DEFAULT 0,
    CONSTRAINT ux_kitchen_station_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT fk_kitchen_station_store FOREIGN KEY (store_id, tenant_id) REFERENCES store (id, tenant_id),
    CONSTRAINT ck_kitchen_station_alert CHECK (alert_after_minutes >= 1 AND alert_after_minutes <= 180)
);
CREATE UNIQUE INDEX ux_kitchen_station_name ON kitchen_station (tenant_id, store_id, lower(name));
CREATE UNIQUE INDEX ux_kitchen_station_code ON kitchen_station (tenant_id, store_id, lower(code));
CREATE INDEX ix_kitchen_station_store ON kitchen_station (tenant_id, store_id, sort_order);

CREATE TABLE kitchen_ticket (
    id          uuid PRIMARY KEY,
    tenant_id   uuid          NOT NULL,
    store_id    uuid          NOT NULL,
    station_id  uuid          NOT NULL,
    tab_id      uuid          NOT NULL,
    number      varchar(32)   NOT NULL,
    created_at  timestamptz   NOT NULL,
    updated_at  timestamptz   NOT NULL,
    created_by  uuid,
    updated_by  uuid,
    version     bigint        NOT NULL DEFAULT 0,
    CONSTRAINT ux_kitchen_ticket_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT fk_kitchen_ticket_station FOREIGN KEY (station_id, tenant_id)
        REFERENCES kitchen_station (id, tenant_id),
    CONSTRAINT fk_kitchen_ticket_tab FOREIGN KEY (tab_id, tenant_id) REFERENCES tab (id, tenant_id),
    CONSTRAINT fk_kitchen_ticket_store FOREIGN KEY (store_id, tenant_id) REFERENCES store (id, tenant_id)
);
CREATE UNIQUE INDEX ux_kitchen_ticket_number ON kitchen_ticket (tenant_id, store_id, number);
CREATE INDEX ix_kitchen_ticket_station ON kitchen_ticket (tenant_id, store_id, station_id, created_at DESC);

CREATE TABLE kitchen_ticket_item (
    id           uuid PRIMARY KEY,
    tenant_id    uuid          NOT NULL,
    ticket_id    uuid          NOT NULL,
    tab_item_id  uuid          NOT NULL,
    display_name varchar(180)  NOT NULL,
    quantity     numeric(14,3) NOT NULL,
    notes        varchar(255),
    addons       varchar(500),
    status       varchar(16)   NOT NULL,
    alerted      boolean       NOT NULL,
    sent_at      timestamptz   NOT NULL,
    started_at   timestamptz,
    ready_at     timestamptz,
    delivered_at timestamptz,
    sort_order   int           NOT NULL,
    CONSTRAINT ux_kitchen_ticket_item_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT fk_kitchen_ticket_item_ticket FOREIGN KEY (ticket_id, tenant_id)
        REFERENCES kitchen_ticket (id, tenant_id) ON DELETE CASCADE,
    CONSTRAINT fk_kitchen_ticket_item_tab_item FOREIGN KEY (tab_item_id, tenant_id)
        REFERENCES tab_item (id, tenant_id),
    CONSTRAINT ck_kitchen_ticket_item_status CHECK (status IN (
        'NEW', 'PREPARING', 'READY', 'DELIVERED', 'CANCELLED'))
);
CREATE INDEX ix_kitchen_ticket_item_ticket ON kitchen_ticket_item (ticket_id, sort_order);
CREATE INDEX ix_kitchen_ticket_item_tab_item ON kitchen_ticket_item (tab_item_id);
CREATE INDEX ix_kitchen_ticket_item_status ON kitchen_ticket_item (tenant_id, status);

ALTER TABLE sale ADD COLUMN tab_id uuid;
ALTER TABLE sale ADD CONSTRAINT fk_sale_tab FOREIGN KEY (tab_id, tenant_id) REFERENCES tab (id, tenant_id);
CREATE INDEX ix_sale_tab ON sale (tab_id) WHERE tab_id IS NOT NULL;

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
    END
$$;

DO $rls$
DECLARE
    t text;
BEGIN
    FOREACH t IN ARRAY ARRAY['dining_table', 'tab', 'tab_item', 'tab_item_addon',
                             'kitchen_station', 'kitchen_ticket', 'kitchen_ticket_item']
    LOOP
        EXECUTE format('ALTER TABLE %I ENABLE ROW LEVEL SECURITY', t);
        EXECUTE format('CREATE POLICY tenant_isolation ON %I '
                       'USING (app_rls_bypass() OR tenant_id = app_current_tenant()) '
                       'WITH CHECK (app_rls_bypass() OR tenant_id = app_current_tenant())', t);
    END LOOP;
END
$rls$;
