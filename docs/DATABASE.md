# Banco de Dados

PostgreSQL 16. Todas as alterações estruturais são feitas por **Flyway** (`sl-smart-api/src/main/resources/db/migration`). Hibernate roda com `ddl-auto=validate` em todos os ambientes.

## Convenções

| Item | Convenção |
| --- | --- |
| Identificadores | `uuid` (`gen_random_uuid()` do `pgcrypto`, ou gerado na aplicação) |
| Nomes | `snake_case`, tabelas no singular (`product`, `sale_item`) |
| Valores monetários | `NUMERIC(14,2)` ↔ `BigDecimal` (nunca `double`/`float`) |
| Quantidades | `NUMERIC(14,3)` ↔ `BigDecimal` |
| Datas/horas | `timestamptz` em UTC ↔ `Instant`/`OffsetDateTime`; fuso da loja aplicado na apresentação |
| Colunas comuns | `id`, `tenant_id`, `store_id` (quando aplicável), `created_at`, `updated_at`, `created_by`, `updated_by`, `deleted_at` (exclusão lógica) |
| Concorrência | coluna `version` (lock otimista) em agregados editáveis; `SELECT ... FOR UPDATE` em saldos de estoque/caixa |
| Unicidade | sempre composta com `tenant_id` (ex.: `UNIQUE (tenant_id, sku)`) |
| Busca textual | índices GIN `pg_trgm` sobre `unaccent(lower(...))` |
| Isolamento | `tenant_id NOT NULL` com FK em toda tabela de negócio; índices começando por `tenant_id`; RLS como camada adicional quando viável |

## Migrations

- Nome: `V<n>__<descricao_em_snake_case>.sql`. Migrations aplicadas **nunca** são editadas; correções exigem nova versão.
- Migrations destrutivas (drop/alter type/rename) exigem avaliação dos dados existentes e registro em `DECISIONS.md`.
- Dados de demonstração ficam em local exclusivo de desenvolvimento e nunca são executados em produção (a partir da Fase 1).

### Histórico

| Versão | Descrição |
| --- | --- |
| V1 | `baseline_extensions`: extensões `pgcrypto` (UUID), `pg_trgm` (busca por similaridade) e `unaccent` (busca sem acentos) |
| V2 | `identity_tenancy_audit`: `tenant`, `store`, `role`, `permission`, `role_permission` (catálogo semeado), `app_user`, `user_role`, `user_permission`, `user_store`, `platform_admin`, `refresh_token`, `audit_log`; funções e políticas de RLS |
| V3 | `catalog_pricing`: `category`, `product`, `product_tag`, `product_variant`, `product_barcode`, `product_image`, `product_addon_group`, `product_addon`, `product_addon_group_link`, `product_combo_item`, `recipe_item`, `product_store_price`, `product_store_availability`, `price_rule`, `price_rule_target`, `price_rule_store`; permissões `CATALOG_*`/`PRICES_MANAGE`; colunas `store.logo_media_id` e `store.logo_format` |
| V4 | `stock_purchasing`: `stock_balance`, `stock_lot`, `stock_movement` (imutável: sem `updated_at`/`version`; `REVOKE UPDATE/DELETE`), `stock_transfer` + `stock_transfer_item`, `stock_count` + `stock_count_item`, `supplier`, `purchase_order` + `purchase_order_item`; RLS; `app_record_tenant` para entidades de estoque/compras |
| V5 | `cash_pos`: `app_user.max_discount_percent` e `operation_pin_hash`; motivo `SALE_RETURN` no ledger; `cash_register`, `cash_session`, `cash_movement` (imutável), `payment_method`, `sale`, `sale_item`, `sale_item_addon`, `payment`, `payment_transaction` (imutável), `idempotency_key`, `pos_favorite`; RLS |
| V6 | `dining_kitchen`: `dining_table`, `tab`, `tab_item`, `tab_item_addon`, `kitchen_station`, `kitchen_ticket`, `kitchen_ticket_item`; `sale.tab_id`; unique de comanda aberta por mesa e `qr_token`; RLS; `app_record_tenant` para DINING_TABLE/TAB/KITCHEN_STATION/KITCHEN_TICKET |
| V7 | `delivery_whatsapp`: `store_hours`, `store_settings`, `delivery_zone`, `courier`, `coupon`, `delivery_order` + itens/adicionais, `delivery_status_history`, `whatsapp_template`, `notification_log`, `integration_config`; motivos `RESERVE`/`RELEASE`; RLS |
| V8 | `customers_finance`: `customer`, `customer_address`, `loyalty_account`, `loyalty_transaction`, `customer_credit`, `financial_category`, `cost_center`, `account_receivable`, `account_payable`, `commission`, `campaign`, `campaign_send`; `sale.customer_id`; `STORE_CREDIT`; `store_settings.commission_percent`; permissões `CUSTOMERS_MANAGE`/`FINANCE_MANAGE`; RLS |
| V9 | `dashboard_reports`: `sale_review` (nota 1–5, única por venda, imutável; `REVOKE UPDATE/DELETE`); RLS; `app_record_tenant` SALE_REVIEW |
| V10 | `billing_saas`: `plan` (catálogo da plataforma, sem `tenant_id`); `subscription` e `subscription_payment` com RLS; seed Basic/Pro/Enterprise; trial Basic 14 dias nas empresas existentes |
| V11 | `experience_offline_qr`: `dining_table.qr_token` (varchar 16, único, obrigatório); `tab.opened_by` passa a aceitar nulo (pedido do cliente da mesa) |
| V12 | `fiscal_document`: espécie NFCE/SAT/NFE, status ISSUED/CANCELLED/REJECTED/UNUSED, XML/PDF, `mock`; único ISSUED por venda+espécie; único número por loja/espécie/série; RLS; `app_record_tenant` FISCAL_DOCUMENT |
| V13 | `delivery_accepting_orders`: `store_settings.accepting_orders` (boolean, default true) — abre/fecha o cardápio além do horário |
| V14 | `delivery_checkout_payments`: `delivery_order.change_for`, `payment_amount`, `payment_kind_2`, `payment_amount_2` |
| V15 | `wave2_wave3_integrations`: `payment.external_ref`/`psp_provider`; `payment_transaction.confirmed_by`; `campaign_send.channel/status/notification_log_id`; `delivery_order.loyalty_points_redeemed`; `purchase_xml_import` + RLS |
| V16 | `wave4_platform_diff`: índice único `subscription_payment.reference`; `marketplace_order`; `push_subscription` + RLS |
| V17 | `security_hardening`: `app_store_allowed` e `app.store_scope`; `FORCE ROW LEVEL SECURITY`; segredos de webhook por empresa; `tracking_code` varchar(64); índices de telefone |
| V18 | `loyalty_program`: `tenant.loyalty_enabled` (default false) e `tenant.loyalty_reais_per_point` (1 a 1000, default 1) |
| V19 | `storefront_theme`: `store_settings.storefront_theme` (`LIGHT`/`DARK`, default `LIGHT`) |
| V20 | `tab_customer`: `tab.customer_id` opcional, FK composta `(customer_id, tenant_id)` para `customer`, índice parcial; telefone e CPF continuam só em `customer` (D-121) |
| V21 | `kitchen_station_routing`: `category.kitchen_station_code` e `product.kitchen_station_code` (varchar 20, maiúsculas, opcionais) — código da estação do KDS resolvido por loja no envio (D-122) |
| V22 | `service_fee`: `store.service_fee_enabled`/`service_fee_percent` (0–30; lojas existentes começam desligadas), `category`/`product.service_fee_exempt`, `tab.service_fee_percent` (gravado na abertura)/`service_fee_waived`/`service_fee_reason`, `tab_item.service_fee_exempt`, `sale.service_fee_amount` e `sale.waiter_id` (D-124) |
| V23 | `table_multiple_tabs`: remove `ux_tab_table_open` (a mesa passa a ter várias comandas abertas) e cria o índice comum `ix_tab_table_open`; `dining_table` ganha `UNIQUE (id, tenant_id, store_id)` e `fk_tab_table` passa a incluir `store_id`, para a comanda só apontar para mesa da mesma loja (D-125) |
| V24 | `stock_composition` (D-126): `recipe_item.input_unit`/`input_quantity` (unidade e quantidade digitadas; `quantity` segue na unidade do insumo); `product_variant.purchase_unit`/`purchase_factor` (embalagem de compra, os dois juntos, fator > 0); `purchase_order_item.purchase_unit`/`purchase_factor` (padrão 1; quantidade e custo do item na unidade do pedido); `product_addon.ingredient_variant_id` (FK com `tenant_id`) e `ingredient_quantity`; `store.stock_shortage_policy` (`WARN`/`BLOCK`/`IGNORE`, padrão `WARN`); `ck_stock_balance_qty` passa a exigir só `reserved_quantity >= 0` — o saldo pode ficar negativo quando a loja vende com insumo faltando |
| V25 | `variant_supplier` (D-127): vínculo variação ↔ fornecedor com `preferred` (índice único parcial: um preferido por variação), `supplier_code`, `last_cost` (custo da unidade de estoque no último recebimento) e `last_received_at`, `purchase_unit`/`purchase_factor` do fornecedor e `lead_time_days`; FKs com `tenant_id` para variação (cascata) e fornecedor; RLS `tenant_isolation` |
| V26 | Resumo do dia (D-128): `daily_summary_recipient` (nome, telefone único por loja, modelos `financial`/`stock`/`operations` com ao menos um, `active`, `consent_at`/`consent_by`) e `daily_summary_dispatch` (dia de operação, modelo, destinatário, telefone, `trigger_kind` AUTO/MANUAL, `notification_id`). Índice único parcial `ux_daily_summary_dispatch_auto` garante um envio automático por loja/dia/modelo/destinatário (`insert ... on conflict do nothing`). RLS nas duas |
| V27 | Totem (D-129): `kiosk_device` (loja, nome, `token_hash` SHA-256 único, `created_by`, `last_used_at`, `revoked_at`/`revoked_by` juntos ou nulos); RLS. `ck_tab_type` recriada com `KIOSK` |

Callback `db/callback/afterMigrate.sql` (executado após toda migração): cria/atualiza o usuário da aplicação e reaplica os privilégios. Por ser idempotente, também restaura os privilégios depois de uma restauração de backup feita com `--no-owner --no-privileges`.

## Usuários do banco e RLS (Fase 1)

| Usuário | Uso | Características |
| --- | --- | --- |
| `POSTGRES_USER` (dono do schema) | somente Flyway (`SLSMART_DB_MIGRATION_*`) | dono das tabelas |
| `POSTGRES_APP_USER` (`slsmart_app`) | datasource da aplicação | `NOSUPERUSER`, `NOBYPASSRLS`; DML só nas tabelas de negócio; `audit_log` somente `INSERT`/`SELECT`; catálogo `role`/`permission` somente leitura; sem acesso a `flyway_schema_history`. Senha com mínimo de 12 caracteres |

- A aplicação recusa iniciar se o usuário do datasource for superusuário, tiver `BYPASSRLS` ou for dono de tabela com RLS.
- Cada conexão recebe `app.tenant_id`, `app.rls_bypass` e `app.store_scope`. Vazio libera `app_store_allowed` (consultas que já trazem a loja). `*` agrega a empresa. Uma lista de UUIDs restringe o consolidado às lojas do usuário.
- O modo sistema (bypass) é restrito a operações sem tenant: login por e-mail global, renovação de sessão, bootstrap do administrador e área da plataforma.
- RLS é a terceira camada de isolamento. As outras duas são o `@TenantId` do Hibernate e as verificações explícitas nos serviços (ver D-018).

## Modelo de dados planejado

Ver `MASTER_SPEC.md` §10. As tabelas serão criadas na fase correspondente:

| Fase | Tabelas |
| --- | --- |
| 1 | **criadas na V2** (ver Histórico) |
| 2 | **criadas na V3** (ver Histórico). `store_settings` permanece para as Fases 4 e 6 (D-022, D-025) |
| 3 | **criadas na V4** (ver Histórico) |
| 4 | **criadas na V5** (ver Histórico). `pos_favorite` e `sale_item_addon` entram nesta fase; fiado/cliente permanecem na Fase 7 |
| 5 | **criadas na V6** (ver Histórico). Tipo `DELIVERY` existe no CHECK e passa a ser usado na Fase 6 (D-050) |
| 6 | **criadas na V7** (ver Histórico) |
| 7 | **criadas na V8** (ver Histórico). Campanhas e comissões entram nesta fase |
| 8 | **criadas na V9** (ver Histórico). Dashboard e relatórios não têm tabelas próprias além de `sale_review` |
| 9 | **criadas na V10** (ver Histórico). Sem `tenant_usage` persistido: limites são contados em `store` e `app_user` |
| 10 | **sem tabela nova** (V11 só altera `dining_table` e `tab`) |
| 11 | **criada na V12** (ver Histórico) |

## Backup e restauração

- Backups não carregam dono nem privilégios (`--no-owner --no-privileges`); ao subir a API sobre um banco restaurado, o callback `afterMigrate` recria o usuário da aplicação e os privilégios.
- `scripts/backup-db.sh`: `pg_dump` em formato custom, validado com `pg_restore --list`, com checksum SHA-256 em `backups/`.
- `scripts/restore-db.sh <arquivo>`: restaura por padrão em `<db>_restore`. Sobrescrever o banco principal exige `CONFIRM_OVERWRITE=sim`. O checksum é verificado antes.
- `scripts/verify-backup.sh`: teste de restauração completo. Faz backup, restaura em `slsmart_restore_check`, compara histórico do Flyway, extensões e contagem de linhas por tabela, e remove o banco de verificação. Deve ser executado periodicamente.
