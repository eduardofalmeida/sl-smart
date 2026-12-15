package com.slsmart.reports.controller;

import com.slsmart.reports.dto.ReviewRequest;
import com.slsmart.reports.dto.ReviewResponse;
import com.slsmart.reports.service.ReviewService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/reviews")
@Tag(name = "Avaliações", description = "Avaliação persistida da venda concluída")
public class ReviewController {

    private final ReviewService reviews;

    public ReviewController(ReviewService reviews) {
        this.reviews = reviews;
    }

    @PostMapping
    @PreAuthorize("hasAnyAuthority('REPORTS_VIEW','PDV_ACCESS','DELIVERY_MANAGE')")
    @Operation(summary = "Registrar avaliação")
    public ResponseEntity<ReviewResponse> create(@Valid @RequestBody ReviewRequest request) {
        ReviewResponse created = reviews.create(request);
        return ResponseEntity.created(URI.create("/api/v1/reviews?saleId=" + created.saleId())).body(created);
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('REPORTS_VIEW','PDV_ACCESS','DELIVERY_MANAGE')")
    @Operation(summary = "Consultar avaliação da venda")
    public ReviewResponse get(@RequestParam UUID saleId) {
        return reviews.getBySale(saleId);
    }
}
