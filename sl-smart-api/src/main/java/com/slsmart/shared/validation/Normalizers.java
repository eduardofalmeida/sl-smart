package com.slsmart.shared.validation;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

/** Normalização de entradas textuais antes da persistência. */
public final class Normalizers {

    private Normalizers() {
    }

    /** Remove espaços nas pontas; vazio vira nulo. */
    public static String text(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    public static String email(String value) {
        String text = text(value);
        return text == null ? null : text.toLowerCase(Locale.ROOT);
    }

    /** Mantém apenas dígitos e o "+" inicial. */
    public static String phone(String value) {
        String text = text(value);
        if (text == null) {
            return null;
        }
        String digits = text.replaceAll("[^0-9]", "");
        return text.startsWith("+") ? "+" + digits : digits;
    }

    /**
     * Formas equivalentes de um telefone brasileiro: com e sem máscara, com e sem DDI 55.
     * Serve para achar o mesmo cliente sem cadastrar de novo.
     */
    public static List<String> phoneVariants(String value) {
        String normalized = phone(value);
        if (normalized == null) {
            return List.of();
        }
        String digits = normalized.startsWith("+") ? normalized.substring(1) : normalized;
        if (digits.isEmpty()) {
            return List.of();
        }
        String local = digits.startsWith("55") && digits.length() >= 12 ? digits.substring(2) : digits;
        String withCountry = local.startsWith("55") ? local : "55" + local;
        LinkedHashSet<String> variants = new LinkedHashSet<>();
        variants.add(digits);
        variants.add("+" + digits);
        variants.add(local);
        variants.add("+" + local);
        variants.add(withCountry);
        variants.add("+" + withCountry);
        return List.copyOf(variants);
    }

    /** CEP brasileiro com 8 dígitos, sem máscara. Inválido ou curto vira nulo. */
    public static String postalCode(String value) {
        String text = text(value);
        if (text == null) {
            return null;
        }
        String digits = text.replaceAll("\\D", "");
        return digits.length() == 8 ? digits : null;
    }

    public static String color(String value) {
        String text = text(value);
        return text == null ? null : text.toLowerCase(Locale.ROOT);
    }
}
