package com.slsmart.cash.service;

import com.slsmart.cash.domain.CashMovement;
import com.slsmart.cash.domain.CashMovementType;
import com.slsmart.cash.domain.CashRegister;
import com.slsmart.cash.domain.CashSession;
import com.slsmart.cash.domain.CashSessionStatus;
import com.slsmart.cash.dto.CashAmountRequest;
import com.slsmart.cash.dto.CashSessionResponse;
import com.slsmart.cash.dto.CloseSessionRequest;
import com.slsmart.cash.dto.OpenSessionRequest;
import com.slsmart.cash.dto.ReopenSessionRequest;
import com.slsmart.cash.repository.CashMovementRepository;
import com.slsmart.cash.repository.CashSessionRepository;
import com.slsmart.identity.domain.AppUser;
import com.slsmart.sales.repository.SaleRepository;
import com.slsmart.sales.service.PosOperatorService;
import com.slsmart.shared.audit.AuditActions;
import com.slsmart.shared.audit.AuditEvent;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.security.AuthenticatedPrincipal;
import com.slsmart.shared.security.CurrentPrincipal;
import com.slsmart.shared.tenant.CrossTenantGuard;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.shared.validation.Normalizers;
import com.slsmart.shared.web.PageResponse;
import com.slsmart.shared.web.Pageables;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CashSessionService {

    static final String ENTITY = "CASH_SESSION";
    static final String RESOURCE = "Sessão de caixa";
    private static final Map<String, String> SORTS = Map.of("openedAt", "openedAt", "createdAt", "createdAt");

    private final CashSessionRepository sessions;
    private final CashMovementRepository movements;
    private final CashRegisterService registers;
    private final PosOperatorService operators;
    private final SaleRepository sales;
    private final CrossTenantGuard crossTenantGuard;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public CashSessionService(CashSessionRepository sessions, CashMovementRepository movements,
                              CashRegisterService registers, PosOperatorService operators, SaleRepository sales,
                              CrossTenantGuard crossTenantGuard, ApplicationEventPublisher events, Clock clock) {
        this.sessions = sessions;
        this.movements = movements;
        this.registers = registers;
        this.operators = operators;
        this.sales = sales;
        this.crossTenantGuard = crossTenantGuard;
        this.events = events;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public CashSessionResponse current() {
        return sessions.findByStoreIdAndOpenedByAndStatus(StoreContext.requireStoreId(),
                        CurrentPrincipal.require().subjectId(), CashSessionStatus.OPEN)
                .map(this::toResponse)
                .orElse(null);
    }

    @Transactional(readOnly = true)
    public PageResponse<CashSessionResponse> list(CashSessionStatus status, Pageable pageable) {
        UUID storeId = StoreContext.requireStoreId();
        Pageable page = Pageables.sanitize(pageable, SORTS, Sort.by(Sort.Direction.DESC, "openedAt"));
        var result = status == null ? sessions.findByStoreId(storeId, page)
                : sessions.findByStoreIdAndStatus(storeId, status, page);
        return PageResponse.of(result, this::toResponse);
    }

    @Transactional(readOnly = true)
    public CashSessionResponse get(UUID id) {
        return toResponse(load(id));
    }

    @Transactional
    public CashSessionResponse open(OpenSessionRequest request) {
        UUID storeId = StoreContext.requireStoreId();
        AuthenticatedPrincipal actor = CurrentPrincipal.require();
        CashRegister register = registers.load(request.registerId());
        if (!register.isActive()) {
            throw new BusinessRuleException("Este terminal está desativado.");
        }
        if (sessions.findByRegisterIdAndStatus(register.getId(), CashSessionStatus.OPEN).isPresent()) {
            throw new BusinessRuleException("Este terminal já possui um caixa aberto.");
        }
        ensureOperatorAvailability(actor, storeId);
        Instant now = clock.instant();
        CashSession session = new CashSession(TenantContext.requireTenantId(), storeId, register.getId(),
                actor.subjectId(), now, request.openingFund());
        CashSession saved = sessions.saveAndFlush(session);
        if (saved.getOpeningFund().signum() > 0) {
            movements.save(new CashMovement(saved.getTenantId(), storeId, saved.getId(), CashMovementType.OPENING,
                    saved.getOpeningFund(), "Fundo de abertura", null));
        }
        CashSessionResponse response = toResponse(saved);
        events.publishEvent(AuditEvent.of(AuditActions.CASH_SESSION_OPENED).entity(ENTITY, saved.getId())
                .change(null, response).build());
        return response;
    }

    @Transactional
    public CashSessionResponse supply(UUID id, CashAmountRequest request) {
        CashSession session = lockOpen(id);
        return move(session, CashMovementType.SUPPLY, request.amount(), request.notes(), null, AuditActions.CASH_SUPPLY);
    }

    @Transactional
    public CashSessionResponse withdraw(UUID id, CashAmountRequest request) {
        AppUser user = operators.currentUser();
        operators.assertWithdraw(user, request.pin());
        CashSession session = lockOpen(id);
        return move(session, CashMovementType.WITHDRAW, request.amount(), request.notes(), null,
                AuditActions.CASH_WITHDRAW);
    }

    @Transactional
    public CashSessionResponse close(UUID id, CloseSessionRequest request) {
        CashSession session = lockOpen(id);
        session.close(request.countedCash(), clock.instant(), CurrentPrincipal.require().subjectId());
        CashSession saved = sessions.saveAndFlush(session);
        CashSessionResponse response = toResponse(saved);
        events.publishEvent(AuditEvent.of(AuditActions.CASH_SESSION_CLOSED).entity(ENTITY, id)
                .change(null, response).build());
        events.publishEvent(new CashSessionClosedEvent(saved.getTenantId(), saved.getStoreId(), id,
                saved.getOpenedAt()));
        return response;
    }

    @Transactional
    public CashSessionResponse reopen(UUID id, ReopenSessionRequest request) {
        AuthenticatedPrincipal actor = CurrentPrincipal.require();
        if (!isManager(actor)) {
            throw new BusinessRuleException("Somente gerente ou proprietário pode reabrir o caixa.");
        }
        CashSession session = sessions.lockById(id)
                .filter(item -> item.getStoreId().equals(StoreContext.requireStoreId()))
                .orElseThrow(() -> crossTenantGuard.notFound(ENTITY, id, RESOURCE));
        ensureOperatorAvailability(actor, session.getStoreId());
        if (sessions.findByRegisterIdAndStatus(session.getRegisterId(), CashSessionStatus.OPEN)
                .filter(open -> !open.getId().equals(session.getId())).isPresent()) {
            throw new BusinessRuleException("Este terminal já possui um caixa aberto.");
        }
        session.reopen(Normalizers.text(request.reason()), clock.instant());
        CashSession saved = sessions.saveAndFlush(session);
        CashSessionResponse response = toResponse(saved);
        events.publishEvent(AuditEvent.of(AuditActions.CASH_SESSION_REOPENED).entity(ENTITY, id)
                .reason(request.reason()).change(null, response).build());
        return response;
    }

    @Transactional
    public void recordSaleCash(UUID sessionId, BigDecimal amount, UUID saleId, boolean refund) {
        if (amount == null || amount.signum() <= 0) {
            return;
        }
        CashSession session = sessions.lockById(sessionId)
                .orElseThrow(() -> new BusinessRuleException("Sessão de caixa não encontrada."));
        session.ensureOpen();
        CashMovementType type = refund ? CashMovementType.SALE_REFUND : CashMovementType.SALE_CASH;
        session.apply(type, amount);
        sessions.save(session);
        movements.save(new CashMovement(session.getTenantId(), session.getStoreId(), session.getId(), type, amount,
                refund ? "Estorno de venda" : "Venda em dinheiro", saleId));
    }

    public CashSession requireOpenForSale() {
        return sessions.findByStoreIdAndOpenedByAndStatus(StoreContext.requireStoreId(),
                        CurrentPrincipal.require().subjectId(), CashSessionStatus.OPEN)
                .orElseThrow(() -> new BusinessRuleException("Abra o caixa antes de vender."));
    }

    /** Fecha comanda no caixa do operador ou, se ele não tiver turno, no caixa aberto da loja (D-044). */
    public CashSession requireOpenForTab() {
        UUID storeId = StoreContext.requireStoreId();
        return sessions.findByStoreIdAndOpenedByAndStatus(storeId, CurrentPrincipal.require().subjectId(),
                        CashSessionStatus.OPEN)
                .or(() -> sessions.findFirstByStoreIdAndStatusOrderByOpenedAtAsc(storeId, CashSessionStatus.OPEN))
                .orElseThrow(() -> new BusinessRuleException("Abra o caixa antes de fechar a comanda."));
    }

    public CashSession lockOpenForSale(UUID sessionId) {
        CashSession session = sessions.lockById(sessionId)
                .orElseThrow(() -> new BusinessRuleException("Sessão de caixa não encontrada."));
        session.ensureOpen();
        if (!session.getStoreId().equals(StoreContext.requireStoreId())) {
            throw new BusinessRuleException("A sessão de caixa não pertence a esta loja.");
        }
        return session;
    }

    private CashSessionResponse move(CashSession session, CashMovementType type, BigDecimal amount, String notes,
                                     UUID saleId, String auditAction) {
        session.apply(type, amount);
        sessions.save(session);
        movements.save(new CashMovement(session.getTenantId(), session.getStoreId(), session.getId(), type, amount,
                Normalizers.text(notes), saleId));
        CashSessionResponse response = toResponse(session);
        events.publishEvent(AuditEvent.of(auditAction).entity(ENTITY, session.getId()).change(null, response).build());
        return response;
    }

    private void ensureOperatorAvailability(AuthenticatedPrincipal actor, UUID storeId) {
        List<CashSession> open = sessions.findByOpenedByAndStatus(actor.subjectId(), CashSessionStatus.OPEN);
        if (isManager(actor)) {
            if (open.stream().anyMatch(session -> session.getStoreId().equals(storeId))) {
                throw new BusinessRuleException("Você já possui um caixa aberto nesta loja.");
            }
            return;
        }
        if (!open.isEmpty()) {
            throw new BusinessRuleException("Você já possui um caixa aberto. Feche-o antes de abrir outro.");
        }
    }

    private static boolean isManager(AuthenticatedPrincipal actor) {
        return actor.hasRole(AppUser.OWNER_ROLE) || actor.hasRole("MANAGER");
    }

    private CashSession lockOpen(UUID id) {
        CashSession session = sessions.lockById(id)
                .filter(item -> item.getStoreId().equals(StoreContext.requireStoreId()))
                .orElseThrow(() -> crossTenantGuard.notFound(ENTITY, id, RESOURCE));
        session.ensureOpen();
        return session;
    }

    private CashSession load(UUID id) {
        return sessions.findByIdAndStoreId(id, StoreContext.requireStoreId())
                .orElseThrow(() -> crossTenantGuard.notFound(ENTITY, id, RESOURCE));
    }

    private CashSessionResponse toResponse(CashSession session) {
        String registerName = registers.load(session.getRegisterId()).getName();
        BigDecimal serviceFees = sales.serviceFeesInSession(session.getId());
        return CashResponses.session(session, registerName, movements.findBySessionIdOrderByCreatedAtAsc(session.getId()),
                serviceFees == null ? BigDecimal.ZERO.setScale(2) : serviceFees);
    }
}
