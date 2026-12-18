package com.slsmart.cash.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.slsmart.cash.domain.CashRegister;
import com.slsmart.cash.domain.CashSession;
import com.slsmart.cash.domain.CashSessionStatus;
import com.slsmart.cash.dto.CashAmountRequest;
import com.slsmart.cash.dto.CloseSessionRequest;
import com.slsmart.cash.dto.OpenSessionRequest;
import com.slsmart.cash.dto.ReopenSessionRequest;
import com.slsmart.cash.repository.CashMovementRepository;
import com.slsmart.cash.repository.CashSessionRepository;
import com.slsmart.sales.service.PosOperatorService;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.security.AuthenticatedPrincipal;
import com.slsmart.shared.security.PrincipalType;
import com.slsmart.shared.tenant.StoreContext;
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
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

@ExtendWith(MockitoExtension.class)
class CashSessionServiceTest {

    @Mock
    private CashSessionRepository sessions;
    @Mock
    private CashMovementRepository movements;
    @Mock
    private CashRegisterService registers;
    @Mock
    private PosOperatorService operators;
    @Mock
    private com.slsmart.shared.tenant.CrossTenantGuard crossTenantGuard;
    @Mock
    private ApplicationEventPublisher events;

    private CashSessionService service;
    private final UUID tenantId = UUID.randomUUID();
    private final UUID storeId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();
    private final UUID registerId = UUID.randomUUID();

    @Mock
    private com.slsmart.sales.repository.SaleRepository saleRepository;

    @BeforeEach
    void setUp() {
        service = new CashSessionService(sessions, movements, registers, operators, saleRepository, crossTenantGuard, events,
                Clock.fixed(Instant.parse("2026-10-30T15:00:00Z"), ZoneOffset.UTC));
        TenantContext.enterTenant(tenantId);
        StoreContext.set(storeId);
        authenticate("CASHIER");
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
        StoreContext.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    void openRejectsSecondSessionForCashierAndHidesExpectedUntilClose() {
        CashRegister register = new CashRegister(tenantId, storeId, "PDV 1");
        when(registers.load(registerId)).thenReturn(register);
        when(sessions.findByRegisterIdAndStatus(register.getId(), CashSessionStatus.OPEN)).thenReturn(Optional.empty());
        when(sessions.findByOpenedByAndStatus(userId, CashSessionStatus.OPEN))
                .thenReturn(List.of(new CashSession(tenantId, storeId, register.getId(), userId,
                        Instant.parse("2026-10-30T12:00:00Z"), BigDecimal.TEN)));
        assertThatThrownBy(() -> service.open(new OpenSessionRequest(registerId, BigDecimal.TEN)))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("já possui um caixa aberto");

        when(sessions.findByOpenedByAndStatus(userId, CashSessionStatus.OPEN)).thenReturn(List.of());
        CashSession opened = new CashSession(tenantId, storeId, register.getId(), userId,
                Instant.parse("2026-10-30T15:00:00Z"), new BigDecimal("50.00"));
        when(sessions.saveAndFlush(any())).thenReturn(opened);
        when(movements.findBySessionIdOrderByCreatedAtAsc(opened.getId())).thenReturn(List.of());
        when(registers.load(opened.getRegisterId())).thenReturn(register);
        assertThat(service.open(new OpenSessionRequest(registerId, new BigDecimal("50.00"))).expectedCash()).isNull();

        when(sessions.lockById(opened.getId())).thenReturn(Optional.of(opened));
        when(sessions.saveAndFlush(opened)).thenReturn(opened);
        var closed = service.close(opened.getId(), new CloseSessionRequest(new BigDecimal("48.00")));
        assertThat(closed.expectedCash()).isEqualByComparingTo("50.00");
        assertThat(closed.difference()).isEqualByComparingTo("-2.00");
        assertThat(closed.status()).isEqualTo(CashSessionStatus.CLOSED);
    }

    @Test
    void requireOpenForSaleFailsWithoutSession() {
        when(sessions.findByStoreIdAndOpenedByAndStatus(storeId, userId, CashSessionStatus.OPEN))
                .thenReturn(Optional.empty());
        assertThatThrownBy(service::requireOpenForSale).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void supplyWithdrawReopenAndRecordSaleCash() {
        CashRegister register = new CashRegister(tenantId, storeId, "PDV 1");
        CashSession session = new CashSession(tenantId, storeId, register.getId(), userId,
                Instant.parse("2026-10-30T15:00:00Z"), new BigDecimal("40.00"));
        when(sessions.lockById(session.getId())).thenReturn(Optional.of(session));
        when(sessions.save(session)).thenReturn(session);
        when(registers.load(register.getId())).thenReturn(register);
        when(movements.findBySessionIdOrderByCreatedAtAsc(session.getId())).thenReturn(List.of());
        when(sessions.findByStoreIdAndOpenedByAndStatus(storeId, userId, CashSessionStatus.OPEN))
                .thenReturn(Optional.of(session));
        assertThat(service.current()).isNotNull();
        assertThat(service.current().expectedCash()).isNull();
        assertThat(service.supply(session.getId(), new CashAmountRequest(new BigDecimal("10.00"), "troco", null))
                .status()).isEqualTo(CashSessionStatus.OPEN);
        service.recordSaleCash(session.getId(), new BigDecimal("8.90"), UUID.randomUUID(), false);
        service.recordSaleCash(session.getId(), BigDecimal.ZERO, UUID.randomUUID(), false);
        assertThat(service.lockOpenForSale(session.getId()).isOpen()).isTrue();

        when(sessions.saveAndFlush(session)).thenReturn(session);
        service.close(session.getId(), new CloseSessionRequest(new BigDecimal("58.90")));
        authenticate("OWNER");
        when(sessions.findByOpenedByAndStatus(userId, CashSessionStatus.OPEN)).thenReturn(List.of());
        when(sessions.findByRegisterIdAndStatus(register.getId(), CashSessionStatus.OPEN)).thenReturn(Optional.empty());
        assertThat(service.reopen(session.getId(), new ReopenSessionRequest("contagem")).status())
                .isEqualTo(CashSessionStatus.OPEN);
    }

    private void authenticate(String role) {
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "none")
                .subject(userId.toString())
                .claim("principalType", PrincipalType.USER.name())
                .claim("tenantId", tenantId.toString())
                .claim("roles", List.of(role))
                .claim("permissions", List.of("CASHIER_OPEN", "PDV_ACCESS"))
                .claim("storeIds", List.of(storeId.toString()))
                .claim("pwdChange", false)
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, List.of()));
    }
}
