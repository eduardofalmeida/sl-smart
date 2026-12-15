package com.slsmart.shared.security;

import com.slsmart.shared.audit.AuditActions;
import com.slsmart.shared.audit.AuditEvent;
import com.slsmart.shared.exception.ErrorCode;
import com.slsmart.shared.tenant.StoreAggregationScope;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.StoreScopeContext;
import com.slsmart.shared.tenant.TenantContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.lang.NonNull;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Executado após a autenticação JWT. Para cada requisição autenticada:
 * <ol>
 *   <li>bloqueia tudo, exceto a troca de senha, enquanto ela for obrigatória;</li>
 *   <li>define o tenant da requisição a partir do token (nunca do cliente);</li>
 *   <li>valida o header {@code X-Store-Id} contra as lojas do usuário e o estado da loja,
 *       auditando tentativas negadas.</li>
 * </ol>
 */
public class AccessContextFilter extends OncePerRequestFilter {

    private final ProblemDetailSecurityHandlers problemWriter;
    private final ApplicationEventPublisher events;
    private final LiveAccess liveAccess;
    private final StoreAggregationScope storeAggregation;

    public AccessContextFilter(ProblemDetailSecurityHandlers problemWriter, ApplicationEventPublisher events,
                               LiveAccess liveAccess, StoreAggregationScope storeAggregation) {
        this.problemWriter = problemWriter;
        this.events = events;
        this.liveAccess = liveAccess;
        this.storeAggregation = storeAggregation;
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                                    @NonNull FilterChain chain) throws ServletException, IOException {
        Optional<AuthenticatedPrincipal> current = CurrentPrincipal.get();
        if (current.isEmpty()) {
            chain.doFilter(request, response);
            return;
        }
        AuthenticatedPrincipal principal = current.get();
        try {
            if (principal.tenantId() != null) {
                TenantContext.enterTenant(principal.tenantId());
            }
            UUID storeId = null;
            String storeHeader = request.getHeader(StoreContext.HEADER);
            if (storeHeader != null && !storeHeader.isBlank()) {
                try {
                    storeId = UUID.fromString(storeHeader.trim());
                } catch (IllegalArgumentException ex) {
                    denyStore(request, response, storeHeader.trim());
                    return;
                }
            }
            Optional<ErrorCode> denial = liveAccess.denial(principal, storeId, request.getRequestURI());
            if (denial.isPresent()) {
                if (denial.get() == ErrorCode.STORE_ACCESS_DENIED) {
                    denyStore(request, response, storeHeader == null ? "" : storeHeader.trim());
                    return;
                }
                if (denial.get() == ErrorCode.PASSWORD_CHANGE_REQUIRED) {
                    problemWriter.write(request, response, ErrorCode.PASSWORD_CHANGE_REQUIRED,
                            "Defina uma nova senha antes de continuar.");
                    return;
                }
                problemWriter.write(request, response, denial.get(), "Sessão encerrada. Entre novamente.");
                return;
            }
            if (storeId != null) {
                StoreContext.set(storeId);
            }
            if (principal.tenantId() != null) {
                storeAggregation.bind("true".equalsIgnoreCase(request.getParameter("allStores")));
            }
            chain.doFilter(request, response);
        } finally {
            StoreScopeContext.clear();
            StoreContext.clear();
            TenantContext.clear();
        }
    }

    private void denyStore(HttpServletRequest request, HttpServletResponse response, String storeHeader)
            throws IOException {
        events.publishEvent(AuditEvent.of(AuditActions.STORE_ACCESS_DENIED)
                .entity("STORE", truncate(storeHeader))
                .reason(request.getMethod() + " " + request.getRequestURI())
                .independent()
                .build());
        problemWriter.write(request, response, ErrorCode.STORE_ACCESS_DENIED,
                "Você não tem acesso à loja informada ou ela está inativa.");
    }

    private static String truncate(String value) {
        return value.length() > 64 ? value.substring(0, 64) : value;
    }
}
