package com.slsmart.fiscal.provider;

import com.slsmart.shared.exception.BusinessRuleException;

/** Adaptador de NFC-e, SAT ou NF-e preparado; a emissão real exige homologação. */
public class PreparedFiscalProvider implements FiscalProvider {

    private final String name;

    public PreparedFiscalProvider(String name) {
        this.name = name;
    }

    @Override
    public String name() {
        return name;
    }

    @Override
    public boolean mock() {
        return false;
    }

    @Override
    public FiscalIssueResult issue(FiscalIssueCommand command) {
        throw new BusinessRuleException(
                "O provedor " + name + " ainda não está homologado. A emissão real não está disponível.");
    }

    @Override
    public void cancel(String accessKey, String reason) {
        throw new BusinessRuleException(
                "O provedor " + name + " ainda não está homologado. O cancelamento real não está disponível.");
    }
}
