package com.slsmart.shared.exception;

import com.slsmart.shared.web.RequestIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import org.slf4j.MDC;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;

/**
 * Monta respostas RFC 7807 padronizadas, usadas tanto pelo handler global quanto pelos
 * handlers de segurança (que executam fora do DispatcherServlet).
 */
@Component
public class ProblemDetailFactory {

    static final String TYPE_PREFIX = "urn:slsmart:problem:";
    private static final String TRACE_ID_MDC_KEY = "traceId";

    private final Clock clock;

    public ProblemDetailFactory(Clock clock) {
        this.clock = clock;
    }

    public ProblemDetail create(ErrorCode code, String detail, List<ErrorDetail> details, HttpServletRequest request) {
        return create(code, code.status(), detail, details, request);
    }

    public ProblemDetail create(ErrorCode code, HttpStatusCode status, String detail,
                                List<ErrorDetail> details, HttpServletRequest request) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        enrich(problem, code, details, request);
        return problem;
    }

    public void enrich(ProblemDetail problem, ErrorCode code, List<ErrorDetail> details, HttpServletRequest request) {
        String path = request.getRequestURI();
        problem.setType(URI.create(TYPE_PREFIX + code.name().toLowerCase(Locale.ROOT).replace('_', '-')));
        problem.setTitle(code.title());
        problem.setInstance(URI.create(path));
        problem.setProperty("code", code.name());
        problem.setProperty("timestamp", Instant.now(clock).toString());
        problem.setProperty("path", path);
        problem.setProperty("details", details == null ? List.of() : details);
        putIfPresent(problem, "requestId", RequestIdFilter.currentRequestId(request));
        putIfPresent(problem, "traceId", MDC.get(TRACE_ID_MDC_KEY));
    }

    private static void putIfPresent(ProblemDetail problem, String name, String value) {
        if (value != null && !value.isBlank()) {
            problem.setProperty(name, value);
        }
    }
}
