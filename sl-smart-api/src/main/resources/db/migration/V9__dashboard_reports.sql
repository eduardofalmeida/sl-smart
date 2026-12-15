-- Fase 8: avaliação persistida das vendas. Dashboard e relatórios são consultas (D-064).

CREATE TABLE sale_review (
    id          uuid PRIMARY KEY,
    tenant_id   uuid        NOT NULL,
    store_id    uuid        NOT NULL,
    sale_id     uuid        NOT NULL,
    rating      smallint    NOT NULL,
    comment     varchar(500),
    created_at  timestamptz NOT NULL,
    created_by  uuid,
    CONSTRAINT ux_sale_review_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT ux_sale_review_sale UNIQUE (tenant_id, sale_id),
    CONSTRAINT fk_sale_review_sale FOREIGN KEY (sale_id, tenant_id) REFERENCES sale (id, tenant_id),
    CONSTRAINT fk_sale_review_store FOREIGN KEY (store_id, tenant_id) REFERENCES store (id, tenant_id),
    CONSTRAINT ck_sale_review_rating CHECK (rating BETWEEN 1 AND 5)
);
CREATE INDEX ix_sale_review_store ON sale_review (tenant_id, store_id, created_at DESC);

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
    END
$$;

ALTER TABLE sale_review ENABLE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON sale_review
    USING (app_rls_bypass() OR tenant_id = app_current_tenant())
    WITH CHECK (app_rls_bypass() OR tenant_id = app_current_tenant());
