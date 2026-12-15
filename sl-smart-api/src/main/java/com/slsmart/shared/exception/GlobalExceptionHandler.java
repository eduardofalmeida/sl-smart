package com.slsmart.shared.exception;

import com.slsmart.shared.security.ProblemDetailSecurityHandlers;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Path;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.lang.NonNull;
import org.springframework.lang.Nullable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final String GENERIC_INTERNAL_MESSAGE =
            "Ocorreu um erro inesperado. Tente novamente e, se o problema persistir, informe o código da requisição ao suporte.";

    private final ProblemDetailFactory problemFactory;
    private final ApplicationEventPublisher events;

    public GlobalExceptionHandler(ProblemDetailFactory problemFactory, ApplicationEventPublisher events) {
        this.problemFactory = problemFactory;
        this.events = events;
    }

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ProblemDetail> handleApiException(ApiException ex, HttpServletRequest request) {
        ErrorCode code = ex.getErrorCode();
        return respond(problemFactory.create(code, ex.getMessage(), ex.getDetails(), request));
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ProblemDetail> handleConstraintViolation(ConstraintViolationException ex,
                                                                   HttpServletRequest request) {
        List<ErrorDetail> details = ex.getConstraintViolations().stream()
                .map(v -> new ErrorDetail(leafName(v.getPropertyPath()), v.getMessage(),
                        v.getConstraintDescriptor().getAnnotation().annotationType().getSimpleName()))
                .toList();
        return respond(problemFactory.create(ErrorCode.VALIDATION_ERROR,
                "Um ou mais campos estão inválidos.", details, request));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ProblemDetail> handleTypeMismatch(MethodArgumentTypeMismatchException ex,
                                                            HttpServletRequest request) {
        ErrorDetail detail = new ErrorDetail(ex.getName(), "Valor em formato inválido.", "TypeMismatch");
        return respond(problemFactory.create(ErrorCode.VALIDATION_ERROR,
                "Um ou mais parâmetros estão inválidos.", List.of(detail), request));
    }

    @ExceptionHandler({OptimisticLockingFailureException.class, PessimisticLockingFailureException.class})
    public ResponseEntity<ProblemDetail> handleConcurrency(RuntimeException ex, HttpServletRequest request) {
        log.warn("Conflito de concorrência em {}: {}", request.getRequestURI(), ex.getMessage());
        return respond(problemFactory.create(ErrorCode.CONCURRENT_MODIFICATION,
                "O registro foi alterado por outra operação. Atualize os dados e tente novamente.", List.of(), request));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ProblemDetail> handleDataIntegrity(DataIntegrityViolationException ex,
                                                             HttpServletRequest request) {
        log.warn("Violação de integridade em {}: {}", request.getRequestURI(), ex.getMostSpecificCause().getMessage());
        return respond(problemFactory.create(ErrorCode.CONFLICT,
                "A operação viola uma restrição de integridade dos dados.", List.of(), request));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ProblemDetail> handleAccessDenied(AccessDeniedException ex, HttpServletRequest request) {
        ProblemDetailSecurityHandlers.publishAccessDenied(events, request);
        return respond(problemFactory.create(ErrorCode.FORBIDDEN,
                "Você não possui permissão para executar esta operação.", List.of(), request));
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ProblemDetail> handleAuthentication(AuthenticationException ex, HttpServletRequest request) {
        return respond(problemFactory.create(ErrorCode.UNAUTHORIZED,
                "Autenticação necessária.", List.of(), request));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> handleUnexpected(Exception ex, HttpServletRequest request) {
        log.error("Erro inesperado em {} {}", request.getMethod(), request.getRequestURI(), ex);
        return respond(problemFactory.create(ErrorCode.INTERNAL_ERROR, GENERIC_INTERNAL_MESSAGE, List.of(), request));
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(@NonNull MethodArgumentNotValidException ex,
                                                                  @NonNull HttpHeaders headers,
                                                                  @NonNull HttpStatusCode status,
                                                                  @NonNull WebRequest request) {
        List<ErrorDetail> details = ex.getBindingResult().getAllErrors().stream()
                .map(GlobalExceptionHandler::toDetail)
                .toList();
        ProblemDetail problem = problemFactory.create(ErrorCode.VALIDATION_ERROR, status,
                "Um ou mais campos estão inválidos.", details, servletRequest(request));
        return ResponseEntity.status(status).headers(headers).body(problem);
    }

    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(@NonNull HandlerMethodValidationException ex,
                                                                            @NonNull HttpHeaders headers,
                                                                            @NonNull HttpStatusCode status,
                                                                            @NonNull WebRequest request) {
        List<ErrorDetail> details = ex.getParameterValidationResults().stream()
                .flatMap(result -> result.getResolvableErrors().stream()
                        .map(error -> new ErrorDetail(result.getMethodParameter().getParameterName(),
                                error.getDefaultMessage(), lastCode(error.getCodes()))))
                .toList();
        ProblemDetail problem = problemFactory.create(ErrorCode.VALIDATION_ERROR, status,
                "Um ou mais parâmetros estão inválidos.", details, servletRequest(request));
        return ResponseEntity.status(status).headers(headers).body(problem);
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(@NonNull Exception ex, @Nullable Object body,
                                                             @NonNull HttpHeaders headers,
                                                             @NonNull HttpStatusCode statusCode,
                                                             @NonNull WebRequest request) {
        ProblemDetail problem = body instanceof ProblemDetail existing
                ? existing
                : ProblemDetail.forStatus(statusCode);
        ErrorCode code = ErrorCode.fromStatus(statusCode.value());
        if (statusCode.is5xxServerError()) {
            log.error("Erro do framework ao processar {}", servletRequest(request).getRequestURI(), ex);
            problem.setDetail(GENERIC_INTERNAL_MESSAGE);
        } else {
            problem.setDetail(frameworkDetail(ex, code));
        }
        problemFactory.enrich(problem, code, List.of(), servletRequest(request));
        return ResponseEntity.status(statusCode).headers(headers).body(problem);
    }

    private static String frameworkDetail(Exception ex, ErrorCode code) {
        if (ex instanceof HttpMediaTypeNotSupportedException) {
            return "O tipo de conteúdo enviado não é suportado por este endpoint.";
        }
        return switch (code) {
            case MALFORMED_REQUEST -> "A requisição está malformada ou possui parâmetros ausentes.";
            case RESOURCE_NOT_FOUND -> "O recurso solicitado não existe.";
            case METHOD_NOT_ALLOWED -> "O método HTTP não é permitido para este recurso.";
            case NOT_ACCEPTABLE -> "O formato de resposta solicitado não é suportado.";
            case PAYLOAD_TOO_LARGE -> "O conteúdo enviado excede o tamanho máximo permitido.";
            case UNSUPPORTED_MEDIA_TYPE -> "O tipo de conteúdo enviado não é suportado por este endpoint.";
            default -> code.title() + ".";
        };
    }

    private static ErrorDetail toDetail(ObjectError error) {
        String field = error instanceof FieldError fieldError ? fieldError.getField() : null;
        return new ErrorDetail(field, error.getDefaultMessage(), error.getCode());
    }

    /** Remove o prefixo de método/parâmetro (ex.: {@code listar.page} → {@code page}). */
    private static String leafName(Path path) {
        String leaf = null;
        for (Path.Node node : path) {
            leaf = node.getName();
        }
        return leaf;
    }

    private static String lastCode(String[] codes) {
        return codes == null || codes.length == 0 ? null : codes[codes.length - 1];
    }

    private static HttpServletRequest servletRequest(WebRequest request) {
        return ((NativeWebRequest) request).getNativeRequest(HttpServletRequest.class);
    }

    private static ResponseEntity<ProblemDetail> respond(ProblemDetail problem) {
        return ResponseEntity.status(problem.getStatus()).body(problem);
    }
}
