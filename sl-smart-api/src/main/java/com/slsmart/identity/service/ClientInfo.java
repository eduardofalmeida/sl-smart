package com.slsmart.identity.service;

/** Origem da requisição de autenticação, registrada no refresh token. */
public record ClientInfo(String userAgent, String ipAddress) {

    public ClientInfo {
        userAgent = truncate(userAgent, 255);
        ipAddress = truncate(ipAddress, 45);
    }

    private static String truncate(String value, int max) {
        return value == null || value.length() <= max ? value : value.substring(0, max);
    }
}
