# SL SMART — MASTER SPECIFICATION

> Especificação funcional e arquitetural de referência do SL Smart. Fonte da verdade para escopo e regras.
> Alterações de comportamento devem ser refletidas aqui e registradas em `DECISIONS.md`.

**Produto:** SL Smart
**Categoria:** SaaS de gestão comercial, PDV, adegas, bares e restaurantes
**Objetivo:** SaaS multiempresa e multiloja para PDV e operação de adegas, bares e restaurantes.

---

## 1. Instrução principal

O desenvolvimento deve projetar, implementar, testar, documentar e validar o sistema conforme este documento.

Antes de escrever código: ler a especificação, analisar o ambiente e o que já existe, listar dependências e versões, planejar a arquitetura, apontar riscos e conflitos, apresentar o plano da fase e só então implementar.

### Regras inegociáveis

- Não implementar todas as fases de uma vez; não pular etapas.
- Não criar funcionalidades apenas visuais.
- Não utilizar dados mockados como se fossem dados reais em produção.
- Não deixar métodos vazios, TODOs ou implementações fictícias.
- Não desabilitar testes para conseguir compilação bem-sucedida.
- Não ignorar erros de compilação, migrations ou testes.
- Não duplicar componentes, serviços ou regras de negócio.
- Não alterar funcionalidades existentes sem avaliar impactos.
- Não modificar regras de negócio para facilitar a implementação.
- Não expor entidades JPA diretamente nas APIs.
- Não colocar regras de negócio nos controllers.
- Não utilizar double ou float para valores monetários.
- Não utilizar `ddl-auto=update` em produção.
- Não armazenar credenciais ou segredos no código.
- Não confiar exclusivamente na validação do frontend.
- Não avançar de fase com erros conhecidos.

Quando uma decisão puder comprometer a arquitetura ou as regras de negócio, interromper e apresentar o problema e as alternativas.

**Regra:** uma funcionalidade só está concluída com persistência real, validação no backend, tratamento de erros e testes.

---

## 2. Visão do produto

Sistema de gestão comercial para adegas, bares e restaurantes, centralizando: PDV e vendas rápidas; controle de caixa; estoque por loja; cadastro de produtos; compras e fornecedores; comandas e mesas; gestão de cozinha (KDS); delivery; cardápio digital; pedidos por QR Code; integração com WhatsApp; clientes e fidelidade; financeiro; relatórios; dashboard gerencial; funcionários e permissões; empresas e filiais.

Deve funcionar em computadores, tablets, celulares e dispositivos de atendimento compatíveis.

### Princípios

- **Velocidade:** operações comuns do PDV com o mínimo de cliques.
- **Simplicidade:** interface em português, navegação consistente.
- **Segurança:** isolamento entre empresas, permissões granulares e auditoria.
- **Multiloja:** cada filial com estoque, caixa, preços e operações próprias.
- **Escala:** aguenta crescimento de empresas, lojas e usuários.
- **Resiliência:** operações críticas com recuperação, idempotência e tratamento de falhas.
- **Visual:** qualidade alinhada a produtos comerciais do segmento.

---

## 3. Arquitetura e tecnologias obrigatórias

Não substituir tecnologias sem justificativa técnica documentada (README/DECISIONS).

### 3.1 Backend

Java 21; Spring Boot 3.x; Maven; Spring Web; Spring Data JPA; Spring Security; JWT e Refresh Token; Spring Validation; Spring WebSocket com STOMP; Spring Scheduling; Spring Cache; PostgreSQL 16; Flyway; MapStruct; Lombok; Redis; Spring Actuator; springdoc-openapi; JUnit 5; Mockito; Testcontainers; JaCoCo; Docker.

Arquitetura: **Monólito Modular, Package by Feature**. Cada módulo com Controller, Service, Repository, Domain, DTO, Mapper e Events (quando necessário). Comunicação preferencial por interfaces de serviço e eventos de domínio. Sem dependências circulares. Sem microserviços nesta etapa, mas com possibilidade de extração futura.

### 3.2 Frontend

React 18; TypeScript; Vite; React Router v6; TanStack Query; Zustand; React Hook Form; Zod; shadcn/ui; Tailwind CSS; Radix UI; TanStack Table; Recharts; Lucide React; Framer Motion; Sonner; date-fns; Axios; react-i18next; vite-plugin-pwa; Dexie; @dnd-kit; react-to-print; html5-qrcode.

Arquitetura feature-based. Todos os componentes visuais usam o Design System oficial do SL Smart.

### 3.3 Infraestrutura

Docker Compose orquestrando PostgreSQL, Redis, API, Frontend e Nginx. Dockerfiles multi-stage. Configurações separadas para desenvolvimento, homologação e produção.

---

## 4. Organização do repositório

```text
sl-smart/
├── sl-smart-api/
├── sl-smart-web/
├── docs/ (MASTER_SPEC, IMPLEMENTATION_PLAN, ARCHITECTURE, DATABASE, API, BUSINESS_RULES, DECISIONS)
├── scripts/
├── docker-compose.yml
├── .env.example
├── .gitignore
├── AGENTS.md
└── README.md
```

Responsabilidades: MASTER_SPEC (especificação completa), IMPLEMENTATION_PLAN (fases, subtarefas, dependências e progresso), ARCHITECTURE (decisões arquiteturais, módulos e comunicação), DATABASE (modelo, relacionamentos e integridade), API (padrões, endpoints, autenticação), BUSINESS_RULES (regras críticas), DECISIONS (decisões técnicas e justificativas), AGENTS.md (instruções permanentes ao agente). Atualizar sempre que uma decisão ou implementação alterar o comportamento definido.

---

## 5. Design System e experiência visual

Identidade visual própria, sem cara de painel genérico.

**Direção visual:** tipografia Inter; ícones Lucide; ação em tinta quente; amarelo `#ffc107` só no selo; alerta em ocre; borda de 1 px; raio base de 8 px; sombra só em menus, diálogos e toasts; contraste WCAG AA; temas claro e escuro. A cor e o logotipo da loja personalizam o cardápio público e o topo do menu, sem recolorir botões do painel.

**Componentes compartilhados obrigatórios:** botões, inputs, selects, checkboxes, radios, interruptores, modais, drawers, cards, tabelas, paginação, filtros, badges, tooltips, dropdowns, skeleton loaders, empty states, alertas, confirmações, upload de imagens, seletores de produtos, de clientes e de lojas. Não recriar componentes existentes. Card só para objeto repetido ou painel de configuração; tabela, formulário e métrica não ganham card extra.

**Layout desktop:** a partir de 1024 px, sidebar recolhível (232 px aberta, 56 px recolhida; entre 1024 e 1279 px começa recolhida); topbar com empresa somente leitura, loja ativa e busca global Ctrl/Cmd + K; trilha nas telas de gestão.

**Layout mobile e tablet até 1023 px:** navegação inferior e drawer; no celular a topbar prioriza a loja ativa; menus adaptados; tabelas viram cards quando necessário; PDV, quiosque e comanda mantêm total e ação principal fixos até a área útil caber o painel; cozinha e delivery mostram um status por vez até o quadro caber; mapa de mesas em grade no toque.

Acessibilidade WCAG AA.

---

## 6. Multi-tenancy e segurança

### 6.1 Estrutura

Tenant = empresa contratante. Store = estabelecimento/filial. Exemplo: Empresa "Adega Almeida" com lojas "Adega Centro", "Adega São Jorge" e "Restaurante Almeida".

Toda tabela de negócio possui `tenant_id`; quando aplicável, `store_id`.

### 6.2 Isolamento

TenantContext por requisição; tenant extraído do JWT; validação centralizada; Hibernate Filter ou equivalente; PostgreSQL RLS como camada adicional quando viável; validação de loja ativa; verificação de propriedade dos registros; proteção contra IDOR; testes de isolamento entre tenants.

Nunca confiar em `tenant_id` enviado pelo frontend. A loja ativa é informada pelo header `X-Store-Id` e o backend verifica se o usuário tem acesso a ela. Toda consulta, atualização, exclusão, exportação, relatório e evento WebSocket respeita tenant e loja. Filtros globais não podem ser a única proteção.

### 6.3 JWT

Access Token: validade de 15 minutos; userId, tenantId, roles, permissions, storeIds.
Refresh Token: rotativo, armazenado com hash, revogável, controle de reutilização, logout com invalidação.
Não colocar informações sensíveis no JWT.

### 6.4 RBAC

Papéis: OWNER, MANAGER, CASHIER, WAITER, KITCHEN, STOCK, DELIVERY, FINANCE.

Permissões granulares por módulo e ação, por exemplo: PDV_ACCESS, PDV_DISCOUNT, PDV_CANCEL_ITEM, TAB_MANAGE, KITCHEN_VIEW, INVENTORY_VIEW, INVENTORY_ADJUST, CASHIER_OPEN, CASHIER_WITHDRAW, FINANCE_VIEW, REPORTS_VIEW, USERS_MANAGE, STORES_MANAGE, DELIVERY_MANAGE, SETTINGS_MANAGE.

Configurável pelo administrador: lojas acessíveis, permissões individuais, perfis prontos, limite de desconto, PIN de operações rápidas, horário de acesso.

O frontend esconde funcionalidades não autorizadas; o backend valida todas as permissões independentemente do frontend. Testes específicos para tentativas de acesso não autorizado.

---

## 7. Módulos funcionais

### 7.1 Administração de empresas e lojas

Empresa: razão social, nome fantasia, CNPJ, endereço, contatos, logo, configurações regionais, plano contratado, status da assinatura.
Loja: nome, CNPJ, endereço, WhatsApp, horário de funcionamento, slug público, tipo de estabelecimento, fuso horário, logo e cores.
Configurações: delivery, taxa de serviço, pedido mínimo, tempo de preparo, zonas de entrega, formas de pagamento, impressoras, templates de mensagens.
Na Home/Dashboard, checklist de primeiros passos (dados da loja e empresa, produtos, horário do delivery, terminal de caixa) guia o preenchimento inicial; dispensável por usuário/loja.

### 7.2 Catálogo

Categorias e subcategorias. Produtos: nome, descrição, imagens, código interno, código de barras, unidade, preço de venda, custo, margem, NCM/CFOP/CEST, controle de estoque, estoque mínimo, disponibilidade, tags, restrição +18, flag de envio à cozinha. Variações, adicionais, combos e kits. Ficha técnica e receitas com baixa automática de ingredientes. Preço específico por loja. Promoções e happy hour por período e horário. Importação/exportação CSV/XLSX.

### 7.3 Estoque

Estoque independente por loja: saldos, entradas, saídas, ajustes, perdas, consumo interno, bonificações, transferências, inventários, lotes, validade, alertas, custo médio ponderado, fornecedores, compras, importação de XML de NF-e (etapa avançada), curva ABC, sugestão de reposição.

Movimentações imutáveis. Locking adequado para evitar venda duplicada do último item. Transferências com estados de origem, trânsito e recebimento.

### 7.4 Caixa

Cadastro de terminais. Abertura de turno com fundo de troco. Sangria, suprimento, fechamento cego, diferença de caixa, reabertura autorizada, conciliação.

Formas de pagamento: dinheiro, PIX, débito, crédito, vale-refeição, fiado, crédito interno, pagamento misto.

Um operador não pode operar simultaneamente dois caixas abertos, salvo regra administrativa explícita. O fechamento impede novas vendas naquele turno.

### 7.5 PDV

Tela extremamente rápida. Desktop: produtos à esquerda, carrinho à direita. Mobile: produtos em grade, carrinho em bottom sheet.

Funcionalidades: busca por nome, código interno e código de barras; favoritos; categorias; atalhos; quantidade; observações; desconto; acréscimo; cliente; CPF/CNPJ; venda suspensa; pagamento misto; troco; impressão; cancelamento auditado.

Atalhos: F2 buscar; F4 desconto; F6 cliente; F8 pagamento; F10 finalizar; ESC cancelar.

Venda direta exige caixa aberto. A finalização integra atomicamente venda, estoque e financeiro.

### 7.6 Comandas e mesas

Mapa visual de mesas por loja. Status: LIVRE, OCUPADA, AGUARDANDO_PAGAMENTO, RESERVADA.
Comandas: mesa, avulsa, nominal, QR Code, cartão de identificação.
Operações: adicionar itens, adicionais, observações, envio seletivo à cozinha, divisão de conta, transferência, união e separação, fechamento parcial e total, histórico, pré-conta.

Itens sem flag de cozinha não geram ticket. Itens enviados à cozinha têm histórico de envio e alteração.

### 7.7 Cozinha — KDS

Painel em tempo real. Estações: Cozinha, Churrasqueira, Pizzaria, Bar, Drinks. Fluxo: NOVO → EM_PREPARO → PRONTO → ENTREGUE. Exibe mesa/comanda, itens, adicionais, observações, tempo decorrido e alertas de atraso. Notifica o garçom quando o item fica pronto. Alterações após envio geram alerta destacado.

### 7.8 Delivery

Cardápio público em `/loja/{slug}`, sem autenticação: catálogo, categorias, fotos, busca, filtros, carrinho, adicionais, variações, cupons, endereço, retirada, entrega, taxas, pedido mínimo, horário, pagamento (dinheiro com troco, PIX, débito, crédito, até dois meios), confirmação de maioridade, acompanhamento público. Rodapé com dados da loja (horário, endereço, telefone) e CTA WhatsApp (`wa.me`) também no acompanhamento.

**Fluxo obrigatório:**
1. Cliente finaliza o pedido.
2. Backend valida preço, estoque, horário e regras.
3. Cria comanda do tipo DELIVERY.
4. Cria pedido com código único.
5. Reserva estoque.
6. Registra a operação de forma idempotente.
7. Envia mensagem ao estabelecimento pelo WhatsApp.
8. Pedido aparece no Kanban.
9. Painel toca alerta sonoro.
10. Estabelecimento aceita ou recusa.
11. Ao aceitar, itens de cozinha geram tickets.
12. Cliente recebe mensagem de pedido aceito.
13. Ao despachar, cliente recebe mensagem de saída.
14. Ao entregar, o sistema finaliza estoque e financeiro.
15. Cliente recebe mensagem de agradecimento e avaliação.

Recusa ou cancelamento libera a reserva. Definir por configuração se a baixa definitiva ocorre no aceite ou na entrega, mantendo consistência entre reserva e saldo disponível. Tela mobile para entregadores.

### 7.9 WhatsApp

Interface `WhatsAppGateway` com implementações Meta WhatsApp Cloud API, Evolution API e Z-API, selecionáveis por configuração. Templates editáveis, variáveis dinâmicas, fila persistente, retry com backoff, logs, webhooks, controle de entrega, fallback com link wa.me. Indisponibilidade temporária do WhatsApp nunca bloqueia venda ou pedido.

### 7.10 Clientes e fidelidade

Cadastro, endereços múltiplos, histórico, ticket médio, última compra, pontos, cashback, crédito e fiado, limites, vencimentos, segmentação e campanhas com consentimento LGPD.

### 7.11 Financeiro

Contas a pagar e receber, recorrências, anexos, fluxo de caixa, DRE simplificado, centros de custo, categorias, comissões, conciliação, taxas de operadoras, relatórios por loja e consolidado.

### 7.12 Dashboard

Filtros por período, loja ou todas as lojas (conforme permissão).
Vendas: faturamento, quantidade, ticket médio, comparativo, vendas por horário, formas de pagamento, canal.
Produtos: mais vendidos, menos vendidos, margem, curva ABC.
Estoque: mínimo, rupturas, valor, perdas, validade.
Financeiro: pagar, receber, saldo previsto, lucro estimado.
Operação: mesas ocupadas, comandas abertas, pedidos delivery, tempo de preparo, caixas abertos.
Equipe: vendas, cancelamentos, descontos, indicadores por operador.

### 7.13 Relatórios

Vendas, produtos, estoque, caixa, financeiro, delivery, comissões, auditoria. Exportação PDF, XLSX e CSV. Tenant e loja respeitados em todas as consultas.

### 7.14 Fiscal

Abstração `FiscalProvider`. Mock exclusivamente para desenvolvimento e testes. Adaptadores preparados para NFC-e, SAT e NF-e. Armazenar XML, PDF, status, cancelamentos e inutilizações. Emissão mockada nunca é emissão fiscal válida.

### 7.15 Configurações e administração

Dados da empresa, lojas, usuários, perfis, permissões, impressoras, formas de pagamento, integrações, WhatsApp, backups, LGPD, auditoria, personalização visual.

---

## 8. Assinaturas e administração do SaaS

Área exclusiva do proprietário da plataforma em `/super-admin`, fora do tenant comum.

Funcionalidades: cadastro e edição de planos, assinaturas, período de teste, cobrança mensal e anual, inadimplência, upgrade, downgrade, suspensão, reativação, limites por plano, empresas, lojas, usuários ativos, MRR, histórico de pagamentos, indicadores de crescimento.

Planos iniciais sugeridos: **Basic** (1 loja, limite de usuários configurável, PDV, estoque, caixa); **Pro** (mais lojas, delivery, WhatsApp, financeiro, relatórios avançados); **Enterprise** (limites personalizados, gestão avançada, recursos adicionais, suporte prioritário). Valores e limites configuráveis pelo Super Admin.

Abstração para gateway de cobrança, sem acoplamento a um provedor. Primeiro o controle de planos e assinaturas; a integração real de cobrança é etapa independente. O bloqueio por inadimplência preserva os dados e permite regularização.

---

## 9. Pagamentos

Camada independente `PaymentProvider` com adaptadores para integrações futuras. Responsabilidades: PIX, QR Code dinâmico, cartões, pagamento misto, confirmação, webhooks, estornos, conciliação, taxas, idempotência.

Dinheiro e pagamentos manuais funcionam sem gateway externo. Não armazenar dados sensíveis de cartão. Um PIX nunca é considerado pago apenas porque o frontend informou; a confirmação vem de mecanismo confiável do provedor.

---

## 10. Modelo de dados

UUID como identificador. Campos comuns quando aplicáveis: `id`, `tenant_id`, `store_id`, `created_at`, `updated_at`, `created_by`, `updated_by`, `deleted_at`.

Entidades principais:

- **SaaS:** tenant, plan, subscription, subscription_payment, tenant_usage.
- **Acesso:** app_user, role, permission, user_permission, user_store, refresh_token.
- **Operação:** store, store_hours, store_settings, category, product, product_variant, product_addon_group, product_addon, product_combo_item, recipe_item, product_store_price, price_rule.
- **Estoque:** stock_balance, stock_lot, stock_movement, stock_transfer, stock_count, stock_count_item.
- **Compras:** supplier, purchase_order, purchase_order_item.
- **Clientes:** customer, customer_address, loyalty_account, loyalty_transaction, customer_credit.
- **Caixa:** cash_register, cash_session, cash_movement.
- **Vendas:** sale, sale_item, payment, payment_method, payment_transaction.
- **Comandas:** dining_table, tab, tab_item, tab_item_addon.
- **Cozinha:** kitchen_station, kitchen_ticket, kitchen_ticket_item.
- **Delivery:** delivery_order, delivery_zone, courier, delivery_status_history, coupon.
- **Financeiro:** account_payable, account_receivable, financial_category, cost_center.
- **Integrações:** notification_log, whatsapp_template, integration_config.
- **Fiscal e auditoria:** fiscal_document, audit_log.

Utilizar NUMERIC(14,2) para valores monetários, NUMERIC(14,3) para quantidades, BigDecimal no Java, índices adequados, unicidade por tenant, pg_trgm para buscas textuais e Flyway para todas as alterações estruturais. Não criar migrations destrutivas sem avaliar os dados existentes.

---

## 11. API e documentação

Padrão `/api/v1/...`; respostas consistentes; paginação `page`, `size`, `sort`; filtros e buscas padronizados.

Erros em RFC 7807 ProblemDetail com campos adicionais `timestamp`, `code`, `details`, `path`.

Swagger em `/swagger-ui.html` e `/v3/api-docs`, documentando todos os endpoints, DTOs, exemplos, códigos HTTP, erros, autenticação JWT, header X-Store-Id e APIs públicas, agrupados por módulo. Endpoints internos/administrativos nunca publicados sem proteção.

**Idempotência** em vendas, delivery, pagamentos e sincronização offline: identificador único da requisição persistido no servidor, com controle de concorrência e resposta consistente para retries.

---

## 12. Operações offline

PWA com IndexedDB (Dexie). PDV com vendas offline dentro de limites operacionais definidos: catálogo sincronizado, preços com data da última atualização, fila persistente, UUID por venda, clientRequestId, retry automático, controle de duplicidade, status de sincronização, tratamento de conflitos, histórico, recuperação após fechar o navegador.

Estados: PENDENTE, SINCRONIZANDO, SINCRONIZADO, ERRO, CONFLITO.

Uma venda pendente nunca pode ser interpretada como registrada no servidor. Pagamentos que dependem de autorização externa respeitam a disponibilidade online. Limitações documentadas.

---

## 13. Auditoria e LGPD

Auditar: alteração de preços, ajustes de estoque, cancelamentos, descontos, sangrias, suprimentos, fechamentos, alterações de permissões e configurações, operações financeiras.

Registrar: usuário, tenant, loja, data, operação, entidade, valor anterior, valor novo, motivo, identificador da requisição. Registros de auditoria não podem ser alterados ou excluídos por operações comuns.

LGPD: consentimento, opt-in, exportação, anonimização, exclusão quando legalmente permitida, controle de acesso, retenção, registro de tratamento.

---

## 14. Qualidade, performance e observabilidade

**Performance:** operações comuns do PDV abaixo de 200 ms (excluindo serviços externos e impressão); listas sempre paginadas; consultas otimizadas; cache de catálogo; índices; evitar N+1; controle de concorrência.

**Testes:** JUnit 5, Mockito, Testcontainers, JaCoCo. Cobertura mínima de 70% nos serviços críticos; testes de integração em vendas, estoque, caixa e delivery. Tipos: unidade, integração, segurança, regras de negócio, concorrência, idempotência, isolamento entre tenants. H2 não substitui PostgreSQL nos testes de integração.

**Observabilidade:** logs JSON, traceId, Actuator, health checks, métricas, monitoramento de integrações e filas, tratamento de falhas, logs de auditoria. Scripts de backup e restauração do PostgreSQL, com testes periódicos de restauração.

---

## 15. Dados de demonstração

Seed apenas para desenvolvimento: tenant "Adega Demo"; lojas "Adega Demo" e "Restaurante Demo"; usuário `admin@slsmart.com` com senha de desenvolvimento documentada e troca obrigatória antes de uso real; usuários de exemplo por papel; categorias; ~40 produtos (bebidas, destilados, vinhos, refrigerantes, porções, pratos, combos, adicionais); mesas; caixas; formas de pagamento; zonas de entrega; templates WhatsApp. Nunca carregados automaticamente em produção.

---

## 16. DevOps e entrega

docker-compose.yml, Dockerfile da API, Dockerfile do frontend, Nginx, .env.example, application-dev.yml, application-prod.yml, scripts de backup e de inicialização, pipeline GitHub Actions executando: build backend, testes backend, build frontend, lint frontend, verificação de migrations e testes de integração. Documentação completa de instalação e execução.

---

## 17. Plano de execução

Execução incremental por fases, cada uma com subtarefas; uma fase só inicia após os critérios de aceite da anterior. Detalhamento e progresso em `IMPLEMENTATION_PLAN.md`.

- **Fase 0 — Fundação:** estrutura, backend, frontend, PostgreSQL/Flyway, Redis, Docker Compose, exceções globais, Swagger e segurança base, Axios/refresh token, Design System inicial, layouts/rotas, logs/Actuator/health, testes de inicialização. *Aceite:* ambiente sobe via Docker Compose, frontend acessível, API funcionando, Swagger acessível, migrations executadas.
- **Fase 1 — Identidade, tenant e acesso:** tenant, store, usuários, roles, permissions, login, refresh, logout, acesso por loja, guards frontend, auditoria base, testes de isolamento. *Aceite:* cadastrar empresas, lojas e usuários; validar permissões; impedir acesso cruzado.
- **Fase 2 — Cadastros e catálogo:** categorias, produtos, imagens e códigos de barras, variações, adicionais, combos, receitas, preços por loja, promoções, importação/exportação. *Aceite:* produtos reais cadastrados, editados, consultados e utilizados com persistência e validações.
- **Fase 3 — Estoque e compras:** saldos por loja, movimentações, ajustes, perdas, transferências, inventário, lotes e validade, fornecedores, pedidos de compra, custo médio, alertas. *Aceite:* movimentações consistentes, saldos corretos, isolamento entre lojas.
- **Fase 4 — Caixa e PDV:** terminais, abertura, sangria, suprimento, fechamento cego, cadastro de pagamentos, venda direta, pagamento misto, cancelamento, impressão, PIX, idempotência, testes de concorrência. *Aceite:* ciclo completo de venda de balcão.
- **Fase 5 — Comandas e cozinha:** mapa de mesas, comandas, lançamento de itens, adicionais, envio seletivo, estações, KDS, WebSocket, fechamento, divisão, transferência, garçom mobile. *Aceite:* abrir mesa, lançar prato e bebida, enviar só o prato, marcar pronto e fechar a conta.
- **Fase 6 — Delivery e WhatsApp:** cardápio público, carrinho, checkout, comanda DELIVERY, reserva de estoque, idempotência, WhatsApp Gateway, Kanban, aceite/recusa, notificações, entregadores, taxas e zonas, acompanhamento público, testes de integração. *Aceite:* fluxo completo do pedido até a entrega.
- **Fase 7 — Clientes e financeiro:** clientes, endereços, fidelidade, cashback, fiado, contas a pagar e receber, fluxo de caixa, DRE, comissões, conciliação. *Aceite:* operações financeiras vinculadas às vendas e movimentações.
- **Fase 8 — Dashboard e relatórios:** indicadores de vendas, produtos, estoque, financeiro, operação ao vivo, equipe, relatórios, exportação PDF/XLSX/CSV. *Aceite:* dados reais, filtros corretos, consolidação respeitando permissões.
- **Fase 9 — Administração SaaS:** planos, assinaturas, trial, limites, cobranças, inadimplência, super admin, MRR, upgrade/downgrade. *Aceite:* administrar empresas e planos independentemente dos tenants.
- **Fase 10 — Diferenciais:** PWA, offline, sincronização, QR Code, painel de TV, happy hour, promoções, push, sugestão de reposição, upsell/cross-sell, quiosque, leitura por câmera, assistente IA com consultas pré-definidas.
- **Fase 11 — Fiscal e lançamento:** FiscalProvider, mock fiscal, preparação para provedores reais, revisão de segurança, revisão LGPD, testes de carga, testes de restauração, testes finais, documentação, homologação, checklist de produção. *Aceite:* pronto para homologação comercial, com limitações de integrações externas documentadas.

---

## 18. Protocolo ao final de cada subfase

1. Build do backend. 2. Testes backend. 3. Build do frontend. 4. Lint. 5. Validar migrations. 6. Validar endpoints no Swagger. 7. Validar persistência no PostgreSQL. 8. Verificar logs. 9. Testar fluxos relacionados. 10. Atualizar documentação.

Se qualquer etapa falhar: não avançar, identificar a causa, corrigir e revalidar.

**Relatório obrigatório:** ENTREGA (arquivos, funcionalidades, regras), TESTES (executados, resultado, cobertura), API (endpoints, métodos, exemplos), FRONTEND (telas, componentes, fluxos testados), PENDÊNCIAS (problemas, dependências externas, limitações reais), STATUS (CONCLUÍDO, BLOQUEADO, EM ANDAMENTO). Uma tarefa nunca é declarada concluída apenas pela existência dos arquivos.

---

## 19. Critérios de aceite final

1. **Administração:** criar tenant, duas lojas, usuários, permissões e planos; cada usuário acessa apenas suas lojas e funcionalidades.
2. **Adega:** cadastrar produto, dar entrada no estoque, abrir caixa, vender com PIX e dinheiro, fechar caixa e consultar dashboard.
3. **Restaurante:** abrir mesa, lançar prato e bebida, enviar só o prato à cozinha, marcar pronto, dividir a conta e finalizar pagamentos.
4. **Delivery:** cliente acessa o cardápio e faz o pedido; estabelecimento recebe WhatsApp, aceita, prepara, despacha e entrega; estoque, financeiro e notificações atualizados.
5. **Offline:** venda sem internet, reconexão e sincronização sem duplicidade.
6. **Segurança:** tentativas de acesso a outro tenant e a outra loja bloqueadas e auditadas.
7. **SaaS:** criar empresa, associar plano, controlar limites e administrar assinatura pelo Super Admin.
8. **Produção:** Docker Compose, frontend, API e Swagger acessíveis; backup e restauração validados.

Todos os cenários devem possuir testes automatizados correspondentes.

---

**Prioridade: sistema que funcione, seja confiável e possa ser vendido — não volume de código.**
