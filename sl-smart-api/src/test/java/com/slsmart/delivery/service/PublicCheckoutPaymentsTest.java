package com.slsmart.delivery.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.slsmart.delivery.domain.FulfillmentType;
import com.slsmart.delivery.dto.PublicCheckoutLine;
import com.slsmart.delivery.dto.PublicCheckoutPayment;
import com.slsmart.delivery.dto.PublicCheckoutRequest;
import com.slsmart.sales.domain.PaymentKind;
import com.slsmart.shared.exception.BusinessRuleException;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class PublicCheckoutPaymentsTest {

    @Test
    void acceptsSingleKindShorthand() {
        var lines = PublicCheckoutPayments.normalize(request(PaymentKind.PIX, null, null), money("40.00"));
        assertThat(lines).hasSize(1);
        assertThat(lines.getFirst().kind()).isEqualTo(PaymentKind.PIX);
        assertThat(lines.getFirst().amount()).isEqualByComparingTo("40.00");
    }

    @Test
    void singlePaymentUsesTheOrderTotal() {
        var lines = PublicCheckoutPayments.normalize(request(null, null, List.of(
                new PublicCheckoutPayment(PaymentKind.PIX, money("15.00"))
        )), money("20.00"));
        assertThat(lines).hasSize(1);
        assertThat(lines.getFirst().amount()).isEqualByComparingTo("20.00");
    }

    @Test
    void acceptsSplitPayments() {
        var lines = PublicCheckoutPayments.normalize(request(null, null, List.of(
                new PublicCheckoutPayment(PaymentKind.CASH, money("15.00")),
                new PublicCheckoutPayment(PaymentKind.PIX, money("25.00"))
        )), money("40.00"));
        assertThat(lines).hasSize(2);
    }

    @Test
    void rejectsWrongSum() {
        assertThatThrownBy(() -> PublicCheckoutPayments.normalize(request(null, null, List.of(
                new PublicCheckoutPayment(PaymentKind.CASH, money("10.00")),
                new PublicCheckoutPayment(PaymentKind.PIX, money("10.00"))
        )), money("40.00")))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("soma");
    }

    @Test
    void rejectsCardOutsideAllowedSet() {
        assertThatThrownBy(() -> PublicCheckoutPayments.normalize(
                request(PaymentKind.STORE_CREDIT, null, null), money("40.00")))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void validatesChangeForCash() {
        var lines = List.of(new PublicCheckoutPayments.Line(PaymentKind.CASH, money("20.00")));
        assertThat(PublicCheckoutPayments.normalizeChangeFor(money("50.00"), lines))
                .isEqualByComparingTo("50.00");
        assertThatThrownBy(() -> PublicCheckoutPayments.normalizeChangeFor(money("10.00"), lines))
                .isInstanceOf(BusinessRuleException.class);
        assertThatThrownBy(() -> PublicCheckoutPayments.normalizeChangeFor(money("10.00"),
                List.of(new PublicCheckoutPayments.Line(PaymentKind.PIX, money("40.00")))))
                .isInstanceOf(BusinessRuleException.class);
    }

    private static BigDecimal money(String value) {
        return new BigDecimal(value);
    }

    private static PublicCheckoutRequest request(PaymentKind kind, BigDecimal changeFor,
                                                 List<PublicCheckoutPayment> payments) {
        return new PublicCheckoutRequest(
                FulfillmentType.PICKUP,
                "Ana",
                "11999990000",
                null, null, null, null, null, null, null, null, null,
                kind,
                changeFor,
                payments,
                null,
                true,
                null,
                List.of(new PublicCheckoutLine(UUID.randomUUID(), money("1"), null, List.of())));
    }
}
