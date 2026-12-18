package com.slsmart.cash.service;

import com.slsmart.cash.domain.CashMovement;
import com.slsmart.cash.domain.CashRegister;
import com.slsmart.cash.domain.CashSession;
import com.slsmart.cash.domain.CashSessionStatus;
import com.slsmart.cash.dto.CashMovementResponse;
import com.slsmart.cash.dto.CashRegisterResponse;
import com.slsmart.cash.dto.CashSessionResponse;
import java.math.BigDecimal;
import java.util.List;

final class CashResponses {

    private CashResponses() {
    }

    static CashRegisterResponse register(CashRegister register) {
        return new CashRegisterResponse(register.getId(), register.getStoreId(), register.getName(),
                register.isActive(), register.getCreatedAt(), register.getUpdatedAt(), register.getVersion());
    }

    static CashSessionResponse session(CashSession session, String registerName, List<CashMovement> movements,
                                       BigDecimal serviceFeeTotal) {
        boolean showExpected = session.getStatus() == CashSessionStatus.CLOSED;
        return new CashSessionResponse(
                session.getId(), session.getStoreId(), session.getRegisterId(), registerName, session.getOpenedBy(),
                session.getOpenedAt(), session.getClosedAt(), session.getClosedBy(), session.getStatus(),
                session.getOpeningFund(), showExpected ? session.getExpectedCash() : null,
                showExpected ? session.getCountedCash() : null, showExpected ? session.getDifference() : null,
                session.getNotes(), serviceFeeTotal, movements.stream().map(CashResponses::movement).toList(),
                session.getCreatedAt(), session.getUpdatedAt(), session.getVersion());
    }

    static CashMovementResponse movement(CashMovement movement) {
        return new CashMovementResponse(movement.getId(), movement.getType(), movement.getAmount(), movement.getNotes(),
                movement.getSaleId(), movement.getCreatedAt());
    }
}
