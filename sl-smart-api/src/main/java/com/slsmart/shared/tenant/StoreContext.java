package com.slsmart.shared.tenant;

import com.slsmart.shared.exception.ApiException;
import com.slsmart.shared.exception.ErrorCode;
import java.util.Optional;
import java.util.UUID;

/**
 * Loja ativa da requisição (header {@code X-Store-Id}), já validada contra as lojas do usuário
 * pelo filtro de segurança antes de chegar aos controllers.
 */
public final class StoreContext {

    public static final String HEADER = "X-Store-Id";

    private static final ThreadLocal<UUID> CURRENT = new ThreadLocal<>();

    private StoreContext() {
    }

    public static Optional<UUID> currentStoreId() {
        return Optional.ofNullable(CURRENT.get());
    }

    public static UUID requireStoreId() {
        return currentStoreId().orElseThrow(() -> new ApiException(ErrorCode.STORE_REQUIRED,
                "Selecione uma loja para executar esta operação."));
    }

    public static void set(UUID storeId) {
        CURRENT.set(storeId);
    }

    public static void clear() {
        CURRENT.remove();
    }
}
