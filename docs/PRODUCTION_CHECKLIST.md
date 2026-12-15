# Checklist de produção e homologação

Use este documento no go-live. Itens com **bloqueia** impedem a abertura comercial.

## Ambiente

- [ ] PostgreSQL 16, Redis 7 e storage S3/R2 provisionados; backups automáticos ligados (**bloqueia**)
- [ ] `SLSMART_DB_*`, `SLSMART_JWT_SECRET` (≥ 256 bits), `SLSMART_STORAGE_*` e senhas com 12+ caracteres (**bloqueia**)
- [ ] `SLSMART_JWT_ALLOW_EPHEMERAL_SECRET` ausente ou `false`
- [ ] `SPRING_PROFILES_ACTIVE=prod` e `ddl-auto=validate`
- [ ] `SLSMART_FISCAL_PROVIDER=none` até a homologação SEFAZ (**bloqueia** se estiver `mock`)
- [ ] `SLSMART_REFRESH_COOKIE_SECURE=true` e CORS só com origens HTTPS
- [ ] Perfil `prod` (Swagger desligado). `SLSMART_SWAGGER_ENABLED` só liga a documentação fora de produção
- [ ] Segredos de webhook lidos em Configurações da empresa (`GET /company/webhook-secrets`), um por empresa
- [ ] TLS na borda; `/actuator/metrics` e `/actuator/prometheus` só na rede interna
- [ ] Administrador da plataforma criado por variável de ambiente, não por seed

## Dados e operação

- [ ] `scripts/verify-backup.sh` executado no ambiente de homologação
- [ ] Restauração documentada (`scripts/restore-db.sh`); overwrite do banco principal só com `CONFIRM_OVERWRITE=sim`
- [ ] Sem carga de demonstração
- [ ] Planos SaaS e trial conferidos; empresa de homologação com plano adequado
- [ ] Impressoras, formas de pagamento e usuários reais cadastrados

## Integrações externas (limitações deste corte)

- [ ] Fiscal real (NFC-e/SAT/NF-e): emissão bloqueada até homologação; status em `GET /fiscal/provider` (`certificatePath` via env)
- [ ] PSP/PIX: webhook `POST /api/v1/public/webhooks/payments/{tenantId}/stub` com o segredo da empresa + confirmação manual
- [ ] WhatsApp Cloud API: opcional (`credentialsConfigured`); fila com summary/retry; sem credencial → wa.me
- [ ] Importação de XML de NF-e de compra: disponível (`POST /purchase-orders/import-xml`); validar matching de itens/fornecedor
- [ ] Billing SaaS automático: webhook `POST /api/v1/public/webhooks/billing/{tenantId}/stub` com o segredo da empresa
- [ ] Marketplace: ingestão stub; conectores iFood/etc. ainda não
- [ ] Web Push: subscriptions + SW; envio real exige VAPID privado (não versionado)

## Testes finais

- [ ] Login, troca de senha, isolamento de tenant e loja
- [ ] PDV, caixa, comanda, cozinha, delivery, clientes, financeiro, dashboard
- [ ] Offline: fila só sincroniza após `201`; PIX offline recusado
- [ ] Fiscal em homologação interna só com `mock`, nunca no domínio de produção
- [ ] LGPD: exportar e anonimizar um cliente de teste
- [ ] `scripts/load-smoke.sh` contra a API de homologação
- [ ] Frontend: `npm run lint && npm run typecheck && npm test && npm run build`

## Homologação comercial

Pronto quando os itens **bloqueia** estiverem ok e o responsável aceitar por escrito as limitações de fiscal e PSP. A Fase 11 deixa a base para homologação comercial; autorização SEFAZ fica fora deste corte.
