package com.slsmart.shared.tenant;

/**
 * Define {@code app.store_scope} antes das consultas que agregam lojas.
 * {@code allStores} falso limpa o escopo: a consulta usa o id da loja corrente.
 */
public interface StoreAggregationScope {

    void bind(boolean allStores);
}
