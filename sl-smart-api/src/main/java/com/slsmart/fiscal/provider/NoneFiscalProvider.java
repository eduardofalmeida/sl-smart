package com.slsmart.fiscal.provider;

import com.slsmart.shared.exception.BusinessRuleException;

public class NoneFiscalProvider implements FiscalProvider {

    @Override
    public String name() {
        return "none";
    }

    @Override
    public boolean mock() {
        return false;
    }

    @Override
    public FiscalIssueResult issue(FiscalIssueCommand command) {
        throw new BusinessRuleException("Nenhum provedor fiscal configurado. Configure slsmart.fiscal.provider.");
    }

    @Override
    public void cancel(String accessKey, String reason) {
        throw new BusinessRuleException("Nenhum provedor fiscal configurado.");
    }
}
