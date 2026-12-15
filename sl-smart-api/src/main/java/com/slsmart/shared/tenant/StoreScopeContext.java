package com.slsmart.shared.tenant;

/**
 * Escopo de loja aplicado na conexão junto com o tenant. Vazio libera o filtro
 * {@code app_store_allowed} (consultas que já trazem o id da loja). {@code *} agrega
 * todas as lojas da empresa. {@code none} não vê nenhuma. Uma lista de UUIDs separada
 * por vírgula restringe a agregação às lojas do usuário.
 */
public final class StoreScopeContext {

    private static final ThreadLocal<String> CURRENT = new ThreadLocal<>();

    private StoreScopeContext() {
    }

    public static String current() {
        String value = CURRENT.get();
        return value == null ? "" : value;
    }

    public static void set(String scope) {
        CURRENT.set(scope == null ? "" : scope);
    }

    public static void clear() {
        CURRENT.remove();
    }
}
