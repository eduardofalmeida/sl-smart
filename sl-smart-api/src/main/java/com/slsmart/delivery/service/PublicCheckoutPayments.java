package com.slsmart.delivery.service;

import com.slsmart.cash.domain.CashSession;
import com.slsmart.delivery.dto.PublicCheckoutPayment;
import com.slsmart.delivery.dto.PublicCheckoutRequest;
import com.slsmart.sales.domain.PaymentKind;
import com.slsmart.shared.exception.BusinessRuleException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** Normaliza e valida a intenção de pagamento do cardápio público (1 ou 2 meios + troco). */
final class PublicCheckoutPayments {

    static final Set<PaymentKind> ALLOWED = EnumSet.of(
            PaymentKind.CASH, PaymentKind.PIX, PaymentKind.DEBIT, PaymentKind.CREDIT);

    private PublicCheckoutPayments() {
    }

    record Line(PaymentKind kind, BigDecimal amount) {
    }

    static List<Line> normalize(PublicCheckoutRequest request, BigDecimal total) {
        BigDecimal expected = CashSession.money(total);
        List<Line> lines = new ArrayList<>();
        if (request.payments() != null && !request.payments().isEmpty()) {
            if (request.payments().size() > 2) {
                throw new BusinessRuleException("O pagamento no delivery aceita no máximo dois meios.");
            }
            for (PublicCheckoutPayment payment : request.payments()) {
                lines.add(line(payment.kind(), payment.amount()));
            }
            if (lines.size() == 1) {
                lines.set(0, new Line(lines.getFirst().kind(), expected));
            }
        } else if (request.paymentKind() != null) {
            lines.add(line(request.paymentKind(), expected));
        } else {
            throw new BusinessRuleException("Informe a forma de pagamento.");
        }
        if (lines.size() == 2 && lines.get(0).kind() == lines.get(1).kind()) {
            throw new BusinessRuleException("No pagamento misto use dois meios diferentes.");
        }
        BigDecimal sum = lines.stream().map(Line::amount).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (sum.compareTo(expected) != 0) {
            throw new BusinessRuleException("A soma dos pagamentos deve ser igual ao total do pedido.");
        }
        return List.copyOf(lines);
    }

    static BigDecimal normalizeChangeFor(BigDecimal changeFor, List<Line> lines) {
        BigDecimal cash = lines.stream()
                .filter(line -> line.kind() == PaymentKind.CASH)
                .map(Line::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (changeFor == null) {
            return null;
        }
        if (cash.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessRuleException("Troco só se aplica quando houver pagamento em dinheiro.");
        }
        BigDecimal value = CashSession.money(changeFor);
        if (value.compareTo(cash) < 0) {
            throw new BusinessRuleException("O valor para troco deve ser maior ou igual à parte em dinheiro.");
        }
        return value;
    }

    private static Line line(PaymentKind kind, BigDecimal amount) {
        if (!ALLOWED.contains(kind)) {
            throw new BusinessRuleException(
                    "No cardápio público o pagamento é dinheiro, PIX, débito ou crédito.");
        }
        return new Line(kind, CashSession.money(amount));
    }
}
