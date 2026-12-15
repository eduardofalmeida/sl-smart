package com.slsmart.sales.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.slsmart.sales.domain.IdempotencyRecord;
import com.slsmart.sales.repository.IdempotencyRecordRepository;
import com.slsmart.shared.exception.ApiException;
import com.slsmart.shared.exception.ErrorCode;
import com.slsmart.shared.exception.ErrorDetail;
import com.slsmart.shared.privacy.PersonalDataErasure;
import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.shared.validation.Normalizers;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class IdempotencyService {

    private final IdempotencyRecordRepository repository;
    private final ObjectMapper json;
    private final Clock clock;
    private final TransactionTemplate requiresNew;

    public IdempotencyService(IdempotencyRecordRepository repository, ObjectMapper json, Clock clock,
                              PlatformTransactionManager transactions) {
        this.repository = repository;
        this.json = json;
        this.clock = clock;
        this.requiresNew = new TransactionTemplate(transactions);
        this.requiresNew.setPropagationBehavior(Propagation.REQUIRES_NEW.value());
    }

    public String requireKey(String key) {
        String value = Normalizers.text(key);
        if (value == null || value.length() < 8 || value.length() > 64 || !value.matches("[A-Za-z0-9._-]+")) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "Informe Idempotency-Key (8 a 64 caracteres).",
                    List.of(new ErrorDetail("Idempotency-Key", "Chave de idempotência obrigatória.", "NotBlank")));
        }
        return value;
    }

    public String hash(Object body) {
        try {
            return sha256(json.writeValueAsBytes(body));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Falha ao serializar o corpo da requisição.", ex);
        }
    }

    public <T> T run(String rawKey, Object body, Class<T> type, String method, String path, Supplier<T> action) {
        String key = requireKey(rawKey);
        String requestHash = hash(body);
        Optional<T> ready = existing(key, requestHash, type);
        if (ready.isPresent()) {
            return ready.get();
        }
        try {
            return requiresNew.execute(status -> {
                Optional<T> again = existing(key, requestHash, type);
                if (again.isPresent()) {
                    return again.get();
                }
                T created = action.get();
                store(key, method, path, requestHash, created);
                return created;
            });
        } catch (RuntimeException ex) {
            if (uniqueKey(ex)) {
                return existing(key, requestHash, type).orElseThrow(() -> ex);
            }
            throw ex;
        }
    }

    public <T> Optional<T> existing(String key, String requestHash, Class<T> type) {
        return repository.findByTenantIdAndKey(TenantContext.requireTenantId(), key).map(record -> {
            if (!record.getRequestHash().equals(requestHash)) {
                throw new ApiException(ErrorCode.CONFLICT,
                        "A chave de idempotência já foi usada com outro conteúdo.");
            }
            try {
                return json.readValue(record.getResponseBody(), type);
            } catch (JsonProcessingException ex) {
                throw new IllegalStateException("Resposta idempotente inválida.", ex);
            }
        });
    }

    public void store(String key, String method, String path, String requestHash, Object response) {
        try {
            repository.save(new IdempotencyRecord(TenantContext.requireTenantId(), key, method, path, requestHash,
                    201, json.writeValueAsString(response), clock.instant()));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Falha ao gravar a resposta idempotente.", ex);
        }
    }

    @Scheduled(cron = "0 20 4 * * *")
    public void purgeExpired() {
        var cutoff = clock.instant().minus(72, ChronoUnit.HOURS);
        TenantContext.runAsSystem(() -> requiresNew.executeWithoutResult(status ->
                repository.deleteByCreatedAtBefore(cutoff)));
    }

    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
    public void erase(PersonalDataErasure event) {
        UUID tenantId = TenantContext.requireTenantId();
        for (String token : event.tokens()) {
            if (token != null && token.length() >= 8) {
                repository.deleteContaining(tenantId, token);
            }
        }
    }

    private static boolean uniqueKey(Throwable error) {
        Throwable current = error;
        while (current != null) {
            String message = current.getMessage();
            if (current instanceof DataIntegrityViolationException && message != null
                    && message.contains("ux_idempotency_key")) {
                return true;
            }
            if (message != null && message.contains("ux_idempotency_key")) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private static String sha256(byte[] payload) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(payload));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
