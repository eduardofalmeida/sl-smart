# Arquitetura

## Visão geral

```text
                   ┌──────────────── Docker Compose (sl-smart) ────────────────┐
 navegador ──:8080─▶ nginx (borda)                                             │
                   │   /api/, /ws/, /swagger-ui, /v3/api-docs, /actuator/health │
                   │        └──────────▶ api (Spring Boot, :8080 interno)       │
                   │                       ├──▶ postgres:16  (Flyway)          │
                   │                       ├──▶ redis:7      (cache)           │
                   │                       └──▶ storage      (SeaweedFS S3)    │
                   │   demais rotas ──────▶ web (nginx-unprivileged, SPA)       │
                   └────────────────────────────────────────────────────────────┘
```

- Frontend e API saem **na mesma origem** pelo Nginx de borda: em produção não precisa de CORS, e o refresh token usa cookie `SameSite=Strict`.
- PostgreSQL e Redis publicam portas apenas em `127.0.0.1` (para desenvolvimento e backups).
- `/actuator/**` não é exposto pela borda, exceto os probes de health.
- WebSocket STOMP em `/ws/stomp` (proxy `/ws/` no Nginx). Autenticação no CONNECT; tópicos por loja para piso, KDS e delivery (D-045, D-053).

## Backend — `sl-smart-api`

Monólito modular, **package by feature**, raiz `com.slsmart`.

```text
com.slsmart
├── SlSmartApiApplication
├── shared/                  infraestrutura transversal (sem regra de negócio)
│   ├── config/              propriedades tipadas, Clock UTC, cache Redis, OpenAPI
│   ├── exception/           ErrorCode, exceções de domínio, ProblemDetail, handler global
│   ├── security/            JWT (chave, decoder, encoder), authorities, SecurityConfig, AccessContextFilter
│   ├── tenant/              TenantContext, TenantAwareDataSource, StoreContext, CrossTenantGuard, RlsSafetyCheck
│   ├── audit/               AuditEvent e ações auditáveis (publicação por evento)
│   └── web/                 RequestIdFilter, paginação
└── <módulo>/                system/ (Fase 0); identity/, tenant/, platform/, audit/ (Fase 1); catalog/, media/ (Fase 2); inventory/ (Fase 3); cash/, sales/ (Fase 4); dining/, kitchen/, realtime/ (Fase 5); delivery/, whatsapp/ (Fase 6); customers/, finance/ (Fase 7); reports/ (Fase 8); billing/ (Fase 9); offline/, experience/ (Fase 10); fiscal/ (Fase 11); kiosk/ (Fase 12, D-129)
    ├── controller/          HTTP: validação de entrada e delegação. Sem regra de negócio.
    ├── service/             regras de negócio e transações
    ├── repository/          Spring Data JPA
    ├── domain/              entidades JPA, enums, eventos de domínio
    ├── dto/                 records de entrada/saída (entidades nunca saem da API)
    └── mapper/              MapStruct (componentModel=spring, unmappedTargetPolicy=ERROR)
```

Regras de dependência:

- Módulos se comunicam por **interfaces de serviço** ou **eventos de domínio** (`ApplicationEventPublisher`, `@TransactionalEventListener`). Não acessam o repositório de outro módulo. O estoque consulta o catálogo só por `CatalogStockQuery`; o PDV e as comandas, por `CatalogPosQuery`. A comanda fecha via `SaleService.completeFromTab`; a cozinha lê número/mesa por `DiningQuery`. PIN e limite de desconto ficam em `sales.PosOperatorService`, usados também pelo caixa. Eventos de piso/KDS saem por `StoreRealtimeEvent` após o commit. Clientes e financeiro leem estatísticas de venda por `SalesCustomerQuery`; a venda e a compra chamam `CustomerFinanceService` na mesma transação. Dashboard e relatórios (Fase 8) agregam os repositórios já existentes, no mesmo espírito do DRE. Cobrança SaaS (`billing`) é da plataforma: `UsageLimitService` é chamado por loja e usuário na criação/reativação. Offline (`offline`) reutiliza `SaleService.create` com meios locais. Experiência (`experience`) calcula reposição/upsell e executa o catálogo fixo do assistente. Fiscal (`fiscal`) emite via `FiscalProvider` a partir de `Sale` concluída; o mock nunca marca `valid=true`. O resumo do dia (`whatsapp`, D-128) lê o painel por `DashboardService`, a reposição por `InsightService` e os caixas por `cash.CashDayQuery`, e reage ao `CashSessionClosedEvent` após o commit; ouvintes pós-commit usam `AfterCommitScope` e gravam em `REQUIRES_NEW`. O totem (`kiosk`, D-129) cria a comanda por `TabService.placeKioskOrder`.
- `shared` não depende de nenhum módulo de negócio.
- Sem dependências circulares.

### Pipeline de requisição

1. `RequestIdFilter` (maior precedência): aceita `X-Request-Id` válido (`^[A-Za-z0-9._-]{8,64}$`) ou gera UUID; grava no MDC e devolve no header.
2. Spring Security: resource server JWT (HS256, issuer validado), stateless, CORS por propriedade, headers `nosniff`, `X-Frame-Options: DENY`, `Referrer-Policy: no-referrer`.
3. `AccessContextFilter`: bloqueia tudo exceto `/auth/me`, `/auth/change-password` e `/auth/logout` enquanto houver troca de senha pendente; abre o escopo do tenant do token no `TenantContext`; valida `X-Store-Id` contra as lojas ativas do usuário. O checkout do delivery grava o cliente via `CustomerService` e dispara WhatsApp após o commit (D-093).
4. Cada conexão JDBC recebe o tenant (`app.tenant_id`) para o RLS (`TenantAwareDataSource`). O Hibernate preenche e filtra `tenant_id` por `@TenantId`.
5. Controller → Service (verificação explícita de propriedade e permissões) → Repository.
6. Erros: `GlobalExceptionHandler` + `ProblemDetailSecurityHandlers` produzem RFC 7807 com `code`, `timestamp`, `path`, `requestId`, `traceId` e `details`.

### Configuração por ambiente

| Profile | Uso | Particularidades |
| --- | --- | --- |
| `dev` | execução local | chave JWT efêmera permitida, CORS para Vite, health detalhado, sampling 100% |
| `test` | testes automatizados | Testcontainers (PostgreSQL 16 e Redis 7 reais) |
| `hml` | homologação | logs ECS JSON |
| `prod` | produção | logs ECS JSON, chave JWT obrigatória |

Não há profile padrão, e a aplicação falha ao subir sem variáveis obrigatórias (`SLSMART_DB_*`, `SLSMART_JWT_SECRET` fora do dev). Threads virtuais estão habilitadas.

### Observabilidade

- Logs: padrão com `traceId`/`spanId`/`requestId` em dev; **ECS JSON** em hml/prod.
- Tracing: Micrometer + Brave (traceId incluído no ProblemDetail).
- Actuator: `health` (probes liveness/readiness; readiness inclui `db` e `redis`), `info`, `metrics`, `prometheus` (apenas na rede interna).

### Cache

Redis via Spring Cache: serialização JSON com validador de tipos restrito a `com.slsmart.` e `java.`, prefixo `slsmart:`, TTL padrão de 10 min. Chaves de cache de dados de negócio devem incluir tenant e loja (a partir da Fase 1).

## Frontend — `sl-smart-web`

```text
src/
├── app/            providers, roteador, rotas lazy
├── components/
│   ├── ui/         primitivas do Design System (padrão shadcn sobre Radix)
│   ├── feedback/   empty state, confirmação
│   ├── data-table/ tabela paginada no servidor + filtros + cards no mobile
│   ├── layout/     app layout, sidebar, topbar, mobile nav, command palette
│   └── theme/      sincronização de tema
├── features/<feature>/  api, hooks, componentes e páginas por funcionalidade
├── lib/            api (axios, erros, refresh), query client, utilitários
├── navigation/     fonte única de itens de navegação e busca
├── stores/         Zustand (sessão, UI)
├── i18n/           react-i18next (pt-BR)
└── styles/         tokens (Tailwind v4, oklch)
```

- **Estado do servidor:** TanStack Query (sem retry em 4xx; até 2 tentativas nos demais erros).
- **Estado do cliente:** Zustand. O access token fica **somente em memória**; persistem apenas `hasSession`, `activeStoreId` e preferências de UI.
- **HTTP:** `apiClient` injeta `Authorization`, `X-Store-Id` (exceto rotas públicas) e `X-Request-Id`. Em 401 com sessão, faz refresh **single-flight** (`POST /auth/refresh`, cookie httpOnly) e repete a requisição uma vez. Toda falha é normalizada em `ApiError` (a partir do ProblemDetail).
- **Sessão:** `RequireAuth` (rota de layout) renova o access token pelo cookie ao recarregar a página, carrega `/auth/me` e força a troca de senha pendente. `RequireAccess` aplica a regra de acesso da rota, que vem do mesmo item de `nav-items.ts` usado no menu. A loja ativa é escolhida no `StoreSwitcher` e substituída automaticamente se deixar de ser acessível (`403 STORE_ACCESS_DENIED`).
- **Formulários:** react-hook-form + zod com `TextField`, `DateField`, `SelectField`, `TextareaField` e `CheckboxField` (`components/ui/form-fields`). Data é o input nativo. Erros de validação do servidor (`details[].field`) são exibidos no campo correspondente (`reportFormError`). O toast de erro de API passa por `toastApiError`.
- **Componentes:** `Select` (Radix, filtro com sentinela) e `NativeSelect` (valor vazio). Busca com sugestão usa `SearchSuggestionList`; a consulta fica na feature. `SheetContent` recebe `size` (`md`, `lg`, `xl`, `2xl`, `3xl`). Confirmação assíncrona usa `ConfirmDialog` sobre o alerta do Radix. Lista do servidor usa `DataTable`; estado vazio de página usa `EmptyState`. Métrica usa `Stat` e seção de gestão usa `SectionHeading` (D-111). Seleção de produto para venda usa `ProductTile`, `CategoryFilter` e `AddonDialog` de `features/pos/components`, compartilhados por PDV, comanda e quiosque (D-120). Estação do KDS em formulários usa `KitchenStationField` e o filtro do KDS e da TV usa `useStationFilter` (D-122). Contrato visual em D-109 e D-111.
- **Rotas:** lazy loading, `errorElement` global, 404 e acesso negado. A página do Design System existe apenas em desenvolvimento, entra só na busca e não entra no bundle de produção. `/mesa/:token`, `/loja/:slug` e o tracking são públicos. A vitrine mostra se a loja está aberta, os dados de contato e as categorias em botões. O tema claro ou escuro da vitrine e do acompanhamento vem de `storefrontTheme` da loja (D-118) e não usa a preferência do painel. O interruptor de abrir/fechar delivery e o atalho da loja pública ficam no cabeçalho e na página de Delivery (D-091, D-105). `/tv` e `/quiosque` exigem sessão, sem sidebar.
- **Menu:** a lateral entra em 1024 px, com 232 px ou um rail de 56 px, e começa recolhida até 1279 px (D-110). Abaixo disso, barra inferior e gaveta. Operação continua sempre aberta. Catálogo, Estoque, Gestão, Configuração e Plataforma podem ficar abertos juntos; a rota atual abre o próprio grupo. No rail, o grupo abre um painel. Painel TV entra pela Cozinha e o quiosque pelo PDV; os dois continuam na busca (Ctrl/Cmd + K). Com logo da loja ativa, o topo do menu troca a marca SL Smart pela logo (D-092). O cabeçalho mostra a empresa da sessão, sem trocar de tenant, e a loja ativa; abaixo de 640 px fica só a loja (D-110). Telas de gestão têm trilha de grupo e destino.
- **Entrada:** quem tem `REPORTS_VIEW` cai no dashboard em `/`. Quem não tem continua no início. `/dashboard` permanece a mesma tela. A leitura segue resultado do período, composição, pagamentos, estoque, operação de agora, financeiro e equipe (D-106). A faixa financeira do painel não mostra o lucro; o demonstrativo fica em `/financeiro` (D-108).
- **PWA:** `manifest.webmanifest` e `sw.js` cacheiam o casco; `/api` e `/ws` não passam pelo cache. A fila offline do PDV fica no IndexedDB (Dexie).
- **Animações:** Framer Motion via `LazyMotion`/`m`, respeitando `prefers-reduced-motion`.

## Testes

| Camada | Ferramentas | Observações |
| --- | --- | --- |
| Backend unidade | JUnit 5, Mockito, AssertJ | serviços, filtros, conversores |
| Backend integração | Spring Boot Test + Testcontainers | PostgreSQL 16 e Redis 7 reais (H2 não é usado); Flyway como dono do schema e a aplicação como `slsmart_app`, para exercitar o RLS |
| Backend cobertura | JaCoCo | mínimo de 70% de linhas nos pacotes `service` (falha o build) |
| Frontend | Vitest, Testing Library, axios-mock-adapter | cliente HTTP, sessão, guards de rota, fluxos das telas e cobertura das chaves de i18n |
| CI | GitHub Actions | backend, migrations, frontend, imagens Docker |
