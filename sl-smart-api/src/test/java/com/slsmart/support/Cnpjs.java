package com.slsmart.support;

import java.util.concurrent.ThreadLocalRandom;

/** Gera CNPJs numéricos válidos (dígitos verificadores corretos) e distintos para os testes. */
public final class Cnpjs {

    private static final int[] FIRST_WEIGHTS = {5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2};
    private static final int[] SECOND_WEIGHTS = {6, 5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2};

    private Cnpjs() {
    }

    public static String random() {
        StringBuilder base = new StringBuilder();
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int i = 0; i < 8; i++) {
            base.append(random.nextInt(10));
        }
        base.append("0001");
        return withCheckDigits(base.toString());
    }

    public static String withCheckDigits(String base12) {
        int first = checkDigit(base12, FIRST_WEIGHTS);
        int second = checkDigit(base12 + first, SECOND_WEIGHTS);
        return base12 + first + second;
    }

    private static int checkDigit(String value, int[] weights) {
        int sum = 0;
        for (int i = 0; i < weights.length; i++) {
            sum += (value.charAt(i) - '0') * weights[i];
        }
        int rest = sum % 11;
        return rest < 2 ? 0 : 11 - rest;
    }
}
