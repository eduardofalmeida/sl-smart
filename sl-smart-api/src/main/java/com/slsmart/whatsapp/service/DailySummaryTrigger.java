package com.slsmart.whatsapp.service;

import com.slsmart.cash.service.CashSessionClosedEvent;
import com.slsmart.shared.tenant.AfterCommitScope;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Depois do commit do fechamento de caixa, dispara o resumo do dia (D-128). Qualquer falha fica no log:
 * o fechamento já foi gravado e não é desfeito (D-054).
 */
@Component
public class DailySummaryTrigger {

    private static final Logger log = LoggerFactory.getLogger(DailySummaryTrigger.class);

    private final DailySummaryService summaries;

    public DailySummaryTrigger(DailySummaryService summaries) {
        this.summaries = summaries;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onCashClosed(CashSessionClosedEvent event) {
        try {
            AfterCommitScope.call(event.tenantId(), event.storeId(), () -> summaries.sendAfterClose(event.openedAt()));
        } catch (RuntimeException ex) {
            log.warn("Resumo do dia não enviado (caixa {} segue fechado): {}", event.sessionId(), ex.getMessage());
        }
    }
}
