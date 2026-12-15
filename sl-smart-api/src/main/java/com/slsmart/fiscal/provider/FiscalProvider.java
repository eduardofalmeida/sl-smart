package com.slsmart.fiscal.provider;

/**
 * Adaptador de emissão. O mock nunca produz documento válido (RN-FIS-01).
 * Adaptadores NFC-e/SAT/NF-e ficam preparados e recusam emissão até homologação.
 */
public interface FiscalProvider {

    String name();

    boolean mock();

    /** true somente após homologação SEFAZ real. */
    default boolean homologated() {
        return false;
    }

    FiscalIssueResult issue(FiscalIssueCommand command);

    void cancel(String accessKey, String reason);
}
