-- =====================================================================
-- Executado após toda migração (idempotente; não versionado).
-- Garante o usuário de banco da aplicação com privilégios mínimos:
-- sem superusuário, sem BYPASSRLS e sem ser dono das tabelas, para que
-- as políticas de Row Level Security sejam sempre aplicadas.
-- A senha vem de configuração externa (placeholder), nunca do repositório.
-- =====================================================================

DO $do$
DECLARE
    v_app_user text := '${appDbUser}';
    -- O Flyway interpreta "$${" como placeholder escapado; o caractere inicial evita essa sequência.
    v_app_password text := substr($pw$x${appDbPassword}$pw$, 2);
BEGIN
    IF v_app_user = current_user THEN
        RAISE EXCEPTION 'O usuário da aplicação (%) não pode ser o mesmo usuário das migrations.', v_app_user;
    END IF;
    IF length(v_app_password) < 12 THEN
        RAISE EXCEPTION 'A senha do usuário da aplicação deve ter ao menos 12 caracteres.';
    END IF;

    IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = v_app_user) THEN
        EXECUTE format('CREATE ROLE %I LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION NOBYPASSRLS PASSWORD %L',
                       v_app_user, v_app_password);
    ELSE
        EXECUTE format('ALTER ROLE %I LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION NOBYPASSRLS PASSWORD %L',
                       v_app_user, v_app_password);
    END IF;

    EXECUTE format('GRANT CONNECT ON DATABASE %I TO %I', current_database(), v_app_user);
    EXECUTE format('GRANT USAGE ON SCHEMA public TO %I', v_app_user);
    EXECUTE format('GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA public TO %I', v_app_user);
    EXECUTE format('GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA public TO %I', v_app_user);

    -- Histórico do Flyway: inacessível à aplicação
    EXECUTE format('REVOKE ALL ON flyway_schema_history FROM %I', v_app_user);
    -- Catálogos mantidos exclusivamente por migrations
    EXECUTE format('REVOKE INSERT, UPDATE, DELETE ON role, permission, role_permission FROM %I', v_app_user);
    -- Auditoria: somente inclusão e leitura
    EXECUTE format('REVOKE UPDATE, DELETE, TRUNCATE ON audit_log FROM %I', v_app_user);
    -- Movimentações de estoque são imutáveis (correção = nova movimentação)
    IF to_regclass('public.stock_movement') IS NOT NULL THEN
        EXECUTE format('REVOKE UPDATE, DELETE, TRUNCATE ON stock_movement FROM %I', v_app_user);
    END IF;
    -- Movimentações de caixa e trilha de PIX são imutáveis
    IF to_regclass('public.cash_movement') IS NOT NULL THEN
        EXECUTE format('REVOKE UPDATE, DELETE, TRUNCATE ON cash_movement FROM %I', v_app_user);
    END IF;
    IF to_regclass('public.payment_transaction') IS NOT NULL THEN
        EXECUTE format('REVOKE UPDATE, DELETE, TRUNCATE ON payment_transaction FROM %I', v_app_user);
    END IF;
    IF to_regclass('public.sale_review') IS NOT NULL THEN
        EXECUTE format('REVOKE UPDATE, DELETE, TRUNCATE ON sale_review FROM %I', v_app_user);
    END IF;
END
$do$;
