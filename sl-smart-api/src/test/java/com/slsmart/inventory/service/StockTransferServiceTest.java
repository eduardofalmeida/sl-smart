package com.slsmart.inventory.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import com.slsmart.inventory.domain.StockTransfer;
import com.slsmart.inventory.domain.TransferStatus;
import com.slsmart.inventory.dto.TransferRequest;
import com.slsmart.inventory.repository.StockTransferRepository;
import com.slsmart.shared.exception.ApiException;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.exception.ResourceNotFoundException;
import com.slsmart.shared.security.PrincipalType;
import com.slsmart.shared.security.TokenClaims;
import com.slsmart.shared.tenant.CrossTenantGuard;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.tenant.dto.StoreSummary;
import com.slsmart.tenant.domain.StoreType;
import com.slsmart.tenant.service.StoreService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class StockTransferServiceTest {

    @Mock
    private StockTransferRepository repository;
    @Mock
    private StockLedger ledger;
    @Mock
    private StockQueryService queries;
    @Mock
    private StoreService storeService;
    @Mock
    private CrossTenantGuard crossTenantGuard;
    @Mock
    private ApplicationEventPublisher events;

    private StockTransferService service;
    private final UUID tenantId = UUID.randomUUID();
    private final UUID origin = UUID.randomUUID();
    private final UUID destination = UUID.randomUUID();
    private final UUID variantId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new StockTransferService(repository, ledger, queries, storeService, crossTenantGuard, events,
                Clock.fixed(Instant.parse("2026-10-30T15:00:00Z"), ZoneOffset.UTC));
        TenantContext.enterTenant(tenantId);
        StoreContext.set(origin);
        authenticate(Set.of(origin, destination));
        when(ledger.applyAll(any())).thenReturn(List.of());
        when(repository.saveAndFlush(any(StockTransfer.class))).thenAnswer(inv -> inv.getArgument(0));
        when(storeService.summaries(eq(tenantId), anyCollection())).thenReturn(List.of(
                new StoreSummary(origin, "A", "a", StoreType.ADEGA, true),
                new StoreSummary(destination, "B", "b", StoreType.BAR, true)));
        when(queries.names(any())).thenReturn(Map.of(variantId, "Gin"));
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
        StoreContext.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    void createReceiveCancelListAndGet() {
        when(storeService.isActiveStore(destination)).thenReturn(true);
        var created = service.create(new TransferRequest(destination, "repo",
                List.of(new TransferRequest.Item(variantId, new BigDecimal("2"), null),
                        new TransferRequest.Item(UUID.randomUUID(), BigDecimal.ONE, null))));
        assertThatThrownBy(() -> service.create(new TransferRequest(destination, null,
                List.of(new TransferRequest.Item(variantId, BigDecimal.ONE, null),
                        new TransferRequest.Item(variantId, BigDecimal.ONE, null)))))
                .isInstanceOf(BusinessRuleException.class);
        assertThat(created.status()).isEqualTo(TransferStatus.IN_TRANSIT);

        StockTransfer stored = entity(TransferStatus.IN_TRANSIT);
        when(repository.findByIdAndTenantId(stored.getId(), tenantId)).thenReturn(Optional.of(stored));
        StoreContext.set(destination);
        assertThat(service.receive(stored.getId()).status()).isEqualTo(TransferStatus.RECEIVED);

        StockTransfer other = entity(TransferStatus.IN_TRANSIT);
        when(repository.findByIdAndTenantId(other.getId(), tenantId)).thenReturn(Optional.of(other));
        StoreContext.set(origin);
        assertThat(service.cancel(other.getId()).status()).isEqualTo(TransferStatus.CANCELLED);

        when(repository.search(any(), any(), any(), any())).thenReturn(new PageImpl<>(List.of(stored)));
        assertThat(service.list(TransferStatus.IN_TRANSIT, PageRequest.of(0, 10)).content()).hasSize(1);
        assertThat(service.get(stored.getId()).originStoreName()).isEqualTo("A");
    }

    @Test
    void rejectsSameStoreInactiveDestinationWrongStoreAndMissing() {
        assertThatThrownBy(() -> service.create(new TransferRequest(origin, null,
                List.of(new TransferRequest.Item(variantId, BigDecimal.ONE, null)))))
                .isInstanceOf(BusinessRuleException.class);

        UUID inactive = UUID.randomUUID();
        when(storeService.isActiveStore(inactive)).thenReturn(false);
        assertThatThrownBy(() -> service.create(new TransferRequest(inactive, null,
                List.of(new TransferRequest.Item(variantId, BigDecimal.ONE, null)))))
                .isInstanceOf(BusinessRuleException.class);

        authenticate(Set.of(origin));
        UUID foreign = UUID.randomUUID();
        when(storeService.isActiveStore(foreign)).thenReturn(true);
        assertThatThrownBy(() -> service.create(new TransferRequest(foreign, null,
                List.of(new TransferRequest.Item(variantId, BigDecimal.ONE, null)))))
                .isInstanceOf(ApiException.class);

        StockTransfer transfer = entity(TransferStatus.IN_TRANSIT);
        when(repository.findByIdAndTenantId(transfer.getId(), tenantId)).thenReturn(Optional.of(transfer));
        assertThatThrownBy(() -> service.receive(transfer.getId())).isInstanceOf(BusinessRuleException.class);
        StoreContext.set(destination);
        transfer.receive();
        assertThatThrownBy(() -> service.receive(transfer.getId())).isInstanceOf(BusinessRuleException.class);
        StoreContext.set(origin);
        assertThatThrownBy(() -> service.cancel(transfer.getId())).isInstanceOf(BusinessRuleException.class);

        UUID missing = UUID.randomUUID();
        when(repository.findByIdAndTenantId(missing, tenantId)).thenReturn(Optional.empty());
        when(crossTenantGuard.notFound("STOCK_TRANSFER", missing, "Transferência"))
                .thenReturn(new ResourceNotFoundException("Transferência"));
        assertThatThrownBy(() -> service.get(missing)).isInstanceOf(ResourceNotFoundException.class);
    }

    private StockTransfer entity(TransferStatus ignored) {
        StockTransfer transfer = new StockTransfer(tenantId, "TR-1", origin, destination, null);
        transfer.addItem(variantId, BigDecimal.ONE, null);
        return transfer;
    }

    private void authenticate(Set<UUID> stores) {
        Jwt jwt = Jwt.withTokenValue("token")
                .header("alg", "none")
                .subject(UUID.randomUUID().toString())
                .claim(TokenClaims.PRINCIPAL_TYPE, PrincipalType.USER.name())
                .claim(TokenClaims.TENANT_ID, tenantId.toString())
                .claim(TokenClaims.ROLES, List.of("STOCK"))
                .claim(TokenClaims.PERMISSIONS, List.of())
                .claim(TokenClaims.STORE_IDS, stores.stream().map(UUID::toString).toList())
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, List.of()));
    }
}
