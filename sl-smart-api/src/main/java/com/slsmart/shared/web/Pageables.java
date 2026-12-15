package com.slsmart.shared.web;

import java.util.Map;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/**
 * Normaliza a paginação recebida do cliente: limita o tamanho da página e aceita apenas campos de
 * ordenação conhecidos (nome público → propriedade da entidade), evitando erros e consultas arbitrárias.
 */
public final class Pageables {

    public static final int MAX_PAGE_SIZE = 100;

    private Pageables() {
    }

    public static Pageable sanitize(Pageable requested, Map<String, String> allowedSorts, Sort defaultSort) {
        int size = Math.min(Math.max(requested.getPageSize(), 1), MAX_PAGE_SIZE);
        int page = Math.max(requested.getPageNumber(), 0);
        Sort sort = Sort.unsorted();
        for (Sort.Order order : requested.getSort()) {
            String property = allowedSorts.get(order.getProperty());
            if (property != null) {
                sort = sort.and(Sort.by(order.getDirection(), property));
            }
        }
        return PageRequest.of(page, size, sort.isSorted() ? sort : defaultSort);
    }
}
