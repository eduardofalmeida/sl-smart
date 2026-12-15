package com.slsmart.fiscal.provider;

import com.slsmart.fiscal.domain.FiscalKind;
import com.slsmart.sales.domain.Sale;

public record FiscalIssueCommand(Sale sale, FiscalKind kind, int number, int series) {
}
