package com.slsmart.sales.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.slsmart.sales.domain.IdempotencyRecord;
import com.slsmart.sales.domain.SaleStatus;
import com.slsmart.sales.dto.SaleResponse;
import com.slsmart.sales.repository.IdempotencyRecordRepository;
import com.slsmart.shared.exception.ApiException;
import com.slsmart.shared.tenant.TenantContext;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;

@ExtendWith(MockitoExtension.class)
class IdempotencyServiceTest {

    @Mock
    private IdempotencyRecordRepository repository;
    @Mock
    private PlatformTransactionManager transactions;

    private IdempotencyService service;
    private final UUID tenantId = UUID.randomUUID();
    private final ObjectMapper json = new ObjectMapper();

    @BeforeEach
    void setUp() {
        json.registerModule(new JavaTimeModule());
        json.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        service = new IdempotencyService(repository, json, Clock.fixed(Instant.parse("2026-10-30T15:00:00Z"),
                ZoneOffset.UTC), transactions);
        TenantContext.enterTenant(tenantId);
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    @Test
    void requireKeyAndDetectsConflictingPayload() throws Exception {
        assertThatThrownBy(() -> service.requireKey("abc")).isInstanceOf(ApiException.class);
        String key = service.requireKey("sale-key-01");
        SaleResponse body = new SaleResponse(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), null, "V-1",
                SaleStatus.COMPLETED, UUID.randomUUID(), null, null, null, BigDecimal.TEN, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, null, BigDecimal.TEN, BigDecimal.ZERO, true, null, null, null, List.of(), List.of(),
                Instant.parse("2026-10-30T15:00:00Z"), Instant.parse("2026-10-30T15:00:00Z"), 0L);
        String stored = json.writeValueAsString(body);
        when(repository.findByTenantIdAndKey(tenantId, key)).thenReturn(Optional.of(
                new IdempotencyRecord(tenantId, key, "POST", "/api/v1/sales", "aaa", 201, stored,
                        Instant.parse("2026-10-30T15:00:00Z"))));
        assertThatThrownBy(() -> service.existing(key, "bbb", SaleResponse.class)).isInstanceOf(ApiException.class);
        assertThat(service.existing(key, "aaa", SaleResponse.class)).contains(body);
    }
}
