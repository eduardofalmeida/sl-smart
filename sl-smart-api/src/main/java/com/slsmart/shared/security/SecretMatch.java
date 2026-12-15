package com.slsmart.shared.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/** Comparação de segredo em tempo constante, sem revelar o tamanho quando os dois existem. */
public final class SecretMatch {

    private SecretMatch() {
    }

    public static boolean matches(String expected, String provided) {
        if (expected == null || expected.isBlank() || provided == null) {
            return false;
        }
        byte[] left = expected.getBytes(StandardCharsets.UTF_8);
        byte[] right = provided.getBytes(StandardCharsets.UTF_8);
        if (left.length != right.length) {
            MessageDigest.isEqual(left, left);
            return false;
        }
        return MessageDigest.isEqual(left, right);
    }
}
