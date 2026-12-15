package com.slsmart.reports.service;

import com.slsmart.reports.domain.SaleReview;
import com.slsmart.reports.dto.ReviewRequest;
import com.slsmart.reports.dto.ReviewResponse;
import com.slsmart.reports.repository.SaleReviewRepository;
import com.slsmart.sales.domain.Sale;
import com.slsmart.sales.repository.SaleRepository;
import com.slsmart.shared.audit.AuditActions;
import com.slsmart.shared.audit.AuditEvent;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.exception.ResourceNotFoundException;
import com.slsmart.shared.security.CurrentPrincipal;
import com.slsmart.shared.tenant.StoreContext;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReviewService {

    private final SaleReviewRepository reviews;
    private final SaleRepository sales;
    private final ApplicationEventPublisher events;

    public ReviewService(SaleReviewRepository reviews, SaleRepository sales, ApplicationEventPublisher events) {
        this.reviews = reviews;
        this.sales = sales;
        this.events = events;
    }

    @Transactional
    public ReviewResponse create(ReviewRequest request) {
        Sale sale = sales.findByIdAndStoreId(request.saleId(), StoreContext.requireStoreId())
                .orElseThrow(() -> new ResourceNotFoundException("Venda"));
        if (!sale.completed()) {
            throw new BusinessRuleException("Só é possível avaliar uma venda concluída.");
        }
        if (reviews.existsBySaleId(sale.getId())) {
            throw new BusinessRuleException("Esta venda já foi avaliada.");
        }
        SaleReview saved = reviews.saveAndFlush(new SaleReview(sale.getTenantId(), sale.getStoreId(), sale.getId(),
                request.rating(), request.comment(), CurrentPrincipal.require().subjectId()));
        events.publishEvent(AuditEvent.of(AuditActions.SALE_REVIEWED)
                .entity("SALE_REVIEW", saved.getId())
                .change(null, toResponse(saved))
                .build());
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public ReviewResponse getBySale(java.util.UUID saleId) {
        return reviews.findBySaleId(saleId).map(ReviewService::toResponse)
                .orElseThrow(() -> new ResourceNotFoundException("Avaliação"));
    }

    static ReviewResponse toResponse(SaleReview review) {
        return new ReviewResponse(review.getId(), review.getSaleId(), review.getRating(), review.getComment(),
                review.getCreatedAt());
    }
}
