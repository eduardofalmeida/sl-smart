package com.slsmart.shared.tenant;

import java.util.UUID;

/** Verifica, no tenant corrente, se a loja existe e está ativa. Implementado pelo módulo de lojas. */
public interface StoreAccessVerifier {

    boolean isActiveStore(UUID storeId);
}
