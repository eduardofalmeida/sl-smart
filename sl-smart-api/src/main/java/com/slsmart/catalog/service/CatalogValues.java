package com.slsmart.catalog.service;

import com.slsmart.catalog.domain.MeasureUnit;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** Interpretação dos valores da planilha (booleanos, números, listas e unidade). */
final class CatalogValues {

    private CatalogValues() {
    }

    static Optional<Boolean> bool(String raw) {
        String value = normalize(raw);
        if (value.isEmpty()) {
            return Optional.empty();
        }
        return switch (value) {
            case "sim", "s", "yes", "y", "true", "1", "ativo" -> Optional.of(true);
            case "nao", "n", "no", "false", "0", "inativo" -> Optional.of(false);
            default -> throw new IllegalArgumentException("Use sim ou não.");
        };
    }

    static Optional<BigDecimal> decimal(String raw) {
        if (raw == null) {
            return Optional.empty();
        }
        String value = raw.trim().replace(" ", "");
        if (value.isEmpty()) {
            return Optional.empty();
        }
        if (value.contains(",") && value.contains(".")) {
            value = value.replace(".", "").replace(',', '.');
        } else if (value.contains(",")) {
            value = value.replace(',', '.');
        }
        try {
            return Optional.of(new BigDecimal(value));
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Número inválido.");
        }
    }

    static Optional<MeasureUnit> unit(String raw) {
        String value = normalize(raw);
        if (value.isEmpty()) {
            return Optional.empty();
        }
        try {
            return Optional.of(MeasureUnit.valueOf(value.toUpperCase(Locale.ROOT)));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Unidade inválida. Use UN, CX, PCT, DZ, KG, G, L ou ML.");
        }
    }

    static List<String> list(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        List<String> items = new ArrayList<>();
        for (String part : raw.split("[;|]")) {
            String item = part.trim();
            if (!item.isEmpty()) {
                items.add(item);
            }
        }
        return items;
    }

    /** Código da estação do KDS como a estação o guarda: sem espaços nas pontas e em maiúsculas. */
    static String stationCode(String raw) {
        String text = raw == null ? null : raw.trim();
        return text == null || text.isEmpty() ? null : text.toUpperCase(java.util.Locale.ROOT);
    }

    static String text(String raw) {
        return raw == null ? "" : raw.trim();
    }

    private static String normalize(String raw) {
        return CatalogColumn.normalize(raw);
    }
}
