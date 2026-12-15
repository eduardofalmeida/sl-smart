-- =====================================================================
-- Fase 2 — Cadastros e catálogo.
-- Catálogo único por empresa (tenant); cada loja define preço próprio por
-- variação e disponibilidade por produto. Cada variação é um item vendável
-- (código, códigos de barras, preço e custo próprios). Todo produto tem ao
-- menos uma variação; produtos simples têm uma única variação sem nome.
-- =====================================================================

-- ---------------------------------------------------------------------
-- Permissões do catálogo
-- ---------------------------------------------------------------------
INSERT INTO permission (code, module, name, description, sort_order) VALUES
    ('CATALOG_VIEW',   'CATALOGO', 'Consultar catálogo',  'Consultar produtos, preços vigentes e promoções.', 5),
    ('CATALOG_MANAGE', 'CATALOGO', 'Gerenciar catálogo',  'Cadastrar categorias, produtos, adicionais, combos e receitas; importar e exportar.', 6),
    ('PRICES_MANAGE',  'CATALOGO', 'Gerenciar preços',    'Definir preços e disponibilidade por loja e promoções.', 7);

INSERT INTO role_permission (role_code, permission_code) VALUES
    ('OWNER', 'CATALOG_VIEW'), ('OWNER', 'CATALOG_MANAGE'), ('OWNER', 'PRICES_MANAGE'),
    ('MANAGER', 'CATALOG_VIEW'), ('MANAGER', 'CATALOG_MANAGE'), ('MANAGER', 'PRICES_MANAGE'),
    ('CASHIER', 'CATALOG_VIEW'),
    ('WAITER', 'CATALOG_VIEW'),
    ('STOCK', 'CATALOG_VIEW');

-- ---------------------------------------------------------------------
-- Logo da loja (objeto no armazenamento de arquivos)
-- ---------------------------------------------------------------------
ALTER TABLE store ADD COLUMN logo_media_id uuid;
ALTER TABLE store ADD COLUMN logo_format varchar(4);
ALTER TABLE store ADD CONSTRAINT ck_store_logo
    CHECK ((logo_media_id IS NULL) = (logo_format IS NULL) AND (logo_format IS NULL OR logo_format IN ('jpg', 'png')));

-- ---------------------------------------------------------------------
-- Categorias (dois níveis: categoria e subcategoria)
-- ---------------------------------------------------------------------
CREATE TABLE category (
    id          uuid PRIMARY KEY,
    tenant_id   uuid         NOT NULL REFERENCES tenant (id),
    parent_id   uuid,
    name        varchar(80)  NOT NULL,
    description varchar(255),
    sort_order  int          NOT NULL DEFAULT 0,
    active      boolean      NOT NULL,
    created_at  timestamptz  NOT NULL,
    updated_at  timestamptz  NOT NULL,
    created_by  uuid,
    updated_by  uuid,
    version     bigint       NOT NULL DEFAULT 0,
    CONSTRAINT ux_category_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT fk_category_parent FOREIGN KEY (parent_id, tenant_id) REFERENCES category (id, tenant_id),
    CONSTRAINT ck_category_not_self CHECK (parent_id IS NULL OR parent_id <> id)
);
CREATE UNIQUE INDEX ux_category_name
    ON category (tenant_id, coalesce(parent_id, '00000000-0000-0000-0000-000000000000'::uuid), lower(name));
CREATE INDEX ix_category_parent ON category (tenant_id, parent_id);

-- ---------------------------------------------------------------------
-- Grupos de adicionais (reutilizáveis entre produtos) e suas opções
-- ---------------------------------------------------------------------
CREATE TABLE product_addon_group (
    id          uuid PRIMARY KEY,
    tenant_id   uuid         NOT NULL REFERENCES tenant (id),
    name        varchar(80)  NOT NULL,
    description varchar(255),
    min_select  int          NOT NULL,
    max_select  int          NOT NULL,
    active      boolean      NOT NULL,
    created_at  timestamptz  NOT NULL,
    updated_at  timestamptz  NOT NULL,
    created_by  uuid,
    updated_by  uuid,
    version     bigint       NOT NULL DEFAULT 0,
    CONSTRAINT ux_addon_group_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT ck_addon_group_select CHECK (min_select >= 0 AND max_select >= 1 AND min_select <= max_select)
);
CREATE UNIQUE INDEX ux_addon_group_name ON product_addon_group (tenant_id, lower(name));

CREATE TABLE product_addon (
    id          uuid PRIMARY KEY,
    tenant_id   uuid          NOT NULL,
    group_id    uuid          NOT NULL,
    name        varchar(80)   NOT NULL,
    price       numeric(12,2) NOT NULL,
    active      boolean       NOT NULL,
    sort_order  int           NOT NULL,
    CONSTRAINT fk_addon_group FOREIGN KEY (group_id, tenant_id)
        REFERENCES product_addon_group (id, tenant_id) ON DELETE CASCADE,
    CONSTRAINT ck_addon_price CHECK (price >= 0)
);
CREATE UNIQUE INDEX ux_addon_name ON product_addon (group_id, lower(name));
CREATE INDEX ix_addon_tenant ON product_addon (tenant_id);

-- ---------------------------------------------------------------------
-- Produtos
-- ---------------------------------------------------------------------
CREATE TABLE product (
    id              uuid PRIMARY KEY,
    tenant_id       uuid          NOT NULL REFERENCES tenant (id),
    category_id     uuid          NOT NULL,
    name            varchar(120)  NOT NULL,
    description     varchar(1000),
    type            varchar(20)   NOT NULL,
    unit            varchar(5)    NOT NULL,
    sellable        boolean       NOT NULL,
    track_stock     boolean       NOT NULL,
    min_stock       numeric(14,3),
    age_restricted  boolean       NOT NULL,
    send_to_kitchen boolean       NOT NULL,
    ncm             varchar(8),
    cest            varchar(7),
    cfop            varchar(4),
    active          boolean       NOT NULL,
    created_at      timestamptz   NOT NULL,
    updated_at      timestamptz   NOT NULL,
    created_by      uuid,
    updated_by      uuid,
    version         bigint        NOT NULL DEFAULT 0,
    CONSTRAINT ux_product_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT fk_product_category FOREIGN KEY (category_id, tenant_id) REFERENCES category (id, tenant_id),
    CONSTRAINT ck_product_type CHECK (type IN ('STANDARD', 'COMBO')),
    CONSTRAINT ck_product_unit CHECK (unit IN ('UN', 'CX', 'PCT', 'DZ', 'KG', 'G', 'L', 'ML')),
    CONSTRAINT ck_product_min_stock CHECK (min_stock IS NULL OR (min_stock >= 0 AND track_stock)),
    CONSTRAINT ck_product_combo CHECK (type <> 'COMBO' OR (sellable AND NOT track_stock)),
    CONSTRAINT ck_product_ncm CHECK (ncm IS NULL OR ncm ~ '^[0-9]{8}$'),
    CONSTRAINT ck_product_cest CHECK (cest IS NULL OR cest ~ '^[0-9]{7}$'),
    CONSTRAINT ck_product_cfop CHECK (cfop IS NULL OR cfop ~ '^[1-7][0-9]{3}$')
);
CREATE UNIQUE INDEX ux_product_name ON product (tenant_id, lower(name));
CREATE INDEX ix_product_category ON product (tenant_id, category_id);
CREATE INDEX ix_product_name_trgm ON product USING gin (lower(name) gin_trgm_ops);

CREATE TABLE product_tag (
    tenant_id  uuid        NOT NULL,
    product_id uuid        NOT NULL,
    tag        varchar(30) NOT NULL,
    PRIMARY KEY (product_id, tag),
    CONSTRAINT fk_product_tag_product FOREIGN KEY (product_id, tenant_id)
        REFERENCES product (id, tenant_id) ON DELETE CASCADE,
    CONSTRAINT ck_product_tag CHECK (tag = lower(tag) AND length(tag) > 0)
);
CREATE INDEX ix_product_tag ON product_tag (tenant_id, tag);

-- Variações: o item efetivamente vendido (e, na Fase 3, estocado).
CREATE TABLE product_variant (
    id          uuid PRIMARY KEY,
    tenant_id   uuid          NOT NULL,
    product_id  uuid          NOT NULL,
    name        varchar(60),
    code        varchar(30),
    sale_price  numeric(12,2) NOT NULL,
    cost_price  numeric(14,4),
    active      boolean       NOT NULL,
    sort_order  int           NOT NULL,
    CONSTRAINT ux_variant_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT fk_variant_product FOREIGN KEY (product_id, tenant_id)
        REFERENCES product (id, tenant_id) ON DELETE CASCADE,
    CONSTRAINT ck_variant_sale_price CHECK (sale_price >= 0),
    CONSTRAINT ck_variant_cost_price CHECK (cost_price IS NULL OR cost_price >= 0),
    CONSTRAINT ck_variant_code CHECK (code IS NULL OR code ~ '^[A-Za-z0-9._/-]{1,30}$')
);
CREATE UNIQUE INDEX ux_variant_code ON product_variant (tenant_id, lower(code)) WHERE code IS NOT NULL;
CREATE UNIQUE INDEX ux_variant_name ON product_variant (product_id, lower(coalesce(name, '')));
CREATE INDEX ix_variant_product ON product_variant (tenant_id, product_id);

-- Códigos de barras GTIN (EAN-8, UPC-A, EAN-13, GTIN-14), únicos na empresa.
CREATE TABLE product_barcode (
    tenant_id  uuid        NOT NULL,
    variant_id uuid        NOT NULL,
    code       varchar(14) NOT NULL,
    PRIMARY KEY (tenant_id, code),
    CONSTRAINT fk_barcode_variant FOREIGN KEY (variant_id, tenant_id)
        REFERENCES product_variant (id, tenant_id) ON DELETE CASCADE,
    CONSTRAINT ck_barcode_code CHECK (code ~ '^([0-9]{8}|[0-9]{12,14})$')
);
CREATE INDEX ix_barcode_variant ON product_barcode (variant_id);

CREATE TABLE product_image (
    id          uuid PRIMARY KEY,
    tenant_id   uuid        NOT NULL,
    product_id  uuid        NOT NULL,
    media_id    uuid        NOT NULL,
    format      varchar(4)  NOT NULL,
    width       int         NOT NULL,
    height      int         NOT NULL,
    sort_order  int         NOT NULL,
    created_at  timestamptz NOT NULL,
    CONSTRAINT fk_image_product FOREIGN KEY (product_id, tenant_id)
        REFERENCES product (id, tenant_id) ON DELETE CASCADE,
    CONSTRAINT ck_image_format CHECK (format IN ('jpg', 'png')),
    CONSTRAINT ck_image_size CHECK (width > 0 AND height > 0)
);
CREATE UNIQUE INDEX ux_image_media ON product_image (media_id);
CREATE INDEX ix_image_product ON product_image (tenant_id, product_id);

CREATE TABLE product_addon_group_link (
    tenant_id  uuid NOT NULL,
    product_id uuid NOT NULL,
    group_id   uuid NOT NULL,
    sort_order int  NOT NULL,
    PRIMARY KEY (product_id, group_id),
    CONSTRAINT fk_addon_link_product FOREIGN KEY (product_id, tenant_id)
        REFERENCES product (id, tenant_id) ON DELETE CASCADE,
    CONSTRAINT fk_addon_link_group FOREIGN KEY (group_id, tenant_id)
        REFERENCES product_addon_group (id, tenant_id)
);
CREATE INDEX ix_addon_link_group ON product_addon_group_link (tenant_id, group_id);

-- Combos e kits: composição fixa de variações de outros produtos.
CREATE TABLE product_combo_item (
    id               uuid PRIMARY KEY,
    tenant_id        uuid          NOT NULL,
    combo_product_id uuid          NOT NULL,
    variant_id       uuid          NOT NULL,
    quantity         numeric(14,3) NOT NULL,
    sort_order       int           NOT NULL,
    CONSTRAINT fk_combo_product FOREIGN KEY (combo_product_id, tenant_id)
        REFERENCES product (id, tenant_id) ON DELETE CASCADE,
    CONSTRAINT fk_combo_variant FOREIGN KEY (variant_id, tenant_id) REFERENCES product_variant (id, tenant_id),
    CONSTRAINT ck_combo_quantity CHECK (quantity > 0)
);
CREATE UNIQUE INDEX ux_combo_item ON product_combo_item (combo_product_id, variant_id);
CREATE INDEX ix_combo_item_variant ON product_combo_item (tenant_id, variant_id);

-- Ficha técnica: ingredientes consumidos por unidade vendida da variação.
-- Quantidade na unidade de estoque do ingrediente. A baixa ocorre na venda (Fase 4).
CREATE TABLE recipe_item (
    id                    uuid PRIMARY KEY,
    tenant_id             uuid          NOT NULL,
    variant_id            uuid          NOT NULL,
    ingredient_variant_id uuid          NOT NULL,
    quantity              numeric(14,4) NOT NULL,
    sort_order            int           NOT NULL,
    CONSTRAINT fk_recipe_variant FOREIGN KEY (variant_id, tenant_id)
        REFERENCES product_variant (id, tenant_id) ON DELETE CASCADE,
    CONSTRAINT fk_recipe_ingredient FOREIGN KEY (ingredient_variant_id, tenant_id)
        REFERENCES product_variant (id, tenant_id),
    CONSTRAINT ck_recipe_quantity CHECK (quantity > 0),
    CONSTRAINT ck_recipe_not_self CHECK (variant_id <> ingredient_variant_id)
);
CREATE UNIQUE INDEX ux_recipe_item ON recipe_item (variant_id, ingredient_variant_id);
CREATE INDEX ix_recipe_ingredient ON recipe_item (tenant_id, ingredient_variant_id);

-- ---------------------------------------------------------------------
-- Preço e disponibilidade por loja
-- ---------------------------------------------------------------------
CREATE TABLE product_store_price (
    tenant_id  uuid          NOT NULL,
    store_id   uuid          NOT NULL,
    variant_id uuid          NOT NULL,
    sale_price numeric(12,2) NOT NULL,
    updated_at timestamptz   NOT NULL,
    updated_by uuid,
    PRIMARY KEY (store_id, variant_id),
    CONSTRAINT fk_store_price_store FOREIGN KEY (store_id, tenant_id) REFERENCES store (id, tenant_id),
    CONSTRAINT fk_store_price_variant FOREIGN KEY (variant_id, tenant_id)
        REFERENCES product_variant (id, tenant_id) ON DELETE CASCADE,
    CONSTRAINT ck_store_price CHECK (sale_price >= 0)
);
CREATE INDEX ix_store_price_variant ON product_store_price (tenant_id, variant_id);

CREATE TABLE product_store_availability (
    tenant_id  uuid        NOT NULL,
    store_id   uuid        NOT NULL,
    product_id uuid        NOT NULL,
    available  boolean     NOT NULL,
    updated_at timestamptz NOT NULL,
    updated_by uuid,
    PRIMARY KEY (store_id, product_id),
    CONSTRAINT fk_store_availability_store FOREIGN KEY (store_id, tenant_id) REFERENCES store (id, tenant_id),
    CONSTRAINT fk_store_availability_product FOREIGN KEY (product_id, tenant_id)
        REFERENCES product (id, tenant_id) ON DELETE CASCADE
);
CREATE INDEX ix_store_availability_product ON product_store_availability (tenant_id, product_id);

-- ---------------------------------------------------------------------
-- Promoções e happy hour
-- days_of_week: máscara de bits ISO (segunda = 1, terça = 2, ..., domingo = 64).
-- Janela de horário opcional; se end_time <= start_time, a janela atravessa a
-- meia-noite e o dia da semana considerado é o do início da janela.
-- Datas e horários são avaliados no fuso de cada loja.
-- ---------------------------------------------------------------------
CREATE TABLE price_rule (
    id             uuid PRIMARY KEY,
    tenant_id      uuid          NOT NULL REFERENCES tenant (id),
    name           varchar(80)   NOT NULL,
    description    varchar(255),
    discount_type  varchar(20)   NOT NULL,
    discount_value numeric(12,2) NOT NULL,
    start_date     date,
    end_date       date,
    days_of_week   smallint      NOT NULL,
    start_time     time,
    end_time       time,
    active         boolean       NOT NULL,
    created_at     timestamptz   NOT NULL,
    updated_at     timestamptz   NOT NULL,
    created_by     uuid,
    updated_by     uuid,
    version        bigint        NOT NULL DEFAULT 0,
    CONSTRAINT ux_price_rule_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT ck_price_rule_type CHECK (discount_type IN ('PERCENT', 'AMOUNT', 'FIXED_PRICE')),
    CONSTRAINT ck_price_rule_value CHECK (
        (discount_type = 'PERCENT' AND discount_value > 0 AND discount_value <= 100)
        OR (discount_type = 'AMOUNT' AND discount_value > 0)
        OR (discount_type = 'FIXED_PRICE' AND discount_value >= 0)),
    CONSTRAINT ck_price_rule_dates CHECK (start_date IS NULL OR end_date IS NULL OR end_date >= start_date),
    CONSTRAINT ck_price_rule_days CHECK (days_of_week BETWEEN 1 AND 127),
    CONSTRAINT ck_price_rule_times CHECK (
        (start_time IS NULL AND end_time IS NULL)
        OR (start_time IS NOT NULL AND end_time IS NOT NULL AND start_time <> end_time))
);
CREATE INDEX ix_price_rule_tenant_active ON price_rule (tenant_id, active);

-- Alvo: exatamente um entre produto, variação ou categoria (inclui subcategorias).
CREATE TABLE price_rule_target (
    id          uuid PRIMARY KEY,
    tenant_id   uuid NOT NULL,
    rule_id     uuid NOT NULL,
    product_id  uuid,
    variant_id  uuid,
    category_id uuid,
    CONSTRAINT fk_rule_target_rule FOREIGN KEY (rule_id, tenant_id)
        REFERENCES price_rule (id, tenant_id) ON DELETE CASCADE,
    CONSTRAINT fk_rule_target_product FOREIGN KEY (product_id, tenant_id)
        REFERENCES product (id, tenant_id) ON DELETE CASCADE,
    CONSTRAINT fk_rule_target_variant FOREIGN KEY (variant_id, tenant_id)
        REFERENCES product_variant (id, tenant_id) ON DELETE CASCADE,
    CONSTRAINT fk_rule_target_category FOREIGN KEY (category_id, tenant_id)
        REFERENCES category (id, tenant_id) ON DELETE CASCADE,
    CONSTRAINT ck_rule_target_one CHECK (num_nonnulls(product_id, variant_id, category_id) = 1)
);
CREATE UNIQUE INDEX ux_rule_target ON price_rule_target (rule_id, coalesce(product_id, variant_id, category_id));
CREATE INDEX ix_rule_target_tenant ON price_rule_target (tenant_id);

-- Lojas da promoção. Sem registros = todas as lojas da empresa.
CREATE TABLE price_rule_store (
    tenant_id uuid NOT NULL,
    rule_id   uuid NOT NULL,
    store_id  uuid NOT NULL,
    PRIMARY KEY (rule_id, store_id),
    CONSTRAINT fk_rule_store_rule FOREIGN KEY (rule_id, tenant_id)
        REFERENCES price_rule (id, tenant_id) ON DELETE CASCADE,
    CONSTRAINT fk_rule_store_store FOREIGN KEY (store_id, tenant_id) REFERENCES store (id, tenant_id)
);
CREATE INDEX ix_rule_store_tenant ON price_rule_store (tenant_id, store_id);

-- ---------------------------------------------------------------------
-- Auditoria de acesso entre tenants: novos tipos de registro
-- ---------------------------------------------------------------------
CREATE OR REPLACE FUNCTION app_record_tenant(p_entity text, p_id uuid) RETURNS uuid
    LANGUAGE sql STABLE SECURITY DEFINER
    SET search_path = public, pg_temp
AS $$
    SELECT CASE p_entity
        WHEN 'USER'        THEN (SELECT tenant_id FROM app_user WHERE id = p_id)
        WHEN 'STORE'       THEN (SELECT tenant_id FROM store WHERE id = p_id)
        WHEN 'CATEGORY'    THEN (SELECT tenant_id FROM category WHERE id = p_id)
        WHEN 'PRODUCT'     THEN (SELECT tenant_id FROM product WHERE id = p_id)
        WHEN 'VARIANT'     THEN (SELECT tenant_id FROM product_variant WHERE id = p_id)
        WHEN 'ADDON_GROUP' THEN (SELECT tenant_id FROM product_addon_group WHERE id = p_id)
        WHEN 'PRICE_RULE'  THEN (SELECT tenant_id FROM price_rule WHERE id = p_id)
    END
$$;

-- ---------------------------------------------------------------------
-- Row Level Security
-- ---------------------------------------------------------------------
DO $rls$
DECLARE
    t text;
BEGIN
    FOREACH t IN ARRAY ARRAY['category', 'product_addon_group', 'product_addon', 'product', 'product_tag',
                             'product_variant', 'product_barcode', 'product_image', 'product_addon_group_link',
                             'product_combo_item', 'recipe_item', 'product_store_price',
                             'product_store_availability', 'price_rule', 'price_rule_target', 'price_rule_store']
    LOOP
        EXECUTE format('ALTER TABLE %I ENABLE ROW LEVEL SECURITY', t);
        EXECUTE format('CREATE POLICY tenant_isolation ON %I '
                       'USING (app_rls_bypass() OR tenant_id = app_current_tenant()) '
                       'WITH CHECK (app_rls_bypass() OR tenant_id = app_current_tenant())', t);
    END LOOP;
END
$rls$;
