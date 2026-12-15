package com.slsmart.shared.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.slsmart.shared.audit.AuditActions;
import com.slsmart.shared.audit.AuditEvent;
import com.slsmart.shared.exception.ErrorCode;
import com.slsmart.shared.exception.ProblemDetailFactory;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

/**
 * Converte falhas de autenticação/autorização ocorridas na cadeia de filtros em ProblemDetail,
 * mantendo o mesmo contrato de erro do restante da API.
 */
@Component
public class ProblemDetailSecurityHandlers implements AuthenticationEntryPoint, AccessDeniedHandler {

    static final String FORBIDDEN_MESSAGE = "Você não possui permissão para executar esta operação.";

    private final ProblemDetailFactory problemFactory;
    private final ObjectMapper objectMapper;
    private final ApplicationEventPublisher events;

    public ProblemDetailSecurityHandlers(ProblemDetailFactory problemFactory, ObjectMapper objectMapper,
                                         ApplicationEventPublisher events) {
        this.problemFactory = problemFactory;
        this.objectMapper = objectMapper;
        this.events = events;
    }

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException authException) throws IOException {
        response.setHeader("WWW-Authenticate", "Bearer");
        write(request, response, ErrorCode.UNAUTHORIZED, "Autenticação necessária ou token inválido/expirado.");
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
                       AccessDeniedException accessDeniedException) throws IOException {
        publishAccessDenied(events, request);
        write(request, response, ErrorCode.FORBIDDEN, FORBIDDEN_MESSAGE);
    }

    public void write(HttpServletRequest request, HttpServletResponse response, ErrorCode code, String message)
            throws IOException {
        ProblemDetail problem = problemFactory.create(code, message, List.of(), request);
        response.setStatus(problem.getStatus());
        response.setCharacterEncoding("UTF-8");
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        objectMapper.writeValue(response.getOutputStream(), problem);
    }

    /** Registra a negativa de permissão de um usuário autenticado. */
    public static void publishAccessDenied(ApplicationEventPublisher events, HttpServletRequest request) {
        if (CurrentPrincipal.get().isPresent()) {
            events.publishEvent(AuditEvent.of(AuditActions.ACCESS_DENIED)
                    .reason(request.getMethod() + " " + request.getRequestURI())
                    .independent()
                    .build());
        }
    }
}
