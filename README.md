# SL Smart

SaaS de gestão comercial, PDV, adegas, bares e restaurantes. Multiempresa, multiloja e responsivo.

> **Estado atual:** Fase 11 (Fiscal e lançamento) concluída. Ver [`docs/IMPLEMENTATION_PLAN.md`](docs/IMPLEMENTATION_PLAN.md).

| Componente | Tecnologia |
| --- | --- |
| `sl-smart-api` | Java 21, Spring Boot 3.5, PostgreSQL 16, Flyway, Redis 7, Spring Security (JWT) |
| `sl-smart-web` | React 18, TypeScript, Vite, TanStack Query, Zustand, Tailwind v4, Radix/shadcn |
| Infra | Docker Compose, Nginx (borda), SeaweedFS (S3 local), GitHub Actions |

## Documentação

| Documento | Conteúdo |
| --- | --- |
| [MASTER_SPEC](docs/MASTER_SPEC.md) | especificação completa |
| [IMPLEMENTATION_PLAN](docs/IMPLEMENTATION_PLAN.md) | fases e progresso |
| [ARCHITECTURE](docs/ARCHITECTURE.md) | arquitetura e módulos |
| [DATABASE](docs/DATABASE.md) | modelo, convenções, migrations, backup |
| [API](docs/API.md) | padrões, erros, endpoints |
| [BUSINESS_RULES](docs/BUSINESS_RULES.md) | regras críticas |
| [DECISIONS](docs/DECISIONS.md) | decisões técnicas |
| [SECURITY_REVIEW](docs/SECURITY_REVIEW.md) | revisão de segurança e LGPD |
| [PRODUCTION_CHECKLIST](docs/PRODUCTION_CHECKLIST.md) | homologação e go-live |
| [AGENTS](AGENTS.md) | instruções permanentes para agentes |

## Pré-requisitos

- Docker Desktop (ou Docker Engine + Compose v2).
- Para desenvolvimento fora dos contêineres: JDK 21 e Node 22.12+.
  - Neste ambiente estão em `~/.local/sl-smart-tools`; carregue com `source scripts/dev-env.sh`.
  - O Maven não precisa ser instalado: use `./mvnw`.

## Subir o ambiente completo (Docker Compose)

```bash
cp .env.example .env
# Edite .env: troque as senhas "troque-..." e gere a chave JWT:
#   openssl rand -base64 64   → SLSMART_JWT_SECRET
#   openssl rand -hex 24      → POSTGRES_APP_PASSWORD
# Defina SLSMART_BOOTSTRAP_ADMIN_EMAIL e SLSMART_BOOTSTRAP_ADMIN_PASSWORD (administrador inicial)
scripts/start.sh
```

O script valida as variáveis, constrói as imagens, aguarda todos os serviços ficarem saudáveis e verifica os endpoints.

### Primeiro acesso

1. Na primeira inicialização, a API cria o **administrador da plataforma** com `SLSMART_BOOTSTRAP_ADMIN_EMAIL` e `SLSMART_BOOTSTRAP_ADMIN_PASSWORD`. Isso só ocorre se ainda não houver administrador; alterar as variáveis depois não muda a senha.
2. Entre em http://localhost:8080 com essas credenciais. A troca de senha é obrigatória no primeiro acesso.
3. Em **Empresas → Nova empresa**, cadastre a empresa, a primeira loja e o proprietário (com senha provisória).
4. O proprietário entra, troca a senha e cadastra lojas e usuários em **Lojas** e **Usuários**.

| URL | Descrição |
| --- | --- |
| http://localhost:8080 | aplicação web |
| http://localhost:8080/swagger-ui.html | Swagger UI |
| http://localhost:8080/v3/api-docs | contrato OpenAPI |
| http://localhost:8080/api/v1/public/system/status | status da API |
| http://localhost:8080/actuator/health | health check |

Outros comandos:

```bash
docker compose ps                 # estado dos serviços
docker compose logs -f api        # logs da API (JSON ECS em prod)
docker compose down               # parar (dados preservados nos volumes)
```

## Desenvolvimento local

Modo recomendado: banco e Redis no Docker, API e frontend com hot reload.

```bash
source scripts/dev-env.sh
docker compose up -d postgres redis

# Terminal 1 — API em http://localhost:8080 (profile dev)
scripts/run-api-dev.sh

# Terminal 2 — Web em http://localhost:5173 (proxy /api → localhost:8080)
cd sl-smart-web && npm install && npm run dev
```

> Nesse modo, não suba os serviços `api`/`nginx` do Compose, pois a porta 8080 seria disputada. Para apontar o Vite para outro destino, use `VITE_DEV_API_PROXY_TARGET`.

Para rodar a API pelo IntelliJ: importe `sl-smart-api/pom.xml` como projeto Maven, ative **Settings → Build → Compiler → Annotation Processors → Enable annotation processing** (o MapStruct gera os `*MapperImpl`) e use o profile `dev`. Antes de dar Run, pare o contêiner `api` do Compose se ele estiver na porta 8080.

## Testes e qualidade

```bash
# Backend: unidade + integração (Testcontainers: exige Docker) + cobertura JaCoCo
cd sl-smart-api && ./mvnw -B verify

# Frontend
cd sl-smart-web && npm run lint && npm run typecheck && npm test && npm run build
```

O CI (`.github/workflows/ci.yml`) executa:
- build e testes do backend, com verificação das migrations em PostgreSQL real;
- lint, typecheck, testes e build do frontend;
- build das imagens Docker.

## Scripts

| Script | Função |
| --- | --- |
| `scripts/dev-env.sh` | carrega JDK/Node locais e variáveis do Docker (`source`) |
| `scripts/start.sh` | sobe e valida o ambiente completo |
| `scripts/run-api-dev.sh` | executa a API com profile `dev` contra o Compose |
| `scripts/backup-db.sh` | backup (`pg_dump -Fc`) validado, com checksum, em `backups/` |
| `scripts/restore-db.sh <arquivo>` | restaura em `<db>_restore` (banco principal só com `CONFIRM_OVERWRITE=sim`) |
| `scripts/verify-backup.sh` | teste de restauração completo em banco temporário |

## Configuração

Todas as configurações vêm de variáveis de ambiente (ver `.env.example`). Nenhum segredo é versionado.

| Variável | Uso |
| --- | --- |
| `SPRING_PROFILES_ACTIVE` | `dev`, `hml` ou `prod` |
| `POSTGRES_*`, `REDIS_*` | credenciais e portas (publicadas só em 127.0.0.1). `POSTGRES_USER` é o dono do schema (somente migrações) |
| `STORAGE_ACCESS_KEY`, `STORAGE_SECRET_KEY`, `STORAGE_BUCKET` | armazenamento S3-compatível (SeaweedFS no Compose; imagens de produtos e logos) |
| `POSTGRES_APP_USER`, `POSTGRES_APP_PASSWORD` | usuário da aplicação, criado pelas migrações sem superusuário/BYPASSRLS (senha ≥ 12 caracteres); ver D-018 |
| `SLSMART_JWT_SECRET` | chave HMAC Base64 (≥ 32 bytes), obrigatória fora do dev |
| `SLSMART_BOOTSTRAP_ADMIN_EMAIL`, `_PASSWORD`, `_NAME` | administrador inicial da plataforma (opcional; senha provisória com a política de senhas). Nome com espaços entre aspas |
| `SLSMART_REFRESH_COOKIE_SECURE` | atributo `Secure` do cookie de sessão (padrão `true`; use `false` só em HTTP local) |
| `SLSMART_CORS_ALLOWED_ORIGINS` | origens CORS (vazio = mesma origem via Nginx) |
| `SLSMART_SWAGGER_ENABLED` | habilita Swagger UI e `/v3/api-docs` |

## Limitações conhecidas

- Mudanças de papéis e permissões valem no próximo access token (até 15 min). Desativação e redefinição de senha revogam as sessões imediatamente ([D-020](docs/DECISIONS.md)).
- Leitura de código de barras por câmera e `html5-qrcode` ficam para a Fase 10; no PDV o código é digitado (nome, código interno ou barras). Impressão do comprovante usa `window.print` (`react-to-print` não foi adicionado, D-014).
- Importação de XML de NF-e de compra permanece futura; a emissão fiscal mockada está na Fase 11 (D-081). Curva ABC/reposição está na Fase 10 (D-029).
- PIX sem PSP: pendente até o operador confirmar no caixa (D-033). Fiado, cliente e DRE: Fase 7 (D-034, D-058 a D-063).
- Cardápio QR público e leitura por câmera ficam na Fase 10; a comanda `QR_CODE` já gera `qr_token` (D-047). Tipo `DELIVERY` está reservado para a Fase 6 (D-048).
- Configurações operacionais da loja (taxa, pedido mínimo, tempo de preparo) e horário de funcionamento entram na Fase 6.
- Funcionamento offline (PWA/IndexedDB) está previsto na Fase 10.
- React Router v6 tem um aviso de segurança cuja correção só existe na v7. Está mitigado por `safeInternalPath`; ver [D-014](docs/DECISIONS.md).
