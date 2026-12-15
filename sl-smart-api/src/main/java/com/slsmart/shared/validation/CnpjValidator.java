package com.slsmart.shared.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Valida CNPJ no formato numérico tradicional e no alfanumérico (Receita Federal, a partir de 07/2026):
 * 12 caracteres [0-9A-Z] + 2 dígitos verificadores numéricos. O valor de cada caractere é o seu código
 * ASCII menos 48, de modo que dígitos mantêm o valor original.
 */
public class CnpjValidator implements ConstraintValidator<Cnpj, String> {

    private static final Pattern FORMAT = Pattern.compile("^[0-9A-Z]{12}[0-9]{2}$");
    private static final Pattern REPEATED = Pattern.compile("^(.)\\1{13}$");
    private static final int[] WEIGHTS_FIRST = {5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2};
    private static final int[] WEIGHTS_SECOND = {6, 5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2};

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        return value == null || isValid(value);
    }

    /** Remove máscara (pontos, barra, hífen, espaços) e converte para maiúsculas. */
    public static String normalize(String value) {
        return value == null ? null : value.replaceAll("[.\\-/\\s]", "").toUpperCase(Locale.ROOT);
    }

    public static boolean isValid(String raw) {
        String cnpj = normalize(raw);
        if (cnpj == null || !FORMAT.matcher(cnpj).matches() || REPEATED.matcher(cnpj).matches()) {
            return false;
        }
        int first = checkDigit(cnpj, WEIGHTS_FIRST);
        int second = checkDigit(cnpj, WEIGHTS_SECOND);
        return cnpj.charAt(12) - '0' == first && cnpj.charAt(13) - '0' == second;
    }

    private static int checkDigit(String cnpj, int[] weights) {
        int sum = 0;
        for (int i = 0; i < weights.length; i++) {
            sum += (cnpj.charAt(i) - '0') * weights[i];
        }
        int remainder = sum % 11;
        return remainder < 2 ? 0 : 11 - remainder;
    }
}
