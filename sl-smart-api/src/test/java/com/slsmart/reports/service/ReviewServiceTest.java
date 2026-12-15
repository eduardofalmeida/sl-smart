package com.slsmart.reports.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.slsmart.reports.domain.SaleReview;
import com.slsmart.reports.dto.ReviewRequest;
import com.slsmart.reports.repository.SaleReviewRepository;
import com.slsmart.sales.domain.PaymentKind;
import com.slsmart.sales.domain.PaymentMethod;
import com.slsmart.sales.domain.Sale;
import com.slsmart.sales.repository.SaleRepository;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.exception.ResourceNotFoundException;
import com.slsmart.shared.security.PrincipalType;
import com.slsmart.shared.tenant.StoreContext;
import java.math.BigDecimal;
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
class ReviewServiceTest {

    @Mock private SaleReviewRepository reviews;
    @Mock private SaleRepository sales;
    @Mock private ApplicationEventPublisher events;

    private ReviewService service;
    private final UUID tenantId = UUID.randomUUID();
    private final UUID storeId = UUID.randomUUID();
    private final UUID saleId = UUID.randomUUID();
    private final UUID actor = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new ReviewService(reviews, sales, events);
        StoreContext.set(storeId);
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "none")
                .subject(actor.toString())
                .claim("principalType", PrincipalType.USER.name())
                .claim("tenantId", tenantId.toString())
                .claim("roles", List.of("OWNER"))
                .claim("permissions", List.of("REPORTS_VIEW"))
                .claim("storeIds", List.of(storeId.toString()))
                .claim("pwdChange", false)
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(jwt, List.of()));
    }

    @AfterEach
    void tearDown() {
        StoreContext.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    void createsReviewOnlyForCompletedSaleOnce() {
        Sale sale = completedSale();
        when(sales.findByIdAndStoreId(saleId, storeId)).thenReturn(Optional.of(sale));
        when(reviews.existsBySaleId(sale.getId())).thenReturn(false);
        when(reviews.saveAndFlush(any(SaleReview.class))).thenAnswer(inv -> inv.getArgument(0));

        var created = service.create(new ReviewRequest(saleId, 5, "Ótimo"));
        assertThat(created.rating()).isEqualTo(5);
        assertThat(created.comment()).isEqualTo("Ótimo");

        when(reviews.existsBySaleId(sale.getId())).thenReturn(true);
        assertThatThrownBy(() -> service.create(new ReviewRequest(saleId, 4, null)))
                .isInstanceOf(BusinessRuleException.class);

        Sale open = new Sale(tenantId, storeId, UUID.randomUUID(), "V-2", actor, null, null);
        when(sales.findByIdAndStoreId(saleId, storeId)).thenReturn(Optional.of(open));
        assertThatThrownBy(() -> service.create(new ReviewRequest(saleId, 3, null)))
                .isInstanceOf(BusinessRuleException.class);

        when(sales.findByIdAndStoreId(saleId, storeId)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.create(new ReviewRequest(saleId, 5, null)))
                .isInstanceOf(ResourceNotFoundException.class);

        when(reviews.findBySaleId(sale.getId())).thenReturn(Optional.of(
                new SaleReview(tenantId, storeId, sale.getId(), 5, "Ótimo", actor)));
        assertThat(service.getBySale(sale.getId()).rating()).isEqualTo(5);
    }

    private Sale completedSale() {
        Sale sale = new Sale(tenantId, storeId, UUID.randomUUID(), "V-1", actor, null, null);
        sale.addItem(UUID.randomUUID(), UUID.randomUUID(), "Item", BigDecimal.ONE, new BigDecimal("10.00"), null);
        sale.applyTotals(BigDecimal.ZERO, BigDecimal.ZERO);
        sale.addPayment(new PaymentMethod(tenantId, "Dinheiro", PaymentKind.CASH, false, false, 1),
                new BigDecimal("10.00"), new BigDecimal("10.00"));
        sale.refreshPaymentState();
        return sale;
    }
}
