package com.slsmart.shared.exception;

import org.springframework.http.HttpStatus;

/**
 * Códigos de erro estáveis expostos no campo {@code code} das respostas ProblemDetail.
 * O frontend depende destes valores; renomear um código é uma mudança incompatível de API.
 */
public enum ErrorCode {

    VALIDATION_ERROR(HttpStatus.BAD_REQUEST, "Dados inválidos"),
    MALFORMED_REQUEST(HttpStatus.BAD_REQUEST, "Requisição malformada"),
    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "Não autenticado"),
    FORBIDDEN(HttpStatus.FORBIDDEN, "Acesso negado"),
    RESOURCE_NOT_FOUND(HttpStatus.NOT_FOUND, "Recurso não encontrado"),
    METHOD_NOT_ALLOWED(HttpStatus.METHOD_NOT_ALLOWED, "Método não permitido"),
    NOT_ACCEPTABLE(HttpStatus.NOT_ACCEPTABLE, "Formato de resposta não suportado"),
    CONFLICT(HttpStatus.CONFLICT, "Conflito"),
    CONCURRENT_MODIFICATION(HttpStatus.CONFLICT, "Registro alterado por outra operação"),
    PAYLOAD_TOO_LARGE(HttpStatus.PAYLOAD_TOO_LARGE, "Conteúdo muito grande"),
    UNSUPPORTED_MEDIA_TYPE(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Tipo de conteúdo não suportado"),
    BUSINESS_RULE_VIOLATION(HttpStatus.UNPROCESSABLE_ENTITY, "Regra de negócio violada"),
    TOO_MANY_REQUESTS(HttpStatus.TOO_MANY_REQUESTS, "Muitas requisições"),
    SERVICE_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "Serviço indisponível"),
    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "Erro interno"),

    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "Credenciais inválidas"),
    SESSION_EXPIRED(HttpStatus.UNAUTHORIZED, "Sessão expirada"),
    REFRESH_TOKEN_ROTATED(HttpStatus.CONFLICT, "Sessão renovada por outra requisição"),
    PASSWORD_CHANGE_REQUIRED(HttpStatus.FORBIDDEN, "Troca de senha obrigatória"),
    TENANT_SUSPENDED(HttpStatus.FORBIDDEN, "Empresa suspensa"),
    STORE_ACCESS_DENIED(HttpStatus.FORBIDDEN, "Acesso à loja negado"),
    STORE_REQUIRED(HttpStatus.BAD_REQUEST, "Loja não informada"),
    DUPLICATE_VALUE(HttpStatus.CONFLICT, "Valor já cadastrado");

    private final HttpStatus status;
    private final String title;

    ErrorCode(HttpStatus status, String title) {
        this.status = status;
        this.title = title;
    }

    public HttpStatus status() {
        return status;
    }

    public String title() {
        return title;
    }

    public static ErrorCode fromStatus(int status) {
        return switch (status) {
            case 400 -> MALFORMED_REQUEST;
            case 401 -> UNAUTHORIZED;
            case 403 -> FORBIDDEN;
            case 404 -> RESOURCE_NOT_FOUND;
            case 405 -> METHOD_NOT_ALLOWED;
            case 406 -> NOT_ACCEPTABLE;
            case 409 -> CONFLICT;
            case 413 -> PAYLOAD_TOO_LARGE;
            case 415 -> UNSUPPORTED_MEDIA_TYPE;
            case 422 -> BUSINESS_RULE_VIOLATION;
            case 429 -> TOO_MANY_REQUESTS;
            case 503 -> SERVICE_UNAVAILABLE;
            default -> status >= 500 ? INTERNAL_ERROR : MALFORMED_REQUEST;
        };
    }
}
