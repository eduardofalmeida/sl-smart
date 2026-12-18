# API

Base: `/api/v1`. Documentação interativa: `/swagger-ui.html`; contrato OpenAPI: `/v3/api-docs` (controlados por `SLSMART_SWAGGER_ENABLED`).

## Padrões

- JSON em UTF-8; datas ISO-8601 em UTC (`2026-10-30T19:49:35Z`).
- Valores monetários como **string decimal** ou número decimal exato no contrato (mapeados para `BigDecimal`); nunca ponto flutuante na lógica.
- Paginação: `page` (base 0), `size` (máx. definido por endpoint), `sort=campo,asc|desc`.
- Recursos públicos sem autenticação ficam em `/api/v1/public/**`.
- Entidades JPA nunca são serializadas; toda resposta é um DTO.

## Headers

| Header | Direção | Descrição |
| --- | --- | --- |
| `Authorization: Bearer <jwt>` | requisição | access token (15 min) |
| `X-Store-Id` | requisição | loja ativa (UUID). Validada a cada requisição contra as lojas ativas acessíveis ao usuário; valor malformado ou sem acesso → `403 STORE_ACCESS_DENIED` (auditado). Não é enviado em rotas públicas, `/auth/**` nem pela área da plataforma |
| `X-Request-Id` | requisição/resposta | correlação; aceito se `^[A-Za-z0-9._-]{8,64}$`, senão o servidor gera um UUID. Sempre devolvido |
| `Idempotency-Key` | requisição | obrigatório em vendas, pagamentos, fechamento de comanda, delivery e sincronização offline (Fase 4 em diante) |

O `tenant_id` **nunca** é aceito do cliente: é derivado do token.

## Autenticação

- Login por **e-mail (único na plataforma) e senha**. Senhas com Argon2; política: 10 a 128 caracteres, com letras e números.
- Access token JWT HS256 (15 min) com issuer validado. Claims: `sub`, `principalType` (`USER`/`PLATFORM_ADMIN`), `tenantId` (só usuários de empresa), `roles`, `permissions` (efetivas), `storeIds`, `pwdChange`. Sem nome, e-mail ou outros dados pessoais. Token sem `principalType` válido é rejeitado.
- `roles` vira `ROLE_<papel>` e `permissions` vira authority simples, para uso em `@PreAuthorize`. Mudanças de papel/permissão/lojas valem no próximo access token (até 15 min); desativação e redefinição de senha revogam as sessões imediatamente.
- Refresh token opaco no cookie `slsmart_rt`: `HttpOnly`, `Secure` (configurável por `SLSMART_REFRESH_COOKIE_SECURE`; desligar só em HTTP local), `SameSite=Strict`, `Path=/api/v1/auth`. Armazenado como hash SHA-256. Validade de 7 dias renovável, limite absoluto de 30 dias.
- Rotação por família a cada renovação. Reuso do token anterior dentro de 30 s → `409 REFRESH_TOKEN_ROTATED` (corrida entre abas; o cliente repete uma vez). Fora dessa janela, a família inteira é revogada e o evento `REFRESH_TOKEN_REUSE` é auditado.
- 5 senhas erradas bloqueiam a conta por 15 min. A resposta continua `401 INVALID_CREDENTIALS` genérica (não revela se o e-mail existe nem se a conta está bloqueada).
- Senha provisória (cadastro, redefinição, administrador inicial) obriga troca: até lá, só `/auth/me`, `/auth/change-password` e `/auth/logout` respondem; o resto retorna `403 PASSWORD_CHANGE_REQUIRED`.
- Nginx limita `/auth/login` e `/auth/change-password` a 10 req/min por IP (rajada 5) → `429`.
- Respostas de login, renovação e troca de senha usam `Cache-Control: no-store`.

## Erros — RFC 7807

`Content-Type: application/problem+json`

```json
{
  "type": "urn:slsmart:problem:validation-error",
  "title": "Dados inválidos",
  "status": 400,
  "detail": "Um ou mais campos possuem valores inválidos.",
  "instance": "/api/v1/...",
  "code": "VALIDATION_ERROR",
  "timestamp": "2026-10-30T19:49:35.123Z",
  "path": "/api/v1/...",
  "requestId": "3f0c1b2e-...",
  "traceId": "6720a0f1c2...",
  "details": [{ "field": "name", "message": "não deve estar em branco", "code": "NotBlank" }]
}
```

| `code` | HTTP | Quando |
| --- | --- | --- |
| `VALIDATION_ERROR` | 400 | Bean Validation, tipo de parâmetro inválido |
| `MALFORMED_REQUEST` | 400 | corpo ilegível/JSON inválido |
| `UNAUTHORIZED` | 401 | token ausente, inválido, expirado ou de outro emissor |
| `FORBIDDEN` | 403 | sem permissão |
| `RESOURCE_NOT_FOUND` | 404 | recurso ou rota inexistente (inclusive de outro tenant, para não revelar existência) |
| `METHOD_NOT_ALLOWED` | 405 | método HTTP não suportado |
| `NOT_ACCEPTABLE` | 406 | formato de resposta não suportado |
| `CONFLICT` | 409 | violação de integridade |
| `CONCURRENT_MODIFICATION` | 409 | lock otimista/pessimista |
| `PAYLOAD_TOO_LARGE` | 413 | corpo acima do limite |
| `UNSUPPORTED_MEDIA_TYPE` | 415 | content-type não suportado |
| `BUSINESS_RULE_VIOLATION` | 422 | regra de negócio violada (`BusinessRuleException`) |
| `TOO_MANY_REQUESTS` | 429 | limite de requisições |
| `INTERNAL_ERROR` | 500 | erro inesperado (mensagem genérica; detalhes apenas no log com `requestId`) |
| `SERVICE_UNAVAILABLE` | 503 | dependência indisponível |
| `INVALID_CREDENTIALS` | 401 | e-mail/senha inválidos, conta bloqueada ou inativa (mensagem única) |
| `SESSION_EXPIRED` | 401 | refresh token ausente, expirado, revogado ou reutilizado |
| `REFRESH_TOKEN_ROTATED` | 409 | refresh token rotacionado por outra requisição há menos de 30 s |
| `PASSWORD_CHANGE_REQUIRED` | 403 | senha provisória ainda não trocada |
| `TENANT_SUSPENDED` | 403 | login de usuário de empresa suspensa |
| `STORE_ACCESS_DENIED` | 403 | `X-Store-Id` malformado, inativo ou fora das lojas do usuário |
| `STORE_REQUIRED` | 400 | operação dependente de loja sem `X-Store-Id` |
| `DUPLICATE_VALUE` | 409 | valor único já cadastrado (e-mail, CNPJ, slug) |

A lista completa e oficial está em `ErrorCode.java`.

## Endpoints

### Sistema

| Método | Caminho | Auth | Descrição |
| --- | --- | --- | --- |
| GET | `/api/v1/public/system/status` | pública | nome da aplicação, versão e horário do servidor |

```bash
curl -s http://localhost:8080/api/v1/public/system/status
# {"application":"SL Smart API","version":"0.1.0-SNAPSHOT","serverTime":"2026-10-30T19:49:35.120Z"}
```

### Autenticação — `/api/v1/auth`

| Método | Caminho | Auth | Descrição |
| --- | --- | --- | --- |
| POST | `/login` | pública | `{email, password}` → `{accessToken, tokenType, expiresIn, expiresAt, passwordChangeRequired}` + cookie de refresh |
| POST | `/refresh` | cookie | novo access token e cookie rotacionado |
| POST | `/logout` | cookie | revoga a família do refresh token e expira o cookie (`204`) |
| GET | `/me` | token | perfil e autorizações **atuais, lidas do banco**: `type`, `tenant`, `roles`, `permissions`, `stores` (ativas e acessíveis, com `logoUrl` da miniatura quando houver), `passwordChangeRequired` |
| POST | `/change-password` | token | `{currentPassword, newPassword}`; revoga as demais sessões e devolve nova sessão |

### Empresa e lojas (usuário de empresa)

| Método | Caminho | Permissão | Descrição |
| --- | --- | --- | --- |
| GET / PUT | `/api/v1/company` | `SETTINGS_MANAGE` | dados da empresa do token. CNPJ não é alterável; PUT exige `version` |
| GET / PUT | `/api/v1/company/loyalty` | `SETTINGS_MANAGE` | programa de pontos: `{enabled, reaisPerPoint, version}`. `reaisPerPoint` de 1 a 1000. PUT exige `version` da empresa |
| GET / POST | `/api/v1/stores` | `STORES_MANAGE` | listar / cadastrar (slug gerado do nome se vazio) |
| GET / PUT | `/api/v1/stores/{id}` | `STORES_MANAGE` | consultar / atualizar (exige `version`) |
| POST | `/api/v1/stores/{id}/activate`, `/deactivate` | `STORES_MANAGE` | a empresa mantém ao menos uma loja ativa; corpo opcional `{reason}` na desativação |
| POST | `/api/v1/stores/{id}/logo` | `STORES_MANAGE` | multipart `file` (JPEG, PNG ou WebP ≤ 5 MB); a imagem é reprocessada |
| DELETE | `/api/v1/stores/{id}/logo` | `STORES_MANAGE` | remove o logo |

### Catálogo — categorias, produtos e adicionais

Catálogo único da empresa (D-024). Toda variação é um item vendável; produto simples tem uma variação sem nome. Valores monetários entram e saem como string decimal. Edição exige `version` (lock otimista).

| Método | Caminho | Permissão | Descrição |
| --- | --- | --- | --- |
| GET / POST | `/api/v1/catalog/categories` | `CATALOG_VIEW` / `CATALOG_MANAGE` | listar / cadastrar (dois níveis; `parentId` para subcategoria; `kitchenStationCode` opcional, D-122) |
| GET / PUT | `/api/v1/catalog/categories/{id}` | `CATALOG_VIEW` / `CATALOG_MANAGE` | consultar / atualizar |
| POST | `/api/v1/catalog/categories/{id}/activate`, `/deactivate` | `CATALOG_MANAGE` | desativar oculta a categoria e os produtos na venda |
| DELETE | `/api/v1/catalog/categories/{id}` | `CATALOG_MANAGE` | só se não houver filhos, produtos nem promoções (`204`) |
| GET / POST | `/api/v1/catalog/products` | `CATALOG_VIEW` / `CATALOG_MANAGE` | listar (paginado; `search`, categoria, tipo, `sellable` para separar cardápio de insumos, ativo; a linha traz `hasRecipe`) / cadastrar (`kitchenStationCode` opcional, prevalece sobre o da categoria, D-122). Ficha técnica: `recipe[].unit` opcional — a quantidade digitada (50 `ML`) é convertida para a unidade do insumo (0,05 L) e a resposta devolve `quantity` convertida mais `inputUnit`/`inputQuantity`; conversões: g↔kg, ml↔l, dz↔un; outras → 400 em `variants[i].recipe[j].unit`. Variação: `purchaseUnit` + `purchaseFactor` (embalagem de compra, os dois juntos), D-126 |
| GET / PUT | `/api/v1/catalog/products/{id}` | `CATALOG_VIEW` / `CATALOG_MANAGE` | consultar / atualizar (a lista de variações substitui a atual) |
| POST | `/api/v1/catalog/products/{id}/activate`, `/deactivate` | `CATALOG_MANAGE` | desativar oculta o produto no PDV, nas comandas e no cardápio; bloqueado se entra em combo ou receita |
| DELETE | `/api/v1/catalog/products/{id}` | `CATALOG_MANAGE` | exclui só se não houver venda, comanda, delivery, estoque, combo, receita ou promoção (`204`); senão, desative |
| POST | `/api/v1/catalog/products/{id}/images` | `CATALOG_MANAGE` | até 8 imagens por produto |
| DELETE | `/api/v1/catalog/products/{id}/images/{imageId}` | `CATALOG_MANAGE` | remove a imagem |
| PUT | `/api/v1/catalog/products/{id}/images/order` | `CATALOG_MANAGE` | a primeira é a principal |
| GET | `/api/v1/catalog/variants` | `CATALOG_VIEW` | seletor (nome, código interno ou código de barras) para combos, receitas, promoções e estoque. Filtro opcional `trackStock=true` |
| GET / POST | `/api/v1/catalog/addon-groups` | `CATALOG_VIEW` / `CATALOG_MANAGE` | grupos reutilizáveis de adicionais. Opção com insumo: `ingredientVariantId` + `ingredientQuantity` (na unidade do insumo, os dois juntos; combo não pode ser insumo); a resposta traz `ingredientName`. Cada adicional vendido baixa o insumo junto com a ficha técnica (D-126) |
| GET / PUT | `/api/v1/catalog/addon-groups/{id}` | `CATALOG_VIEW` / `CATALOG_MANAGE` | consultar / atualizar (a lista de opções substitui a atual) |
| POST | `/api/v1/catalog/addon-groups/{id}/activate`, `/deactivate` | `CATALOG_MANAGE` | desativar deixa de oferecer o grupo na venda |
| DELETE | `/api/v1/catalog/addon-groups/{id}` | `CATALOG_MANAGE` | só se não for usado em produtos |

### Catálogo — preços, promoções e planilha

| Método | Caminho | Permissão | Descrição |
| --- | --- | --- | --- |
| GET / PUT | `/api/v1/catalog/store-prices` | `PRICES_MANAGE` | usa `X-Store-Id`. Preço vazio volta ao preço base; produto indisponível some da venda desta loja |
| GET | `/api/v1/catalog/store-items` | `CATALOG_VIEW` ou `PDV_ACCESS` | itens à venda com preço vigente (loja + melhor promoção no fuso). Produto, variação ou categoria inativos, e produto indisponível na loja, não entram. `search`, `categoryId`, `at` (ISO-8601) |
| GET / POST | `/api/v1/catalog/price-rules` | `PRICES_MANAGE` | listar / cadastrar. Promoções não se acumulam: vale a de menor preço. Só o proprietário cria para todas as lojas |
| GET / PUT | `/api/v1/catalog/price-rules/{id}` | `PRICES_MANAGE` | consultar / atualizar |
| POST | `/api/v1/catalog/price-rules/{id}/activate`, `/deactivate` | `PRICES_MANAGE` | corpo opcional `{reason}` na desativação |
| GET | `/api/v1/catalog/export` | `CATALOG_VIEW` | `format=csv` ou `xlsx` (padrão xlsx). Produtos comuns, sem combos |
| GET | `/api/v1/catalog/import/template` | `CATALOG_MANAGE` | modelo da planilha |
| POST | `/api/v1/catalog/import` | `CATALOG_MANAGE` | multipart `file`. Valida todas as linhas antes de gravar; erro em qualquer linha persiste nada |

### Estoque — saldos, movimentações, transferências e inventário

Usa `X-Store-Id`. Permissões `INVENTORY_VIEW` (consulta) e `INVENTORY_ADJUST` (escrita). Quantidades em string decimal (`numeric(14,3)`); custos em string decimal (`numeric(14,2)`). Motivo `SALE` é recusado no lançamento manual (reservado ao PDV).

| Método | Caminho | Permissão | Descrição |
| --- | --- | --- | --- |
| GET | `/api/v1/stock/balances` | `INVENTORY_VIEW` | saldos da loja (variações com `trackStock`, inclusive zero). `search`. `alertsOnly=true` devolve só itens no mínimo ou abaixo, paginados sobre até 100 variações controladas |
| GET | `/api/v1/stock/alerts` | `INVENTORY_VIEW` | abaixo do mínimo e lotes vencidos ou a vencer em 7 dias (fuso da loja) |
| GET / PUT | `/api/v1/stock/settings` | `INVENTORY_VIEW` / `SETTINGS_MANAGE` | regra da loja para venda com insumo insuficiente: `{shortagePolicy: WARN \| BLOCK \| IGNORE}` (padrão `WARN`). `WARN` vende, devolve `stockWarnings` na venda e o saldo pode ficar negativo; `BLOCK` recusa com `BUSINESS_RULE_VIOLATION`; `IGNORE` vende calado. Auditoria `STOCK_SETTINGS_UPDATED` (D-126) |
| GET / POST | `/api/v1/stock/movements` | `INVENTORY_VIEW` / `INVENTORY_ADJUST` | histórico / lançar. Motivos manuais: `PURCHASE`, `BONUS`, `ADJUSTMENT_IN`, `LOSS`, `CONSUMPTION`, `ADJUSTMENT_OUT`. Quantidade sempre positiva; o sentido vem do motivo |
| GET / POST | `/api/v1/stock/transfers` | `INVENTORY_VIEW` / `INVENTORY_ADJUST` | listar (origem ou destino = loja ativa) / criar (`TRANSFER_OUT` na origem, status `IN_TRANSIT`) |
| GET | `/api/v1/stock/transfers/{id}` | `INVENTORY_VIEW` | consultar |
| POST | `/api/v1/stock/transfers/{id}/receive` | `INVENTORY_ADJUST` | na loja de destino: `TRANSFER_IN` |
| POST | `/api/v1/stock/transfers/{id}/cancel` | `INVENTORY_ADJUST` | na origem, em trânsito: devolve a quantidade |
| GET / POST | `/api/v1/stock/counts` | `INVENTORY_VIEW` / `INVENTORY_ADJUST` | listar / criar rascunho |
| GET / PUT | `/api/v1/stock/counts/{id}` | `INVENTORY_VIEW` / `INVENTORY_ADJUST` | consultar / editar rascunho |
| POST | `/api/v1/stock/counts/{id}/apply` | `INVENTORY_ADJUST` | gera `COUNT_IN`/`COUNT_OUT` contra o saldo atual |
| POST | `/api/v1/stock/counts/{id}/cancel` | `INVENTORY_ADJUST` | descarta rascunho sem movimentar |

```bash
curl -s -H "Authorization: Bearer $TOKEN" -H "X-Store-Id: $STORE" -H 'Content-Type: application/json' \
  -d '{"variantId":"<uuid>","reason":"PURCHASE","quantity":"10","unitCost":"4.50"}' \
  http://localhost:8080/api/v1/stock/movements
```

### Compras — fornecedores e pedidos

Fornecedor é da empresa. Pedido é da loja (`X-Store-Id`). O recebimento gera `PURCHASE` e atualiza o custo médio ponderado.

| Método | Caminho | Permissão | Descrição |
| --- | --- | --- | --- |
| GET / POST | `/api/v1/suppliers` | `INVENTORY_VIEW` / `INVENTORY_ADJUST` | listar (`search`, `active`) / cadastrar. Nome único na empresa; CNPJ opcional e único |
| GET / PUT | `/api/v1/suppliers/{id}` | `INVENTORY_VIEW` / `INVENTORY_ADJUST` | consultar / atualizar (exige `version`) |
| POST | `/api/v1/suppliers/{id}/activate`, `/deactivate` | `INVENTORY_ADJUST` | inativo não entra em pedido novo |
| GET / POST | `/api/v1/purchase-orders` | `INVENTORY_VIEW` / `INVENTORY_ADJUST` | listar (`status`) / cadastrar rascunho. `items[].packaged=true`: quantidade e custo por embalagem de compra da variação (sem embalagem cadastrada → 422); a resposta traz `purchaseUnit` e `purchaseFactor` do item (D-126) |
| GET / PUT | `/api/v1/purchase-orders/{id}` | `INVENTORY_VIEW` / `INVENTORY_ADJUST` | consultar / editar rascunho |
| POST | `/api/v1/purchase-orders/{id}/send` | `INVENTORY_ADJUST` | `DRAFT` → `SENT` |
| POST | `/api/v1/purchase-orders/{id}/receive` | `INVENTORY_ADJUST` | `{items:[{itemId, quantity, lotCode?, expiryDate?}]}`. Parcial → `PARTIALLY_RECEIVED`. Item em embalagem: `quantity` em caixas; entra no estoque `quantity × purchaseFactor` ao custo `unitCost ÷ purchaseFactor` (D-126) |
| POST | `/api/v1/purchase-orders/{id}/cancel` | `INVENTORY_ADJUST` | só se nada tiver sido recebido |
| POST | `/api/v1/purchase-orders/import-xml` | `INVENTORY_ADJUST` | multipart `file` + `confirm` (bool); preview ou DRAFT da NF-e. Cada item traz `unit` (uCom) e `packaged`: verdadeiro quando a unidade da nota (CX/CXA, FD/PCT, DZ) é a embalagem de compra da variação; o pedido criado converte no recebimento (D-126) |
| POST | `/api/v1/purchase-orders/replenishment` | `INVENTORY_ADJUST` | `201`. `{variantIds?}` (vazio = todas as sugestões da loja). Cria **um pedido em rascunho por fornecedor preferido** com a quantidade que completa o estoque-alvo (2 × mínimo); na embalagem do fornecedor arredonda para caixas inteiras; custo = último custo do fornecedor, ou o do cadastro. Devolve `{orders, skipped:[{variantId, displayName, reason}]}` — fica de fora o que já está em pedido aberto (rascunho, enviado, recebido em parte), não tem fornecedor preferido ou tem fornecedor inativo. Não envia nada ao fornecedor (D-127) |
| GET / PUT | `/api/v1/stock/variants/{variantId}/suppliers` | `INVENTORY_VIEW` / `INVENTORY_ADJUST` | fornecedores da variação: `{suppliers:[{supplierId, preferred?, supplierCode?, purchaseUnit?, purchaseFactor?, leadTimeDays?}]}`; a lista substitui a atual; um só preferido (com um fornecedor só, ele vira o preferido); a resposta traz `supplierName`, `lastCost` (custo da unidade de estoque no último recebimento) e `lastReceivedAt`. O recebimento de pedido atualiza o último custo e cria o vínculo que faltar (D-127) |

### Caixa — terminais e sessões

Usa `X-Store-Id`. Valores monetários em string decimal. Enquanto a sessão está `OPEN`, a API omite `expectedCash` (fechamento cego).

| Método | Caminho | Permissão | Descrição |
| --- | --- | --- | --- |
| GET / POST | `/api/v1/cash/registers` | `CASHIER_OPEN`/`PDV_ACCESS` / `SETTINGS_MANAGE` | listar / cadastrar terminal da loja |
| PUT | `/api/v1/cash/registers/{id}` | `SETTINGS_MANAGE` | renomear (exige `version`) |
| POST | `/api/v1/cash/registers/{id}/activate`, `/deactivate` | `SETTINGS_MANAGE` | ativar / desativar |
| GET | `/api/v1/cash/sessions/current` | `CASHIER_OPEN` ou `PDV_ACCESS` | sessão `OPEN` do operador na loja; sem esperado. `serviceFeeTotal` soma a taxa de serviço das vendas concluídas da sessão (D-124) |
| GET | `/api/v1/cash/sessions` | `CASHIER_OPEN` | histórico (`status`) |
| GET | `/api/v1/cash/sessions/{id}` | `CASHIER_OPEN` | consultar (esperado só se `CLOSED`) |
| POST | `/api/v1/cash/sessions` | `CASHIER_OPEN` | `{registerId, openingFund}` abrir turno |
| POST | `/api/v1/cash/sessions/{id}/supply` | `CASHIER_OPEN` | `{amount, notes?}` |
| POST | `/api/v1/cash/sessions/{id}/withdraw` | `CASHIER_WITHDRAW` | `{amount, notes?, pin?}` |
| POST | `/api/v1/cash/sessions/{id}/close` | `CASHIER_OPEN` | `{countedCash}` — o servidor calcula esperado e diferença |
| POST | `/api/v1/cash/sessions/{id}/reopen` | `ROLE_OWNER` ou `ROLE_MANAGER` | `{reason}` reabrir sessão fechada |

### PDV — contexto, vendas e pagamentos

Usa `X-Store-Id`. `POST /sales` e `POST /sales/{id}/pay` exigem `Idempotency-Key` (8–64, `[A-Za-z0-9._-]`). Preços vêm do catálogo no momento da finalização. A tela do PDV pagina `store-items`, consulta `GET /pos/items/{variantId}` quando há adicional obrigatório e imprime o comprovante no cupom `.print-ticket` (D-107). A mesma chave cobre a retentativa da mesma intenção de pagamento.

| Método | Caminho | Permissão | Descrição |
| --- | --- | --- | --- |
| GET | `/api/v1/pos/context` | `PDV_ACCESS` | sessão, formas ativas, categorias e favoritos |
| GET | `/api/v1/pos/categories` | `PDV_ACCESS` ou `TAB_MANAGE` | categorias ativas (`id`, `name`, `parentId`) para filtrar PDV, comanda e quiosque (D-120) |
| GET | `/api/v1/pos/items/{variantId}` | `PDV_ACCESS` ou `TAB_MANAGE` | item vendável com grupos de adicionais (sem os insumos) e `ingredients`: nomes da ficha técnica para os atalhos "Sem X" da observação, que não mudam a baixa (D-126). A venda (`SaleResponse`, também dentro da comanda fechada) traz `stockWarnings` quando a loja avisa e vende com insumo faltando |
| POST / DELETE | `/api/v1/pos/favorites`, `/api/v1/pos/favorites/{variantId}` | `PDV_ACCESS` | favoritos do operador |
| GET / POST | `/api/v1/payment-methods` | `PDV_ACCESS`/`CASHIER_OPEN` / `SETTINGS_MANAGE` | listar (completa as formas padrão que faltam) / cadastrar |
| PUT | `/api/v1/payment-methods/{id}` | `SETTINGS_MANAGE` | atualizar; PIX sempre `requiresConfirmation` |
| POST | `/api/v1/payment-methods/{id}/activate`, `/deactivate` | `SETTINGS_MANAGE` | ativar / desativar |
| GET | `/api/v1/sales` | `PDV_ACCESS` | listar (`status`, `sessionId`) |
| GET | `/api/v1/sales/{id}` | `PDV_ACCESS` | consultar |
| POST | `/api/v1/sales` | `PDV_ACCESS` | sem `payments`: `SUSPENDED`; com pagamentos: conclui ou `AWAITING_PAYMENT` (PIX) |
| POST | `/api/v1/sales/{id}/pay` | `PDV_ACCESS` | pagar venda suspensa |
| POST | `/api/v1/sales/{id}/cancel` | `PDV_ACCESS` | concluída exige `PDV_CANCEL_ITEM`; devolve estoque e dinheiro |
| POST | `/api/v1/payments/{id}/confirm` | `PDV_ACCESS` | confirma PIX pendente (operador, sessão aberta) |

No frontend, **Adicionar à comanda** (D-094) reutiliza os endpoints de comandas (`GET/POST /tabs`, `POST /tabs/{id}/items`, `POST /tabs/{id}/send`) com `TAB_MANAGE`; não há endpoint novo no PDV.

### Clientes — `/api/v1/customers`

Cliente é da empresa (sem `store_id`). `PDV_ACCESS` / `TAB_MANAGE` / `FINANCE_VIEW` consultam; escrita exige `CUSTOMERS_MANAGE`.

| Método | Caminho | Auth | Descrição |
| --- | --- | --- | --- |
| GET | `/api/v1/customers` | `CUSTOMERS_MANAGE`, `PDV_ACCESS`, `TAB_MANAGE`, `FINANCE_VIEW` | listar (`search`, `active`) |
| GET | `/api/v1/customers/{id}` | idem | consultar com pontos, fiado, ticket médio e endereços |
| POST / PUT | `/api/v1/customers`, `/api/v1/customers/{id}` | `CUSTOMERS_MANAGE` | cadastrar / atualizar (`version` na edição) |
| POST | `/api/v1/customers/quick` | `CUSTOMERS_MANAGE`, `PDV_ACCESS`, `TAB_MANAGE` | cadastro rápido `{name, phone, document?}`: telefone brasileiro com DDD e CPF com dígitos verificadores; telefone ou CPF já cadastrado → `409 DUPLICATE_VALUE`; devolve a ficha reduzida (`id`, `name`, `phoneHint`, `active`); limite de fiado zero (D-121) |
| POST | `/api/v1/customers/{id}/activate`, `/deactivate` | `CUSTOMERS_MANAGE` | ativar / desativar |
| GET | `/api/v1/customers/{id}/export` | `CUSTOMERS_MANAGE` | exportar dados pessoais (LGPD) |
| POST | `/api/v1/customers/{id}/anonymize` | `CUSTOMERS_MANAGE` | anonimizar PII, endereços e consentimento; irreversível |
| POST / PUT / DELETE | `/api/v1/customers/{id}/addresses` | `CUSTOMERS_MANAGE` | endereços múltiplos |
| POST | `/api/v1/customers/{id}/credit-adjust` | `CUSTOMERS_MANAGE` | ajuste manual de fiado (valor com sinal) |
| POST | `/api/v1/customers/{id}/loyalty-adjust` | `CUSTOMERS_MANAGE` | ajuste manual de pontos |
| GET / POST | `/api/v1/campaigns` | `CUSTOMERS_MANAGE` | campanhas |
| POST | `/api/v1/campaigns/{id}/send` | `CUSTOMERS_MANAGE` | envia só a clientes com `marketingConsent` (RN-LGPD-01) |

`POST /sales` aceita `customerId` e `STORE_CREDIT` (fiado). Sem cliente, fiado é recusado.

### Financeiro — `/api/v1/finance`

| Método | Caminho | Auth | Descrição |
| --- | --- | --- | --- |
| GET / POST | `/api/v1/finance/categories` | `FINANCE_VIEW` / `FINANCE_MANAGE` | categorias (`INCOME`, `COGS`, `EXPENSE`) |
| POST | `/api/v1/finance/categories/{id}/activate`, `/deactivate` | `FINANCE_MANAGE` | ativar / desativar |
| GET / POST | `/api/v1/finance/cost-centers` | `FINANCE_VIEW` / `FINANCE_MANAGE` | centros de custo |
| GET / POST | `/api/v1/finance/receivables` | `FINANCE_VIEW` / `FINANCE_MANAGE` | contas a receber (`search`, `overdue`); venda no fiado gera AR automaticamente |
| POST | `/api/v1/finance/receivables/{id}/settle`, `/reconcile` | `FINANCE_MANAGE` | baixa integral (recorrência clona a próxima) / conciliação |
| GET / POST | `/api/v1/finance/payables` | `FINANCE_VIEW` / `FINANCE_MANAGE` | contas a pagar (`search`, `overdue`); recebimento de compra gera AP |
| POST | `/api/v1/finance/payables/{id}/settle`, `/reconcile` | `FINANCE_MANAGE` | baixa / conciliação |
| GET | `/api/v1/finance/commissions` | `FINANCE_VIEW` | comissões da venda (`store_settings.commission_percent`) |
| POST | `/api/v1/finance/commissions/{id}/settle` | `FINANCE_MANAGE` | baixar comissão |
| GET / PUT | `/api/v1/finance/settings` | `FINANCE_VIEW` / `FINANCE_MANAGE` | percentual de comissão da loja ativa |
| GET | `/api/v1/finance/cash-flow?from&to&allStores` | `FINANCE_VIEW` | entradas (pagamentos confirmados ≠ fiado + AR baixadas) − saídas (AP + comissões baixadas) |
| GET | `/api/v1/finance/dre?from&to&allStores` | `FINANCE_VIEW` | receita (vendas concluídas) − CMV − despesas. `expenses` inclui comissões baixadas; `commissions` repete essa parcela sem alterar o lucro. `serviceFees` mostra a taxa de serviço já incluída em `revenue` (D-124) |
| GET | `/api/v1/finance/reading?from&to&allStores` | `FINANCE_VIEW` | mesma leitura do DRE e do fluxo, mais aging dos títulos em aberto, baixas por categoria, fiado em aberto por cliente e movimentos do período (até 80 por origem) |
| GET | `/api/v1/finance/supplier-options` | `FINANCE_VIEW` | id e nome dos fornecedores ativos, para o lançamento de conta a pagar |

```bash
curl -s -H "Authorization: Bearer $TOKEN" -H "X-Store-Id: $STORE" -H "Idempotency-Key: venda-caixa-01" \
  -H 'Content-Type: application/json' \
  -d '{"items":[{"variantId":"<uuid>","quantity":"1"}],"payments":[{"paymentMethodId":"<uuid>","amount":"8.90","receivedAmount":"10.00"}]}' \
  http://localhost:8080/api/v1/sales
```

### Mesas — `/api/v1/dining-tables`

Usa `X-Store-Id`. Status: `FREE`, `OCCUPIED`, `AWAITING_PAYMENT`, `RESERVED`.

| Método | Caminho | Permissão | Descrição |
| --- | --- | --- | --- |
| GET | `/api/v1/dining-tables` | `TAB_MANAGE` | mapa da loja. A mesa pode ter várias comandas (D-125): `openTabCount`, `openTotal` e `openTabs[]` (`id`, `number`, `guestName`, `status`, `total`, da mais antiga para a mais nova); `openTabId`/`openTabNumber` apontam para a mais antiga. `status` é derivado das comandas: livre sem comandas, aguardando pagamento quando todas estão em pré-conta, senão ocupada |
| POST | `/api/v1/dining-tables` | `SETTINGS_MANAGE` | cadastrar (`name`, `seats`, `posX`, `posY`) |
| PUT | `/api/v1/dining-tables/{id}` | `SETTINGS_MANAGE` | alterar nome/lugares (`version`) |
| POST | `/api/v1/dining-tables/layout` | `SETTINGS_MANAGE` | reposicionar (`[{id, posX, posY, version}]`) |
| POST | `/api/v1/dining-tables/{id}/activate`, `/deactivate` | `SETTINGS_MANAGE` | ativar / desativar (só mesa livre) |
| POST | `/api/v1/dining-tables/{id}/reserve`, `/unreserve` | `TAB_MANAGE` | reservar mesa livre / liberar reserva |
| GET | `/api/v1/dining-tables/{id}/tabs` | `TAB_MANAGE` | comandas abertas da mesa (`tabs[]` completas), `subtotal`, `serviceFee` e `total` da mesa (D-125) |
| POST | `/api/v1/dining-tables/{id}/check` | `TAB_MANAGE` | pré-conta da mesa: toda comanda aberta com itens passa a aguardar pagamento. Mesa sem comandas com itens → 422 |
| POST | `/api/v1/dining-tables/{id}/close` | `TAB_MANAGE` | `Idempotency-Key` obrigatório; `{payments, tabIds?, notes?}`. Sem `tabIds`, entram todas as comandas abertas com itens. A soma dos pagamentos deve ser igual ao total das comandas (sem desconto; 422 se diferente). Gera **uma venda por comanda**: os pagamentos são repartidos na ordem das comandas e o troco em dinheiro fica na parte que encerra o pagamento. Forma de pagamento que exige confirmação (PIX integrado) não é repartida: 422 com mais de uma comanda. Resposta `{tableId, tabs[] (cada uma com sale), total, changeAmount}`; auditoria `DINING_TABLE_CLOSED` |

### Comandas — `/api/v1/tabs`

`TAB_MANAGE`. Tipos: `TABLE`, `STANDALONE`, `NOMINAL`, `QR_CODE`, `ID_CARD`. `DELIVERY` continua recusado em `POST /tabs` (D-048/D-050); o checkout público cria a comanda internamente. Fechamento exige `Idempotency-Key` e gera `sale` com preços travados (D-041); estoque baixa nesse momento (D-042).

| Método | Caminho | Descrição |
| --- | --- | --- |
| GET | `/api/v1/tabs` | paginado; filtro `status` |
| GET | `/api/v1/tabs/{id}` | consultar |
| POST | `/api/v1/tabs` | abrir. `TABLE` exige `tableId`; `NOMINAL` exige `guestName`; `ID_CARD` exige `cardCode`; `customerId` opcional (cliente ativo) |
| PUT | `/api/v1/tabs/{id}/service-fee` | `{waived, reason}`: remove (`true`) ou reativa (`false`) a taxa de serviço; `reason` obrigatório (400 sem ele). Qualquer operador com `TAB_MANAGE`; auditoria `TAB_SERVICE_FEE_CHANGED` com o motivo. Comanda sem taxa → 422 (D-124) |
| PUT | `/api/v1/tabs/{id}/customer` | `{customerId}` vincula; `{customerId: null}` desvincula. A resposta traz só `customerId` e `customerName` (D-121) |
| PUT | `/api/v1/tabs/{id}` | pessoas, nome, observação, CPF/CNPJ |
| POST | `/api/v1/tabs/{id}/items` | lançar (`variantId`, `quantity`, `notes`, `addonIds`) |
| PUT | `/api/v1/tabs/{id}/items/{itemId}` | quantidade/observação; após envio alerta o KDS |
| POST | `/api/v1/tabs/{id}/items/{itemId}/cancel` | cancelar item |
| POST | `/api/v1/tabs/{id}/send` | enviar selecionados à cozinha (`itemIds`, `stationId` opcional) |
| POST | `/api/v1/tabs/{id}/check` | pré-conta |
| POST | `/api/v1/tabs/{id}/resume` | voltar ao atendimento |
| POST | `/api/v1/tabs/{id}/transfer` | `{tableId}` de qualquer mesa ativa, inclusive ocupada (ela passa a ter mais uma comanda); o estado das duas mesas é recalculado (D-125) |
| POST | `/api/v1/tabs/{id}/merge` | `{sourceTabId}` — origem fecha vazia |
| POST | `/api/v1/tabs/{id}/split` | `{itemIds}` — nova comanda na mesma mesa (`TABLE`); comanda sem mesa gera `STANDALONE` (D-125) |
| POST | `/api/v1/tabs/{id}/items/move` | `{targetTabId, itemIds}`: move itens não faturados nem cancelados para outra comanda aberta da loja (mesma mesa ou outra). Recalcula a isenção da taxa de serviço no destino. Resposta: a comanda de origem. Auditoria `TAB_ITEMS_MOVED` (D-125) |
| POST | `/api/v1/tabs/{id}/close` | faturar total ou `itemIds`; `{payments, discountAmount?, surchargeAmount?, customerId?}`. Sem `customerId`, a venda recebe o cliente da comanda (D-121). A taxa de serviço dos itens faturados é calculada no servidor e gravada em `sale.serviceFeeAmount`, com `waiterId` = quem abriu a comanda; os pagamentos devem cobrir o `total` com a taxa (D-124) |
| POST | `/api/v1/tabs/{id}/cancel` | cancelar comanda sem itens faturados |

Taxa de serviço (D-124): `GET /api/v1/dining/service-fee` (`TAB_MANAGE` ou `SETTINGS_MANAGE`) e `PUT` (`SETTINGS_MANAGE`, `{enabled, percent}` de 0 a 30) da loja ativa; vale para comandas abertas depois. A comanda devolve `serviceFeePercent` (ausente = sem taxa), `serviceFeeWaived`, `serviceFeeReason` e `serviceFeeAmount` (já somado ao `total`); cada item traz `serviceFeeExempt`. Categoria e produto aceitam `serviceFeeExempt`. A venda devolve `serviceFeeAmount` e `waiterId`.

```bash
curl -s -H "Authorization: Bearer $TOKEN" -H "X-Store-Id: $STORE" \
  -H 'Content-Type: application/json' \
  -d '{"type":"TABLE","tableId":"<uuid>","covers":2}' \
  http://localhost:8080/api/v1/tabs
```

### Cozinha — `/api/v1/kitchen`

| Método | Caminho | Permissão | Descrição |
| --- | --- | --- | --- |
| GET | `/api/v1/kitchen/stations` | `KITCHEN_VIEW` / `TAB_MANAGE` / `SETTINGS_MANAGE` / `CATALOG_MANAGE` | lista; na primeira consulta da loja semeia as 5 estações padrão. A primeira ativa na ordem é a padrão |
| POST | `/api/v1/kitchen/stations` | `SETTINGS_MANAGE` | cadastrar |
| PUT | `/api/v1/kitchen/stations/{id}` | `SETTINGS_MANAGE` | alterar (`version`) |
| POST | `/api/v1/kitchen/stations/{id}/activate`, `/deactivate` | `SETTINGS_MANAGE` | ativar / desativar |
| GET | `/api/v1/kitchen/tickets` | `KITCHEN_VIEW` | abertos; `stationId` opcional; atraso calculado no servidor |

O envio à cozinha (comanda, QR da mesa e aceite do delivery) abre **um ticket por estação**. Sem `stationId` no envio, cada item vai para a estação ativa do código do produto, da categoria ou da categoria pai, nessa ordem; sem nenhuma, para a estação padrão da loja. Com `stationId`, todos os itens vão para ela (D-122).
| POST | `/api/v1/kitchen/tickets/{id}/advance` | `KITCHEN_VIEW` | avançar o ticket (`NEW`→`PREPARING`→`READY`→`DELIVERED`) |
| POST | `/api/v1/kitchen/tickets/{id}/items/{itemId}/advance` | `KITCHEN_VIEW` | avançar um item |

### Tempo real

| Caminho | Auth | Descrição |
| --- | --- | --- |
| `/ws/stomp` | JWT no frame `CONNECT` | broker simples `/topic`. Tópicos `/topic/store.{storeId}.kitchen` (`KITCHEN_VIEW`), `/topic/store.{storeId}.floor` (`TAB_MANAGE`) e `/topic/store.{storeId}.delivery` (`DELIVERY_MANAGE`). HTTP `/ws/**` é público; o interceptor STOMP autentica. Cliente não envia (`SEND` recusado). |

### Cardápio público e delivery

Rotas públicas (sem JWT; tenant derivado do slug):

| Método | Caminho | Auth | Descrição |
| --- | --- | --- | --- |
| GET | `/api/v1/public/stores/{slug}` | pública | loja, endereço, horário, aberto agora, taxas, formas CASH/PIX e `storefrontTheme` (`LIGHT` ou `DARK`) |
| GET | `/api/v1/public/stores/{slug}/menu` | pública | itens vendáveis (`search`, `categoryId`) |
| GET | `/api/v1/public/stores/{slug}/categories` | pública | categorias ativas |
| GET | `/api/v1/public/stores/{slug}/items/{variantId}` | pública | item + adicionais |
| POST | `/api/v1/public/stores/{slug}/quote` | pública | taxas, cupom e total |
| POST | `/api/v1/public/stores/{slug}/checkout` | pública | cria pedido; `paymentKind` ou `payments` (1–2 de CASH/PIX/DEBIT/CREDIT) + `changeFor` opcional. Um meio usa o total do servidor (inclui taxa de entrega). CEP gravado com 8 dígitos. Grava/atualiza cliente; WhatsApp de recebido; `Idempotency-Key` obrigatório |
| GET | `/api/v1/public/stores/{slug}/orders?phone=` | pública | últimos 30 dias do telefone (máx. 20; resumo) |
| GET | `/api/v1/public/stores/{slug}/orders/{code}` | pública | acompanhamento pelo código (com histórico) |
| GET | `/api/v1/public/cep/{cep}` | pública | logradouro, complemento, bairro, cidade e UF (ViaCEP) |

Operação (`DELIVERY_MANAGE`, loja do `X-Store-Id`):

| Método | Caminho | Descrição |
| --- | --- | --- |
| GET | `/api/v1/delivery/orders` | Quadro; filtro `status`. Sem filtro: até 100 pedidos em aberto e os 20 mais recentes de cada situação encerrada (entregue, recusado, cancelado) |
| GET | `/api/v1/delivery/orders/{id}` | detalhe + histórico |
| POST | `/api/v1/delivery/orders/{id}/accept` | aceita, reserva→baixa se configurado, tickets de cozinha |
| POST | `/api/v1/delivery/orders/{id}/reject` | recusa e libera estoque |
| POST | `/api/v1/delivery/orders/{id}/preparing`, `/ready` | avanço manual |
| POST | `/api/v1/delivery/orders/{id}/dispatch` | `{courierId}` (somente entrega) |
| POST | `/api/v1/delivery/orders/{id}/deliver` | faturamento (caixa aberto) + baixa se configurada |
| POST | `/api/v1/delivery/orders/{id}/step-back` | `{reason}` obrigatório: volta uma etapa (`PREPARING→ACCEPTED`, `READY→PREPARING`, `DISPATCHED→READY`, este último limpando entregador e `dispatchedAt`); outras situações → 422. Grava histórico e auditoria `DELIVERY_ORDER_STEPPED_BACK`; não avisa o cliente (D-123) |
| POST | `/api/v1/delivery/orders/{id}/cancel` | cancela pedido aberto |

Configuração (`DELIVERY_MANAGE` e/ou `SETTINGS_MANAGE`): `GET/PUT /delivery/settings` (inclui `acceptingOrders`, `open` e `storefrontTheme`), `PUT /delivery/accepting-orders` (`{acceptingOrders, version}`), `/hours`, `/zones`, `/couriers`, `/coupons` (`GET` lista, `POST` cria, `PUT /{id}` altera, `DELETE /{id}` exclui). Zona traz taxa, pedido mínimo, prazo e prefixos de CEP; entregador traz telefone; cupom traz tipo (`PERCENT` ou `FIXED`), valor, mínimo e validade. Excluir devolve erro de regra se o cadastro já entrou em algum pedido; a desativação no próprio cadastro tira o item de pedidos novos e preserva o histórico. `GET/PUT /whatsapp/templates` (modelos por status do cliente e novo pedido da loja), `/whatsapp/integration` (`credentialsConfigured`); `GET /whatsapp/logs?status=`; `GET /whatsapp/queue/summary`; `POST /whatsapp/logs/{id}/retry`. Cardápio público: `GET /public/stores/{slug}/loyalty?phone=` devolve `{enabled, points, reaisPerPoint}`; com o programa desligado o checkout recusa resgate. A lista por telefone não traz código de rastreio; o detalhe `GET /public/stores/{slug}/orders/{code}?phone=` exige o telefone e omite documento e endereço. Webhook PSP stub: `POST /api/v1/public/webhooks/payments/{tenantId}/stub` (`X-Webhook-Secret` da empresa). Segredos: `GET /company/webhook-secrets`.

Mudanças de status do kanban (`accept`, `preparing`, `ready`, `dispatch`, `deliver`, `reject`, `cancel`) disparam WhatsApp ao telefone do pedido; falha só registra log (D-054, D-093).

### Mídia pública

| Método | Caminho | Auth | Descrição |
| --- | --- | --- | --- |
| GET | `/api/v1/public/media/{id}-{lg ou sm}.{jpg ou png}` | pública | imagem reprocessada; cache imutável de 1 ano |

### Usuários e catálogo de acesso

| Método | Caminho | Permissão | Descrição |
| --- | --- | --- | --- |
| GET | `/api/v1/users` | `USERS_MANAGE` | paginado; filtros `search` (nome/e-mail), `status`, `role`, `storeId`; ordenação `fullName`, `email`, `createdAt`, `status` |
| GET / POST | `/api/v1/users`, `/api/v1/users/{id}` | `USERS_MANAGE` | cadastro com senha provisória; e-mail não é alterável |
| PUT | `/api/v1/users/{id}` | `USERS_MANAGE` | `{fullName, phone, roles, storeIds, permissionOverrides, maxDiscountPercent?, operationPin?, version}`. PIN 4–6 dígitos; a API devolve `hasOperationPin`, nunca o hash |
| POST | `/api/v1/users/{id}/activate`, `/deactivate` | `USERS_MANAGE` | desativar revoga sessões; não é possível desativar a si mesmo nem o último proprietário ativo |
| POST | `/api/v1/users/{id}/reset-password` | `USERS_MANAGE` | `{newPassword}` provisória; revoga sessões |
| GET | `/api/v1/access/roles`, `/api/v1/access/permissions` | `USERS_MANAGE` | catálogo de papéis (com permissões) e permissões |

Regras de concessão: ninguém concede papel, permissão ou loja que não possui; só proprietários concedem `OWNER` ou gerenciam proprietários. Violação → `403 FORBIDDEN`.

### Auditoria

| Método | Caminho | Permissão | Descrição |
| --- | --- | --- | --- |
| GET | `/api/v1/audit-logs` | `AUDIT_VIEW` | paginado (máx. 100); filtros `action`, `entityType`, `entityId`, `actorId`, `storeId`, `from`, `to` (instantes ISO-8601); padrão `createdAt desc` |

### Dashboard e relatórios — `/api/v1`

| Método | Caminho | Permissão | Descrição |
| --- | --- | --- | --- |
| GET | `/api/v1/dashboard` | `REPORTS_VIEW` | `from`, `to`, `allStores`; vendas (hora, pagamento, canal), produtos, estoque, financeiro, operação e equipe com `operatorName` |
| GET | `/api/v1/reports` | `REPORTS_VIEW` | `kind` (`SALES`/`PRODUCTS`/`STOCK`/`CASH`/`FINANCE`/`DELIVERY`/`COMMISSIONS`/`AUDIT`/`MARGIN`/`ABC`/`SERVICE_FEES`; este último por garçom: vendas, consumo sem a taxa e taxa), `from`, `to`, `allStores` |
| GET | `/api/v1/reports/export` | `REPORTS_VIEW` | mesmos filtros + `format` (`csv`/`xlsx`/`pdf`); arquivo em anexo |
| POST | `/api/v1/reviews` | `REPORTS_VIEW` ou `PDV_ACCESS` ou `DELIVERY_MANAGE` | `{saleId, rating 1–5, comment?}`; uma por venda concluída |
| GET | `/api/v1/reviews` | idem | `saleId` |

### Plataforma (administrador da plataforma)

| Método | Caminho | Auth | Descrição |
| --- | --- | --- | --- |
| GET | `/api/v1/platform/tenants` | `ROLE_PLATFORM_ADMIN` | empresas, paginado; `search` por nome ou CNPJ |
| GET | `/api/v1/platform/tenants/{id}` | `ROLE_PLATFORM_ADMIN` | consultar empresa |
| PUT | `/api/v1/platform/tenants/{id}` | `ROLE_PLATFORM_ADMIN` | atualiza o cadastro (`CompanyUpdateRequest`). O CNPJ não muda e a situação não entra neste pedido |
| GET | `/api/v1/platform/tenants/{id}/stores` | `ROLE_PLATFORM_ADMIN` | lojas: nome, tipo, situação e data. Sem documento, contato ou endereço |
| GET | `/api/v1/platform/tenants/{id}/users` | `ROLE_PLATFORM_ADMIN` | usuários: nome, e-mail, papéis, situação e último acesso. Sem telefone, senha, PIN ou permissão individual |
| GET | `/api/v1/platform/tenants/{id}/usage` | `ROLE_PLATFORM_ADMIN` | lojas e usuários ativos contra o teto do plano. Sem assinatura, os tetos vêm nulos |
| GET | `/api/v1/platform/tenants/{id}/history` | `ROLE_PLATFORM_ADMIN` | histórico administrativo desta empresa, paginado. Sem venda, cliente, estoque, cozinha, JSON bruto ou IP |
| POST | `/api/v1/platform/tenants` | `ROLE_PLATFORM_ADMIN` | `{company, store, owner}` em uma transação: empresa, trial Basic 14 dias, primeira loja e proprietário (senha provisória). Falha em qualquer parte desfaz tudo |
| GET | `/api/v1/platform/plans` | `ROLE_PLATFORM_ADMIN` | catálogo de planos |
| POST | `/api/v1/platform/plans` | `ROLE_PLATFORM_ADMIN` | criar plano |
| PUT | `/api/v1/platform/plans/{id}` | `ROLE_PLATFORM_ADMIN` | atualizar plano (`version`) |
| GET | `/api/v1/platform/subscriptions` | `ROLE_PLATFORM_ADMIN` | assinaturas de todas as empresas |
| GET | `/api/v1/platform/subscriptions/{id}` | `ROLE_PLATFORM_ADMIN` | consultar assinatura |
| POST | `/api/v1/platform/subscriptions/{id}/change-plan` | `ROLE_PLATFORM_ADMIN` | `{planId, billingCycle}` |
| POST | `/api/v1/platform/subscriptions/{id}/payments` | `ROLE_PLATFORM_ADMIN` | `{amount, paid, reference?}` |
| GET | `/api/v1/platform/subscriptions/{id}/payments` | `ROLE_PLATFORM_ADMIN` | histórico de cobranças |
| POST | `/api/v1/platform/subscriptions/{id}/mark-delinquent` | `ROLE_PLATFORM_ADMIN` | `PAST_DUE` + suspende a empresa |
| POST | `/api/v1/platform/subscriptions/{id}/reactivate` | `ROLE_PLATFORM_ADMIN` | reativa assinatura e empresa |
| POST | `/api/v1/platform/billing/process-overdue` | `ROLE_PLATFORM_ADMIN` | marca cobranças vencidas e suspende |
| GET | `/api/v1/platform/metrics` | `ROLE_PLATFORM_ADMIN` | MRR, contagens de assinatura e empresas |
| GET | `/api/v1/platform/audit-logs` | `ROLE_PLATFORM_ADMIN` | auditoria da plataforma, paginada: ações da plataforma ou fatos do administrador da plataforma. Sem JSON bruto, IP ou segredo. A edição feita pelo proprietário da empresa não entra |
| GET | `/api/v1/platform/admins` | `ROLE_PLATFORM_ADMIN` | administradores. Sem hash, tentativas de login ou token |
| POST | `/api/v1/platform/admins` | `ROLE_PLATFORM_ADMIN` | `{fullName, email, password}` provisória, com troca obrigatória. O e-mail é único também entre usuários de empresa |
| POST | `/api/v1/platform/admins/{id}/deactivate` | `ROLE_PLATFORM_ADMIN` | desativa e revoga as sessões. Recusa a própria conta e o último administrador ativo |
| POST | `/api/v1/platform/admins/{id}/activate` | `ROLE_PLATFORM_ADMIN` | reativa o administrador |

A interface fica em `/plataforma`, `/plataforma/empresas`, `/plataforma/empresas/{id}`, `/plataforma/planos`, `/plataforma/auditoria` e `/plataforma/administradores`. O segredo de webhook continua fora da interface. `GET /audit-logs` da empresa não é esta trilha.

### Totem por link de dispositivo (D-129)

| Método | Caminho | Auth | Descrição |
| --- | --- | --- | --- |
| GET | `/api/v1/kiosk/devices` | `SETTINGS_MANAGE` | totens da loja: `{id, name, active, lastUsedAt, createdAt, revokedAt}` (sem token) |
| POST | `/api/v1/kiosk/devices` | `SETTINGS_MANAGE` | `201`. `{name}`; devolve o `token` **só nesta resposta**; até 20 ativos por loja (422) |
| POST | `/api/v1/kiosk/devices/{id}/revoke` | `SETTINGS_MANAGE` | revoga na hora, sem volta; auditoria `KIOSK_DEVICE_REVOKED` |
| GET | `/api/v1/public/kiosk/{token}` | pública | `{storeName, deviceName, items[]}` (cardápio da loja); token inválido ou revogado → 404 |
| POST | `/api/v1/public/kiosk/{token}/orders` | pública | `201`. `Idempotency-Key` obrigatório; `{guestName, items:[{variantId, quantity, notes?, addonIds?}]}` (1 a 50 itens; sem nome → 422). Abre comanda `KIOSK`, envia à cozinha e devolve só `{number, guestName, total, items}`. Pagamento no caixa (`POST /tabs/{id}/close`) |

`POST /api/v1/tabs` recusa `type: KIOSK` (422).

### Resumo do fechamento do dia — `/api/v1/daily-summary` (D-128)

| Método | Caminho | Auth | Descrição |
| --- | --- | --- | --- |
| GET | `/recipients` | `SETTINGS_MANAGE` | destinatários da loja: `{id, name, phone, models[], active, consentAt, version}` |
| POST | `/recipients` | `SETTINGS_MANAGE` | `201`. `{name, phone, models: [FINANCIAL\|STOCK\|OPERATIONS], active?, consent}`; `consent=true` obrigatório (422 em `consent`); telefone com DDD, gravado como `55` + DDD + número (422 em `phone`); telefone repetido na loja → 422 |
| PUT | `/recipients/{id}` | `SETTINGS_MANAGE` | mesmo corpo; trocar o telefone exige `consent=true` de novo |
| DELETE | `/recipients/{id}` | `SETTINGS_MANAGE` | `204`; os envios antigos ficam, sem o vínculo |
| GET | `/preview?date=` | `SETTINGS_MANAGE` ou `REPORTS_VIEW` | `{date, from, to, messages:[{model, title, text}]}`; sem data, hoje no fuso da loja. O dia vai da abertura do primeiro caixa da data ao fechamento do último (ou agora, com caixa aberto) |
| POST | `/send` | `SETTINGS_MANAGE` | “Enviar agora”: `{date?, models?, recipientIds?}`; reenvia mesmo o que já saiu, grava `DAILY_SUMMARY_SENT` na auditoria e devolve `{date, messages, recipients}`; sem destinatário ativo → 422 |
| GET | `/dispatches` | `SETTINGS_MANAGE` | últimos 50 envios: `{date, model, destination, trigger: AUTO\|MANUAL, notificationId, createdAt}` |

Envio automático: ao fechar o último caixa aberto da loja (`POST /cash/sessions/{id}/close`), depois do commit, cada destinatário ativo recebe os modelos marcados, uma única vez por loja, dia, modelo e destinatário. As mensagens entram na fila do WhatsApp (`/whatsapp/logs`, modelos `DAILY_FINANCIAL`, `DAILY_STOCK`, `DAILY_OPERATIONS`, editáveis em `/whatsapp/templates` com `{title}`, `{store}`, `{date}`, `{summary}`). Falha de envio não afeta o fechamento.

### Offline, QR da mesa, insights e assistente — `/api/v1`

| Método | Caminho | Auth | Descrição |
| --- | --- | --- | --- |
| GET | `/api/v1/offline/snapshot` | `PDV_ACCESS` | catálogo da loja e formas ativas para o PDV offline |
| POST | `/api/v1/offline/sales` | `PDV_ACCESS` | venda offline; `Idempotency-Key` obrigatório; só dinheiro, vale ou fiado |
| GET | `/api/v1/public/tables/{token}` | pública | cardápio da mesa pelo `qr_token`. Não revela as comandas abertas na mesa (D-125) |
| POST | `/api/v1/public/tables/{token}/orders` | pública | `{guestName, items[]}`; `guestName` obrigatório (422 sem ele). Lança na comanda aberta da mesa com o mesmo nome (sem diferenciar maiúsculas) ou abre uma nova comanda do cliente na mesa, e envia à cozinha (D-125) |
| GET | `/api/v1/insights/replenishment` | `INVENTORY_VIEW` | itens no mínimo, com quantidade sugerida até o estoque-alvo (2 × mínimo) e o fornecedor preferido (`supplierId`, `supplierName`, `supplierCode`, `lastCost`, `purchaseUnit`, `purchaseFactor`, `leadTimeDays`), D-127 |
| GET | `/api/v1/insights/upsell` | `PDV_ACCESS` ou `CATALOG_VIEW` | `variantId`; até 5 itens vendidos juntos |
| GET | `/api/v1/assistant/queries` | `REPORTS_VIEW` | catálogo fixo de consultas |
| POST | `/api/v1/assistant/ask` | `REPORTS_VIEW` | `{key?, prompt?, from?, to?, allStores}`; `prompt` só mapeia para chaves do catálogo |
| GET | `/api/v1/push/config` | autenticado | VAPID pública (se houver) |
| POST | `/api/v1/push/subscribe` | autenticado | inscrição Web Push da loja |
| DELETE | `/api/v1/push/subscribe?endpoint=` | autenticado | desativa inscrição |
| POST | `/api/v1/marketplace/orders/ingest` | `DELIVERY_MANAGE` | importa pedido externo → delivery |
| POST | `/api/v1/public/webhooks/billing/{tenantId}/stub` | público + segredo da empresa | confirma cobrança SaaS por `reference` |
| POST | `/api/v1/public/webhooks/marketplace/{slug}/stub` | público + secret | importa pedido marketplace |

Relatórios: kinds incluem `MARGIN` e `ABC` (custo estimado pelo custo médio do estoque).

### Fiscal — `/api/v1/fiscal`

`valid` é `false` sempre que `mock=true` (RN-FIS-01). Produção usa `slsmart.fiscal.provider=none` até homologação.

| Método | Caminho | Auth | Descrição |
| --- | --- | --- | --- |
| GET | `/api/v1/fiscal/provider` | `FINANCE_VIEW`, `FINANCE_MANAGE` | status (`provider`, `mock`, `homologated`, `certificateConfigured`, `message`) |
| GET | `/api/v1/fiscal/documents` | idem | listar da loja ativa |
| GET | `/api/v1/fiscal/documents/{id}` | idem | detalhe com XML |
| GET | `/api/v1/fiscal/documents/{id}/pdf` | idem | baixar PDF (mock não é DANFE válido) |
| POST | `/api/v1/fiscal/documents` | `FINANCE_MANAGE` | `{saleId, kind}` em venda concluída |
| POST | `/api/v1/fiscal/documents/{id}/cancel` | `FINANCE_MANAGE` | `{reason}` |
| POST | `/api/v1/fiscal/documents/unused` | `FINANCE_MANAGE` | `{kind, number, series}` inutiliza o número |

```bash
# Login (o cookie de refresh fica em cookies.txt)
curl -s -c cookies.txt -H 'Content-Type: application/json' \
  -d '{"email":"admin@slsmart.local","password":"<senha>"}' http://localhost:8080/api/v1/auth/login
# Renovação
curl -s -b cookies.txt -c cookies.txt -X POST http://localhost:8080/api/v1/auth/refresh
```

### Operacionais (fora de `/api/v1`)

| Caminho | Exposição na borda |
| --- | --- |
| `/actuator/health`, `/actuator/health/liveness`, `/actuator/health/readiness` | sim |
| `/actuator/info`, `/actuator/metrics`, `/actuator/prometheus` | não (somente rede interna) |
| `/swagger-ui.html`, `/v3/api-docs` | sim, se `SLSMART_SWAGGER_ENABLED=true` |
