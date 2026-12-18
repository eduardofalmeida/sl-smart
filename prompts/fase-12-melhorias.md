# Prompt — Fase 12: Melhorias operacionais multissegmento

> Cole este prompt para o agente. Ele foi escrito a partir da análise do código atual (Fases 0–11 concluídas, decisões até D-118, migrations até V19).

---

## Contexto

Você vai implementar a **Fase 12 — Melhorias operacionais multissegmento** do SL Smart.

Antes de qualquer alteração, leia `AGENTS.md`, `docs/MASTER_SPEC.md`, `docs/IMPLEMENTATION_PLAN.md`, `docs/DECISIONS.md`, `docs/ARCHITECTURE.md`, `docs/BUSINESS_RULES.md` e `docs/DATABASE.md`. Todas as regras de processo e proibições do `AGENTS.md` continuam valendo.

O sistema atende **adegas, bares, restaurantes, lanchonetes e pizzarias**. Nenhuma funcionalidade pode ser desenhada para um único segmento. Quando o comportamento variar por segmento, ele deve ser **configurável por loja**. O `StoreType` (ADEGA, BAR, RESTAURANTE, LANCHONETE, PIZZARIA, OUTRO) pode definir **valores padrão iniciais**, nunca travar uma regra.

## Regras de execução

1. **Antes de tudo:** rode `source scripts/dev-env.sh`, `cd sl-smart-api && ./mvnw -B verify` e a validação completa do frontend. Registre o resultado como linha de base. Se algo já falhar (por exemplo, a cobertura de delivery/WhatsApp da Fase 6), reporte e pare antes de começar.
2. Implemente **uma subfase por vez**, na ordem abaixo. Ao fim de cada subfase, execute o protocolo da §18 da especificação, entregue o relatório (ENTREGA, TESTES, API, FRONTEND, PENDÊNCIAS, STATUS) e **pare, aguardando autorização** para a próxima.
3. Antes de codificar cada subfase, apresente o plano, os riscos e os conflitos. Itens marcados **[DECIDIDO]** já foram aprovados pelo usuário: não reabra. Itens marcados **[CONFIRMAR]** trazem uma proposta padrão: pergunte antes de implementar.
4. Novas migrations começam em **V20**, uma por subfase quando necessário, com `tenant_id`, RLS e `app_record_tenant` como nas anteriores. Nunca edite migrations aplicadas.
5. Toda regra nova fica no backend (service), com testes unitários e de integração (Testcontainers). Mantenha a cobertura dos pacotes `service` em pelo menos 70%.
6. Frontend: reutilize componentes existentes (especialmente o seletor de itens do PDV, `DataTable`, `ConfirmDialog`, campos de formulário). Textos via i18n, acessibilidade WCAG AA e regras de acesso em `nav-items.ts`.
7. Permissões novas entram no catálogo de permissões e nos perfis padrão, com testes de acesso negado.
8. Toda alteração de valores, estoque, status ou configuração é auditada.
9. Registre cada decisão em `docs/DECISIONS.md` (a partir de D-119) e atualize `IMPLEMENTATION_PLAN.md` (nova seção "Fase 12"), `API.md`, `DATABASE.md`, `BUSINESS_RULES.md` e `ARCHITECTURE.md`.

---

## Subfase 12.1 — Tela da comanda mais rápida

**Situação atual:** `sl-smart-web/src/features/dining/pages/tab-page.tsx` lista itens só por busca de texto, sem foto, sem categoria e sem escolha de adicionais. O backend já suporta tudo isso: `posApi.listItems` aceita `categoryId` e devolve `thumbnailUrl`; `tab_item_addon` existe.

**Entregar:**
- Grade de produtos da comanda com **foto** (miniatura, com fallback sem imagem), **filtro por categorias** e busca.
- **Escolha de adicionais** ao lançar o item, respeitando mínimos e máximos dos grupos (obrigatório, opcional), igual ao PDV. Observação por item.
- Extrair o seletor de produto e adicionais do PDV para um componente compartilhado usado por **PDV, comanda e quiosque**. Não duplicar.
- Funcionar no celular do garçom: grade em toque e carrinho fixo.

**Aceite:** lançar na comanda um produto com adicional obrigatório e observação, filtrando por categoria, e ver o valor correto no total. Testes de frontend para os três fluxos.

## Subfase 12.2 — Cliente vinculado à comanda

**Situação atual:** `Tab` guarda só `guestName` e `customerDocument`, sem `customer_id` e sem telefone. O cadastro de clientes e o seletor do PDV existem (`customers`).

**Entregar:**
- `tab.customer_id` (FK, opcional) e endpoint para vincular ou desvincular o cliente na abertura ou depois.
- Seletor que busca por **nome, telefone ou CPF**, com **cadastro rápido** (nome, telefone, CPF opcional) quando não encontrar. Validação de CPF e telefone no backend.
- Telefone e CPF ficam só no cadastro do cliente (LGPD), nunca duplicados na comanda.
- No fechamento, o cliente segue para a venda: fidelidade, fiado e histórico funcionam como no PDV.

**Aceite:** abrir comanda, cadastrar cliente na hora, fechar e ver a venda no histórico do cliente com pontos (se o programa estiver ativo).

## Subfase 12.3 — Estações do KDS por produto

**Situação atual (defeito):** o produto não tem estação. A comanda envia sem `stationId`, então tudo cai na estação padrão "Cozinha" e o filtro "Bar" nunca recebe itens. Não existe tela para gerenciar estações, embora a API exista.

**Entregar:**
- Estação padrão na **categoria** e estação opcional no **produto**, que prevalece sobre a da categoria. Sem nenhuma das duas, vai para a estação padrão da loja.
- No envio à cozinha, os itens são **agrupados em um ticket por estação**. Isso vale para comanda, delivery (no aceite) e QR da mesa.
- Tela de **gestão de estações** (criar, renomear, ordenar, ativar ou desativar, tempo-alvo), com permissão adequada.
- Filtro do KDS: "Todas" + estações ativas, com a seleção lembrada por dispositivo. O painel de TV também aceita filtro por estação.

**Aceite:** lançar um prato e um drink na mesma comanda, enviar e ver o prato só na Cozinha e o drink só no Bar; "Todas" mostra os dois.

## Subfase 12.4 — Voltar etapa no delivery

**Situação atual:** `DeliveryStatus` só avança; não há retorno.

**Entregar:**
- Ação "voltar etapa" no card do Kanban, com **motivo obrigatório**, registro em `delivery_status_history` e auditoria.
- **[DECIDIDO]** Só retornos seguros: `PREPARING → ACCEPTED`, `READY → PREPARING`, `DISPATCHED → READY`. Bloqueados: voltar para `NEW` (o aceite já gerou tickets e talvez baixa de estoque), sair de `DELIVERED`, `REJECTED` ou `CANCELLED`.
- **[CONFIRMAR]** Não enviar WhatsApp ao cliente no retorno.
- Ao voltar de `DISPATCHED`, limpar `dispatchedAt` e o entregador.

**Aceite:** testes de cada retorno permitido e de cada bloqueio; estoque e financeiro intactos.

## Subfase 12.5 — Taxa de serviço (10% do garçom)

**Situação atual:** a comanda só tem acréscimo manual. `service_fee` existe apenas no delivery, como valor fixo. A comissão por operador (`finance.Commission`) é outro conceito.

**Entregar ([CONFIRMAR] elegibilidade e relatório; a remoção está decidida):**
- Configuração por loja: ativa ou não, percentual (padrão 10%; desligada por padrão para ADEGA).
- Calculada **no servidor** sobre os itens elegíveis da comanda. A flag "isento de taxa de serviço" fica na categoria ou no produto.
- Aparece na pré-conta, no cupom e no fechamento. **[DECIDIDO]** Qualquer operador com acesso à comanda pode remover ou reativar a taxa, com **motivo obrigatório** e auditoria (sem permissão especial nem PIN).
- Registrada **separada** da venda (campo próprio em `sale`), aparecendo no caixa, no DRE e em relatório por garçom (quem abriu ou atendeu a comanda).
- Fora do escopo: rateio e pagamento aos garçons (só relatório).

**Aceite:** comanda de R$ 100 com R$ 20 em item isento gera R$ 8 de serviço; remoção sem motivo é recusada; remoção com motivo fica na auditoria; relatório por garçom correto.

## Subfase 12.6 — Mesa com várias comandas

**Situação atual:** o índice `ux_tab_table_open` permite só uma comanda aberta por mesa.

**Entregar ([DECIDIDO] modelo A):**
- **Modelo A:** a mesa pode ter **várias comandas independentes** ("Mesa 5 – João", "Mesa 5 – Maria"), cada uma com cliente, itens e fechamento próprios.
- Migration removendo a unicidade e mantendo a integridade (comanda aberta pertence a uma mesa da mesma loja).
- Status da mesa derivado: `LIVRE` sem comandas; `OCUPADA` com pelo menos uma aberta; `AGUARDANDO_PAGAMENTO` quando todas aguardam pagamento.
- Ações: abrir nova comanda na mesa ocupada, **pré-conta e fechamento da mesa inteira** (junta as comandas abertas num pagamento), transferir item ou comanda entre comandas e mesas, unir e separar.
- **[CONFIRMAR]** O QR da mesa passa a abrir ou escolher a comanda do cliente. Proposta: o cliente informa o nome e abre (ou retoma) a própria comanda na mesa.
- Mapa de mesas mostrando a quantidade de comandas e o total da mesa.

**Aceite:** abrir duas comandas na mesma mesa, fechar uma sozinha e depois fechar a mesa com a restante; testes de concorrência na abertura simultânea.

## Subfase 12.7 — Estoque por composição (multissegmento)

**Situação atual:** a ficha técnica (receita) e o combo já baixam insumos na venda (D-038). Produto tem `sellable` e `trackStock`. Faltam as peças abaixo.

**Entregar:**
1. **Conversão de unidades** na receita (g↔kg, ml↔l): o usuário digita na unidade natural e o sistema converte para a unidade do insumo. Bloquear conversões impossíveis (ml → un).
2. **Fator de embalagem na compra:** variação com unidade de compra (CX, FD, DZ) e fator (1 cx = 12 un). Pedido de compra, recebimento e importação de XML convertem para a unidade de estoque e recalculam o custo unitário.
3. **Insumo no adicional:** o adicional pode ter insumo e quantidade, e a venda dá baixa (bacon extra, dose extra, borda recheada). Cancelamento devolve.
4. **[DECIDIDO] Retirada de ingrediente** ("sem cebola"): só **observação** para a cozinha (pode ter atalhos rápidos a partir dos ingredientes da receita). O estoque continua baixando a receita completa.
5. **[DECIDIDO] Insumo insuficiente:** padrão *avisar e permitir* (alerta ao operador, venda segue). Configurável por loja para *bloquear* ou *ignorar*, considerando a receita e os adicionais.
6. **Cardápio × Insumos no catálogo:** filtro "Cardápio / Insumos / Todos", atalho "Novo insumo" (sem preço de venda e com `sellable=false`) e indicação visual de produtos com ficha técnica.

**Aceite:** vender uma dose de 50 ml baixa 0,05 L da garrafa; receber 2 cx de 12 un gera 24 un com custo correto; vender um lanche com bacon extra baixa a receita mais o bacon; testes para adega, bar e restaurante.

**Fora desta subfase:** pizza meio a meio, produção interna (preparo em lote) e venda por peso com balança. São subfases futuras, só com autorização.

## Subfase 12.8 — Fornecedor do produto e reposição

**Situação atual:** existem alerta de mínimo, sugestão de reposição (`experience`) e pedido de compra, mas o fornecedor não tem vínculo com produtos.

**Entregar:**
- Vínculo **variação ↔ fornecedor**: fornecedor preferido, código do item no fornecedor, último custo, unidade de compra e fator (da 12.7) e prazo de entrega.
- Último custo atualizado no recebimento do pedido de compra.
- Na tela de reposição, **gerar pedidos de compra em rascunho agrupados por fornecedor preferido**, com quantidade sugerida até o estoque-alvo. Sem envio automático ao fornecedor.
- **[CONFIRMAR]** Outras regras que o usuário quiser (estoque máximo, dias de cobertura, envio do pedido por WhatsApp ao fornecedor).

**Aceite:** produto abaixo do mínimo aparece na reposição e gera rascunho no fornecedor certo.

## Subfase 12.9 — Resumo do fechamento do dia por WhatsApp

**Situação atual:** existem fila WhatsApp (`notification_log`, retry e fallback), modelos editáveis, fechamento de caixa, DRE e relatórios. Não há resumo diário.

**Entregar ([DECIDIDO] destinatários e momento; [CONFIRMAR] conteúdo dos modelos):**
- **[DECIDIDO] Destinatários:** lista cadastrada pelo gerente **por loja** (nome, telefone, consentimento registrado), escolhendo quais modelos cada destinatário recebe.
- **[DECIDIDO] Momento:** envio automático no **fechamento do último caixa aberto do dia** da loja, mais botão "enviar agora". Idempotência por loja, dia operacional e modelo; um reenvio manual é explícito e auditado. Sem horário fixo nesta fase.
- Modelos editáveis:
  - **Financeiro:** faturamento, número de vendas, ticket médio, por forma de pagamento, taxa de serviço, descontos, cancelamentos, sangrias e suprimentos, diferença de caixa.
  - **Estoque:** itens abaixo do mínimo, rupturas, perdas do dia, validade próxima.
  - **Operação:** comandas, mesas atendidas, pedidos delivery (aceitos, recusados, tempo médio), top produtos.
- Os números vêm das mesmas consultas do dashboard e dos relatórios. Não duplicar cálculo.
- A falha do WhatsApp nunca bloqueia o fechamento (D-054). Botão "enviar agora" e "pré-visualizar".

**Aceite:** fechar o último caixa gera um envio por modelo e destinatário; reenvio no mesmo dia não duplica.

## Subfase 12.10 — Link do modo totem

**Situação atual:** `/quiosque` existe, mas exige login (D-075).

**Entregar ([DECIDIDO] link de dispositivo, pagamento no caixa):**
- O gerente gera um **link de dispositivo** (token aleatório, revogável, com nome do dispositivo e loja) que abre o quiosque sem login de usuário. O token tem escopo mínimo: só cardápio e criação de pedido.
- Pedido do totem gera comanda tipo `KIOSK` (ou reutiliza `QR_CODE`), envia à cozinha por estação (12.3) e o pagamento acontece **no caixa** (sem pagamento no totem nesta fase).
- Lista e revogação de dispositivos, rate limit e auditoria. Atualizar D-075 com a nova decisão.

**Aceite:** abrir o link em um tablet, fazer um pedido e vê-lo no KDS e no caixa; token revogado deixa de funcionar.

## Subfase 12.11 — Nota fiscal real (bloqueada por dependência externa)

**Situação atual:** `FiscalProvider` com mock em dev/test; `nfce`, `sat` e `nfe` recusam emissão (D-082).

**Antes de codificar, pare e peça ao usuário:**
- o emissor escolhido (por exemplo Focus NFe, PlugNotas, NFE.io);
- o ambiente de homologação e as credenciais (fora do repositório);
- o certificado A1 e o CSC por loja;
- o regime tributário.

**Depois da confirmação:**
- Adaptador do emissor implementando `FiscalProvider`, com emissão de NFC-e na venda (manual ou automática por configuração), contingência, cancelamento, inutilização, armazenamento de XML e PDF, e webhook de retorno com segredo.
- Completar e validar os dados fiscais do produto (NCM, CFOP, CSOSN/CST, CEST, origem) e da loja.
- Testes com o ambiente de homologação do emissor; o mock continua só em dev/test.

---

## Já atendido (não reimplementar)

- **Ajuste manual de estoque:** `/estoque` já tem entrada, ajuste, perda, consumo e bonificação, com motivo e auditoria. Se o usuário não encontrou, avaliar só a visibilidade (atalho na tela do produto e no estoque).

## Ordem e dependências

12.1 → 12.2 → 12.3 → 12.4 → 12.5 → 12.6 → 12.7 → 12.8 (depende do fator de embalagem da 12.7) → 12.9 (usa a taxa da 12.5) → 12.10 (usa as estações da 12.3) → 12.11 (bloqueada até as definições do usuário).
