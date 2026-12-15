# Revisão de segurança e LGPD (Fase 11)

Revisão estática do código e dos contratos. Não substitui pentest nem parecer jurídico.

## Isolamento e autenticação

- Tenant vem do JWT e do `TenantContext`; `tenant_id` do cliente é ignorado.
- Loja ativa vem de `X-Store-Id`, conferida no banco a cada requisição (vínculo e loja ativa). Usuário inativo perde o access token na hora.
- `allStores` agrega só as lojas do usuário. Quem cobre todas as lojas ativas vê a empresa; os demais veem o subconjunto.
- RLS no PostgreSQL com `FORCE ROW LEVEL SECURITY`. O usuário da aplicação não é dono das tabelas e não tem `BYPASSRLS`.
- Refresh token em cookie httpOnly; access token só em memória no frontend.
- Senhas com Argon2; JWT HS256 com segredo de ambiente (nunca efêmero em produção).

## Superfície HTTP

- Endpoints de negócio atrás de JWT + `@PreAuthorize`.
- Rotas públicas: login, status, cardápio da loja, tracking, QR da mesa (`/api/v1/public/tables/{token}`).
- Service worker não cacheia `/api` nem `/ws`.
- Headers: `nosniff`, `X-Frame-Options: DENY`, `Referrer-Policy: no-referrer`, `Content-Security-Policy` aplicada (não só relatório).
- Upload limitado (5 MB / 10 MB). Swagger fica desligado no perfil `prod`.

## Dados e dinheiro

- Valores monetários em `NUMERIC`/`BigDecimal`. Sem PAN/CVV.
- `audit_log` imutável para a aplicação (`INSERT`/`SELECT`).
- `sale_review` e `stock_movement` sem `UPDATE`/`DELETE` no usuário da aplicação.
- Segredos de webhook ficam na empresa (`payment`, `billing`, `marketplace`), não em variável global. Pagamento e billing usam `/{tenantId}/stub`.

## Fiscal (RN-FIS-01)

- Mock só em `dev`/`test`. Produção: `slsmart.fiscal.provider=none`.
- Resposta sempre inclui `mock` e `valid`; mock implica `valid=false`.
- Adaptadores NFC-e/SAT/NF-e recusam emissão até homologação. Certificado digital não entra no repositório.

## LGPD

- Consentimento de marketing (`marketing_consent` + `consent_at`); campanha só com opt-in (RN-LGPD-01).
- Exportação e anonimização do titular (RN-LGPD-02), auditadas (`CUSTOMER_EXPORTED`, `CUSTOMER_ANONYMIZED`).
- Anonimização remove nome, documento, e-mail, telefone, notas, endereços e consentimento; desativa o cadastro.
- A mesma operação redige pedido de delivery, destino e corpo de notificação e apaga respostas idempotentes que continham o dado. O `audit_log` histórico não é reescrito (a aplicação não tem `UPDATE`). Auditorias novas de cliente guardam só situação, limite e consentimento.
- A busca pública por telefone não devolve o código de rastreio. O detalhe exige código e telefone e não devolve documento nem endereço.
- Ficha completa de cliente exige `CUSTOMERS_MANAGE` ou `FINANCE_VIEW`. Balcão e salão recebem id, nome, final do telefone e situação.
- Vendas, fiado e pontos permanecem sem PII (retenção fiscal/contábil).
- Direito de exclusão total de lançamentos financeiros não é oferecido (base legal de obrigação legal).

## Riscos aceitos neste corte

- Sem WAF dedicado; há rate limit Nginx (auth + `/api/v1/public/`) e filtro in-memory na API (`PublicRateLimitFilter`). CSP em modo Report-Only (borda + API).
- Sem FCM; notificações dependem do navegador aberto.
- WhatsApp e PSP reais não estão ligados.
- Cobertura JaCoCo de delivery/WhatsApp foi ampliada (D-100); `./mvnw verify` deve ser revalidado no ambiente com Docker.
