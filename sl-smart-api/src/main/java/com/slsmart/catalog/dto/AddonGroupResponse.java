package com.slsmart.catalog.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record AddonGroupResponse(
        UUID id,
        String name,
        String description,
        int minSelect,
        int maxSelect,
        boolean active,
        List<Option> options,
        long productCount,
        Instant createdAt,
        Instant updatedAt,
        Long version) {

    /** Mesma resposta com o nome do insumo de cada opção (tela de cadastro, D-126). */
    public AddonGroupResponse withIngredientNames(Map<UUID, String> names) {
        return withOptions(options.stream().map(option -> new Option(option.id(), option.name(), option.price(),
                option.active(), option.ingredientVariantId(), option.ingredientQuantity(),
                option.ingredientVariantId() == null ? null : names.get(option.ingredientVariantId()))).toList());
    }

    /** Sem os insumos: o PDV e a vitrine pública não precisam saber a composição do adicional. */
    public AddonGroupResponse withoutIngredients() {
        return withOptions(options.stream().map(option -> new Option(option.id(), option.name(), option.price(),
                option.active(), null, null, null)).toList());
    }

    private AddonGroupResponse withOptions(List<Option> replaced) {
        return new AddonGroupResponse(id, name, description, minSelect, maxSelect, active, replaced, productCount,
                createdAt, updatedAt, version);
    }

    public record Option(UUID id, String name, BigDecimal price, boolean active, UUID ingredientVariantId,
                         BigDecimal ingredientQuantity, String ingredientName) {
    }
}
