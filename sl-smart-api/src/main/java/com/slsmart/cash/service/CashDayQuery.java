package com.slsmart.cash.service;

import com.slsmart.cash.domain.CashSessionStatus;
import com.slsmart.cash.repository.CashSessionRepository;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.TenantContext;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Leitura dos caixas da loja do contexto para outros módulos (resumo do dia, D-128). */
@Service
public class CashDayQuery {

    private final CashSessionRepository sessions;

    public CashDayQuery(CashSessionRepository sessions) {
        this.sessions = sessions;
    }

    public record DaySession(Instant openedAt, Instant closedAt, boolean open, BigDecimal difference) {
    }

    @Transactional(readOnly = true)
    public long openSessions() {
        return sessions.countOpen(TenantContext.requireTenantId(), StoreContext.requireStoreId());
    }

    /** Caixas abertos no intervalo (pela abertura), qualquer status. */
    @Transactional(readOnly = true)
    public List<DaySession> openedBetween(Instant from, Instant to) {
        return sessions.listInPeriod(TenantContext.requireTenantId(), StoreContext.requireStoreId(), from, to,
                        PageRequest.of(0, 200)).stream()
                .map(session -> new DaySession(session.getOpenedAt(), session.getClosedAt(),
                        session.getStatus() == CashSessionStatus.OPEN, session.getDifference()))
                .toList();
    }
}
