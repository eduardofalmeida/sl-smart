package com.slsmart.shared.exception;

import java.util.List;

public class BusinessRuleException extends ApiException {

    public BusinessRuleException(String message) {
        super(ErrorCode.BUSINESS_RULE_VIOLATION, message);
    }

    public BusinessRuleException(String message, List<ErrorDetail> details) {
        super(ErrorCode.BUSINESS_RULE_VIOLATION, message, details);
    }
}
