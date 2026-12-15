# Regras de Negócio

Regras críticas consolidadas da `MASTER_SPEC.md`. Cada regra recebe um identificador estável, que deve ser citado nos testes que a cobrem. A coluna **Status** indica se a regra já está implementada e testada.

## Transversais

| ID | Regra | Status |
| --- | --- | --- |
| RN-GER-01 | Valores monetários usam `NUMERIC(14,2)`/`BigDecimal`; quantidades `NUMERIC(14,3)`; nunca `double`/`float`. | **Implementada e testada** (Fase 2: preços, custos, promoções e planilha) |
| RN-GER-02 | Toda validação do frontend é repetida no backend. | Ativa: Bean Validation + handler global |
| RN-GER-03 | Erros seguem RFC 7807 com `code` estável. Erros inesperados não vazam detalhes internos. | **Implementada e testada** (Fase 0) |
| RN-GER-04 | Toda requisição possui `requestId` para correlação em logs e erros. | **Implementada e testada** (Fase 0) |
| RN-GER-05 | Operações de venda, pagamento, delivery e sincronização offline são idempotentes por `Idempotency-Key`/`clientRequestId`. | **Implementada e testada** na Fase 4 para `POST /sales` e `POST /sales/{id}/pay` (chave única por tenant; replay com o mesmo corpo devolve a resposta; corpo diferente → `409`). Delivery/offline: Fases 6/10 |

## Multi-tenancy e acesso

| ID | Regra | Status |
| --- | --- | --- |
| RN-SEG-01 | O tenant vem exclusivamente do token. `tenant_id` enviado pelo cliente é ignorado. | **Implementada e testada** (Fase 1: `TenantIsolationIntegrationTest`) |
| RN-SEG-02 | A loja ativa (`X-Store-Id`) é validada contra as lojas do usuário em cada requisição. | **Implementada e testada** (Fase 1: `AccessContextFilter`; malformado/sem acesso → 403 auditado) |
| RN-SEG-03 | Registro de outro tenant/loja responde 404 (não revela existência) e a tentativa é auditada. | **Implementada e testada** (Fase 1: `CROSS_TENANT_ACCESS`) |
| RN-SEG-04 | Filtros globais (Hibernate Filter/RLS) não são a única proteção: serviços verificam a propriedade. | **Implementada e testada** (Fase 1: `@TenantId` + verificação nos serviços + RLS com usuário sem bypass) |
| RN-SEG-05 | Backend valida todas as permissões; o frontend apenas esconde o que não é permitido. | **Implementada e testada** (Fase 1: `@PreAuthorize` por permissão; menus e rotas filtrados pela mesma regra) |
| RN-SEG-06 | JWT sem dados sensíveis; access token de 15 min; refresh token rotativo, com hash, revogável e com detecção de reutilização. | **Implementada e testada** (Fase 1) |
| RN-SEG-07 | Endpoints administrativos/internos nunca públicos sem proteção. | **Implementada e testada** (Fase 0: tudo fora de `/api/v1/public/**` exige autenticação) |
| RN-SEG-08 | E-mail de login é único na plataforma; login só com e-mail e senha. | **Implementada e testada** (Fase 1, D-017) |
| RN-SEG-09 | Senha: Argon2; 10 a 128 caracteres com letras e números; 5 falhas bloqueiam por 15 min; falha de login sempre com mensagem genérica. | **Implementada e testada** (Fase 1) |
| RN-SEG-10 | Senha definida por terceiros (cadastro, redefinição, administrador inicial) é provisória e exige troca antes de qualquer outra operação. | **Implementada e testada** (Fase 1) |
| RN-SEG-11 | Ninguém concede papel, permissão ou loja que não possui. Só proprietários concedem `OWNER` ou gerenciam proprietários. | **Implementada e testada** (Fase 1) |
| RN-SEG-12 | A empresa mantém ao menos um proprietário ativo e uma loja ativa; ninguém desativa a si mesmo. | **Implementada e testada** (Fase 1) |
| RN-SEG-13 | Desativar usuário, redefinir ou trocar senha revoga as sessões (refresh tokens) imediatamente. | **Implementada e testada** (Fase 1) |
| RN-SEG-14 | Empresas são cadastradas pelo administrador da plataforma em operação atômica (empresa + primeira loja + proprietário). | **Implementada e testada** (Fase 1, D-019) |
| RN-SEG-15 | Alterações de papéis, permissões e lojas valem no próximo access token (até 15 min). A tela usa `/auth/me`, lido do banco a cada consulta. | **Implementada** (Fase 1, D-020) |

## Catálogo e preços

| ID | Regra | Status |
| --- | --- | --- |
| RN-CAT-01 | O catálogo (categorias, produtos, variações, adicionais, combos e receitas) é da empresa. Preço próprio por variação e disponibilidade por produto são da loja. | **Implementada e testada** (Fase 2, D-024) |
| RN-CAT-02 | Todo produto tem ao menos uma variação; produto simples tem uma variação sem nome. Cada variação é um item vendável (código, códigos de barras, preço e custo). | **Implementada e testada** (Fase 2) |
| RN-CAT-03 | Códigos de barras aceitos: EAN-8, EAN-13, UPC-A e GTIN-14, com dígito verificador. | **Implementada e testada** (Fase 2) |
| RN-CAT-04 | Categorias têm dois níveis. Nome único por nível. Exclusão bloqueada se houver subcategorias, produtos ou promoções. | **Implementada e testada** (Fase 2) |
| RN-CAT-05 | Promoções não se acumulam: vale a de menor preço, avaliada no fuso da loja. | **Implementada e testada** (Fase 2: `PriceCalculator` + `store-items`) |
| RN-CAT-06 | Só o proprietário cria ou altera promoção para todas as lojas; os demais restringem às lojas a que têm acesso. | **Implementada e testada** (Fase 2) |
| RN-CAT-07 | Importação CSV/XLSX valida todas as linhas antes de gravar; qualquer erro persiste nada. Casa produto pelo nome e variação por código ou nome; variações ausentes da planilha são preservadas. Combos, adicionais, receitas, imagens e promoções não entram na planilha. | **Implementada e testada** (Fase 2, D-026) |
| RN-CAT-08 | Imagens (produto e logo) são reprocessadas: metadados EXIF/GPS descartados; JPEG/PNG/WebP até 5 MB; no máximo 8 por produto. | **Implementada e testada** (Fase 2, D-025) |

## Estoque

| ID | Regra | Status |
| --- | --- | --- |
| RN-EST-01 | Estoque independente por loja. | **Implementada e testada** (Fase 3: saldo por `store_id` + `variant_id`; isolamento no `StockIntegrationTest`) |
| RN-EST-02 | Movimentações são imutáveis; correções são novas movimentações. | **Implementada e testada** (Fase 3: `stock_movement` sem `UPDATE`/`DELETE`; `StockLedger` é o único caminho de escrita) |
| RN-EST-03 | Locking impede vender duas vezes o último item. | **Implementada e testada** (Fase 3 saídas manuais; Fase 4 venda no PDV: `CashPosIntegrationTest.lastUnitCannotBeSoldTwice`) |
| RN-EST-04 | Transferência passa por origem → trânsito → recebimento. | **Implementada e testada** (Fase 3, D-031: `TRANSFER_OUT` na criação, `IN_TRANSIT`, `TRANSFER_IN` no recebimento) |
| RN-EST-05 | Lotes são opcionais; saída sem lote consome FIFO (validade mais próxima). Produto sem `trackStock` não aceita movimento. | **Implementada e testada** (Fase 3, D-030) |
| RN-EST-06 | Custo médio ponderado na entrada: `(qtdAtual × médio + qtdEntrada × custo) / (qtdAtual + qtdEntrada)`. Saída não altera o médio. | **Implementada e testada** (Fase 3, D-032) |
| RN-EST-07 | Pedido de compra: `DRAFT` → `SENT` → recebimento parcial/total. Fornecedor inativo não entra em pedido novo. | **Implementada e testada** (Fase 3, D-032) |

## Caixa e PDV

| ID | Regra | Status |
| --- | --- | --- |
| RN-CX-01 | Venda direta exige caixa aberto. | **Implementada e testada** (Fase 4) |
| RN-CX-02 | Um operador não opera dois caixas abertos simultaneamente, salvo regra administrativa explícita. | **Implementada e testada** (Fase 4, D-040: caixa comum 1 `OPEN` na empresa; `OWNER`/`MANAGER` 1 por loja) |
| RN-CX-03 | Caixa fechado não aceita novas vendas naquele turno. | **Implementada e testada** (Fase 4) |
| RN-CX-04 | Finalização da venda integra venda, estoque e financeiro de forma atômica. | **Implementada e testada** (Fase 4, D-035: estoque `SALE` + gaveteiro na mesma transação) |
| RN-CX-05 | Cancelamentos e descontos são auditados e respeitam limites de permissão. | **Implementada e testada** (Fase 4, D-037: `PDV_DISCOUNT`, `PDV_CANCEL_ITEM`, PIN) |

## Comandas, cozinha e delivery

| ID | Regra | Status |
| --- | --- | --- |
| RN-CMD-01 | Itens sem flag de cozinha não geram ticket. | **Implementada e testada** (Fase 5, D-044: `sendToKitchen=false` recusado no envio; fechamento não abre ticket) |
| RN-CMD-02 | Itens enviados à cozinha mantêm histórico; alterações posteriores geram alerta destacado no KDS. | **Implementada e testada** (Fase 5: `updateItem`/`cancelItem` após envio marca `alerted` no ticket) |
| RN-DLV-01 | Backend revalida preço, estoque, horário e regras no checkout. | **Implementada** (Fase 6: `DeliveryOrderService.checkout` recalcula preço, zona, cupom, horário/`accepting_orders` e estoque; D-091) |
| RN-DLV-02 | Pedido reserva estoque; recusa ou cancelamento libera a reserva. | **Implementada** (Fase 6: `RESERVE` no checkout; `RELEASE` na recusa/cancelamento) |
| RN-DLV-03 | Momento da baixa definitiva (aceite ou entrega) é configurável, mantendo consistência entre reserva e saldo. | **Implementada** (Fase 6: `store_settings.stock_deduct_on` `ACCEPT` ou `DELIVER`; `RELEASE` + `SALE`) |
| RN-DLV-04 | Indisponibilidade do WhatsApp nunca bloqueia venda ou pedido. | **Implementada** (Fase 6: envio após commit; falha vira fallback wa.me; pedido permanece) |
| RN-DLV-05 | Checkout do delivery grava ou atualiza o cliente (documento/telefone) e endereço de entrega. | **Implementada** (D-093) |
| RN-DLV-06 | Cada mudança de status do pedido dispara mensagem WhatsApp ao cliente (modelos por status). | **Implementada** (D-093) |
| RN-DLV-07 | Checkout público aceita dinheiro (com troco), PIX, débito e crédito, em até dois meios; faturamento na entrega confirma o pagamento. | **Implementada** (D-099) |

## Pagamentos, fiscal e SaaS

| ID | Regra | Status |
| --- | --- | --- |
| RN-PAG-01 | PIX só é considerado pago com confirmação confiável do provedor (nunca pelo frontend). | **Implementada e testada** na Fase 4 como confirmação do operador (`POST /payments/{id}/confirm`, D-033). No delivery, a confirmação ocorre no faturamento da entrega (D-055). Webhook de PSP: Fases 9/11 |
| RN-PAG-02 | Dados sensíveis de cartão nunca são armazenados. | **Implementada** (Fase 4: só método, valor e status; sem PAN/CVV) |
| RN-PAG-03 | Dinheiro e pagamentos manuais funcionam sem gateway externo. | **Implementada e testada** (Fase 4) |
| RN-FIS-01 | Emissão mockada nunca é emissão fiscal válida; mock só em dev/test. | **Implementada e testada** (Fase 11, D-081: `valid=false` se `mock=true`; produção `none`) |
| RN-SAS-01 | Bloqueio por inadimplência preserva os dados e permite regularização. | **Implementada e testada** (Fase 9: `Tenant.suspend()`; login já recusa `SUSPENDED`; `reactivate` e pagamento confirmado reativam) |
| RN-SAS-02 | Novo cadastro inicia trial Basic de 14 dias. | **Implementada e testada** (Fase 9, D-068: trial no onboard; V10 nas empresas já existentes) |
| RN-SAS-03 | Criar ou reativar loja/usuário respeita o teto do plano vigente. | **Implementada e testada** (Fase 9, D-069: Basic 1 loja/5 usuários; `BillingSaaSIntegrationTest`) |

## Dashboard, relatórios e avaliação

| ID | Regra | Status |
| --- | --- | --- |
| RN-REL-01 | Dashboard e relatórios leem dados reais do período; `allStores` só consolida o tenant quando há `REPORTS_VIEW`. | **Implementada e testada** (Fase 8, D-064) |
| RN-REL-02 | Exportação CSV/XLSX/PDF usa a mesma tabela do relatório. | **Implementada e testada** (Fase 8, D-065) |
| RN-REL-03 | Avaliação: uma nota 1–5 por venda concluída; o registro é imutável. | **Implementada e testada** (Fase 8, D-066) |

## Offline, auditoria e LGPD

| ID | Regra | Status |
| --- | --- | --- |
| RN-OFF-01 | Venda pendente nunca é tratada como registrada no servidor. | **Implementada e testada** (Fase 10, D-073: fila local até `POST /offline/sales` aceitar; PIX/crédito/débito recusados) |
| RN-AUD-01 | Registros de auditoria não são alterados nem excluídos por operações comuns. | **Implementada e testada** (Fase 1: o usuário da aplicação só tem `INSERT`/`SELECT` em `audit_log`) |
| RN-AUD-02 | São auditados: login (sucesso/falha/bloqueio), logout, reutilização de refresh token, troca/redefinição de senha, acesso negado, loja negada, acesso a outro tenant e toda alteração de empresa, loja e usuário (com valores anterior e novo). A auditoria de falhas é gravada mesmo quando a operação é revertida. | **Implementada e testada** (Fase 1) |
| RN-LGPD-01 | Campanhas exigem consentimento (opt-in) registrado. | **Implementada e testada** (Fase 7: envio recusa se nenhum cliente ativo com `marketing_consent`) |
| RN-LGPD-02 | Titular pode exportar e pedir anonimização dos dados pessoais. | **Implementada e testada** (Fase 11, D-084) |
| RN-DEMO-01 | Dados de demonstração nunca são carregados em produção. | Ativa: não existe carga de demonstração. A V2 semeia apenas o catálogo de papéis e permissões (dado de referência). O administrador inicial só é criado se configurado por variável de ambiente |
