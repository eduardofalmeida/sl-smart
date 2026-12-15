package com.slsmart.shared.tenant;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Escopo de isolamento da thread atual. Define qual tenant é visível ao Hibernate ({@code @TenantId})
 * e ao PostgreSQL (Row Level Security) nas conexões obtidas a partir de então.
 *
 * <p>O tenant de uma requisição autenticada vem exclusivamente do access token. O modo sistema
 * (sem filtro de tenant) existe apenas para fluxos que, por natureza, precedem a identificação do
 * tenant (login, renovação de sessão) ou são da administração da plataforma.
 *
 * <p>O escopo é aplicado na conexão no momento em que ela é obtida; por isso, trocas de escopo
 * dentro de uma transação ativa são proibidas.
 */
public final class TenantContext {

    private static final ThreadLocal<Scope> CURRENT = new ThreadLocal<>();

    private TenantContext() {
    }

    /** {@code tenantId} nulo com {@code system=false} significa "nenhum tenant": nada é visível. */
    public record Scope(UUID tenantId, boolean system) {

        static final Scope NONE = new Scope(null, false);
        static final Scope SYSTEM = new Scope(null, true);

        static Scope tenant(UUID tenantId) {
            return new Scope(Objects.requireNonNull(tenantId, "tenantId"), false);
        }
    }

    public static Scope current() {
        Scope scope = CURRENT.get();
        return scope == null ? Scope.NONE : scope;
    }

    public static Optional<UUID> currentTenantId() {
        return Optional.ofNullable(current().tenantId());
    }

    public static UUID requireTenantId() {
        return currentTenantId().orElseThrow(() -> new IllegalStateException(
                "Operação exige um tenant no contexto da requisição."));
    }

    public static boolean isSystem() {
        return current().system();
    }

    /** Executa {@code action} sem filtro de tenant. Uso restrito a fluxos de autenticação e plataforma. */
    public static <T> T callAsSystem(Supplier<T> action) {
        return callWith(Scope.SYSTEM, action);
    }

    public static void runAsSystem(Runnable action) {
        callAsSystem(() -> {
            action.run();
            return null;
        });
    }

    /** Executa {@code action} restrito ao tenant informado. */
    public static <T> T callInTenant(UUID tenantId, Supplier<T> action) {
        return callWith(Scope.tenant(tenantId), action);
    }

    /** Define o escopo da requisição. Uso exclusivo do filtro de segurança, que deve chamar {@link #clear()}. */
    public static void enterTenant(UUID tenantId) {
        ensureNoActiveTransaction();
        CURRENT.set(Scope.tenant(tenantId));
    }

    public static void clear() {
        CURRENT.remove();
    }

    private static <T> T callWith(Scope scope, Supplier<T> action) {
        ensureNoActiveTransaction();
        Scope previous = CURRENT.get();
        CURRENT.set(scope);
        try {
            return action.get();
        } finally {
            if (previous == null) {
                CURRENT.remove();
            } else {
                CURRENT.set(previous);
            }
        }
    }

    private static void ensureNoActiveTransaction() {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException(
                    "O escopo de tenant não pode ser alterado dentro de uma transação ativa.");
        }
    }
}
