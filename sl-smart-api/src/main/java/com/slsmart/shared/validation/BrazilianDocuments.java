package com.slsmart.shared.validation;

import java.util.regex.Pattern;

/** Validação de CPF e de telefone brasileiro usada nos cadastros feitos na operação (D-121). */
public final class BrazilianDocuments {

    private static final Pattern CPF_FORMAT = Pattern.compile("^\\d{11}$");
    private static final Pattern REPEATED = Pattern.compile("^(\\d)\\1{10}$");

    private BrazilianDocuments() {
    }

    /** CPF com 11 dígitos (máscara já removida) e dígitos verificadores corretos. */
    public static boolean isValidCpf(String digits) {
        if (digits == null || !CPF_FORMAT.matcher(digits).matches() || REPEATED.matcher(digits).matches()) {
            return false;
        }
        return checkDigit(digits, 9) == digits.charAt(9) - '0' && checkDigit(digits, 10) == digits.charAt(10) - '0';
    }

    private static int checkDigit(String digits, int length) {
        int sum = 0;
        for (int index = 0; index < length; index++) {
            sum += (digits.charAt(index) - '0') * (length + 1 - index);
        }
        int rest = (sum * 10) % 11;
        return rest == 10 ? 0 : rest;
    }

    /**
     * Telefone brasileiro: DDD de 11 a 99 e 8 dígitos (fixo) ou 9 começando por 9 (celular).
     * Aceita o DDI 55 na frente, com ou sem {@code +}.
     */
    public static boolean isValidPhone(String normalized) {
        if (normalized == null) {
            return false;
        }
        String digits = normalized.startsWith("+") ? normalized.substring(1) : normalized;
        if (!digits.chars().allMatch(Character::isDigit)) {
            return false;
        }
        if ((digits.length() == 12 || digits.length() == 13) && digits.startsWith("55")) {
            digits = digits.substring(2);
        }
        if (digits.length() != 10 && digits.length() != 11) {
            return false;
        }
        if (digits.charAt(0) == '0' || digits.charAt(1) == '0') {
            return false;
        }
        return digits.length() == 10 || digits.charAt(2) == '9';
    }
}
