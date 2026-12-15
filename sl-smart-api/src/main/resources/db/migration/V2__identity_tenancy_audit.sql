-- =====================================================================
-- Fase 1 — Identidade, tenants, lojas, acesso e auditoria.
-- Isolamento: tenant_id em toda tabela de negócio + Row Level Security.
-- O contexto (tenant atual / modo sistema) é definido pela aplicação em
-- cada conexão via set_config('app.tenant_id') e set_config('app.rls_bypass').
-- =====================================================================

CREATE FUNCTION app_current_tenant() RETURNS uuid
    LANGUAGE sql STABLE
AS $$ SELECT nullif(current_setting('app.tenant_id', true), '')::uuid $$;

CREATE FUNCTION app_rls_bypass() RETURNS boolean
    LANGUAGE sql STABLE
AS $$ SELECT coalesce(current_setting('app.rls_bypass', true), '') = 'on' $$;

-- ---------------------------------------------------------------------
-- Empresas (tenants)
-- ---------------------------------------------------------------------
CREATE TABLE tenant (
    id                  uuid PRIMARY KEY,
    legal_name          varchar(160) NOT NULL,
    trade_name          varchar(120) NOT NULL,
    document            varchar(14)  NOT NULL,
    email               varchar(254),
    phone               varchar(20),
    address_street      varchar(160),
    address_number      varchar(20),
    address_complement  varchar(80),
    address_district    varchar(80),
    address_city        varchar(80),
    address_state       varchar(2),
    address_zip_code    varchar(8),
    timezone            varchar(64)  NOT NULL,
    locale              varchar(10)  NOT NULL,
    currency            varchar(3)      NOT NULL,
    status              varchar(20)  NOT NULL,
    created_at          timestamptz  NOT NULL,
    updated_at          timestamptz  NOT NULL,
    created_by          uuid,
    updated_by          uuid,
    version             bigint       NOT NULL DEFAULT 0,
    CONSTRAINT ck_tenant_status CHECK (status IN ('ACTIVE', 'SUSPENDED')),
    CONSTRAINT ck_tenant_document CHECK (document ~ '^[0-9A-Z]{12}[0-9]{2}$'),
    CONSTRAINT ck_tenant_currency CHECK (currency ~ '^[A-Z]{3}$'),
    CONSTRAINT ck_tenant_address_state CHECK (address_state IS NULL OR address_state ~ '^[A-Z]{2}$'),
    CONSTRAINT ck_tenant_address_zip CHECK (address_zip_code IS NULL OR address_zip_code ~ '^[0-9]{8}$')
);
CREATE UNIQUE INDEX ux_tenant_document ON tenant (document);
CREATE INDEX ix_tenant_trade_name_trgm ON tenant USING gin (lower(trade_name) gin_trgm_ops);

-- ---------------------------------------------------------------------
-- Lojas
-- ---------------------------------------------------------------------
CREATE TABLE store (
    id                  uuid PRIMARY KEY,
    tenant_id           uuid         NOT NULL REFERENCES tenant (id),
    name                varchar(120) NOT NULL,
    slug                varchar(60)  NOT NULL,
    type                varchar(20)  NOT NULL,
    document            varchar(14),
    email               varchar(254),
    phone               varchar(20),
    whatsapp            varchar(20),
    address_street      varchar(160),
    address_number      varchar(20),
    address_complement  varchar(80),
    address_district    varchar(80),
    address_city        varchar(80),
    address_state       varchar(2),
    address_zip_code    varchar(8),
    timezone            varchar(64)  NOT NULL,
    primary_color       varchar(7),
    active              boolean      NOT NULL,
    created_at          timestamptz  NOT NULL,
    updated_at          timestamptz  NOT NULL,
    created_by          uuid,
    updated_by          uuid,
    version             bigint       NOT NULL DEFAULT 0,
    CONSTRAINT ux_store_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT ck_store_type CHECK (type IN ('ADEGA', 'BAR', 'RESTAURANTE', 'LANCHONETE', 'PIZZARIA', 'OUTRO')),
    CONSTRAINT ck_store_slug CHECK (slug ~ '^[a-z0-9]+(-[a-z0-9]+)*$'),
    CONSTRAINT ck_store_document CHECK (document IS NULL OR document ~ '^[0-9A-Z]{12}[0-9]{2}$'),
    CONSTRAINT ck_store_color CHECK (primary_color IS NULL OR primary_color ~ '^#[0-9a-f]{6}$'),
    CONSTRAINT ck_store_address_state CHECK (address_state IS NULL OR address_state ~ '^[A-Z]{2}$'),
    CONSTRAINT ck_store_address_zip CHECK (address_zip_code IS NULL OR address_zip_code ~ '^[0-9]{8}$')
);
CREATE UNIQUE INDEX ux_store_slug ON store (slug);
CREATE UNIQUE INDEX ux_store_tenant_name ON store (tenant_id, lower(name));
CREATE INDEX ix_store_tenant ON store (tenant_id);

-- ---------------------------------------------------------------------
-- Catálogo de papéis e permissões (global, mantido por migrations)
-- ---------------------------------------------------------------------
CREATE TABLE role (
    code        varchar(30)  PRIMARY KEY,
    name        varchar(60)  NOT NULL,
    description varchar(255) NOT NULL,
    sort_order  int          NOT NULL
);

CREATE TABLE permission (
    code        varchar(40)  PRIMARY KEY,
    module      varchar(30)  NOT NULL,
    name        varchar(80)  NOT NULL,
    description varchar(255) NOT NULL,
    sort_order  int          NOT NULL
);

CREATE TABLE role_permission (
    role_code       varchar(30) NOT NULL REFERENCES role (code),
    permission_code varchar(40) NOT NULL REFERENCES permission (code),
    PRIMARY KEY (role_code, permission_code)
);

INSERT INTO role (code, name, description, sort_order) VALUES
    ('OWNER',    'Proprietário', 'Acesso total à empresa, a todas as lojas e configurações.', 1),
    ('MANAGER',  'Gerente',      'Gestão operacional das lojas atribuídas.', 2),
    ('CASHIER',  'Caixa',        'Operação de PDV e caixa.', 3),
    ('WAITER',   'Garçom',       'Atendimento de mesas e comandas.', 4),
    ('KITCHEN',  'Cozinha',      'Painel de produção (KDS).', 5),
    ('STOCK',    'Estoquista',   'Consulta e movimentação de estoque.', 6),
    ('DELIVERY', 'Entregador',   'Entregas de pedidos delivery.', 7),
    ('FINANCE',  'Financeiro',   'Consulta financeira e relatórios.', 8);

INSERT INTO permission (code, module, name, description, sort_order) VALUES
    ('PDV_ACCESS',       'PDV',        'Acessar PDV',              'Realizar vendas no PDV.', 10),
    ('PDV_DISCOUNT',     'PDV',        'Conceder desconto',        'Aplicar descontos em vendas.', 11),
    ('PDV_CANCEL_ITEM',  'PDV',        'Cancelar item',            'Cancelar itens de vendas.', 12),
    ('TAB_MANAGE',       'COMANDAS',   'Gerenciar comandas',       'Abrir, lançar e fechar comandas e mesas.', 20),
    ('KITCHEN_VIEW',     'COZINHA',    'Visualizar cozinha',       'Acessar o painel de produção.', 30),
    ('INVENTORY_VIEW',   'ESTOQUE',    'Visualizar estoque',       'Consultar saldos e movimentações.', 40),
    ('INVENTORY_ADJUST', 'ESTOQUE',    'Ajustar estoque',          'Registrar ajustes, perdas e inventários.', 41),
    ('CASHIER_OPEN',     'CAIXA',      'Abrir e fechar caixa',     'Abrir e fechar turnos de caixa.', 50),
    ('CASHIER_WITHDRAW', 'CAIXA',      'Sangria e suprimento',     'Registrar sangrias e suprimentos.', 51),
    ('FINANCE_VIEW',     'FINANCEIRO', 'Visualizar financeiro',    'Consultar contas e fluxo de caixa.', 60),
    ('REPORTS_VIEW',     'RELATORIOS', 'Visualizar relatórios',    'Consultar relatórios e dashboard.', 70),
    ('DELIVERY_MANAGE',  'DELIVERY',   'Gerenciar delivery',       'Aceitar, recusar e despachar pedidos.', 80),
    ('USERS_MANAGE',     'ADMIN',      'Gerenciar usuários',       'Cadastrar usuários, papéis e permissões.', 90),
    ('STORES_MANAGE',    'ADMIN',      'Gerenciar lojas',          'Cadastrar e editar lojas.', 91),
    ('SETTINGS_MANAGE',  'ADMIN',      'Gerenciar configurações',  'Alterar dados da empresa e configurações.', 92),
    ('AUDIT_VIEW',       'ADMIN',      'Visualizar auditoria',     'Consultar a trilha de auditoria.', 93);

-- OWNER recebe todas as permissões
INSERT INTO role_permission (role_code, permission_code)
SELECT 'OWNER', code FROM permission;

INSERT INTO role_permission (role_code, permission_code) VALUES
    ('MANAGER', 'PDV_ACCESS'), ('MANAGER', 'PDV_DISCOUNT'), ('MANAGER', 'PDV_CANCEL_ITEM'),
    ('MANAGER', 'TAB_MANAGE'), ('MANAGER', 'KITCHEN_VIEW'), ('MANAGER', 'INVENTORY_VIEW'),
    ('MANAGER', 'INVENTORY_ADJUST'), ('MANAGER', 'CASHIER_OPEN'), ('MANAGER', 'CASHIER_WITHDRAW'),
    ('MANAGER', 'FINANCE_VIEW'), ('MANAGER', 'REPORTS_VIEW'), ('MANAGER', 'DELIVERY_MANAGE'),
    ('MANAGER', 'USERS_MANAGE'), ('MANAGER', 'AUDIT_VIEW'),
    ('CASHIER', 'PDV_ACCESS'), ('CASHIER', 'CASHIER_OPEN'), ('CASHIER', 'TAB_MANAGE'),
    ('WAITER', 'TAB_MANAGE'),
    ('KITCHEN', 'KITCHEN_VIEW'),
    ('STOCK', 'INVENTORY_VIEW'), ('STOCK', 'INVENTORY_ADJUST'),
    ('FINANCE', 'FINANCE_VIEW'), ('FINANCE', 'REPORTS_VIEW');

-- ---------------------------------------------------------------------
-- Usuários das empresas
-- ---------------------------------------------------------------------
CREATE TABLE app_user (
    id                    uuid PRIMARY KEY,
    tenant_id             uuid         NOT NULL REFERENCES tenant (id),
    email                 varchar(254) NOT NULL,
    full_name             varchar(120) NOT NULL,
    phone                 varchar(20),
    password_hash         varchar(255) NOT NULL,
    status                varchar(20)  NOT NULL,
    must_change_password  boolean      NOT NULL,
    failed_login_attempts int          NOT NULL DEFAULT 0,
    locked_until          timestamptz,
    last_login_at         timestamptz,
    password_changed_at   timestamptz  NOT NULL,
    created_at            timestamptz  NOT NULL,
    updated_at            timestamptz  NOT NULL,
    created_by            uuid,
    updated_by            uuid,
    version               bigint       NOT NULL DEFAULT 0,
    CONSTRAINT ux_app_user_id_tenant UNIQUE (id, tenant_id),
    CONSTRAINT ck_app_user_status CHECK (status IN ('ACTIVE', 'INACTIVE')),
    CONSTRAINT ck_app_user_email_lower CHECK (email = lower(email))
);
CREATE UNIQUE INDEX ux_app_user_email ON app_user (email);
CREATE INDEX ix_app_user_tenant ON app_user (tenant_id);
CREATE INDEX ix_app_user_name_trgm ON app_user USING gin (lower(full_name) gin_trgm_ops);

CREATE TABLE user_role (
    user_id   uuid        NOT NULL,
    tenant_id uuid        NOT NULL,
    role_code varchar(30) NOT NULL REFERENCES role (code),
    PRIMARY KEY (user_id, role_code),
    FOREIGN KEY (user_id, tenant_id) REFERENCES app_user (id, tenant_id) ON DELETE CASCADE
);
CREATE INDEX ix_user_role_tenant ON user_role (tenant_id, role_code);

CREATE TABLE user_permission (
    user_id         uuid        NOT NULL,
    tenant_id       uuid        NOT NULL,
    permission_code varchar(40) NOT NULL REFERENCES permission (code),
    effect          varchar(10) NOT NULL,
    PRIMARY KEY (user_id, permission_code),
    FOREIGN KEY (user_id, tenant_id) REFERENCES app_user (id, tenant_id) ON DELETE CASCADE,
    CONSTRAINT ck_user_permission_effect CHECK (effect IN ('GRANT', 'REVOKE'))
);
CREATE INDEX ix_user_permission_tenant ON user_permission (tenant_id);

CREATE TABLE user_store (
    user_id   uuid NOT NULL,
    tenant_id uuid NOT NULL,
    store_id  uuid NOT NULL,
    PRIMARY KEY (user_id, store_id),
    FOREIGN KEY (user_id, tenant_id) REFERENCES app_user (id, tenant_id) ON DELETE CASCADE,
    FOREIGN KEY (store_id, tenant_id) REFERENCES store (id, tenant_id)
);
CREATE INDEX ix_user_store_tenant ON user_store (tenant_id, store_id);

-- ---------------------------------------------------------------------
-- Administradores da plataforma (fora de qualquer tenant)
-- ---------------------------------------------------------------------
CREATE TABLE platform_admin (
    id                    uuid PRIMARY KEY,
    email                 varchar(254) NOT NULL,
    full_name             varchar(120) NOT NULL,
    password_hash         varchar(255) NOT NULL,
    active                boolean      NOT NULL,
    must_change_password  boolean      NOT NULL,
    failed_login_attempts int          NOT NULL DEFAULT 0,
    locked_until          timestamptz,
    last_login_at         timestamptz,
    password_changed_at   timestamptz  NOT NULL,
    created_at            timestamptz  NOT NULL,
    updated_at            timestamptz  NOT NULL,
    version               bigint       NOT NULL DEFAULT 0,
    CONSTRAINT ck_platform_admin_email_lower CHECK (email = lower(email))
);
CREATE UNIQUE INDEX ux_platform_admin_email ON platform_admin (email);

-- ---------------------------------------------------------------------
-- Refresh tokens (somente hash SHA-256; rotação por família)
-- ---------------------------------------------------------------------
CREATE TABLE refresh_token (
    id                uuid PRIMARY KEY,
    subject_type      varchar(20)  NOT NULL,
    subject_id        uuid         NOT NULL,
    tenant_id         uuid REFERENCES tenant (id),
    family_id         uuid         NOT NULL,
    token_hash        varchar(64)  NOT NULL,
    issued_at         timestamptz  NOT NULL,
    expires_at        timestamptz  NOT NULL,
    family_expires_at timestamptz  NOT NULL,
    revoked_at        timestamptz,
    revoked_reason    varchar(30),
    replaced_by       uuid,
    user_agent        varchar(255),
    ip_address        varchar(45),
    CONSTRAINT ck_refresh_token_subject CHECK (subject_type IN ('USER', 'PLATFORM_ADMIN')),
    CONSTRAINT ck_refresh_token_tenant CHECK ((subject_type = 'USER') = (tenant_id IS NOT NULL)),
    CONSTRAINT ck_refresh_token_hash CHECK (token_hash ~ '^[0-9a-f]{64}$')
);
CREATE UNIQUE INDEX ux_refresh_token_hash ON refresh_token (token_hash);
CREATE INDEX ix_refresh_token_family ON refresh_token (family_id);
CREATE INDEX ix_refresh_token_subject_active ON refresh_token (subject_type, subject_id) WHERE revoked_at IS NULL;

-- ---------------------------------------------------------------------
-- Auditoria (imutável)
-- ---------------------------------------------------------------------
CREATE TABLE audit_log (
    id          uuid PRIMARY KEY,
    tenant_id   uuid REFERENCES tenant (id),
    store_id    uuid,
    actor_type  varchar(20)  NOT NULL,
    actor_id    uuid,
    actor_email varchar(254),
    action      varchar(60)  NOT NULL,
    entity_type varchar(60),
    entity_id   varchar(64),
    old_value   jsonb,
    new_value   jsonb,
    reason      varchar(500),
    request_id  varchar(64),
    ip_address  varchar(45),
    created_at  timestamptz  NOT NULL,
    CONSTRAINT ck_audit_actor_type CHECK (actor_type IN ('USER', 'PLATFORM_ADMIN', 'ANONYMOUS', 'SYSTEM'))
);
CREATE INDEX ix_audit_log_tenant_created ON audit_log (tenant_id, created_at DESC);
CREATE INDEX ix_audit_log_tenant_action ON audit_log (tenant_id, action, created_at DESC);
CREATE INDEX ix_audit_log_entity ON audit_log (tenant_id, entity_type, entity_id);

CREATE FUNCTION audit_log_immutable() RETURNS trigger
    LANGUAGE plpgsql
AS $$
BEGIN
    RAISE EXCEPTION 'audit_log é imutável: % não permitido', TG_OP;
END
$$;

CREATE TRIGGER trg_audit_log_immutable
    BEFORE UPDATE OR DELETE ON audit_log
    FOR EACH ROW EXECUTE FUNCTION audit_log_immutable();

CREATE TRIGGER trg_audit_log_no_truncate
    BEFORE TRUNCATE ON audit_log
    FOR EACH STATEMENT EXECUTE FUNCTION audit_log_immutable();

-- ---------------------------------------------------------------------
-- Verificações de unicidade global. E-mail e slug são únicos em toda a
-- plataforma; estas funções (SECURITY DEFINER) respondem apenas sim/não,
-- sem expor dados de outros tenants e sem desabilitar o RLS na sessão.
-- ---------------------------------------------------------------------
CREATE FUNCTION app_email_in_use(p_email text, p_ignore_user uuid) RETURNS boolean
    LANGUAGE sql STABLE SECURITY DEFINER
    SET search_path = public, pg_temp
AS $$
    SELECT EXISTS (SELECT 1 FROM app_user WHERE email = lower(p_email)
                   AND (p_ignore_user IS NULL OR id <> p_ignore_user))
        OR EXISTS (SELECT 1 FROM platform_admin WHERE email = lower(p_email))
$$;

CREATE FUNCTION app_store_slug_in_use(p_slug text, p_ignore_store uuid) RETURNS boolean
    LANGUAGE sql STABLE SECURITY DEFINER
    SET search_path = public, pg_temp
AS $$
    SELECT EXISTS (SELECT 1 FROM store WHERE slug = p_slug
                   AND (p_ignore_store IS NULL OR id <> p_ignore_store))
$$;

-- Tenant dono de um registro, usado exclusivamente para auditar tentativas de
-- acesso entre tenants (a resposta ao cliente continua sendo 404).
CREATE FUNCTION app_record_tenant(p_entity text, p_id uuid) RETURNS uuid
    LANGUAGE sql STABLE SECURITY DEFINER
    SET search_path = public, pg_temp
AS $$
    SELECT CASE p_entity
        WHEN 'USER'  THEN (SELECT tenant_id FROM app_user WHERE id = p_id)
        WHEN 'STORE' THEN (SELECT tenant_id FROM store WHERE id = p_id)
    END
$$;

-- ---------------------------------------------------------------------
-- Row Level Security
-- ---------------------------------------------------------------------
ALTER TABLE tenant ENABLE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON tenant
    USING (app_rls_bypass() OR id = app_current_tenant())
    WITH CHECK (app_rls_bypass() OR id = app_current_tenant());

ALTER TABLE store ENABLE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON store
    USING (app_rls_bypass() OR tenant_id = app_current_tenant())
    WITH CHECK (app_rls_bypass() OR tenant_id = app_current_tenant());

ALTER TABLE app_user ENABLE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON app_user
    USING (app_rls_bypass() OR tenant_id = app_current_tenant())
    WITH CHECK (app_rls_bypass() OR tenant_id = app_current_tenant());

ALTER TABLE user_role ENABLE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON user_role
    USING (app_rls_bypass() OR tenant_id = app_current_tenant())
    WITH CHECK (app_rls_bypass() OR tenant_id = app_current_tenant());

ALTER TABLE user_permission ENABLE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON user_permission
    USING (app_rls_bypass() OR tenant_id = app_current_tenant())
    WITH CHECK (app_rls_bypass() OR tenant_id = app_current_tenant());

ALTER TABLE user_store ENABLE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON user_store
    USING (app_rls_bypass() OR tenant_id = app_current_tenant())
    WITH CHECK (app_rls_bypass() OR tenant_id = app_current_tenant());

ALTER TABLE platform_admin ENABLE ROW LEVEL SECURITY;
CREATE POLICY system_only ON platform_admin
    USING (app_rls_bypass())
    WITH CHECK (app_rls_bypass());

ALTER TABLE refresh_token ENABLE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation ON refresh_token
    USING (app_rls_bypass() OR tenant_id = app_current_tenant())
    WITH CHECK (app_rls_bypass() OR tenant_id = app_current_tenant());

ALTER TABLE audit_log ENABLE ROW LEVEL SECURITY;
CREATE POLICY tenant_read ON audit_log FOR SELECT
    USING (app_rls_bypass() OR tenant_id = app_current_tenant());
-- Inclusão: eventos do próprio tenant ou eventos de plataforma (sem tenant).
CREATE POLICY tenant_insert ON audit_log FOR INSERT
    WITH CHECK (app_rls_bypass() OR tenant_id IS NULL OR tenant_id = app_current_tenant());
