package com.slsmart.fiscal.provider;

public record FiscalIssueResult(
        String accessKey,
        String protocol,
        String xml,
        byte[] pdf,
        boolean mock) {
}
