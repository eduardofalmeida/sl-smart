package com.slsmart.billing.controller;

import com.slsmart.billing.dto.ChangePlanRequest;
import com.slsmart.billing.dto.PlanRequest;
import com.slsmart.billing.dto.PlanResponse;
import com.slsmart.billing.dto.PlanUpdateRequest;
import com.slsmart.billing.dto.PlatformMetricsResponse;
import com.slsmart.billing.dto.RecordPaymentRequest;
import com.slsmart.billing.dto.SubscriptionPaymentResponse;
import com.slsmart.billing.dto.SubscriptionResponse;
import com.slsmart.billing.service.PlanService;
import com.slsmart.billing.service.SubscriptionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/platform")
@Tag(name = "Plataforma — Planos e assinaturas", description = "Administração SaaS independente dos tenants")
@PreAuthorize("hasRole('PLATFORM_ADMIN')")
public class PlatformBillingController {

    private final PlanService plans;
    private final SubscriptionService subscriptions;

    public PlatformBillingController(PlanService plans, SubscriptionService subscriptions) {
        this.plans = plans;
        this.subscriptions = subscriptions;
    }

    @GetMapping("/plans")
    @Operation(summary = "Listar planos")
    public List<PlanResponse> plans() {
        return plans.list();
    }

    @PostMapping("/plans")
    @Operation(summary = "Criar plano")
    public ResponseEntity<PlanResponse> createPlan(@Valid @RequestBody PlanRequest request) {
        PlanResponse created = plans.create(request);
        return ResponseEntity.created(URI.create("/api/v1/platform/plans/" + created.id())).body(created);
    }

    @PutMapping("/plans/{id}")
    @Operation(summary = "Atualizar plano")
    public PlanResponse updatePlan(@PathVariable UUID id, @Valid @RequestBody PlanUpdateRequest request) {
        return plans.update(id, request);
    }

    @GetMapping("/subscriptions")
    @Operation(summary = "Listar assinaturas")
    public List<SubscriptionResponse> subscriptions() {
        return subscriptions.list();
    }

    @GetMapping("/subscriptions/{id}")
    @Operation(summary = "Consultar assinatura")
    public SubscriptionResponse subscription(@PathVariable UUID id) {
        return subscriptions.get(id);
    }

    @PostMapping("/subscriptions/{id}/change-plan")
    @Operation(summary = "Upgrade ou downgrade")
    public SubscriptionResponse changePlan(@PathVariable UUID id, @Valid @RequestBody ChangePlanRequest request) {
        return subscriptions.changePlan(id, request);
    }

    @PostMapping("/subscriptions/{id}/payments")
    @Operation(summary = "Registrar cobrança/pagamento")
    public SubscriptionPaymentResponse recordPayment(@PathVariable UUID id,
                                                     @Valid @RequestBody RecordPaymentRequest request) {
        return subscriptions.recordPayment(id, request);
    }

    @GetMapping("/subscriptions/{id}/payments")
    @Operation(summary = "Histórico de cobranças")
    public List<SubscriptionPaymentResponse> payments(@PathVariable UUID id) {
        return subscriptions.payments(id);
    }

    @PostMapping("/subscriptions/{id}/mark-delinquent")
    @Operation(summary = "Marcar inadimplência e suspender empresa")
    public SubscriptionResponse markDelinquent(@PathVariable UUID id) {
        return subscriptions.markDelinquent(id);
    }

    @PostMapping("/subscriptions/{id}/reactivate")
    @Operation(summary = "Reativar assinatura e empresa")
    public SubscriptionResponse reactivate(@PathVariable UUID id) {
        return subscriptions.reactivate(id);
    }

    @PostMapping("/billing/process-overdue")
    @Operation(summary = "Processar cobranças vencidas")
    public int processOverdue() {
        return subscriptions.processOverdue();
    }

    @GetMapping("/metrics")
    @Operation(summary = "MRR e indicadores da plataforma")
    public PlatformMetricsResponse metrics() {
        return subscriptions.metrics();
    }
}
