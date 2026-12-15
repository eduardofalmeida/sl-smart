# AGENTS.md — Instruções permanentes

Leia antes de qualquer alteração: `docs/MASTER_SPEC.md` (escopo), `docs/IMPLEMENTATION_PLAN.md` (fase atual), `docs/DECISIONS.md` (decisões vigentes).

## Processo

- Trabalhe **somente na fase autorizada** (ver `IMPLEMENTATION_PLAN.md`). Ao concluir uma fase, pare e aguarde autorização explícita.
- Antes de codificar: analise o código existente, planeje e identifique riscos e conflitos.
- Decisões que afetem a arquitetura ou as regras de negócio: interrompa e apresente o problema e as alternativas.
- Uma funcionalidade só está concluída de ponta a ponta: persistência real, validação no backend, tratamento de erros e testes.
- Ao final de cada subfase, execute o protocolo da §18 da especificação e entregue o relatório (ENTREGA, TESTES, API, FRONTEND, PENDÊNCIAS, STATUS).
- Atualize `docs/` sempre que comportamento, contrato ou decisão mudar.
- Comunicação com o usuário em **português**.

## Proibições

- Funcionalidades apenas visuais; dados mockados tratados como reais; métodos vazios, TODOs ou implementações fictícias.
- Desabilitar, ignorar ou enfraquecer testes, lint ou cobertura para passar o build.
- Expor entidades JPA nas APIs; regra de negócio em controllers; `double`/`float` para dinheiro.
- `ddl-auto=update`; editar migrations já aplicadas.
- Segredos no código ou em arquivos versionados.
- Confiar em `tenant_id` vindo do cliente; dados sensíveis no JWT; armazenar dados de cartão.
- H2 como substituto de PostgreSQL em testes de integração.
- Carregar dados de demonstração em produção.
- Restaurar backup sobre o banco principal sem autorização explícita do usuário.

## Ambiente

```bash
source scripts/dev-env.sh          # JDK 21, Node 22, Docker (toolchain em ~/.local/sl-smart-tools)
```

| Ação | Comando |
| --- | --- |
| Backend: testes + cobertura | `cd sl-smart-api && ./mvnw -B verify` (exige Docker) |
| Frontend: validação completa | `cd sl-smart-web && npm run lint && npm run typecheck && npm test && npm run build` |
| Subir tudo | `scripts/start.sh` |
| Teste de restauração | `scripts/verify-backup.sh` |

## Convenções de código

**Backend** (`com.slsmart.<módulo>`):
- Pacotes `controller`, `service`, `repository`, `domain`, `dto`, `mapper`.
- DTOs são `record`; mapeamento via MapStruct.
- Erros de negócio: `BusinessRuleException` / `ResourceNotFoundException` com `ErrorCode`. Nunca montar respostas de erro manualmente.
- `Clock` injetado (UTC); nunca `LocalDateTime.now()` direto.
- Todo serviço novo precisa de testes. A cobertura de pacotes `service` é verificada pelo JaCoCo (≥ 70%).
- Migrations: `V<n>__descricao.sql`, com `tenant_id` em toda tabela de negócio.

**Frontend** (`src/features/<feature>/`):
- Chamadas HTTP somente via `apiClient`; dados do servidor via TanStack Query; erros via `ApiError`.
- Use os componentes de `components/ui`, `feedback`, `data-table` e `layout`. Não recrie componentes.
- Navegação: `navigation/nav-items.ts` é a fonte única.
- Textos via i18n (`i18n/locales/pt-BR.ts`).
- Redirecionamentos derivados de entrada externa passam por `safeInternalPath`.
- Acessibilidade WCAG AA: rótulos, foco visível, navegação por teclado. O lint `jsx-a11y` é obrigatório.
