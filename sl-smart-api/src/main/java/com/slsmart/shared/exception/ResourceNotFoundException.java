package com.slsmart.shared.exception;

public class ResourceNotFoundException extends ApiException {

    public ResourceNotFoundException(String resourceName) {
        super(ErrorCode.RESOURCE_NOT_FOUND, resourceName + " não encontrado(a).");
    }
}
