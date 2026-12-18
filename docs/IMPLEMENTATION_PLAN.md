# Plano de Implementação

Execução incremental por fases (ver `MASTER_SPEC.md` §17). Uma fase só inicia após os critérios de aceite da anterior **e autorização explícita**.

| Fase | Nome | Status |
| --- | --- | --- |
| 0 | Fundação | CONCLUÍDO |
| 1 | Identidade, tenant e acesso | CONCLUÍDO |
| 2 | Cadastros e catálogo | CONCLUÍDO |
| 3 | Estoque e compras | CONCLUÍDO |
| 4 | Caixa e PDV | CONCLUÍDO |
| 5 | Comandas e cozinha | CONCLUÍDO |
| 6 | Delivery e WhatsApp | CONCLUÍDA (sem testes, por autorização) |
| 7 | Clientes e financeiro | CONCLUÍDA |
| 8 | Dashboard e relatórios | CONCLUÍDA |
| 9 | Administração SaaS | CONCLUÍDA |
| 10 | Diferenciais | CONCLUÍDA |
| 11 | Fiscal e lançamento | CONCLUÍDA |
| 12 | Melhorias operacionais multissegmento | EM ANDAMENTO |

---

## Fase 0 — Fundação

**Critério de aceite:** ambiente sobe completamente via Docker Compose, frontend acessível, API funcionando, Swagger acessível e migrations executadas.

| # | Subtarefa | Status | Evidência |
| --- | --- | --- | --- |
| 0.1 | Análise do ambiente | CONCLUÍDO | Toolchain local em `~/.local/sl-smart-tools` (JDK 21, Node 22, Maven Wrapper); Docker Desktop |
| 0.2 | Estrutura do repositório | CONCLUÍDO | Estrutura da §4 da especificação |
| 0.3 | Backend Spring Boot | CONCLUÍDO | `sl-smart-api` (Spring Boot 3.5, Java 21, package by feature) |
| 0.4 | Frontend React | CONCLUÍDO | `sl-smart-web` (React 18, Vite, TS strict) |
| 0.5 | PostgreSQL, Redis e Docker | CONCLUÍDO | `docker-compose.yml` com 5 serviços e healthchecks |
| 0.6 | Flyway | CONCLUÍDO | `V1__baseline_extensions.sql`; `ddl-auto=validate` |
| 0.7 | Tratamento global de erros | CONCLUÍDO | RFC 7807 em `GlobalExceptionHandler` + handlers de segurança |
| 0.8 | Swagger | CONCLUÍDO | `/swagger-ui.html`, `/v3/api-docs`, esquema bearer |
| 0.9 | Segurança base | CONCLUÍDO | Resource server JWT HS256, stateless, CORS, headers |
| 0.10 | Axios e refresh token | CONCLUÍDO | `apiClient` com refresh single-flight e normalização `ApiError` |
| 0.11 | Design System inicial | CONCLUÍDO | Tokens, tema claro/escuro, componentes compartilhados |
| 0.12 | Layouts e rotas | CONCLUÍDO | Sidebar, topbar, mobile nav, Ctrl/Cmd+K, rotas com error boundary |
| 0.13 | Logs, Actuator, health | CONCLUÍDO | ECS JSON (hml/prod), traceId/requestId, probes, Prometheus |
| 0.14 | Testes e builds | CONCLUÍDO | Backend 48 testes / Frontend 48 testes; builds sem avisos |
| 0.15 | Inicialização completa | CONCLUÍDO | `scripts/start.sh` com 5 contêineres saudáveis |
| 0.16 | Backup e restauração | CONCLUÍDO | `scripts/verify-backup.sh` (restauração isolada e comparação) |
| 0.17 | CI | CONCLUÍDO | `.github/workflows/ci.yml` (ainda não executado no GitHub: repositório sem remoto) |
| 0.18 | Documentação | CONCLUÍDO | `docs/*`, `README.md`, `AGENTS.md` |

### Itens da Fase 0 entregues como estrutura e concluídos nas fases seguintes

- Login, guards de rota, seletor de loja e emissão de tokens: **Fase 1** (o cliente HTTP e o store de sessão já estão prontos).
- Upload de imagens e seletores de produto, cliente e loja: **Fases 1, 2 e 7**, quando existirem as APIs reais que os alimentam. Criá-los antes produziria componentes apenas visuais.
- WebSocket/STOMP: **Fase 5**. O proxy `/ws/` já está configurado no Nginx.

---

## Fase 1 — Identidade, tenant e acesso

**Critério de aceite:** cadastrar empresas, lojas e usuários; validar permissões; impedir acesso cruzado.
**Decisões do responsável:** e-mail único na plataforma (D-017), isolamento em três camadas com RLS (D-018), empresas cadastradas pelo administrador da plataforma (D-019).

| # | Subtarefa | Status | Evidência |
| --- | --- | --- | --- |
| 1.1 | Migrations e usuário de banco da aplicação | CONCLUÍDO | `V2__identity_tenancy_audit.sql`, `afterMigrate.sql`, `RlsSafetyCheck`; aplicada no ambiente local |
| 1.2 | Contexto de tenant e loja | CONCLUÍDO | `TenantContext`, `TenantAwareDataSource`, `AccessContextFilter`, `CrossTenantGuard` |
| 1.3 | Login, refresh, logout, troca de senha | CONCLUÍDO | `AuthService`, `RefreshTokenService` (rotação por família, reutilização), Argon2, bloqueio |
| 1.4 | RBAC e permissões individuais | CONCLUÍDO | 8 papéis, 16 permissões, `GRANT`/`REVOKE` por usuário, `@PreAuthorize` |
| 1.5 | Empresa, lojas e usuários | CONCLUÍDO | `CompanyController`, `StoreController`, `UserController`, `AccessCatalogController` |
| 1.6 | Área da plataforma e administrador inicial | CONCLUÍDO | `PlatformTenantController` (cadastro atômico), `PlatformAdminBootstrap` |
| 1.7 | Auditoria base | CONCLUÍDO | `audit_log` imutável para a aplicação, `GET /audit-logs`, eventos em transação própria para falhas |
| 1.8 | Testes de isolamento | CONCLUÍDO | `TenantIsolationIntegrationTest` (API, `X-Store-Id`, RLS de leitura e escrita, privilégios do usuário de banco) |
| 1.9 | Frontend: login, sessão, guards | CONCLUÍDO | `/login`, `/change-password`, `RequireAuth` (renovação ao recarregar), `RequireAccess`, troca de senha obrigatória |
| 1.10 | Frontend: menus por permissão, seletor de loja, menu do usuário | CONCLUÍDO | `nav-items.ts` com regras de acesso, `StoreSwitcher`, `UserMenu` |
| 1.11 | Frontend: telas de gestão | CONCLUÍDO | Empresa, Lojas, Usuários, Auditoria, Plataforma/Empresas |
| 1.12 | Testes e builds | CONCLUÍDO | Backend 120 testes (cobertura de linhas 95,6%); Frontend 92 testes; lint, typecheck e build sem avisos |
| 1.13 | Verificação do ambiente | CONCLUÍDO | `start.sh` com 5 serviços saudáveis; ciclo de sessão via Nginx; `verify-backup.sh` com 13 tabelas |
| 1.14 | Documentação | CONCLUÍDO | `API.md`, `DATABASE.md`, `BUSINESS_RULES.md`, `DECISIONS.md` (D-017 a D-023), `README.md` |

### Itens da especificação tratados em outras fases

- Limite de desconto e PIN de operações rápidas por usuário: **Fase 4** (PDV), onde são usados.
- Horário de acesso por usuário: **Fase 9**, junto às políticas de conta (não pedido no escopo da Fase 1).
- Horário de funcionamento: **Fase 6**. Configurações operacionais da loja (`store_settings`): **Fases 4 e 6**. Logo da loja: **Fase 2** (D-022, D-025).
- Autocadastro de empresas e planos: **Fase 9**.

---

## Fase 2 — Cadastros e catálogo

**Critério de aceite:** produtos reais cadastrados, editados, consultados e utilizados com persistência e validações.
**Decisões do responsável:** catálogo da empresa com preço/disponibilidade por loja (D-024); imagens em S3-compatível e logo da loja agora (D-025); importação/exportação CSV e XLSX só de produtos (D-026). Leitura de código de barras por câmera fica para as Fases 4 e 10.

| # | Subtarefa | Status | Evidência |
| --- | --- | --- | --- |
| 2.1 | Migration V3 e permissões | CONCLUÍDO | `V3__catalog_pricing.sql`: categorias, produtos, variações, códigos de barras, imagens, adicionais, combos, receitas, preços/disponibilidade por loja, promoções; `CATALOG_VIEW`, `CATALOG_MANAGE`, `PRICES_MANAGE`; coluna de logo em `store` |
| 2.2 | Categorias (dois níveis) | CONCLUÍDO | `CategoryService`/`CategoryController`; nome único por nível; exclusão bloqueada se houver filhos, produtos ou promoções |
| 2.3 | Produtos, variações, códigos e receitas | CONCLUÍDO | agregado `Product` com ≥1 variação; GTIN (EAN-8/13, UPC-A, GTIN-14); custo da receita e margem; lock otimista (`version` + `markUpdated` em alteração só de filhos) |
| 2.4 | Adicionais e combos | CONCLUÍDO | grupos reutilizáveis; combos por variação/quantidade; edição só pela tela (fora da planilha) |
| 2.5 | Imagens e logo | CONCLUÍDO | SeaweedFS S3 no Compose; JPEG/PNG/WebP até 5 MB; reprocessamento sem EXIF/GPS (1600 px + miniatura 400 px); até 8 imagens por produto; logo da loja `POST`/`DELETE /stores/{id}/logo` |
| 2.6 | Preços por loja e promoções | CONCLUÍDO | preço próprio por variação e disponibilidade por produto; promoções não se acumulam (menor preço no fuso da loja); happy hour com dias e janela de horário |
| 2.7 | Importação e exportação | CONCLUÍDO | CSV UTF-8 e XLSX; modelo para download; validação de todas as linhas antes de gravar; casa produto pelo nome e variação por código/nome; variações ausentes são preservadas |
| 2.8 | Frontend do catálogo | CONCLUÍDO | `/catalogo/produtos`, `/categorias`, `/adicionais`, `/precos`, `/promocoes`; seletor de variações; upload de imagens; importação; logo no cadastro da loja; i18n pt-BR |
| 2.9 | Testes e builds | CONCLUÍDO | Backend 156 testes (cobertura de linhas 90,9%; serviços ≥ 70%); Frontend 100 testes / 22 arquivos; lint, typecheck e build sem avisos |
| 2.10 | Verificação do ambiente | CONCLUÍDO | `start.sh` com 6 serviços saudáveis (postgres, redis, storage, api, web, nginx); health, status, Swagger e OpenAPI via Nginx; `verify-backup.sh` com 29 tabelas |
| 2.11 | Documentação | CONCLUÍDO | `API.md`, `DATABASE.md`, `BUSINESS_RULES.md`, `DECISIONS.md` (D-024 a D-026), `README.md`, `ARCHITECTURE.md` |

### Itens da especificação tratados em outras fases

- `store_hours` e demais `store_settings` (taxa, pedido mínimo, tempo de preparo): **Fases 4 e 6**.
- Leitura de código de barras por câmera: **Fases 4 e 10** (na Fase 2 a entrada é digitada, com validação GTIN).
- Cardápio público e delivery que consomem o catálogo: **Fase 6**.

---

## Fase 3 — Estoque e compras

**Critério de aceite:** movimentações consistentes, saldos corretos, isolamento entre lojas.
**Decisões:** ledger único com lock pessimista (D-027); permissões `INVENTORY_VIEW`/`INVENTORY_ADJUST` reutilizadas (D-028); XML/ABC/reposição adiados (D-029); lotes opcionais com FIFO (D-030); transferência origem → trânsito → recebimento (D-031); pedido de compra e custo médio ponderado (D-032).

| # | Subtarefa | Status | Evidência |
| --- | --- | --- | --- |
| 3.1 | Migration V4 | CONCLUÍDO | `V4__stock_purchasing.sql`: saldos, lotes, movimentações imutáveis, transferências, inventário, fornecedores, pedidos; RLS; `afterMigrate.sql` revoga `UPDATE`/`DELETE` em `stock_movement` |
| 3.2 | Ledger, saldos e movimentações | CONCLUÍDO | `StockLedger` com `SELECT … FOR UPDATE`; motivos manuais; recusa de `SALE` e de saldo negativo; custo médio ponderado |
| 3.3 | Transferências e inventário | CONCLUÍDO | `TRANSFER_OUT` na criação, `IN_TRANSIT`, `TRANSFER_IN` no recebimento; inventário `DRAFT` → `APPLIED` com `COUNT_IN`/`COUNT_OUT` |
| 3.4 | Fornecedores e pedidos de compra | CONCLUÍDO | fornecedor da empresa; pedido da loja; `DRAFT`/`SENT`/`PARTIALLY_RECEIVED`/`RECEIVED`/`CANCELLED`; recebimento gera `PURCHASE` |
| 3.5 | Lotes, validade e alertas | CONCLUÍDO | lote opcional; FIFO na saída; alertas de mínimo e de validade (7 dias no fuso da loja) |
| 3.6 | Frontend | CONCLUÍDO | `/estoque` (saldos, movimentações, transferências, inventário), `/estoque/fornecedores`, `/estoque/compras`; i18n pt-BR; nav-items |
| 3.7 | Testes e builds | CONCLUÍDO | Backend 181 testes (cobertura de linhas 91,8%; serviços ≥ 70%); Frontend 103 testes / 25 arquivos; lint, typecheck e build sem avisos |
| 3.8 | Verificação do ambiente | CONCLUÍDO | `start.sh` com 6 serviços saudáveis; health, status, Swagger e OpenAPI via Nginx (20 rotas de estoque/compras); `verify-backup.sh` com 39 tabelas |
| 3.9 | Documentação | CONCLUÍDO | `API.md`, `DATABASE.md`, `BUSINESS_RULES.md`, `DECISIONS.md` (D-027 a D-032), `README.md`, `ARCHITECTURE.md` |

### Itens da especificação tratados em outras fases

- Motivo `SALE` e baixa automática de receita na venda: **Fase 4**.
- Reserva de estoque no delivery: **Fase 6**.
- Curva ABC e sugestão de reposição: **Fase 10**.
- Importação de XML de NF-e: **Fase 11**.

---

## Fase 4 — Caixa e PDV

**Critério de aceite:** ciclo completo de venda de balcão.
**Decisões:** PIX pendente até o operador (D-033); fiado/cliente na Fase 7 (D-034); financeiro atômico = gaveteiro (D-035); preço recalculado no servidor (D-036); PIN e limite de desconto no usuário (D-037); `SALE`/`SALE_RETURN` com receita/combo (D-038); idempotência por tenant (D-039); um caixa aberto por operador, com exceção administrativa, e fechamento cego (D-040). A experiência do balcão (D-107) pagina o catálogo, lança código exato, filtra favoritos já carregados, pede adicional obrigatório, destaca o total e imprime o cupom. Preço, estoque, pagamento e idempotência continuam no servidor.

| # | Subtarefa | Status | Evidência |
| --- | --- | --- | --- |
| 4.1 | Migration V5 | CONCLUÍDO | `V5__cash_pos.sql`: terminais, sessões, movimentos imutáveis, formas, vendas, pagamentos, idempotência, favoritos; PIN e desconto em `app_user`; `SALE_RETURN`; RLS; `afterMigrate.sql` revoga `UPDATE`/`DELETE` em `cash_movement` e `payment_transaction` |
| 4.2 | Terminais, abertura, sangria, suprimento, fechamento cego | CONCLUÍDO | `CashRegisterService`, `CashSessionService`; esperado omitido enquanto `OPEN`; reabertura `OWNER`/`MANAGER` |
| 4.3 | Formas de pagamento e PDV | CONCLUÍDO | seed CASH/PIX/DEBIT/CREDIT/MEAL_VOUCHER; venda direta, suspensa, mista, PIX, cancelamento auditado, baixa de receita/combo |
| 4.4 | Idempotência e concorrência | CONCLUÍDO | `Idempotency-Key` em venda e pagamento; replay; último item não vende duas vezes |
| 4.5 | Frontend | CONCLUÍDO | `/pdv` (grade + carrinho, atalhos F2/F4/F6/F8/F10/ESC, misto, suspensa, comprovante) e `/caixa` (turno, terminais, formas, histórico/reabertura); PIN e desconto no cadastro de usuário |
| 4.6 | Testes e builds | CONCLUÍDO | Backend 201 testes (cobertura de linhas 91,0%; serviços ≥ 70%); Frontend 105 testes / 27 arquivos; lint, typecheck e build sem avisos |
| 4.7 | Verificação do ambiente | CONCLUÍDO | `start.sh` com 6 serviços saudáveis; health, status, Swagger e OpenAPI via Nginx (24 rotas de caixa/PDV); `verify-backup.sh` com 50 tabelas |
| 4.8 | Documentação | CONCLUÍDO | `API.md`, `DATABASE.md`, `BUSINESS_RULES.md`, `DECISIONS.md` (D-033 a D-040), `README.md`, `ARCHITECTURE.md` |

### Itens da especificação tratados em outras fases

- Fiado, crédito interno e cadastro de cliente: **Fase 7** (D-034).
- Contas a receber/pagar e DRE: **Fase 7**.
- Comandas, mesas e cozinha: **Fase 5**.
- Delivery e PSP de PIX: **Fase 6**.

---

## Fase 5 — Comandas e cozinha

**Critério de aceite:** abrir mesa, lançar prato e bebida, enviar só o prato, marcar pronto e fechar a conta.
**Decisões:** preço travado no lançamento (D-041); estoque só no fechamento (D-042); garçom fecha em qualquer caixa aberto da loja (D-043); ticket só com `sendToKitchen` no envio explícito (D-044); STOMP com JWT no CONNECT (D-045); estações semeadas na primeira consulta (D-046); QR gerado, cardápio público na Fase 10 (D-047); `DELIVERY` reservado (D-048); mapa por `posX`/`posY` sem @dnd-kit (D-049).

| # | Subtarefa | Status | Evidência |
| --- | --- | --- | --- |
| 5.1 | Migration V6 | CONCLUÍDO | `V6__dining_kitchen.sql`: mesas, comandas, itens/adicionais, estações, tickets; `sale.tab_id`; unique de comanda aberta por mesa e `qr_token`; RLS |
| 5.2 | Mesas e comandas | CONCLUÍDO | `DiningTableService`, `TabService`; tipos TABLE/STANDALONE/NOMINAL/QR_CODE/ID_CARD; lançamento, envio seletivo, pré-conta, transferência, união, divisão, cancelamento, fechamento total/parcial |
| 5.3 | KDS e estações | CONCLUÍDO | estações Cozinha/Churrasqueira/Pizzaria/Bar/Drinks; tickets NEW→PREPARING→READY→DELIVERED; atraso e alerta pós-envio |
| 5.4 | Tempo real | CONCLUÍDO | STOMP `/ws/stomp`, tópicos `/topic/store.{id}.kitchen\|floor`; JWT no CONNECT; HTTP `/ws/**` público; interceptor autentica subscribe |
| 5.5 | Frontend | CONCLUÍDO | `/comandas` mapa + comanda (lançar, enviar, pré-conta, fechar, separar, transferir, cancelar); `/cozinha` KDS com filtro de estação, polling 5 s e WebSocket; atalho mobile |
| 5.6 | Testes e builds | CONCLUÍDO | Backend 210 testes (cobertura de linhas 90,9%; serviços ≥ 70%); Frontend 108 testes / 30 arquivos; lint, typecheck e build sem avisos |
| 5.7 | Verificação do ambiente | CONCLUÍDO | `start.sh` com 6 serviços saudáveis; health, status, Swagger e OpenAPI via Nginx (27 rotas de mesas/comandas/KDS); `verify-backup.sh` com 57 tabelas |
| 5.8 | Documentação | CONCLUÍDO | `API.md`, `DATABASE.md`, `BUSINESS_RULES.md`, `DECISIONS.md` (D-041 a D-049), `README.md`, `ARCHITECTURE.md` |

### Itens da especificação tratados em outras fases

- Tipo `DELIVERY` e fluxo de delivery: **Fase 6** (D-048, D-050).
- PSP de PIX: **Fase 6** manteve confirmação do operador (D-055); webhook de provedor permanece nas Fases 9/11.
- Cliente, fiado e crédito: **Fase 7**.
- Cardápio QR público e leitura de QR por câmera: **Fase 10** (D-047). O cardápio por slug `/loja/{slug}` entra na Fase 6 (D-052).
- Arrastar mesas com @dnd-kit: não adotado; posições absolutas bastam (D-049). Kanban da Fase 6 também sem @dnd-kit (D-053).
- Offline: **Fase 10**.
- Fiscal: **Fase 11**.

---

## Fase 6 — Delivery e WhatsApp

**Critério de aceite:** fluxo completo do pedido até a entrega.
**Decisões:** comanda DELIVERY só pelo checkout (D-050); reserva/baixa configurável (D-051); cardápio público por slug (D-052); Kanban sem @dnd-kit (D-053); WhatsApp nunca bloqueia (D-054); PIX no delivery confirma no faturamento (D-055); entrega exige caixa aberto (D-056); horário 10–22 na primeira consulta (D-057).

| # | Subtarefa | Status | Evidência |
| --- | --- | --- | --- |
| 6.1 | Migration V7 | CONCLUÍDO | `V7__delivery_whatsapp.sql`: horas, settings, zona, entregador, cupom, pedido/itens, histórico, templates, fila, integração; motivos `RESERVE`/`RELEASE`; RLS |
| 6.2 | Checkout público e comanda DELIVERY | CONCLUÍDO | `/api/v1/public/stores/{slug}` (cardápio, quote, checkout idempotente, tracking); `TabService.openDelivery` |
| 6.3 | Reserva de estoque e Kanban | CONCLUÍDO | reserva no checkout; liberação na recusa/cancelamento; baixa no aceite ou na entrega; aceite gera tickets KDS; faturamento na entrega |
| 6.4 | WhatsApp | CONCLUÍDO | `WhatsAppGateway` Meta/Evolution/Z-API + fallback wa.me; fila `notification_log` com retry; falha nunca impede o pedido |
| 6.5 | Frontend | CONCLUÍDO | `/loja/{slug}`, `/loja/{slug}/pedido/{code}`, `/delivery` (Kanban + alerta sonoro), `/delivery/config` |
| 6.6 | Testes e builds | NÃO EXECUTADO | autorização explícita para não escrever nem rodar testes nesta fase |
| 6.7 | Documentação | CONCLUÍDO | `API.md`, `DATABASE.md`, `BUSINESS_RULES.md`, `DECISIONS.md` (D-050 a D-057), `README.md`, `ARCHITECTURE.md` |

### Itens da especificação tratados em outras fases

- Cliente, endereços salvos e fidelidade no checkout: **Fase 7** (cadastro e seletor no PDV; checkout público da loja continua sem conta).
- Webhook de PSP PIX: **Fases 9/11**.
- Cardápio QR de mesa e leitura por câmera: **Fase 10** (D-047).
- Avaliação persistida: **Fase 8**. Campanhas com consentimento: **Fase 7**.

---

## Fase 7 — Clientes e financeiro

**Critério de aceite:** operações financeiras vinculadas às vendas e movimentações.
**Decisões:** cliente da empresa (D-058); fiado = `STORE_CREDIT` (D-059); 1 ponto/R$ (D-060); AR/AP automáticos (D-061); DRE e fluxo calculados (D-062); campanha só com consentimento (D-063).

| # | Subtarefa | Status | Evidência |
| --- | --- | --- | --- |
| 7.1 | Migration V8 | CONCLUÍDO | `V8__customers_finance.sql`: clientes, fidelidade, fiado, categorias, centros, AR/AP, comissão, campanha; `STORE_CREDIT`; RLS |
| 7.2 | Clientes, fidelidade e fiado | CONCLUÍDO | `/api/v1/customers`; ledger de pontos e crédito; limite de fiado; seletor no PDV |
| 7.3 | Contas, DRE e fluxo | CONCLUÍDO | venda no fiado → AR; recebimento de compra → AP; baixa/recorrência/conciliação; `/finance/cash-flow` e `/finance/dre` |
| 7.4 | Campanhas LGPD | CONCLUÍDO | `/api/v1/campaigns/{id}/send` recusa sem `marketing_consent` (RN-LGPD-01) |
| 7.5 | Frontend | CONCLUÍDO | `/clientes`, `/financeiro`, seletor de cliente no PDV |
| 7.6 | Testes e builds | CONCLUÍDO | Backend 223 testes (serviços da Fase 7: customers 84%, finance 90%, todos ≥ 70%); Frontend 110 testes / 32 arquivos; lint, typecheck e build sem avisos. `./mvnw verify` ainda falha no JaCoCo da Fase 6 (delivery/WhatsApp), autorizada sem testes |
| 7.7 | Documentação | CONCLUÍDO | D-058 a D-063; API, DATABASE, BUSINESS_RULES, ARCHITECTURE |

### Itens da especificação tratados em outras fases

- Disparo real de e-mail/WhatsApp da campanha: **Fase 8/6** (aqui só o registro do destinatário).
- Dashboard gerencial com estes números: **Fase 8**.
- Taxas de operadora automáticas via PSP: **Fases 9/11**.

---

## Fase 8 — Dashboard e relatórios

**Critério de aceite:** dados reais, filtros corretos, consolidação respeitando permissões.
**Decisões:** dashboard e relatórios são consultas (D-064); exportação CSV/XLSX/PDF (D-065); avaliação persistida por venda (D-066).

| # | Subtarefa | Status | Evidência |
| --- | --- | --- | --- |
| 8.1 | Migration V9 | CONCLUÍDO | `V9__dashboard_reports.sql`: `sale_review` imutável, RLS, `app_record_tenant` SALE_REVIEW |
| 8.2 | Dashboard | CONCLUÍDO | `GET /api/v1/dashboard`: vendas, produtos, estoque, financeiro, operação e equipe; `allStores` como no financeiro |
| 8.3 | Relatórios e exportação | CONCLUÍDO | `GET /api/v1/reports` e `/reports/export` (csv/xlsx/pdf) para SALES, PRODUCTS, STOCK, CASH, FINANCE, DELIVERY, COMMISSIONS, AUDIT |
| 8.4 | Avaliação | CONCLUÍDO | `POST/GET /api/v1/reviews` em venda concluída, uma por venda |
| 8.5 | Frontend | CONCLUÍDO | `/dashboard`, `/relatorios`; i18n; nav-items; `REPORTS_VIEW` |
| 8.6 | Testes e documentação | CONCLUÍDO | `ReportsDashboardIntegrationTest` + serviços de reports 91,6% linha; backend 235 testes; frontend 113 testes |

### Itens da especificação tratados em outras fases

- Gráficos Recharts: não adicionados; o dashboard usa cartões e listas (D-064). A ordem de leitura foi reorganizada depois, sem indicador novo (D-106).
- Disparo real de campanha: permanece pendente (Fase 6/futura).

---

## Fase 9 — Administração SaaS

**Critério de aceite:** administrar empresas e planos independentemente dos tenants.
**Decisões:** planos no catálogo da plataforma (D-067); trial Basic 14 dias no onboard (D-068); limites de loja/usuário (D-069); gateway manual (D-070); inadimplência suspende o tenant (D-071); UI em `/plataforma` (D-072).

| # | Subtarefa | Status | Evidência |
| --- | --- | --- | --- |
| 9.1 | Migration V10 | CONCLUÍDO | `plan`, `subscription`, `subscription_payment`; seed Basic/Pro/Enterprise; trial nas empresas existentes |
| 9.2 | Planos, trial e limites | CONCLUÍDO | cadastro de planos; trial no onboard; `UsageLimitService` em loja e usuário |
| 9.3 | Cobrança e MRR | CONCLUÍDO | `BillingGateway` + `ManualBillingGateway`; pagamento, inadimplência, reativação, `GET /platform/metrics` |
| 9.4 | Frontend | CONCLUÍDO | `/plataforma/planos` (planos, assinaturas, MRR) |
| 9.5 | Testes e documentação | CONCLUÍDO | `BillingSaaSIntegrationTest` + billing.service 96,5% linha; backend 235 testes; frontend 113 testes |

### Itens da especificação tratados em outras fases

- Integração real de PSP/webhook: **Fases 9/11** (aqui só o gateway manual).
- Horário de acesso por usuário: permanece para política de conta futura.
- App separado `/super-admin`: não criado; a área continua em `/plataforma` (D-072).

### Complemento de interface (autorizado em 2026-11-03, D-116)

Painel em `/plataforma`, ficha somente leitura da empresa e operação de planos e assinaturas com os endpoints já existentes. Sem migration, sem provedor de pagamento e sem cancelamento de assinatura.

### Complemento da ficha (autorizado em 2026-11-03, D-117)

Ficha com lojas, usuários, uso e histórico administrativo; edição do cadastro sem mudar o CNPJ; auditoria da plataforma; alta e baixa de administradores. Sem migration, sem provedor de pagamento e sem administração de usuários de outras empresas.

---

## Fase 10 — Diferenciais

**Critério de aceite:** PWA, venda offline com sincronização sem duplicidade, QR da mesa, painel de TV, quiosque, leitura por câmera, reposição, upsell e assistente com consultas pré-definidas.
**Decisões:** fila Dexie + `POST /offline/sales` (D-073); `dining_table.qr_token` e cardápio público (D-074); `/tv` e `/quiosque` (D-075); insights calculados (D-076); assistente só com chaves pré-definidas (D-077); alertas via STOMP + Notification API (D-078); `html5-qrcode` (D-079); PWA com manifest + service worker (D-080). Happy hour e promoções já existem na Fase 2.

| # | Subtarefa | Status | Evidência |
| --- | --- | --- | --- |
| 10.1 | Migration V11 | CONCLUÍDO | `dining_table.qr_token` único; `tab.opened_by` nulo para pedido do cliente |
| 10.2 | Offline | CONCLUÍDO | `GET /offline/snapshot`, `POST /offline/sales` (dinheiro/vale/fiado; `Idempotency-Key`); fila Dexie no PDV |
| 10.3 | QR da mesa | CONCLUÍDO | `GET/POST /api/v1/public/tables/{token}`; tela `/mesa/:token` |
| 10.4 | Insights e assistente | CONCLUÍDO | reposição, upsell, consultas `SALES_TODAY`/`LOW_STOCK`/`OPEN_TABS`/`OPEN_DELIVERIES`/`TOP_PRODUCTS`/`DRE` |
| 10.5 | Frontend | CONCLUÍDO | PWA, scanner, `/tv`, `/quiosque`, `/assistente`, `/estoque/reposicao`, fila offline no PDV |
| 10.6 | Testes e documentação | CONCLUÍDO | `ExperienceOfflineIntegrationTest` + serviços da fase; frontend 119 testes; build sem avisos |

### Itens da especificação tratados em outras fases

- Happy hour e promoções: **Fase 2**.
- FCM/VAPID: não adotados; alertas usam STOMP + Notification API (D-078).
- Fiscal: **Fase 11**.

---

## Fase 11 — Fiscal e lançamento

**Critério de aceite:** pronto para homologação comercial, com limitações de integrações externas documentadas.
**Decisões:** `FiscalProvider` com mock só em dev/test (D-081); adaptadores NFC-e/SAT/NF-e recusam emissão até homologação (D-082); emissão só de venda concluída e `valid=false` quando `mock=true` (D-083); exportação e anonimização LGPD (D-084); revisão de segurança e checklist de produção (D-085). Importação de XML de NF-e de compra permanece fora deste corte.

| # | Subtarefa | Status | Evidência |
| --- | --- | --- | --- |
| 11.1 | Migration V12 | CONCLUÍDO | `fiscal_document` com RLS, XML/PDF, cancelamento e inutilização; `app_record_tenant` FISCAL_DOCUMENT |
| 11.2 | FiscalProvider | CONCLUÍDO | mock (dev/test), `none` (produção), stubs `nfce`/`sat`/`nfe` |
| 11.3 | API fiscal | CONCLUÍDO | emissão, consulta, PDF, cancelamento, inutilização; `FINANCE_VIEW`/`FINANCE_MANAGE` |
| 11.4 | LGPD | CONCLUÍDO | `GET /customers/{id}/export`, `POST /customers/{id}/anonymize` |
| 11.5 | Frontend | CONCLUÍDO | `/fiscal`; exportar/anonimizar em `/clientes` |
| 11.6 | Segurança, carga e restauração | CONCLUÍDO | `SECURITY_REVIEW.md`, `PRODUCTION_CHECKLIST.md`; smoke 40/40 no health da API; `verify-backup.sh` (81 tabelas) |
| 11.7 | Testes e documentação | CONCLUÍDO | `FiscalLgpdIntegrationTest` + `FiscalServiceTest`/`MockFiscalProviderTest`; frontend 121 testes; lint/typecheck/build sem avisos |

### Itens da especificação tratados em outras fases / pendências de homologação

- Emissão real NFC-e/SAT/NF-e: exige credencial, certificado e homologação SEFAZ (D-082).
- Importação de XML de NF-e de compra: permanece futura.
- Webhook de PSP: gateway manual da Fase 9.

---

## Fase 12 — Melhorias operacionais multissegmento

**Escopo:** `prompts/fase-12-melhorias.md` (subfases 12.1 a 12.11, com as decisões do responsável marcadas como [DECIDIDO]).
**Linha de base (2026-12-15):** `./mvnw verify` tinha 62 falhas em 304 testes, quase todas `429` do rate limit fixo. Corrigido em D-119; agora são 309 testes, todos passando.

| # | Subtarefa | Status | Evidência |
| --- | --- | --- | --- |
| 12.0 | Linha de base dos testes | CONCLUÍDO | D-119: rate limit configurável, testes alinhados a D-102/D-112, correção do `500` em `/stock/alerts` |
| 12.1 | Comanda mais rápida | CONCLUÍDO | D-120: `GET /pos/categories` (`PosServiceTest`, `CashPosIntegrationTest`); `ProductTile`, `CategoryFilter`, `AddonDialog` em PDV, comanda e quiosque; comanda com foto, categoria, complementos e observação; backend 311 testes, frontend 198 testes, lint/typecheck/build sem avisos |
| 12.2 | Cliente vinculado à comanda | CONCLUÍDO | D-121: V20 `tab.customer_id`; `PUT /tabs/{id}/customer`, `customerId` na abertura, cliente da comanda no fechamento; `POST /customers/quick` com validação de CPF e telefone (`BrazilianDocumentsTest`, `CustomerServiceTest`, `TabServiceTest`, `DiningKitchenIntegrationTest`: garçom cadastra, vincula, fecha e a venda gera pontos); `CustomerLinkPicker` no salão e na comanda; backend 339 testes, frontend 201 testes |
| 12.3 | Estações do KDS por produto | CONCLUÍDO | D-122: V21 `kitchen_station_code` em categoria e produto; `KitchenRoutingQuery` e ticket por estação em `openTickets` (`KitchenRoutingQueryTest`, `KitchenTicketServiceTest`, `KitchenStationServiceTest`, `CategoryServiceTest`, `DiningKitchenIntegrationTest`: prato só na Cozinha, drink só no Bar, "Todas" com os dois); tela `/cozinha/estacoes`; estação na categoria e no produto; filtro do KDS lembrado por aparelho e filtro no painel de TV; backend 349 testes, frontend 209 testes |
| 12.4 | Voltar etapa no delivery | CONCLUÍDO | D-123: `POST /delivery/orders/{id}/step-back` com motivo; `DeliveryStatus.previousStep()` e `DeliveryOrder.stepBack` (sai do despacho limpando entregador e `dispatchedAt`); histórico e auditoria `DELIVERY_ORDER_STEPPED_BACK`, sem WhatsApp. `DeliveryOrderStepBackTest` (3 retornos, 5 bloqueios, motivo obrigatório, sem tocar cozinha/estoque/venda/fidelidade) e `delivery-page.test` (diálogo com motivo); backend 359 testes, frontend 210 testes |
| 12.5 | Taxa de serviço (10% do garçom) | CONCLUÍDO | D-124: V22; configuração por loja (`/dining/service-fee`), isenção em categoria e produto, percentual gravado na comanda, remoção/reativação com motivo e auditoria, `sale.service_fee_amount` e `waiter_id`, caixa (`serviceFeeTotal`), DRE (`serviceFees`) e relatório `SERVICE_FEES` por garçom; fidelidade e comissão sem a taxa. `ServiceFeeIntegrationTest` (R$ 100 com R$ 20 isentos → R$ 8; sem motivo → 400; motivo na auditoria; venda, caixa, DRE e relatório), `TabServiceTest`, `ServiceFeeSettingsServiceTest`, `ServiceFeeEligibilityQueryTest`, `CustomerFinanceServiceTest`; frontend: pré-conta, cupom, remoção com motivo, configuração e isenção. Backend 368 testes, frontend 214 testes |
| 12.6 | Mesa com várias comandas | CONCLUÍDO | D-125: V23 (sem unicidade de comanda aberta por mesa; FK com `store_id`); estado da mesa derivado das comandas; abrir comanda em mesa ocupada; mapa com quantidade e total; pré-conta e fechamento da mesa inteira (`/dining-tables/{id}/tabs`, `/check`, `/close`, uma venda por comanda); mover itens entre comandas; separar fica na mesma mesa; transferir para mesa ocupada; QR por nome do cliente, sem expor comandas. `TableMultipleTabsIntegrationTest` (duas comandas, fecha uma, fecha a mesa com a restante; 4 aberturas simultâneas; QR por nome), `TableBillingServiceTest`, `TabServiceTest`; frontend: diálogo da mesa, fechar mesa, nova comanda na mesa, mover itens, QR com nome obrigatório. Backend 377 testes, frontend 216 testes |
| 12.7 | Estoque por composição | CONCLUÍDO | D-126: V24; unidade na ficha técnica com conversão (g/kg, ml/l, dz/un), embalagem de compra na variação e no pedido (recebimento converte quantidade e custo), `uCom` da NF-e, insumo no adicional, baixa somando todos os caminhos (correção do combo com insumo repetido), regra de falta por loja (`/stock/settings`, `stockWarnings`), atalhos "Sem X", Cardápio/Insumos e "Novo insumo". `StockCompositionIntegrationTest` (dose de 50 ml baixa 0,05 L; 2 cx de 12 a R$ 60 → 24 un a R$ 5,00; hambúrguer com bacon extra baixa ficha + bacon, cancela e devolve; WARN negativo com aviso; BLOCK recusa), `StockLedgerTest`, `CatalogPosQueryTest`, `UnitConversionTest`; frontend: unidade na ficha, embalagem, insumo do adicional, compra em embalagem, regras de estoque, aviso pós-venda, "Sem X" |
| 12.8 | Fornecedor do produto e reposição | CONCLUÍDO | D-127: V25 `variant_supplier`; `/stock/variants/{id}/suppliers`; último custo e vínculo no recebimento; reposição com fornecedor preferido; `POST /purchase-orders/replenishment` (rascunho por fornecedor, caixas inteiras, sem duplicar item em pedido aberto); correção da busca de fornecedores sem texto. `ReplenishmentIntegrationTest`, `VariantSupplierServiceTest`, `InsightServiceTest`; frontend: fornecedor na reposição, gerar pedidos, diálogo de fornecedores da variação. Pendente de decisão do usuário: estoque máximo, dias de cobertura, envio ao fornecedor por WhatsApp |
| 12.9 | Resumo do fechamento do dia no WhatsApp | CONCLUÍDO | D-128: V26; `/api/v1/daily-summary` (destinatários com consentimento, prévia, enviar agora, envios); envio automático idempotente ao fechar o último caixa; modelos financeiro/estoque/operação; correção dos ouvintes pós-commit do WhatsApp (delivery). `DailySummaryIntegrationTest`, `DailySummaryComposerTest`, `AfterCommitScopeTest`; frontend `/resumo-do-dia`. Pendente: teste de ponta a ponta do aviso de delivery |
| 12.10 | Link do modo totem | CONCLUÍDO | D-129 (atualiza D-075): V27 `kiosk_device` (só o SHA-256 do token) e tipo de comanda `KIOSK`; `/api/v1/kiosk/devices` (gerar, listar, revogar; auditoria) e `/api/v1/public/kiosk/{token}` (cardápio e pedido, sem login, sob o rate limit público); pedido vira comanda `KIOSK` enviada à cozinha por estação e paga no caixa. `KioskDeviceIntegrationTest`; frontend `/totens` e `/totem/:token` |
| 12.11 | Nota fiscal real | BLOQUEADO | Depende do usuário: emissor (Focus NFe, PlugNotas, NFE.io ou outro), ambiente de homologação e credenciais (fora do repositório), certificado A1 e CSC por loja, regime tributário. Nada foi codificado; o `FiscalProvider` segue com o mock em dev/test e NFC-e/SAT/NF-e recusam emissão (D-082) |


### Pendência conhecida — cobertura JaCoCo (autorizada em 2026-12-15)

O `verify` passa nos testes, mas falha no `jacoco:check` (≥ 70% de linhas por classe de `service`). A dívida é anterior à Fase 12: Fase 6 entregue sem testes e ondas 2 a 4 (D-101, D-102). O responsável autorizou seguir com a Fase 12 e manter a pendência registrada, sem reduzir o limite.

| Classe | Cobertura de linhas |
| --- | --- |
| `delivery.service.DeliveryOrderService` (+ `PricedCart`) | 13% (0%) |
| `delivery.service.DeliverySettingsService` | 34% |
| `whatsapp.service.NotificationService` | 21% |
| `whatsapp.service.DeliveryNotifyEvent` | 0% |
| `whatsapp.service.ConfiguredWhatsAppGateway` | 38% |
| `whatsapp.service.NotificationDispatchService` | 40% |
| `billing.service.BillingWebhookService` | 44% |
| `tenant.service.WebhookAuthenticator` (+ `Kind`) | 23% (0%) |
| `experience.service.PushDispatchService` | 12% |
| `marketplace.service.MarketplaceIngestService` | 16% |
| `inventory.service.PurchaseXmlImportService` | 42% |
| `inventory.service.SupplierService.SupplierName` | 0% |
| `reports.service.ReportService` | 56% |

Toda classe de serviço criada ou alterada na Fase 12 deve atingir 70% por conta própria.

### Pendência conhecida — testes instáveis da área da plataforma

`platform-dashboard-page.test.tsx` e `platform-tenants-page.test.tsx` falham de vez em quando na suíte completa e passam isoladamente. Não é tempo esgotado (a espera global já é de 10 s): o `findBy` encontra o elemento e um novo render o remove do DOM antes da asserção. Investigar o render duplicado das telas da plataforma; não alterar as asserções para esconder o problema. Na validação da 12.5 falharam em 2 de 2 rodadas completas (1 ou 2 testes por rodada) e passaram 11/11 isolados: a frequência está aumentando.
