# Decisões Técnicas

Formato: contexto → decisão → consequências. Decisões novas são acrescentadas ao final; decisões substituídas são marcadas como **SUBSTITUÍDA** e apontam para a nova.

---

## D-001 — Toolchain local sem privilégios administrativos (Fase 0)

**Contexto:** a máquina de desenvolvimento não tinha JDK 21, Node 22 nem Maven.
**Decisão:** instalar JDK Temurin 21 e Node 22 LTS em `~/.local/sl-smart-tools`, sem sudo nem Homebrew. O Maven é fornecido pelo **Maven Wrapper** (`./mvnw`, Maven 3.9). `scripts/dev-env.sh` carrega o PATH. O build não depende de nada instalado globalmente além do Docker.
**Consequências:** ambiente reproduzível; o CI usa as mesmas versões principais.

## D-002 — Versões das bibliotecas (Fase 0)

| Item | Versão | Motivo |
| --- | --- | --- |
| Spring Boot | 3.5.x | exigido "3.x"; última linha 3 estável |
| TypeScript | 5.9 | o typescript-eslint ainda não suporta TS 7 |
| ESLint | 9 | o `eslint-plugin-jsx-a11y` ainda não suporta ESLint 10 |
| TanStack Table | 8 | versão estável compatível com React 18 |
| Tailwind CSS | 4 (`@tailwindcss/vite`) | versão atual; tokens em CSS (`@theme`) |
| Vite | 8 | versão atual; Node ≥ 22.12 |
| Vitest + Testing Library | — | a especificação não define o runner de testes do frontend; Vitest é o nativo do Vite |
| Zod | 4 | integração com React Hook Form via `@hookform/resolvers` 6 |

## D-003 — shadcn/ui com primitivas Radix unificadas

**Decisão:** os componentes seguem o padrão shadcn/ui (código no repositório em `components/ui`, `cva` + `tailwind-merge`) sobre o pacote unificado `radix-ui`, com tokens próprios do SL Smart (oklch; ação em tinta; selo `#ffc107`; Inter — ver D-103 e D-104). Não se usa o CLI do shadcn: os componentes foram escritos e adaptados ao Design System.
**Consequências:** um único local por componente, sem duplicação. Novos componentes devem reutilizar os tokens existentes.

## D-004 — Autenticação: JWT HS256 via Spring Resource Server; refresh em cookie httpOnly

**Contexto:** a especificação exige JWT com access token de 15 min e refresh token rotativo, com hash, revogável e sem dados sensíveis.
**Decisão:**
- Usar `spring-boot-starter-oauth2-resource-server` (Nimbus) para validar e emitir tokens assinados com **HS256**. A chave é Base64 em `SLSMART_JWT_SECRET` (mínimo 32 bytes) e o issuer é validado. Isso evita uma biblioteca JWT adicional e código de validação manual.
- O access token fica **somente em memória** no frontend, o que reduz o impacto de XSS. O refresh token será um cookie `httpOnly; Secure; SameSite=Strict` restrito ao caminho de auth, com rotação e detecção de reutilização no servidor (Fase 1).
- Chave efêmera apenas em `dev`/`test` (`allow-ephemeral-secret`); em `prod`, a ausência da chave impede a inicialização.

**Consequências:** a mesma origem (via Nginx) torna o cookie viável sem CORS com credenciais em produção. Migrar para RS256/JWKS no futuro é possível trocando apenas `JwtKeyConfig`.

## D-005 — Sem profile Spring padrão e sem segredos padrão

**Decisão:** `application.yml` não define profile ativo nem senha padrão. A execução exige `SPRING_PROFILES_ACTIVE` e as variáveis `SLSMART_*`. O Docker Compose usa `${VAR:?}` para falhar cedo, e os scripts rejeitam valores vazios ou `troque-*`.
**Consequências:** impossível subir produção acidentalmente com configuração de desenvolvimento ou senha conhecida.

## D-006 — Hibernate `ddl-auto=validate` em todos os ambientes

**Decisão:** o esquema é exclusivamente do Flyway; o Hibernate apenas valida.

## D-007 — Testes de integração com Testcontainers (sem H2)

**Decisão:** PostgreSQL 16 e Redis 7 reais via `@ServiceConnection`. No macOS com Docker Desktop, `scripts/dev-env.sh` define `DOCKER_HOST` e `TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE`.
**Consequências:** os testes de backend exigem Docker em execução.

## D-008 — Build das imagens Docker não executa testes

**Decisão:** o `Dockerfile` da API compila com `-DskipTests`. Os testes completos (com Testcontainers, que exige Docker dentro do build) rodam no CI (`./mvnw verify`) e localmente antes de qualquer entrega. O job de imagens no CI depende do sucesso dos jobs de teste.
**Consequências:** não é desabilitação de testes: o pipeline continua bloqueando qualquer falha.

## D-009 — Swagger habilitável por variável

**Decisão:** `SLSMART_SWAGGER_ENABLED` (padrão `true`, conforme critério de aceite da Fase 0). Em produção pública recomenda-se `false` ou restrição de rede no Nginx. A documentação só descreve contratos; todos os endpoints não públicos continuam exigindo JWT.

## D-010 — Actuator restrito na borda

**Decisão:** o Nginx expõe apenas `/actuator/health`, `/liveness` e `/readiness`. `metrics`, `prometheus` e `info` ficam acessíveis só na rede interna do Compose (coleta por Prometheus interno).

## D-011 — Página do Design System somente em desenvolvimento

**Decisão:** a rota `/design-system` e o item de menu existem apenas com `import.meta.env.DEV`; o código não entra no bundle de produção.
**Motivo:** a especificação proíbe funcionalidades apenas visuais em produção. A página serve de catálogo vivo para desenvolvimento.

## D-012 — Componentes que dependem de dados reais entram nas suas fases

**Decisão:** upload de imagens e seletores de produtos, clientes e lojas serão implementados junto das APIs que os alimentam: seletor de loja na Fase 1, produtos e upload na Fase 2, clientes na Fase 7.
**Motivo:** criá-los na Fase 0 exigiria dados fictícios ou componentes sem integração, o que viola as regras inegociáveis.

## D-013 — Bibliotecas frontend instaladas na fase em que são usadas

**Decisão:** Recharts (Fase 8), Dexie e vite-plugin-pwa (Fase 10), @dnd-kit (Kanban na Fase 6 se necessário; mesas da Fase 5 usam `posX`/`posY`, D-049), react-to-print (Fase 4) e html5-qrcode (Fases 4/10; a Fase 2 aceita código de barras digitado) serão adicionadas quando houver código que as use.
**Motivo:** dependências não utilizadas aumentam a superfície de ataque e o custo de manutenção sem benefício. A stack continua sendo a obrigatória.

## D-014 — React Router v6 e o aviso GHSA-wrjc-x8rr-h8h6 (open redirect)

**Contexto:** o `npm audit` aponta dois avisos moderados no React Router 6.x:
- Open redirect via caminhos com barra invertida (`/\evil.com`) passados para navegação.
- Um problema exclusivo de SSR, que não se aplica (o app é SPA).

A correção oficial existe somente na linha 7, mas a especificação exige React Router v6.
**Decisão:**
- Manter a v6 (6.30.x, com as flags `future` da v7 ativadas para facilitar a migração).
- Mitigar com `safeInternalPath()` (`src/lib/navigation/safe-redirect.ts`), que aceita apenas caminhos internos iniciados por uma única `/`. Ela rejeita `//`, `/\`, esquemas e caracteres de controle e é testada.
- Regra: **todo redirecionamento derivado de entrada externa** (ex.: `?redirect=` no login da Fase 1) deve passar por `safeInternalPath`.

**Pendente:** confirmar com o responsável se a migração para React Router v7 é aceitável.

## D-015 — Erros de recurso de outro tenant respondem 404

**Decisão:** acesso a registro de outro tenant ou loja responde `404 RESOURCE_NOT_FOUND`, e não 403, para não revelar a existência do registro (proteção contra enumeração/IDOR). A tentativa é auditada como `CROSS_TENANT_ACCESS` (Fase 1). Exceção: o header `X-Store-Id` com loja sem acesso responde `403 STORE_ACCESS_DENIED`, pois a loja ativa é um contexto escolhido pelo cliente a partir de `/auth/me`, não um recurso consultado.

## D-016 — Restauração no banco principal exige confirmação explícita

**Decisão:** `restore-db.sh` restaura por padrão em `<db>_restore`. Sobrescrever o banco principal exige `CONFIRM_OVERWRITE=sim`. A verificação periódica (`verify-backup.sh`) usa um banco temporário isolado.

## D-017 — Login com e-mail único na plataforma (Fase 1)

**Contexto:** era preciso decidir se o login identificaria a empresa (código/slug + e-mail) ou só o e-mail.
**Decisão (do responsável):** o e-mail é único em toda a plataforma (`app_user` e `platform_admin`), e o login usa apenas e-mail e senha. A busca do usuário no login roda em modo sistema, pois ainda não há tenant; depois disso o tenant vem do usuário encontrado.
**Consequências:** a mesma pessoa não pode ter contas em duas empresas com o mesmo e-mail. O cadastro devolve `409 DUPLICATE_VALUE` quando o e-mail já existe em qualquer empresa.

## D-018 — Isolamento em três camadas, com usuário de banco sem bypass (Fase 1)

**Decisão (do responsável):** defesa em profundidade:
1. `@TenantId` do Hibernate em todas as entidades de negócio.
2. Verificação explícita nos serviços: buscas por `id` + `tenant`; recurso de outro tenant → 404 auditado.
3. PostgreSQL RLS com a aplicação conectando como `slsmart_app` (sem superusuário e sem BYPASSRLS), separado do dono do schema usado pelo Flyway.

`RlsSafetyCheck` impede a inicialização se o usuário do datasource puder ignorar RLS. Os testes de integração usam a mesma separação de usuários e verificam leitura e escrita bloqueadas por RLS.
**Consequências:** duas credenciais de banco por ambiente (`POSTGRES_APP_*` e a do dono). O modo sistema (bypass) é explícito no código (`TenantContext.callAsSystem`) e restrito a login, renovação de sessão, bootstrap e área da plataforma.

## D-019 — Empresas cadastradas pelo administrador da plataforma (Fase 1)

**Decisão (do responsável):** não há autocadastro. Um administrador da plataforma, criado na inicialização a partir de `SLSMART_BOOTSTRAP_ADMIN_*` (só se não houver nenhum), cadastra empresa, primeira loja e proprietário em uma única transação. O administrador inicial e todo usuário cadastrado por terceiros recebem senha provisória com troca obrigatória.
**Consequências:** o administrador não pertence a nenhum tenant, não tem permissões de empresa e não envia `X-Store-Id`. Autocadastro e planos ficam para a Fase 9 (Administração SaaS).

## D-020 — Autorização no token com validade curta (Fase 1)

**Decisão:** papéis, permissões efetivas e lojas vão no access token (15 min), sem consulta ao banco por requisição. Mudanças de acesso passam a valer no próximo token. Para os casos críticos (desativação, redefinição e troca de senha), as sessões são revogadas na hora, e o usuário perde o acesso em no máximo 15 min, sem conseguir renovar. A loja enviada em `X-Store-Id` é validada contra as lojas **ativas** no banco a cada requisição, e a tela usa `/auth/me`, lido do banco.
**Alternativa descartada:** consultar permissões no banco a cada requisição. Custo maior e pouco ganho com o token de 15 min.

## D-021 — Flyway com URL explícita e placeholder de senha (Fase 1)

**Decisão:**
- `spring.flyway.url` é explícita (`${spring.datasource.url}`). Com usuário de migração próprio, o Spring tentaria derivar a URL do DataSource da aplicação, que é um wrapper (`TenantAwareDataSource`), e falharia na inicialização. Os testes de integração usam a mesma configuração.
- No `afterMigrate.sql`, a senha do usuário da aplicação é lida com `substr($pw$x${appDbPassword}$pw$, 2)`. O Flyway trata `$${` como escape de placeholder e, sem o prefixo, a senha não seria substituída.

## D-022 — `store_hours` e `store_settings` nas fases que as usam (Fase 1)

**Decisão:** a Fase 1 entrega `store` com nome, CNPJ, contatos, WhatsApp, endereço, slug, tipo, fuso e cor. Horário de funcionamento (`store_hours`) vai para a Fase 6, junto do cardápio público e do delivery que o consomem. Configurações operacionais (`store_settings`) ficam para as Fases 4 e 6, quando passam a ter efeito. O **logo da loja** entra na Fase 2 (D-025).
**Motivo:** sem as funcionalidades que leem esses dados, as telas seriam apenas cadastrais, sem efeito no sistema.
**Emenda (Fase 2):** o responsável confirmou logo agora e configurações operacionais depois.

## D-023 — Telas de gestão carregadas sob demanda (Fase 1)

**Decisão:** as páginas de empresa, lojas, usuários, auditoria e plataforma são carregadas com `React.lazy`. A regra de acesso de cada rota vem do mesmo item de `nav-items.ts` que controla o menu (`accessRuleFor`), para que menu e rota nunca divirjam.

## D-024 — Catálogo único da empresa, preço e disponibilidade por loja (Fase 2)

**Decisão:** categorias, produtos, variações, adicionais, combos e receitas são da empresa. Cada loja define preço próprio por variação e disponibilidade por produto. Toda variação é um item vendável (código, códigos de barras, preço e custo próprios). Produto simples tem uma única variação sem nome.
**Consequências:** o PDV (Fase 4) consulta `GET /catalog/store-items` com o `X-Store-Id`. Promoções não se acumulam: vale a de menor preço no fuso da loja.

## D-025 — Imagens em armazenamento S3-compatível; logo da loja na Fase 2 (Fase 2)

**Decisão:**
- Arquivos vão para um armazenamento compatível com S3 (SeaweedFS no Compose local; S3 ou R2 em produção). A API serve as URLs públicas em `/api/v1/public/media/{id}-{lg|sm}.{jpg|png}`. JPEG, PNG e WebP de até 5 MB; a imagem é reprocessada (sem EXIF/GPS), redimensionada (1600 px e miniatura de 400 px) e limitada a 8 por produto.
- O logo da loja usa o mesmo pipeline. Taxa de serviço, pedido mínimo, tempo de preparo e demais `store_settings` ficam para as fases que os consomem.

## D-026 — Importação e exportação de produtos em CSV e XLSX (Fase 2)

**Decisão (do responsável):** a planilha cobre produtos, variações, códigos internos, códigos de barras e categorias (criadas se faltarem). Adicionais, combos, receitas, imagens e promoções continuam só pela tela. Combos não entram na planilha.
**Comportamento:** modelo para download; validação de todas as linhas antes de gravar (nada é persistido se houver erro); atualização casa pelo nome do produto e, na variação, pelo código interno ou pelo nome; variações ausentes da planilha são preservadas. Leitura de código de barras por câmera fica para o PDV (Fase 4) e os diferenciais (Fase 10).

## D-027 — Ledger único de estoque com lock pessimista (Fase 3)

**Contexto:** a especificação exige movimentações imutáveis, saldos corretos por loja e locking para não vender duas vezes o último item.
**Decisão:** todo débito ou crédito de saldo passa por `StockLedger`. O saldo da variação na loja é bloqueado com `SELECT … FOR UPDATE`. Movimentações não têm `UPDATE`/`DELETE`. Correção é sempre uma nova movimentação. Motivo `SALE` fica reservado para o PDV (Fase 4); consumo interno na Fase 3 é manual (`CONSUMPTION`).
**Consequências:** transferências, inventário e recebimento de compra não alteram quantidade sem gerar movimento. A baixa automática de receita na venda entra na Fase 4.

## D-028 — Permissões de estoque e compras reutilizam o catálogo da Fase 1 (Fase 3)

**Decisão:** não há permissão nova. `INVENTORY_VIEW` consulta saldos, alertas, movimentos, transferências, inventários, fornecedores e pedidos. `INVENTORY_ADJUST` registra movimentos, transferências, inventários e o ciclo de compras (inclui cadastro de fornecedor). Papéis `OWNER`, `MANAGER` e `STOCK` já as possuem (V2).
**Motivo:** a especificação já descreveu essas permissões na identidade; duplicá-las quebraria o catálogo estável de 19 códigos.

## D-029 — XML de NF-e, curva ABC e sugestão de reposição ficam para fases posteriores (Fase 3)

**Decisão:** importação de XML de NF-e segue como etapa avançada da Fase 11 (fiscal). Curva ABC e sugestão de reposição ficam na Fase 10 (diferenciais).
**Motivo:** a própria especificação classifica o XML como avançado e posiciona ABC/reposição nos diferenciais. Implementá-los agora inflaria a Fase 3 sem o restante do fluxo fiscal ou analítico.

## D-030 — Lotes são opcionais; saída sem lote usa FIFO (Fase 3)

**Decisão:** lote e validade são opcionais na entrada. Se a loja já tiver lotes da variação, a saída sem `lotId` consome o de validade mais próxima (depois o mais antigo); o restante, se houver, sai do saldo sem lote. O saldo da variação é a fonte da verdade. Produto sem `trackStock` não aceita movimento.

## D-031 — Transferência: origem desconta na criação; destino credita no recebimento (Fase 3)

**Decisão:** criar a transferência gera `TRANSFER_OUT` na origem e status `IN_TRANSIT`. Não há depósito de trânsito. Receber (com `X-Store-Id` da destino e acesso a essa loja) gera `TRANSFER_IN`. Cancelar em trânsito devolve a quantidade à origem. Destino deve ser outra loja ativa da mesma empresa.

## D-032 — Pedido de compra e custo médio ponderado (Fase 3)

**Decisão:** fornecedor é da empresa. Pedido de compra é da loja (`X-Store-Id`). Fluxo `DRAFT` → `SENT` → recebimento parcial ou total (`PARTIALLY_RECEIVED` / `RECEIVED`). Só `DRAFT` é editável; cancelamento só com nada recebido. Cada quantidade recebida gera movimento `PURCHASE` com o custo do item e atualiza o custo médio ponderado: `(qtdAtual × custoMédio + qtdEntrada × custo) / (qtdAtual + qtdEntrada)`. Saída não altera o médio; quantidade zero conserva o último custo.

## D-033 — PIX no PDV fica pendente até o operador confirmar (Fase 4)

**Contexto:** a especificação exige confirmação confiável do provedor e proíbe o frontend de marcar PIX como pago. Não há PSP nesta fase.
**Decisão:** pagamentos PIX nascem `PENDING`. Só `POST /payments/{id}/confirm` (operador autenticado, sessão aberta) os confirma. O frontend nunca envia status de pago.
**Consequências:** venda com PIX fica `AWAITING_PAYMENT` até a confirmação; estoque já foi baixado. Sem webhook nesta fase (Fase 6/9 pode ligar um provedor).

## D-034 — Fiado, crédito interno e entidade cliente ficam na Fase 7

**Decisão:** o PDV aceita CPF/CNPJ opcional na venda (`customer_document`) e não pesquisa cadastro de cliente. Fiado e crédito interno não existem nesta fase.
**Motivo:** cliente, fidelidade e contas a receber pertencem à Fase 7. Inventar um cliente mínimo agora duplicaria o modelo.

## D-035 — “Financeiro” da finalização atômica na Fase 4 é o caixa

**Decisão:** a finalização grava venda + estoque (`SALE` / `SALE_RETURN`) + movimento de caixa (dinheiro no gaveteiro) na mesma transação. Cartão, PIX e vale-refeição não entram no esperado do caixa. Contas a receber/pagar e DRE ficam na Fase 7.

## D-036 — Preço da venda vem do catálogo da loja no momento da finalização

**Decisão:** o cliente envia variação, quantidade, adicionais, desconto/acréscimo e pagamentos. O servidor recalcula preço vigente (`GET /catalog/store-items` / `StorePricingService`), ignora preço enviado e recusa item indisponível na loja.

## D-037 — Limite de desconto e PIN de operação no usuário (Fase 4)

**Decisão:** `app_user.max_discount_percent` (0–100, nulo = até 100% se tiver `PDV_DISCOUNT`) e `operation_pin_hash` (Argon2, PIN de 4 a 6 dígitos). Sem `PDV_DISCOUNT` o desconto é zero. PIN, quando cadastrado, é exigido em desconto, sangria e cancelamento. O hash nunca é exposto; a API devolve `hasOperationPin`.

## D-038 — Baixa de receita e combo no motivo `SALE`; cancelamento usa `SALE_RETURN`

**Decisão:** ao concluir (ou registrar pagamento de venda suspensa) o PDV chama o ledger: produto com `trackStock` sai; receita baixa ingredientes; combo baixa componentes (recursivo). Cancelamento de venda com estoque aplicado gera `SALE_RETURN`. Motivo `SALE` continua bloqueado na API manual de estoque.

## D-039 — Idempotência persistida por empresa

**Decisão:** header `Idempotency-Key` obrigatório em `POST /sales` e `POST /sales/{id}/pay`. A chave é única por tenant; a mesma chave com o mesmo corpo devolve a resposta original; corpo diferente → `409 CONFLICT`.

## D-040 — Venda suspensa persiste; um caixa aberto por operador, com exceção administrativa

**Decisão:** suspensa é `sale.status = SUSPENDED` (sem estoque nem pagamento). Caixa fechado recusa venda nova. Operador comum: no máximo uma sessão `OPEN` em toda a empresa. `OWNER`/`MANAGER`: no máximo uma sessão `OPEN` por loja. Reabertura de sessão fechada só para `OWNER`/`MANAGER`. Fechamento é cego: o cliente envia o valor contado; o servidor calcula esperado e diferença; a API de sessão aberta omite o esperado.

## D-041 — Preço da comanda é travado no lançamento

**Contexto:** no PDV o servidor recalcula o preço vigente na finalização (D-036). Em comanda o item pode ficar aberto por horas.
**Decisão:** o preço unitário e os adicionais são gravados em `tab_item` / `tab_item_addon` no lançamento. O fechamento chama `SaleService.completeFromTab` com esses valores travados e não consulta de novo o catálogo nem exige item ainda vendável.
**Consequências:** alteração de cardápio ou promoção depois do lançamento não muda a conta. Estoque continua sendo o da loja no fechamento.

## D-042 — Estoque da comanda baixa só no fechamento

**Decisão:** lançar ou enviar à cozinha não movimenta estoque. A baixa (`SALE`) ocorre na venda gerada pelo fechamento, total ou parcial. Cancelar item ou comanda não gera movimento.
**Motivo:** pratos podem ser cancelados ou transferidos antes de faturar; reservar no lançamento exigiria um motivo intermediário que a Fase 3 não tem.

## D-043 — Garçom fecha a conta em qualquer caixa aberto da loja

**Decisão:** `CashSessionService.requireOpenForTab` aceita a sessão `OPEN` do próprio operador; se ele não tiver uma, usa a sessão `OPEN` mais antiga da loja.
**Motivo:** o garçom (`TAB_MANAGE`) em geral não abre caixa. Exigir sessão própria bloquearia o salão. O caixa físico continua único por turno (D-040).

## D-044 — Ticket de cozinha só no envio explícito de item com `sendToKitchen`

**Decisão:** `POST /tabs/{id}/send` marca os itens e chama `KitchenTicketService.openTickets`. Item com `sendToKitchen=false` (bebida, por exemplo) é recusado. Item nunca enviado não gera ticket, mesmo no fechamento.
**Consequências:** RN-CMD-01. Alteração ou cancelamento depois do envio alerta o KDS (RN-CMD-02) e sincroniza o status do item da comanda via `KitchenItemUpdatedEvent`.

## D-045 — WebSocket STOMP autenticado no CONNECT

**Decisão:** endpoint `/ws/stomp` (SockJS/WebSocket). HTTP `/ws/**` é `permitAll` (o handshake não carrega o Bearer). O interceptor STOMP exige `Authorization: Bearer` no CONNECT, valida o JWT e autoriza `SUBSCRIBE` em `/topic/store.{storeId}.kitchen` (`KITCHEN_VIEW`) ou `.floor` (`TAB_MANAGE`). `SEND` do cliente é recusado. Eventos saem `AFTER_COMMIT` (`StoreRealtimeDispatcher`).
**Consequências:** o frontend (`@stomp/stompjs`) escuta o tópico da loja ativa e cai para polling de 5 s no KDS se o socket falhar.

## D-046 — Estações de cozinha semeadas na primeira consulta da loja

**Decisão:** a primeira `GET /kitchen/stations` da loja cria Cozinha, Churrasqueira, Pizzaria, Bar e Drinks (mesmo padrão das formas de pagamento). Sem seed global por tenant.
**Motivo:** cada loja pode desativar ou renomear estações; não há cadastro obrigatório antes de abrir o salão.

## D-047 — Token QR é gerado; cardápio público fica na Fase 10

**Decisão:** comanda `QR_CODE` grava `qr_token` único. Não há rota pública de cardápio nem leitura por câmera nesta fase.
**Motivo:** o cardápio QR e `html5-qrcode` são diferenciais da Fase 10. Gerar o token agora evita migration futura na comanda.

## D-048 — Tipo `DELIVERY` reservado e recusado

**Decisão:** o CHECK de `tab.type` inclui `DELIVERY`, mas `TabService.open` recusa o tipo com regra de negócio. Nenhuma comanda de delivery é criada na Fase 5.
**Motivo:** a Fase 6 reutiliza o mesmo agregado sem alterar o CHECK.
**Estado:** complementada por D-050 (Fase 6). `POST /tabs` continua recusando `DELIVERY`.

## D-049 — Mapa de mesas por coordenadas, sem @dnd-kit

**Decisão:** mesa tem `pos_x`/`pos_y` (0–2000). O mapa renderiza posição absoluta. `POST /dining-tables/layout` reposiciona. @dnd-kit não foi adicionado.
**Motivo:** o aceite da fase não exige arrastar no cliente; a biblioteca entra se o Kanban de delivery (Fase 6) precisar.

## D-050 — Comanda DELIVERY só pelo checkout (Fase 6)

**Contexto:** D-048 reservou o tipo sem criar pedidos.
**Decisão:** `TabService.open` continua recusando `DELIVERY`. O checkout público chama `openDelivery` internamente, com `opened_by` do primeiro OWNER ativo da empresa.
**Consequências:** o salão não abre delivery pelo mapa de mesas.

## D-051 — Reserva e baixa de estoque do delivery

**Decisão:** checkout gera `RESERVE` (saída). Recusa ou cancelamento com reserva gera `RELEASE` (entrada). A baixa definitiva (`RELEASE` + `SALE`) ocorre no aceite ou na entrega, conforme `store_settings.stock_deduct_on`. A venda de faturamento marca `stock_applied` sem nova baixa.
**Consequências:** o saldo disponível já reflete pedidos novos; não há dedução em dobro no caixa.

## D-052 — Cardápio público por slug agora; QR na Fase 10

**Decisão:** `/loja/{slug}` e `/api/v1/public/stores/{slug}` usam o slug global da loja. D-047 permanece: token QR e cardápio de mesa ficam na Fase 10.
**Motivo:** o aceite da Fase 6 exige cardápio sem autenticação; isso não é o fluxo de QR da comanda.

## D-053 — Kanban de delivery sem @dnd-kit

**Decisão:** colunas com botões de ação (aceitar, preparar, despachar, entregar). Sem arrastar.
**Motivo:** o fluxo é transições explícitas de status, não reordenação livre.

## D-054 — WhatsApp nunca bloqueia o pedido

**Decisão:** interface de envio com Meta, Evolution e Z-API, selecionáveis por loja. Credenciais vêm do ambiente (`slsmart.whatsapp.*`). Sem credencial ou em falha, grava-se fallback `wa.me`. O envio ocorre após o commit; retry com backoff. Falha só registra `notification_log`.
**Consequências:** RN-DLV-04 cumprida sem fila bloqueante no checkout.

## D-055 — PIX do delivery confirmado no faturamento

**Decisão (atualizada por D-099):** a venda é criada na entrega, com caixa aberto. PIX pendente é confirmado ali pelo operador (mesmo espírito de D-033). Sem webhook de PSP.
**Consequências:** pagamento na entrega/retirada; PIX continua dependente do operador.

## D-056 — Entrega exige caixa aberto

**Decisão:** `sale.session_id` continua obrigatório. Finalizar entrega sem turno aberto recusa com regra de negócio.
**Motivo:** reutilizar o agregado financeiro da Fase 4 sem migration destrutiva.

## D-057 — Horário padrão na primeira consulta

**Decisão:** a primeira leitura de `store_hours` da loja cria os 7 dias das 10:00 às 22:00. Loja sem horário ainda não consultado é tratada como aberta.
**Motivo:** stores já existentes passam a ter expediente sem cadastro manual obrigatório.

## D-058 — Cliente pertence à empresa, não à loja

**Decisão:** `customer` é tenant-scoped (`tenant_id` sem `store_id`). Vendas e contas a receber apontam `customer_id` e `store_id` da operação.
**Motivo:** o mesmo cliente compra em qualquer filial; duplicar cadastro por loja quebraria fiado e fidelidade.

## D-059 — Fiado é `PaymentKind.STORE_CREDIT`

**Decisão:** o PDV paga com a forma "Fiado" (`STORE_CREDIT`), confirmada na hora. A venda exige cliente ativo; o valor gera lançamento de crédito e conta a receber. Não entra no gaveteiro.
**Motivo:** reutilizar o fluxo de pagamento misto sem inventar um atalho paralelo.

## D-060 — Fidelidade: 1 ponto por real da venda concluída

**Decisão:** ao concluir a venda com cliente, credita `floor(total)` pontos. Cancelamento gera `REVERSAL` idempotente por `sale_id`.
**Complementada por D-115:** o programa nasce desligado. Ligado, com a taxa padrão de R$ 1, a conta continua `floor(total)`.
**Motivo:** regra simples e auditável; resgate/ajuste manual ficam no ledger.

## D-061 — Contas nascem das movimentações

**Decisão:** venda no fiado cria `account_receivable`; recebimento de compra cria `account_payable` no valor recebido × custo. Baixa é integral; recorrência clona a próxima data.
**Motivo:** o aceite da Fase 7 exige financeiro ligado a vendas e compras, além dos lançamentos manuais.

## D-062 — DRE e fluxo de caixa são consultas

**Decisão:** DRE = vendas concluídas − AP baixadas de CMV − (AP de despesa + comissões baixadas). Fluxo de caixa = pagamentos confirmados exceto fiado + AR baixadas − AP e comissões baixadas.
**Motivo:** DRE é competência; caixa é regime de caixa. Fiado só vira entrada quando a AR é baixada.

## D-063 — Campanha só com consentimento

**Decisão:** `campaign_send` só inclui clientes ativos com `marketing_consent`. Sem destinatários, a operação falha (RN-LGPD-01). O envio registra o destinatário; não dispara e-mail/WhatsApp nesta fase.
**Motivo:** cumprir LGPD sem acoplar a um provedor de disparo.

## D-064 — Dashboard e relatórios são consultas

**Decisão:** indicadores e relatórios leem vendas, estoque, financeiro, operação e auditoria já persistidos. Não há cubo nem tabela de fato. `allStores` consolida o tenant quando `REPORTS_VIEW` está presente, no mesmo modelo do DRE.
**Motivo:** aceite da Fase 8 exige dados reais e filtros corretos, sem duplicar o ledger.

## D-065 — Exportação CSV, XLSX e PDF

**Decisão:** CSV UTF-8 com BOM (células `=+-@` prefixadas), XLSX via fastexcel e PDF via OpenPDF. O conteúdo é a mesma tabela do `GET /reports`.
**Motivo:** a especificação pede os três formatos; OpenPDF evita iText comercial.

## D-066 — Uma avaliação por venda concluída

**Decisão:** `sale_review` é imutável, nota 1–5, única por `sale_id`. Só venda `COMPLETED` da loja corrente.
**Motivo:** item deixado da Fase 6 (“avaliação persistida”).

## D-067 — Planos são catálogo da plataforma

**Decisão:** `plan` não tem `tenant_id` nem RLS. `subscription` e `subscription_payment` pertencem à empresa e têm RLS.
**Motivo:** o aceite da Fase 9 é administrar planos independentemente dos tenants.

## D-068 — Trial Basic de 14 dias no cadastro

**Decisão:** o onboard cria a assinatura em `TRIAL` no plano `BASIC` antes da primeira loja e do proprietário. Empresas já existentes recebem o mesmo trial na V10.
**Motivo:** a especificação pede período de teste sem depender de PSP.

## D-069 — Limites do plano em loja e usuário ativos

**Decisão:** criar ou reativar loja/usuário consulta a assinatura vigente. Sem assinatura utilizável (`TRIAL`/`ACTIVE`) ou acima do teto, a operação falha.
**Motivo:** o aceite exige controlar limites; flags de delivery/WhatsApp/financeiro ficam persistidas para uso futuro.

## D-070 — Gateway de cobrança manual

**Decisão:** `BillingGateway` sem provedor. `ManualBillingGateway` só registra referência; o pagamento efetivo ocorre quando o administrador confirma (`paid=true`).
**Motivo:** “primeiro o controle de planos; a integração real é etapa independente”.

## D-071 — Inadimplência suspende o tenant

**Decisão:** `PAST_DUE` ou cobrança vencida processada chama `Tenant.suspend()`. O login já recusa empresa suspensa. A regularização (`reactivate` ou pagamento confirmado) reativa empresa e assinatura. Os dados permanecem.
**Motivo:** RN-SAS-01.

## D-072 — Administração SaaS em `/plataforma`

**Complementada por D-116** (painel, ficha de leitura e confirmação das ações).

**Decisão:** não há app separado `/super-admin`. Planos, assinaturas e MRR ficam em `/plataforma/planos`, ao lado de `/plataforma/empresas`.
**Motivo:** o administrador da plataforma já opera nessa área (D-019); um segundo frontend atrasaria o aceite.

## D-073 — Venda offline só com meios locais e fila Dexie

**Decisão:** o PDV guarda vendas pendentes no IndexedDB (Dexie, com fallback em memória nos testes). A sincronização usa `POST /api/v1/offline/sales` com `Idempotency-Key`. Só dinheiro, vale-refeição e crédito da loja. Pendente nunca é tratada como registrada no servidor.
**Motivo:** RN-OFF-01; PIX/cartão exigem autorização externa.

## D-074 — Token QR da mesa e cardápio público

**Decisão:** `dining_table.qr_token` (16 hex, único). `GET/POST /api/v1/public/tables/{token}` resolve a mesa como sistema e opera no tenant/loja. O cliente reutiliza a comanda aberta ou abre uma `TABLE` com `opened_by` nulo.
**Motivo:** o QR da Fase 5 (D-047) precisava do cardápio público sem login.

## D-075 — Painel de TV e quiosque autenticados

**Decisão:** `/tv` é o KDS em tela cheia (sem sidebar). `/quiosque` é um PDV simplificado, autenticado, que paga só com meios locais.
**Motivo:** TV e totem não precisam de navegação administrativa.
**Atualização (D-129):** o autoatendimento do cliente passa a ser o totem por link de dispositivo (`/totem/{token}`), sem login. `/quiosque` continua como PDV simplificado do operador.

## D-076 — Insights de reposição e upsell são consultas

**Decisão:** reposição = saldo ≤ mínimo, sugestão = `max(0, 2×mínimo − saldo)`. Upsell = até 5 variações mais vendidas na mesma venda. Sem tabela de fato.
**Motivo:** o mesmo princípio do dashboard (D-064).

## D-077 — Assistente só com chaves pré-definidas

**Decisão:** o catálogo é fixo (`SALES_TODAY`, `LOW_STOCK`, `OPEN_TABS`, `OPEN_DELIVERIES`, `TOP_PRODUCTS`, `DRE`). Não há LLM nem texto livre.
**Motivo:** a especificação pede “consultas pré-definidas”; um modelo externo atrasaria o aceite e exporia dados.

## D-078 — Alertas operacionais sem FCM

**Decisão:** o KDS e o painel de TV reagem ao STOMP já existente e, com permissão do navegador, disparam `Notification`. Sem VAPID/FCM.
**Motivo:** push nativo exigiria chaves e um provedor; o canal em tempo real já existe.

## D-079 — Leitura de código por `html5-qrcode`

**Decisão:** o PDV abre a câmera sob demanda e casa o código com `barcodes` ou `code` do catálogo sincronizado.
**Motivo:** item deixado das Fases 2 e 4.

## D-080 — PWA com manifest e service worker próprio

**Decisão:** `manifest.webmanifest` + `public/sw.js` (cache do casco; `/api` e `/ws` passam direto). `vite-plugin-pwa` não foi usado por incompatibilidade com Vite 8/Rolldown.
**Motivo:** instalabilidade e casco offline sem quebrar o build atual.

## D-081 — Mock fiscal só em dev/test

**Decisão:** `slsmart.fiscal.provider` padrão `none`; `mock` em `dev`/`test`; produção nunca usa mock. O campo `valid` é sempre `false` quando `mock=true`.
**Motivo:** RN-FIS-01.

## D-082 — Adaptadores reais ficam preparados

**Decisão:** `nfce`, `sat` e `nfe` existem como `PreparedFiscalProvider` e recusam emissão/cancelamento até homologação.
**Motivo:** a spec pede preparação, não integração SEFAZ neste corte.

## D-083 — Emissão só de venda concluída

**Decisão:** `POST /fiscal/documents` exige venda `COMPLETED` da loja ativa; um documento `ISSUED` por espécie/venda; numeração sequencial por loja/espécie/série.
**Motivo:** não emitir rascunho nem duplicar NFC-e.

## D-084 — Exportação e anonimização LGPD

**Decisão:** `GET /customers/{id}/export` devolve os dados pessoais; `POST /customers/{id}/anonymize` apaga PII, endereços e consentimento, desativa o cliente e impede nova anonimização. Histórico financeiro e de vendas permanece sem identificação.
**Motivo:** direito de acesso e de eliminação quando legalmente permitido.

## D-085 — Homologação com limitações documentadas

**Decisão:** a Fase 11 entrega revisão de segurança, checklist de produção e smoke de carga. Integrações fiscais reais, PSP webhook e importação de XML de compra ficam fora do aceite.
**Motivo:** aceite da spec: pronto para homologação comercial com limitações externas explícitas.

## D-086 — Menu lateral em grupos

**Decisão:** a lateral mantém Operação sempre visível (Início, PDV, Caixa, Comandas, Cozinha, Delivery). Catálogo, Estoque, Gestão, Configuração e Plataforma são grupos recolhidos; abrir um fecha o outro. O item de saldos chama-se Saldos dentro de Estoque. Painel TV e quiosque saem da lateral: o atalho fica na Cozinha e no PDV. A busca global continua alcançando todas as telas.
**Motivo:** a lista única passava de vinte botões para quem administra a loja.
**Complementada por D-105:** mais de um grupo pode ficar aberto, e o rail abre um painel em vez de expandir a lateral.

## D-087 — Entrada no dashboard

**Complementada por D-106** (ordem de leitura do painel).

**Decisão:** após o login, quem tem `REPORTS_VIEW` abre o dashboard em `/`. O menu Operação chama esse destino de Painel (D-103) e não repete o item em Gestão, também para o administrador da plataforma quando ele tem a permissão (D-105). Quem não tem a permissão continua no início. O dashboard mostra o que `GET /dashboard` já calculava (hora, pagamento, canal, equipe com nome) em cartões e barras, sem biblioteca de gráficos.
**Motivo:** quem tem relatório deve abrir o dashboard; o status da API fica no início só para quem não tem essa permissão.

## D-088 — Primária âmbar

**SUBSTITUÍDA por D-103.**

**Decisão:** a cor primária da marca, dos botões, do foco, do selo e do ícone é `#ffc107`. O texto sobre ela é `#1a1400` nos temas claro e escuro. O destaque âmbar dos fundos decorativos permanece.
**Motivo:** o vinho (`#7a1f35`) lia como rosa.

## D-089 — Foto no cadastro e vitrine pública

**Decisão:** no cadastro de produto as fotos são escolhidas antes de salvar e enviadas logo após o produto existir, na ordem escolhida. A vitrine `/loja/{slug}` mostra aberto ou fechado, horários, contato, endereço (quando houver) e categorias em botões. O endereço entra em `GET /api/v1/public/stores/{slug}`.
**Motivo:** a foto só aparecia depois de salvar, e o cardápio público não parecia a página da loja.

## D-090 — Máscara ao digitar e consulta de CEP

**Decisão:** preço, quantidade, telefone, CPF/CNPJ, NCM, CEST, CFOP e CEP são formatados no campo enquanto a pessoa digita. Com 8 dígitos, `GET /api/v1/public/cep/{cep}` consulta o ViaCEP e preenche logradouro, complemento (se estiver vazio), bairro, cidade e UF. A consulta passa pela API por causa da política de conexão do frontend.
**Motivo:** o endereço e os valores monetários eram digitados sem máscara, e o CEP não trazia o restante do endereço.

## D-091 — Abrir/fechar delivery no menu

**Decisão:** `store_settings.accepting_orders` liga ou desliga o cardápio além do horário. `isOpenNow` exige a flag e o horário. O interruptor e o atalho `/loja/{slug}` da loja ativa ficam no cabeçalho e, no quadro, no topo da página de Delivery (D-105). `PUT /api/v1/delivery/accepting-orders` altera só essa flag.
**Motivo:** fechar o delivery no dia a dia não pode depender de editar o horário na configuração.

## D-092 — Logo da loja no menu e na vitrine

**Decisão:** o logo continua em `POST/DELETE /stores/{id}/logo` (D-025). No cadastro, o arquivo pode ser escolhido antes de salvar e sobe logo após a loja existir. `GET /auth/me` devolve `stores[].logoUrl` (miniatura). O topo do menu e a vitrine `/loja/{slug}` usam esse logo; a vitrine usa a versão grande.
**Motivo:** o dono precisa ver a marca da loja no painel e no cardápio público, sem depender só da marca SL Smart.

## D-093 — Cliente e WhatsApp a cada status do delivery

**Decisão:** no checkout público, `CustomerService.captureFromDelivery` cria ou atualiza o contato (documento ou telefone) e grava o endereço de entrega. O telefone identifica o cliente mesmo com máscara, “+” ou DDI 55: se o número já existe, o pedido reaproveita o cadastro e não cria outro. Em cada mudança de status (novo, aceito, preparando, pronto, despachado, entregue, recusado, cancelado) dispara `DeliveryNotifyEvent` com o modelo correspondente; falha de WhatsApp não bloqueia o pedido (D-054). Modelos novos entram no seed sem apagar os já editados.
**Motivo:** o cardápio público alimenta a base de clientes e o cliente acompanha o pedido sem depender do painel.

## D-094 — PDV envia carrinho para comanda

**Decisão:** no PDV, quem tem `TAB_MANAGE` vê **Adicionar à comanda**. O diálogo lista comandas `OPEN`, permite abrir mesa livre ou comanda avulsa e reutiliza `POST /tabs` + `POST /tabs/{id}/items` (+ `send` só dos novos itens com `sendToKitchen`). Desconto/acréscimo do PDV não migram; o fechamento continua em Comandas. O mapa completo de mesas permanece em `/comandas`.
**Motivo:** o mesmo operador atende balcão e mesa sem montar o carrinho de novo na tela de comanda.

## D-095 — Impressão da conta da comanda

**Decisão:** **Imprimir conta** gera cupom estreito (≈72 mm) via `window.print`: loja, pré-conta/conta, número, mesa, itens (sem cancelados), subtotal/desconto/acréscimo/total. CSS de impressão esconde o restante da UI. Sem driver de impressora térmica nesta entrega.
**Motivo:** a pré-conta precisa sair limpa para o cliente, sem menu, catálogo ou botões.

## D-096 — Acompanhar pedido na loja pública

**Decisão:** `/loja/{slug}/pedido` busca por código ou telefone (`GET /public/stores/{slug}/orders?phone=`). O detalhe em `/loja/{slug}/pedido/{code}` mostra status/histórico e botão WhatsApp da loja com texto pré-preenchido (número e código). O cardápio ganha **Acompanhar pedido** no topo. Telefone curto ou inexistente devolve lista vazia.
**Motivo:** o link antigo `/pedido/` não tinha rota; o cliente lembra o telefone com mais facilidade que o código.

## D-097 — Rodapé da loja pública

**Decisão:** cardápio e acompanhamento compartilham `StorefrontFooter`: nome, horário do dia, endereço, telefone e CTA **WhatsApp da loja** (`wa.me`). No cardápio o mesmo link fica também no topo, ao lado de acompanhar pedido. Ele só aparece quando a loja tem WhatsApp ou telefone. No detalhe do pedido o CTA pode pré-preencher a mensagem com número/código. O número também se grava na aba de endereço do delivery. Abrir ou fechar o delivery avisa as outras abas da mesma origem para relerem o perfil na hora; a vitrine também consulta o perfil a cada 5 segundos.
**Motivo:** contato e dados da loja ficam visíveis sem depender só do topo da página.

## D-098 — Checklist de primeiros passos na home

**Decisão:** na Home e no Dashboard, `SetupChecklistCard` deriva o progresso de GETs já existentes (loja, empresa, produtos, horário delivery, caixas). Passos filtrados por permissão; dispensável por loja/tenant no `localStorage`; some ao concluir ou ao dispensar. Sem endpoint novo de readiness.
**Motivo:** o onboarding da plataforma só cria empresa/loja/owner; o dono precisa de um guia na entrada para completar o que habilita PDV, delivery e cardápio.

## D-099 — Pagamento do cardápio público (kinds, troco, misto)

**Decisão:** checkout público aceita `CASH`, `PIX`, `DEBIT` e `CREDIT` (1 meio ou 2 distintos). Com um meio só, o valor gravado é o total calculado no servidor (itens, taxa de entrega, taxa de serviço e descontos), mesmo que o cliente tenha enviado o preço sem a taxa. Dois meios precisam somar esse total. `payments[]` + `changeFor` (troco para, só com dinheiro) ficam no pedido (`payment_amount`, `payment_kind_2`, `payment_amount_2`, `change_for`). O CEP da entrega é gravado com 8 dígitos, sem máscara. O faturamento na entrega monta `SalePaymentRequest`s a partir dessa intenção (troco só na linha CASH). Fiado/vale ficam fora do storefront. Compatível com `paymentKind` único legado.
**Motivo:** o cliente informa como vai pagar (e o troco) antes da entrega; o operador confirma no faturamento (D-055).

## D-100 — Onda 0/1: hardening e UX operacional

**Decisão:** rate limit in-memory (`PublicRateLimitFilter`) + Nginx em `/api/v1/public/` e auth; CSP Report-Only na API e na borda; testes WhatsApp/delivery ampliados; kanban delivery mobile por status; config delivery em abas sem `window.prompt`; checkout storefront em 3 passos; mapa de mesas em grade no mobile; impressão de pedido delivery via `.print-ticket`; layout ops e bottom nav priorizam Delivery.
**Motivo:** fechar dívida de confiança/segurança e usabilidade do chão de loja sem mudar regras de negócio centrais.

## D-102 — Onda 4: escala da plataforma (stubs controlados)

**Decisão:**
- **M20:** `slsmart.billing.provider=manual|stub`; stub gera referência; webhook `POST /api/v1/public/webhooks/billing/stub` confirma por `reference` (`slsmart.billing.webhook-secret`). Manual permanece default.
- **M21:** ingestão marketplace reutiliza checkout delivery; `POST /marketplace/orders/ingest` e webhook público por slug; idempotência por `(provider, external_order_id)` em `marketplace_order`.
- **M22:** `push_subscription` + `GET/POST/DELETE /push/*`; sem VAPID só loga; SW trata evento `push`. Não substitui STOMP (D-078 complementado).
- **M23:** assistente aceita `prompt` resolvido **somente** para chaves do catálogo (`ControlledQueryResolver`); sem LLM externo nem SQL livre. Catálogo inclui `MARGIN_ABC`.
- **M24:** relatórios `MARGIN` e `ABC` (custo estimado via `stock_balance.avg_cost`).
**Motivo:** diferenciais de plataforma sem inventar Asaas/iFood/FCM/OpenAI reais.

## D-101 — Ondas 2/3: integrações sem credenciais inventadas

**Decisão:**
- **M06/M19:** `credentialsConfigured` na integração WhatsApp (env); `GET /whatsapp/queue/summary`, filtro/retry de logs; métricas Micrometer na fila.
- **M07:** `PaymentProvider` + `StubPaymentProvider` (gera `external_ref`); webhook público `POST /api/v1/public/webhooks/payments/stub` com `X-Webhook-Secret` (`slsmart.payments.webhook-secret`); confirmação manual do operador permanece. Independente de `BillingGateway`.
- **M08:** `GET /fiscal/provider` passa a `FiscalProviderStatus` (mock/homologated/certificateConfigured/message); emissão SEFAZ continua bloqueada até homologação.
- **M16:** `POST /purchase-orders/import-xml` (multipart) pré-visualiza NF-e e, com `confirm=true`, cria pedido DRAFT se fornecedor/itens casarem; idempotência por chave de acesso.
- **M17:** envio de campanha enfileira WhatsApp (template `CAMPAIGN`) para consentidos com telefone; status por destinatário em `campaign_send`.
- **M18:** faturamento delivery associa `customerId` (EARN); resgate opcional no checkout (`redeemPoints`); saldo público `GET /public/stores/{slug}/loyalty?phone=`; débito no deliver. A taxa e o liga/desliga estão em D-115.
**Motivo:** fechar o ciclo do pedido e backoffice com adaptadores reais de código, sem inventar secrets SEFAZ/PSP.

## D-103 — Ação em tinta, amarelo só no selo

**Complementada por D-104** (wordmark, foco, alerta, raios e sombras).

**Decisão:** o botão primário, o texto de ação e o estado ativo usam tinta quente (`oklch(0.28 0.028 55)` no claro; claro sobre escuro no tema escuro). O amarelo `#ffc107` fica no selo `SL`, na palavra “Smart”, na barra do item ativo e no anel de foco. O menu visível do dashboard chama-se **Painel**; a rota continua `/dashboard`. Abas de filtro usam `SegmentedControl` (fundo neutro), não o botão primário. Selects nativos passam por `NativeSelect`, no mesmo desenho do `Input`. Telas de PDV, cozinha, comandas e quadro de delivery ocupam a largura toda e não mostram a barra inferior. Cozinha, delivery e TV compartilham a coluna de quadro; a TV usa o tema escuro do sistema.
**Motivo:** o amarelo em texto e botão falhava contraste e lia como aviso. A auditoria visual de novembro de 2026 pediu uma ação estável e um selo separado. O acordeão exclusivo da lateral foi revogado por D-105.

## D-104 — Superfície plana, foco em tinta

**Decisão:** o refinamento visual mantém a ação em tinta (`oklch(0.27 0.025 55)` no claro) e o selo `#ffc107` com texto `#1a1400`. O wordmark “SL Smart” fica inteiro em tinta. A barra do item ativo usa `--brand-indicator` (ouro `oklch(0.62 0.14 90)` no claro, mais claro no escuro). O anel de foco usa `--primary`, com 2 px. O alerta é ocre (`oklch(0.42 0.09 55)`), separado do amarelo do selo. Sucesso, erro, alerta e informação têm tinta e superfície; badges usam a superfície, e o badge sem variante é neutro. Raio base de 8 px (campo e botão 6 px, card 8 px, diálogo 12 px, pílula só em badge, interruptor e status). Sombra só em menu, diálogo, sheet e controle flutuante (`--shadow-overlay`). Cabeçalho de tabela em sentence case, com números em `tabular-nums`. `RadioGroup` e `Switch` entram em `components/ui`; o interruptor substitui os controles manuais de delivery. A `primaryColor` da loja continua só na faixa do cardápio público.
**Motivo:** raios e sombras variavam entre módulos, o amarelo do foco e da palavra “Smart” falhava contraste, e o alerta se confundia com a marca.

## D-105 — Casco com contexto de empresa e grupos persistidos

**Decisão:** a lateral aberta tem 232 px e a recolhida, 56 px. Operação continua sempre visível. Catálogo, Estoque, Gestão, Configuração e Plataforma podem ficar abertos ao mesmo tempo; a escolha persiste com o recolher da lateral, e a rota atual abre o próprio grupo. No rail, o grupo abre um painel lateral, sem expandir o menu. O item ativo mantém a barra de 3 px nos dois modos. Saldos só acende em `/estoque`. O cabeçalho mostra o nome fantasia somente leitura (ou Plataforma, para o administrador) e a loja ativa, com a busca no centro. O interruptor de delivery fica nesse cabeçalho e no quadro de Delivery, fora da lateral. Telas de gestão ganham trilha com o grupo e o destino. PDV, cozinha, comandas e o quadro de delivery seguem sem trilha, em largura cheia e sem a barra inferior. A barra inferior mantém Delivery à frente de Cozinha. O menu do usuário mostra o papel já devolvido por `/auth/me`. Não há seletor de empresa nem central de notificações.
**Motivo:** a sanfona exclusiva, a marcação dupla de Saldos e o nome da empresa escondido no avatar atrasavam a navegação. Rotas, permissões e a loja ativa permanecem.

## D-106 — Leitura do painel

**Decisão:** o Painel continua no `GET /dashboard`, sem indicador novo. A ordem é resultado do período (faturamento, vendas, ticket médio), composição (hora do dia, canais e os dez produtos por receita), pagamentos confirmados em faixa própria, estoque (valor atual e alerta só quando há ruptura, item no mínimo ou perda), operação de agora, financeiro (a receber, a pagar e fluxo do período somado ao em aberto) e equipe. O lucro sai da faixa de vendas e, por D-108, também da faixa financeira: o demonstrativo fica em `/financeiro`. O valor em estoque sai do financeiro. A coluna de valor da equipe chama-se faturamento. O contador do produto é lançamento. Barras e listas permanecem; não há biblioteca de gráficos, comparativo nem série diária. O comparativo do financeiro reutiliza a mesma consulta em `/financeiro`.
**Motivo:** a grade misturava o período com o saldo de agora e colocava o lucro do DRE ao lado da receita. CMV, despesas, validade e a curva por dia continuam fora deste contrato.

## D-108 — Leitura do financeiro

**Decisão:** baixa, recorrência, conciliação, DRE e fluxo permanecem como em D-061 e D-062. O lucro do DRE continua `receita − CMV − despesas`, e `despesas` continua incluindo comissões baixadas. A resposta passa a repetir essa parcela em `commissions`, para a tela separar as linhas sem mudar a soma. `GET /finance/reading` agrupa o que esses totais já somam: aging dos títulos em aberto (vencido, até 7 dias, de 8 a 30, depois), baixas por categoria, fiado em aberto por cliente e movimentos do período. O líquido do período não é saldo em banco. No painel, a faixa financeira mostra a receber, a pagar e o número que soma o fluxo do período ao saldo em aberto; o lucro estimado sai dessa faixa e fica no financeiro. Listas de contas paginam, filtram situação e busca, e a conciliação só é oferecida em título baixado.
**Motivo:** a operação pedia vencimento, contraparte e a diferença entre faturamento, resultado e caixa, sem outra fórmula.

## D-107 — Experiência do PDV no balcão

**Decisão:** a tela `/pdv` pagina `GET /catalog/store-items` (40 por página). Enter e a câmera lançam só código interno ou código de barras idêntico; se o código não está na lista carregada nem no snapshot, a tela consulta a busca que já existe. O chip Favoritos filtra página e snapshot pelos ids de `/pos/context`, sem endpoint novo. O toque consulta `GET /pos/items/{variantId}`: grupo com mínimo maior que zero abre a escolha; grupo só opcional entra direto e pode ser editado na linha. O total fica fixo. No celular, a barra inferior mostra total e pagamento. Cédulas só preenchem o campo Recebido. Fiado sem cliente devolve o foco ao seletor já existente. Uma intenção de pagamento reutiliza a mesma `Idempotency-Key` até o sucesso ou até o carrinho mudar. O comprovante bloqueia a próxima venda só com troco ou PIX pendente; a impressão usa o cupom `.print-ticket`. Cancelar venda concluída aparece para quem tem `PDV_CANCEL_ITEM`, com motivo e PIN. Preço, estoque, desconto, caixa e meios de pagamento continuam no servidor.
**Motivo:** o operador precisa achar o produto, ver o total e cobrar sem clique extra, sem abrir mão das regras já gravadas.

## D-109 — Contrato visual dos componentes compartilhados

**Decisão:** a biblioteca continua em `components/ui`, `feedback`, `data-table` e `forms`, sem biblioteca nova de calendário, autocomplete ou toast.
- Campo e botão padrão têm 40 px. Compacto tem 32 px. O botão `touch` tem 56 px; o `SegmentedControl` de toque tem 44 px (`size="touch"`). Checkbox, rádio e interruptor têm no mínimo 24 px.
- `Badge` sem variante continua o neutro preenchido. `secondary` é o contorno discreto.
- Filtro com “todos” usa `Select` e um valor sentinela. Formulário com valor vazio usa `NativeSelect`.
- Cadastro usa `Sheet` com `size`: `lg` no cadastro simples, `xl` em promoção e adicional, `2xl` em usuário, loja e onboarding, `3xl` no produto. Pergunta curta usa `Dialog`. Ação que espera o servidor usa `ConfirmDialog` (alerta do Radix: fecha só após sucesso; erro vai para o toast).
- Data é `DateField` ou `Input type="date"`, com rótulo em `gap-2` nos filtros de período.
- `CustomerPicker` e `VariantPicker` desenham a lista com `SearchSuggestionList` e mantêm a própria consulta.
- Lista do servidor usa `DataTable`. Onde o vazio é o conteúdo da região (preços, caixa, movimentos, equipe do painel), usa `EmptyState`. Linha com `onRowClick` recebe foco e Enter/Espaço.
- Erro de API no toast passa por `toastApiError`. Sucesso continua `toast.success` na feature.

**Motivo:** os mesmos controles tinham dois selects, três formulários e listas de busca desenhadas à mão. O contrato registra a escolha sem mudar validação, payload nem regra de negócio.

## D-110 — Layout por largura útil

**Decisão:** a sidebar e o fim da barra inferior acontecem em 1024 px, não em 768. Entre 1024 e 1279 px a lateral começa recolhida; abrir ou recolher fixa a escolha (`sidebarPinned`). Abaixo de 640 px o cabeçalho mostra só a loja ativa. O PDV coloca o carrinho ao lado quando a área útil tem pelo menos 832 px e aumenta as colunas de produto pela largura dessa área (520 px e 760 px). O carrinho gruda abaixo do cabeçalho. Atalhos de teclado só aparecem com ponteiro fino. O mapa de mesas exige 1024 px e ponteiro fino; no toque permanece a grade, com Reservar visível. Cozinha, abaixo de 1024 px, mostra um status por vez. O quadro de delivery mostra as oito situações lado a lado, com rolagem horizontal (D-114). Comanda usa painel lateral a partir de 768 px de área útil; antes disso, total, enviar e fechar ficam fixos. O quiosque, abaixo de 768 px, repete essa barra. Pagamento, leitura de código, adicionais, fechamento e transferência de comanda abrem na base da tela no celular e quando a altura é menor que 500 px. Fechar de diálogo e de gaveta tem 44 px. Botão compacto e ícone compacto têm 44 px abaixo de 1024 px e 32 px a partir daí. Listas sem card (clientes, fornecedores, compras, fiscal, movimentos, transferências, contagens, reposição, financeiro, equipe e relatórios) ganham card abaixo de 768 px; no tablet, colunas secundárias esperam `lg` ou `xl`. Item de compra e horário de delivery empilham o nome e colocam os campos lado a lado na linha seguinte. No celular, relatórios e as abas do financeiro viram lista nativa.

**Motivo:** em 768 px o tablet recebia a sidebar de desktop e o PDV espremia a grade. A auditoria de novembro de 2026 pediu reorganizar por dispositivo, sem reduzir a função.

## D-111 — Acabamento visual da gestão

**Decisão:** métrica usa `Stat` (tinta no número principal, borda nas demais), sem card em volta. Seção de gestão usa `SectionHeading`. Painel, lista e quadro usam raio de 8 px (`rounded-lg`); 12 px fica no diálogo. O `SegmentedControl` padrão tem 40 px, alinhado ao campo; `sm` continua 32 px e `touch` 44 px no balcão e no cardápio público. Rótulo e campo de formulário avulso usam `gap-2`, como o `FormItem`. Favorito do PDV usa `--brand-indicator`. A configuração de delivery fala pelas chaves de `pt-BR`. Carregamento de painel, financeiro, relatórios e preços usa skeleton; a ação que espera o servidor usa `loading` no botão.

**Motivo:** a auditoria de acabamento de novembro de 2026 encontrou cards de métrica com cara de template, raios de diálogo em painéis, filtros de 32 px ao lado de campos de 40 px, rótulos colados no campo e telas de leitura sem estado de carregamento.

## D-114 — Quadro de delivery com todas as situações

**Decisão:** a página de delivery mostra, em uma faixa só, as colunas Novos, Aceitos, Preparo, Prontos, Rota, Entregues, Recusados e Cancelados. A faixa rola na horizontal e cada coluna rola na vertical. O recorte de uma situação por vez (D-100, D-110) deixa de valer. `GET /delivery/orders` sem filtro continua trazendo até 100 pedidos em aberto e passa a incluir os 20 mais recentes de entregue, recusado e cancelado, para o histórico não esconder um pedido novo.
**Motivo:** a operação precisa ver o pedido em qualquer etapa sem trocar de aba e sem depender de uma tela larga.

## D-113 — Formas de pagamento padrão da empresa

**Decisão:** a consulta de formas de pagamento completa o que falta, por nome, mesmo que a empresa já tenha alguma. O catálogo é dinheiro, PIX, débito e crédito (genérico e bandeiras Visa, Mastercard e Elo; no crédito também American Express e Hipercard), vale-refeição, Alelo, VR, Pluxee, Ticket, Ben, vale-alimentação e fiado. Bandeira e vale usam os tipos já existentes (`DEBIT`, `CREDIT`, `MEAL_VOUCHER`). Nome existente não é recriado nem reativado. A ordem padrão só é reaplicada enquanto ainda falta alguma forma.
**Motivo:** a semeadura antiga só rodava com a lista vazia, então uma empresa que já tinha dinheiro e fiado ficava sem PIX, cartão e vale.

## D-112 — Endurecimento de isolamento, privacidade e webhooks

**Decisão:** `allStores` agrega só as lojas do usuário (D-064 deixa de consolidar a empresa inteira para quem não cobre todas as lojas ativas). A busca pública por telefone não devolve o código de rastreio; o detalhe exige código e telefone e omite documento e endereço. Códigos novos têm 32 caracteres. A ficha completa do cliente exige `CUSTOMERS_MANAGE` ou `FINANCE_VIEW`. Anonimizar redige delivery, notificação e idempotência; o `audit_log` histórico permanece. Swagger fica desligado no perfil `prod`. Webhooks de pagamento, billing e marketplace usam segredo por empresa (D-101 e D-102 deixam de usar segredo global). Alertas de estoque vêm do saldo baixo no SQL. Quadro de delivery e cozinha têm teto. Sessão revalida usuário e loja no banco. Idempotência concorrente devolve a resposta vencedora; pedido de mesa exige chave; chaves expiram em 72 horas. RLS é forçada. CSP é aplicada. O CI roda `npm audit --audit-level=high`.

**Motivo:** auditoria de qualidade e segurança de novembro de 2026.

## D-115 — Programa de pontos opcional da empresa

**Decisão:** o programa fica na empresa (`tenant.loyalty_enabled`, `tenant.loyalty_reais_per_point`), não na loja, porque o cliente e o saldo são da empresa (D-058). O padrão é desligado e 1 real por ponto. A empresa liga em Empresa ou em Delivery → Configuração → Geral. Ligado, vale a conta de D-060 quando a taxa é R$ 1. `GET/PUT /api/v1/company/loyalty` (`SETTINGS_MANAGE`) grava o interruptor e a taxa, de R$ 1 a R$ 1.000, com a versão da empresa. Desligado, venda nova não gera ponto e o checkout recusa `redeemPoints` maior que zero. A taxa vale nos dois sentidos: a cada N reais a venda gera 1 ponto e 1 ponto abate N reais dos produtos. A taxa de entrega não entra no resgate. Pedido que já reservou pontos continua debitando na entrega, mesmo se o programa for desligado depois. O saldo público devolve `enabled`, `points` e `reaisPerPoint`.
**Motivo:** a operação precisa escolher se oferece pontos e quanto cada ponto vale, sem um valor fixo escondido no código.

## D-116 — Painel da plataforma com o contrato atual

**Decisão:** o administrador da plataforma entra em `/plataforma`. O menu desse principal tem Painel, Empresas e Planos, e não mostra o início da operação. O painel lê `GET /platform/metrics` e a lista de assinaturas. A ficha da empresa (`/plataforma/empresas/{id}`) é somente leitura: `GET /platform/tenants/{id}` e a assinatura já listada. Criar e editar plano usam `POST` e `PUT /platform/plans`. Troca de plano, pagamento manual, inadimplência, reativação e processamento de vencidos pedem confirmação. O pagamento manual continua com `paid=true` e referência `MANUAL`, no preço do ciclo vigente. Não há biblioteca de gráficos, cancelamento de assinatura, edição da empresa, lista de lojas, lista de usuários nem auditoria cruzada. O segredo de webhook não aparece na interface.
**Motivo:** a área já administrava empresas e planos; a leitura estava atrás do restante da gestão. O redesenho usa o contrato da Fase 9 (D-067 a D-072).
**Complementada por D-117** (ficha completa, auditoria da plataforma e administradores).

## D-117 — Ficha da empresa, auditoria e administradores da plataforma

**Decisão:** a ficha `/plataforma/empresas/{id}` passa a ler lojas (nome, tipo, situação), usuários (nome, e-mail de acesso, papéis, situação, último acesso) e o uso contra o teto do plano, além do histórico administrativo daquela empresa. O cadastro é editável com o mesmo pedido de `PUT /company`, pelo `PUT /platform/tenants/{id}`; o CNPJ permanece imutável e a suspensão continua no fluxo da assinatura. A auditoria da plataforma (`GET /platform/audit-logs`) mostra as ações da plataforma ou qualquer fato cujo ator seja o administrador da plataforma. A edição feita pelo proprietário da empresa não entra. Nenhuma dessas respostas leva JSON anterior/novo, IP, senha, PIN, telefone de usuário, permissão individual ou segredo de webhook. Administradores da plataforma são listados, criados com senha provisória e ativados ou desativados em `/plataforma/administradores`. Não se desativa a si mesmo nem o último administrador ativo; desativar revoga as sessões. O e-mail continua único entre usuário de empresa e administrador (D-017). Não há gestão de usuários de outras empresas nesta tela.
**Motivo:** a ficha e a trilha da plataforma precisavam dos dados que já existiam no banco, sem reabrir a operação da loja nem reutilizar os DTOs largos de usuário, loja e auditoria.

## D-118 — Tema da vitrine de delivery

**Decisão:** cada loja escolhe `LIGHT` ou `DARK` em Delivery → Configuração → Operação. O valor fica em `store_settings.storefront_theme` (padrão `LIGHT`) e sai em `GET/PUT /delivery/settings` e em `GET /public/stores/{slug}` como `storefrontTheme`. O cardápio `/loja/{slug}` e o acompanhamento `/loja/{slug}/pedido` aplicam essa escolha no documento e restauram o tema da conta ao sair. O cliente não troca o tema. O painel autenticado continua na preferência da conta.
**Motivo:** a vitrine seguia o tema do navegador ou da sessão de quem estava logado, e a loja não conseguia fixar claro ou escuro para quem pede.


## D-119 — Limites do rate limit configuráveis e linha de base dos testes

**Decisão:** os limites do `PublicRateLimitFilter` saem do código e vão para `slsmart.security.rate-limit` (`public-per-minute`, `auth-per-minute`, `phone-per-minute`), lidos com `@Value` (o filtro nasce com o servidor web; depender de `SlSmartProperties` fixava as propriedades antes das dinâmicas dos testes e quebrava o endereço do storage), com os mesmos padrões de D-100 (120, 20 e 10 por minuto), recusa de valor menor que 1 e variáveis `SLSMART_RATE_LIMIT_PUBLIC`, `SLSMART_RATE_LIMIT_AUTH` e `SLSMART_RATE_LIMIT_PHONE`. O perfil `test` eleva os três limites, porque todos os testes de integração saem de 127.0.0.1 e fazem centenas de logins por minuto. O bloqueio continua coberto por `PublicRateLimitFilterTest` com os padrões de produção (rotas públicas, login, troca de senha e telefone vindo de IPs diferentes). Três testes de integração foram alinhados ao contrato vigente: o pedido do QR da mesa envia `Idempotency-Key` e verifica a recusa sem chave e o replay (D-112); o catálogo do assistente tem 7 consultas, com `MARGIN_ABC` (D-102); os testes de token válido usam um usuário real, e um token assinado de usuário inexistente recebe `401 SESSION_EXPIRED` (revalidação de D-112).
Com o 429 fora do caminho apareceu um defeito real: `GET /stock/alerts` e `GET /stock/balances?alertsOnly=true` respondiam 500 (`lower(bytea)` no PostgreSQL quando a busca é nula). A busca de saldo baixo passa a receber o padrão `%termo%` já em minúsculas, como a de fornecedores.
**Motivo:** `./mvnw verify` falhava com 62 de 304 testes antes da Fase 12, quase todos por `429` do limite fixo de login. Produção mantém o mesmo comportamento.

## D-120 — Seleção de produto compartilhada e comanda com categorias, foto e complementos

**Decisão:** PDV, comanda e quiosque usam os mesmos componentes de `features/pos/components`: `ProductTile` (foto, nome e preço vigente; a comanda reserva o espaço da foto), `CategoryFilter` (todas + categorias; o PDV acrescenta favoritos) e `AddonDialog` (mínimo e máximo por grupo e observação opcional, até 255 caracteres). Na comanda, o toque no produto lança direto e só abre a escolha quando há complemento obrigatório; o botão de opções ao lado abre complementos opcionais e observação. Os itens lançados mostram complementos e observação. No quiosque, produto com complementos abre a escolha e o adicional entra no total e no pedido. `GET /api/v1/pos/categories` (`PDV_ACCESS` ou `TAB_MANAGE`) devolve as categorias ativas, porque o garçom não acessa `/pos/context`, que expõe sessão e formas de pagamento. Preço, complementos válidos e observação continuam validados no servidor; nada mudou no contrato de lançamento da comanda nem da venda.
**Motivo:** subfase 12.1. A comanda só tinha busca por texto, sem foto, categoria ou complemento, e o lançamento falhava no servidor para produto com complemento obrigatório.

## D-121 — Cliente vinculado à comanda e cadastro rápido

**Decisão:** `tab.customer_id` (V20) guarda só a referência ao cliente; telefone e CPF ficam no cadastro (LGPD) e a comanda expõe apenas `customerId` e `customerName`. O cliente é vinculado na abertura (`customerId` em `POST /tabs`) ou depois (`PUT /tabs/{id}/customer`, que também desvincula), enquanto a comanda estiver aberta, e a troca é auditada (`TAB_CUSTOMER_CHANGED`). No fechamento, o `customerId` do pedido vale para aquela venda; sem ele, a venda recebe o cliente da comanda, e fidelidade, fiado e histórico seguem o fluxo do PDV (`CustomerFinanceService.onSaleCompleted`). União mantém o cliente do destino ou herda o da origem; divisão não copia. `POST /customers/quick` fica aberto a `PDV_ACCESS` e `TAB_MANAGE`, porque o garçom não tem `CUSTOMERS_MANAGE`: exige nome e telefone brasileiro com DDD, aceita CPF opcional com dígitos verificadores (`BrazilianDocuments`), recusa telefone ou CPF já cadastrado (`409`) para não duplicar o cliente, cria o cliente com limite de fiado zero e sem consentimento de marketing, e devolve só a ficha reduzida. O cadastro completo (`POST /customers`) continua exigindo `CUSTOMERS_MANAGE` e mantém a validação anterior de documento. No frontend, `CustomerLinkPicker` (busca por nome, telefone ou CPF e cadastro rápido) é usado na abertura de mesa e de comanda avulsa e na tela da comanda; o cadastro rápido feito na comanda já vincula o cliente.
**Motivo:** subfase 12.2. A comanda só tinha nome livre e documento, sem vínculo com o cadastro, então a venda da comanda não gerava pontos nem histórico do cliente.

## D-122 — Estação do KDS por produto e categoria, um ticket por estação

**Decisão:** categoria e produto guardam o **código** da estação (`kitchen_station_code`, V21), não o id. As estações são por loja e o catálogo é da empresa; o código é único e imutável na loja e as estações semeadas usam os mesmos códigos em todas as lojas. No envio, `KitchenRoutingQuery` devolve a preferência de cada produto (código do produto, da categoria e da categoria pai) e `KitchenTicketService.openTickets` usa a primeira estação **ativa** da loja com esse código; sem nenhuma, a estação padrão (a primeira ativa na ordem). Os itens são agrupados em um ticket por estação. Comanda, QR da mesa e aceite do delivery passam por esse método, então os três seguem a regra. Um `stationId` explícito no envio continua mandando todos os itens para ela. Um código sem estação na loja não é erro: o formulário mostra "(não existe nesta loja)" e o envio cai no próximo nível. `GET /kitchen/stations` passa a aceitar `CATALOG_MANAGE`, para o cadastro de categoria e produto listar as estações. No frontend, `/cozinha/estacoes` (`SETTINGS_MANAGE`) cria, renomeia, ordena, ativa e desativa estações e define o tempo-alvo; o filtro do KDS e do painel de TV fica salvo no aparelho por loja (`localStorage`) e volta para "Todas" se a estação salva for desativada.
**Motivo:** subfase 12.3. Sem estação no produto, tudo ia para a estação padrão e o filtro "Bar" nunca recebia itens.

## D-123 — Voltar etapa no delivery só em retornos seguros

**Decisão:** `POST /delivery/orders/{id}/step-back` com `reason` obrigatório (`DELIVERY_MANAGE`) volta uma etapa: `PREPARING → ACCEPTED`, `READY → PREPARING` e `DISPATCHED → READY`. A regra fica em `DeliveryStatus.previousStep()`; o frontend espelha em `PREVIOUS_STEP`. Voltar para `NEW` é bloqueado porque o aceite já abriu tickets e pode ter baixado estoque; `DELIVERED`, `REJECTED` e `CANCELLED` não mudam mais. Ao sair de `DISPATCHED`, o pedido perde o entregador e o `dispatchedAt`, e precisa ser despachado de novo. O retorno não mexe em tickets da cozinha, estoque, venda, fidelidade nem no motivo de recusa (`DeliveryOrder.stepBack` em vez de `transition`). Cada retorno grava uma linha em `delivery_status_history` com o motivo e a auditoria `DELIVERY_ORDER_STEPPED_BACK` com status anterior, novo e motivo. O cliente **não** recebe WhatsApp; no acompanhamento público o retorno aparece como mais uma etapa, sem o motivo.
**Motivo:** subfase 12.4. Um clique errado no Kanban não tinha volta e obrigava a cancelar o pedido.

## D-124 — Taxa de serviço da comanda

**Decisão:** a loja guarda `service_fee_enabled` e `service_fee_percent` (0 a 30). Lojas novas nascem com 10% ligado, exceto `ADEGA`; **lojas que já existiam começam desligadas** (V22) para nenhuma conta mudar de valor sem que o dono configure. A configuração fica em `GET/PUT /dining/service-fee` (botão "Taxa de serviço" na tela de comandas, `SETTINGS_MANAGE`) e vale para comandas abertas depois da mudança: a comanda **grava o percentual na abertura** (`tab.service_fee_percent`; nulo = sem taxa), inclusive a aberta pelo QR da mesa; divisão leva a mesma regra. O item copia a isenção no lançamento (`tab_item.service_fee_exempt`), resolvida por `ServiceFeeEligibilityQuery`: produto, categoria ou categoria pai marcados. A taxa é `percentual × soma dos itens não isentos`, **antes** de desconto e acréscimo, arredondada a 2 casas; no fechamento parcial, só sobre os itens faturados. Delivery não usa esta taxa (segue com a taxa fixa própria). Qualquer operador com `TAB_MANAGE` remove ou reativa com `PUT /tabs/{id}/service-fee` e motivo obrigatório; a auditoria `TAB_SERVICE_FEE_CHANGED` guarda antes, depois e motivo. A venda grava `service_fee_amount` separado de `surcharge_amount` (somado ao `total`) e `waiter_id` = quem abriu a comanda (nulo para comanda aberta pelo cliente no QR). Pontos de fidelidade e comissão usam o total **sem** a taxa. No DRE a taxa continua dentro do faturamento e aparece em `serviceFees`; o caixa mostra `serviceFeeTotal` da sessão; o relatório `SERVICE_FEES` agrupa por garçom. Rateio e pagamento aos garçons ficam fora (só relatório).
**Motivo:** subfase 12.5. Garçom = quem abriu a comanda porque a comanda não registra quem atendeu cada item; se a operação precisar de outro critério, ele entra numa fase própria.

## D-125 — Mesa com várias comandas (modelo A)

**Decisão:** a mesa pode ter várias comandas abertas, cada uma com cliente, itens, taxa de serviço e fechamento próprios (V23 remove `ux_tab_table_open`). O estado da mesa deixa de ser comandado por `occupy/free` e passa a ser **recalculado a partir das comandas abertas** a cada mudança (`DiningTable.syncWithTabs`): sem comandas fica livre (ou segue reservada), com todas em pré-conta aguarda pagamento, senão está ocupada. Abrir comanda trava a linha da mesa, o que serializa aberturas simultâneas. O **fechamento da mesa inteira** (`POST /dining-tables/{id}/close`) recebe um pagamento para todas as comandas e gera **uma venda por comanda** (escolha do usuário): os pagamentos são repartidos na ordem das comandas (da mais antiga para a mais nova), um pagamento pode ser dividido entre duas vendas e o troco em dinheiro fica na parte que encerra aquele pagamento. Assim cada venda mantém cliente, garçom e taxa de serviço (D-124). Não há desconto no fechamento da mesa (aplica-se comanda a comanda). Forma de pagamento que exige confirmação (PIX integrado) não é repartida: com mais de uma comanda, o fechamento é recusado e as comandas são fechadas separadamente, para o cliente não receber duas cobranças. Separar (`split`) passa a manter a nova comanda na mesma mesa; transferir aceita mesa ocupada; mover itens (`/tabs/{id}/items/move`) recalcula a isenção da taxa no destino e trava as duas comandas em ordem fixa de id. **QR da mesa** (escolha do usuário): o cliente informa o nome (obrigatório); o pedido entra na comanda aberta da mesa com o mesmo nome, sem diferenciar maiúsculas, ou abre uma nova comanda dele na mesa. A comanda do cliente não copia mais o token do QR (o token é da mesa e era único por comanda), e a página pública não devolve mais a comanda aberta.
**Motivo:** subfase 12.6. Uma venda por comanda preserva o relatório por garçom e o cliente de cada conta; a página pública deixou de expor comandas porque agora elas são de clientes diferentes.

## D-126 — Estoque por composição: unidades, embalagem, adicional com insumo e regra de falta

**Decisão:** a ficha técnica continua gravando a quantidade na unidade do insumo, mas aceita outra unidade conversível (`UnitConversion`: g↔kg, ml↔l, dz↔un; caixa e pacote não têm conversão fixa) e guarda a quantidade e a unidade digitadas para reexibir (V24). A variação ganha a **embalagem de compra** (`purchaseUnit` + `purchaseFactor`): o pedido de compra com `packaged=true` grava a embalagem no item, a quantidade e o custo ficam por caixa e o recebimento lança `quantidade × fator` ao custo `custo ÷ fator`; o importador de NF-e lê o `uCom` e marca o item como embalagem quando ele corresponde à da variação (CX/CXA/CAIXA, PCT/PC/FD/FARDO, DZ). A **opção de adicional** pode ter um insumo e a quantidade baixada por unidade; a baixa da venda e do delivery passa a somar o insumo do adicional, e o cancelamento devolve. A consulta de baixa (`CatalogPosQuery.stockImpacts`) deixou de usar um conjunto de "visitados", que fazia o mesmo insumo chegar só por um caminho (combo com dois produtos que usam a mesma carne baixava a menos); agora soma todos os caminhos, com limite de profundidade como proteção (o cadastro já impede ciclos). **Falta de insumo** (escolha do usuário: avisar e permitir): cada loja tem `stock_shortage_policy` — `WARN` (padrão) vende, devolve `stockWarnings` na venda e o saldo pode ficar negativo; `BLOCK` recusa a venda inteira antes de baixar qualquer item; `IGNORE` vende sem aviso. Por isso `ck_stock_balance_qty` passa a exigir só reserva não negativa; a entrada sobre saldo negativo usa o custo dela como médio. Só a baixa `SALE` pode ficar negativa: perdas, consumo, transferências e a **reserva do delivery** continuam exigindo saldo. "Sem cebola" (escolha do usuário) é só observação: o item mostra atalhos com os ingredientes da ficha técnica e a baixa não muda. O catálogo separa Cardápio e Insumos pelo `sellable`, tem atalho "Novo insumo" (não vendável, com estoque) e marca quem tem ficha técnica (`hasRecipe`).
**Motivo:** subfase 12.7, para atender adega (dose em ml de garrafa em litros), bar e restaurante (prato com vários insumos, adicional que consome estoque) e compra por caixa. Bloquear por padrão pararia o salão por erro de cadastro ou de contagem; o aviso mostra o problema sem impedir a venda.
**Consequência:** o teste de concorrência da última unidade passa a valer para a loja com `BLOCK`; com `WARN` duas vendas simultâneas da última unidade são aceitas e o saldo fica −1, com aviso.

## D-127 — Fornecedor do produto e rascunhos de reposição

**Decisão:** nova tabela `variant_supplier` (V25) liga a variação aos fornecedores, com preferido (um por variação, índice único parcial), código do item no fornecedor, embalagem do fornecedor (`purchase_unit`/`purchase_factor`, que prevalece sobre a da variação no pedido com `packaged=true`), prazo de entrega e **último custo da unidade de estoque**, atualizado em cada recebimento. Receber de um fornecedor sem vínculo cria o vínculo (preferido se a variação não tinha nenhum), para o cadastro se formar sozinho com o uso. A sugestão de reposição (`/insights/replenishment`) passa a trazer o fornecedor preferido; o estoque-alvo continua sendo o dobro do mínimo (`ReplenishmentMath`, mesma regra para a sugestão e para o rascunho). `POST /purchase-orders/replenishment` gera **um pedido em rascunho por fornecedor preferido**, arredondando para caixas inteiras na embalagem do fornecedor e usando o último custo dele (ou o custo do cadastro). Itens já em pedido aberto da loja ficam de fora, o que torna o botão seguro para clicar de novo; os que não têm preferido ou cujo preferido está inativo também, com o motivo na resposta. Nada é enviado ao fornecedor.
**Itens marcados [CONFIRMAR] no prompt e não implementados nesta subfase** (o usuário pediu para seguir sem perguntas; ficam como pendência para decisão): estoque máximo por produto, dias de cobertura com base no giro e envio do pedido ao fornecedor por WhatsApp. O alvo segue o dobro do mínimo.
**Correção junto:** a busca de fornecedores (`SupplierRepository.search`) quebrava no PostgreSQL quando chamada sem texto (parâmetro nulo enviado como `bytea`), o que derrubava `GET /suppliers` sem busca e as opções de fornecedor do contas a pagar (`/finance/supplier-options`). Os parâmetros agora têm tipo explícito; o `ReplenishmentIntegrationTest` cobre as duas chamadas.
**Motivo:** subfase 12.8; aceite: produto abaixo do mínimo aparece na reposição e gera rascunho no fornecedor certo.

## D-128 — Resumo do fechamento do dia por WhatsApp

**Decisão:** destinatários por loja (`daily_summary_recipient`, V26) com nome, WhatsApp e os modelos que recebem: **financeiro** (faturamento, vendas, ticket, formas de pagamento, descontos, caixas fechados e diferença, lucro estimado), **estoque** (abaixo do mínimo, zerados, perdas, até 8 itens para repor e valor em estoque) e **operação** (mais vendidos por valor, canais, cancelamentos, horário de pico e o que ficou aberto). Os números vêm das mesmas consultas do painel (`DashboardService`) e da reposição (`InsightService`), para o resumo bater com a tela. Cada modelo é uma mensagem com modelo editável (`DAILY_FINANCIAL`, `DAILY_STOCK`, `DAILY_OPERATIONS`).
O cadastro exige declarar que o destinatário autorizou (LGPD); gravamos quem declarou e quando, e trocar o telefone pede a declaração de novo. O envio automático acontece depois do commit do fechamento do **último caixa aberto da loja**; o **dia de operação** é a data de abertura do caixa no fuso da loja e vai da abertura do primeiro caixa da data ao fechamento do último, o que atende o bar que fecha depois da meia-noite. A idempotência é do banco: `daily_summary_dispatch` com índice único parcial para `AUTO`, gravado com `on conflict do nothing`; reabrir e fechar o caixa não repete. “Enviar agora” é reenvio explícito: sempre envia, grava um registro `MANUAL` e a auditoria `DAILY_SUMMARY_SENT`. As mensagens usam a fila existente (`notification_log`, retentativas e fallback wa.me), então falha de WhatsApp nunca desfaz o fechamento (D-054).
**Correção junto (bug anterior):** os ouvintes `AFTER_COMMIT` chamavam `TenantContext.callInTenant`, que recusa trocar o escopo enquanto o Spring ainda considera a transação ativa — e nessa fase ela ainda está. Por isso as mensagens de delivery ao cliente e à loja (`NotificationService.onNotify`) falhavam em silêncio (só um aviso no log). Novo `AfterCommitScope` reaproveita o escopo da própria requisição quando o tenant é o mesmo, e a gravação após o commit passou a usar `REQUIRES_NEW` (`NotificationDispatchService.enqueueAndSend`, `DailySummaryService.sendAfterClose`). Coberto por `AfterCommitScopeTest` e pelo envio automático do `DailySummaryIntegrationTest`; o fluxo de delivery ainda não tem teste de ponta a ponta (pendência).
**Motivo:** subfase 12.9; respostas do usuário na revisão: envio no fechamento do último caixa e lista de destinatários por loja.

## D-129 — Totem por link de dispositivo

**Decisão:** o gerente (`SETTINGS_MANAGE`) gera em `/totens` um link por aparelho, com nome. O link leva um token aleatório de 256 bits mostrado **uma única vez**; o banco guarda só o SHA-256 (`kiosk_device`, V27), então nem um vazamento do banco revela links válidos. Revogar é definitivo: para trocar o link, gera-se outro totem. Limite de 20 totens ativos por loja. O token dá acesso só ao cardápio da loja e a criar pedido (`/api/v1/public/kiosk/{token}`); token desconhecido ou revogado responde 404, como o QR da mesa. O pedido abre uma comanda do tipo novo **`KIOSK`** (sem mesa, sem garçom, sem taxa de serviço, observação “Totem: {aparelho}”), com o nome do cliente, e vai à cozinha separado por estação (D-122). O pagamento é **no caixa**: o totem mostra o número da comanda e o total, e o caixa fecha a comanda como qualquer outra. Comanda `KIOSK` não pode ser aberta pela API autenticada. Pedido exige `Idempotency-Key` (toque duplo não duplica), até 50 itens, e passa pelo rate limit público (`PublicRateLimitFilter`). Criação e revogação ficam na auditoria; cada pedido registra o último uso do aparelho.
**Motivo:** subfase 12.10; decisão do usuário: link de dispositivo e pagamento no caixa. Pagamento no próprio totem fica para quando houver PSP real.

