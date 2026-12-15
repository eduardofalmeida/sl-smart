package com.slsmart.shared.validation;

/** Códigos de barras GTIN (EAN-8, UPC-A, EAN-13 e GTIN-14) com dígito verificador. */
public final class Gtin {

    private Gtin() {
    }

    /** Remove espaços e hífens; devolve nulo se vazio. */
    public static String normalize(String value) {
        if (value == null) {
            return null;
        }
        String digits = value.replaceAll("[\\s-]", "");
        return digits.isEmpty() ? null : digits;
    }

    public static boolean isValid(String code) {
        if (code == null || !code.matches("^([0-9]{8}|[0-9]{12,14})$")) {
            return false;
        }
        int sum = 0;
        int length = code.length();
        for (int i = 0; i < length - 1; i++) {
            int digit = code.charAt(i) - '0';
            boolean weightThree = (length - 1 - i) % 2 == 1;
            sum += weightThree ? digit * 3 : digit;
        }
        int check = (10 - sum % 10) % 10;
        return check == code.charAt(length - 1) - '0';
    }
}
