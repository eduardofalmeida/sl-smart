package com.slsmart.billing.service;

import com.slsmart.billing.domain.Plan;
import com.slsmart.billing.dto.PlanRequest;
import com.slsmart.billing.dto.PlanResponse;
import com.slsmart.billing.dto.PlanUpdateRequest;
import com.slsmart.billing.repository.PlanRepository;
import com.slsmart.shared.audit.AuditActions;
import com.slsmart.shared.audit.AuditEvent;
import com.slsmart.shared.domain.Versions;
import com.slsmart.shared.exception.ApiException;
import com.slsmart.shared.exception.ErrorCode;
import com.slsmart.shared.exception.ErrorDetail;
import com.slsmart.shared.exception.ResourceNotFoundException;
import com.slsmart.shared.tenant.TenantContext;
import java.util.List;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class PlanService {

    private final PlanRepository plans;
    private final ApplicationEventPublisher events;
    private final TransactionTemplate tx;

    public PlanService(PlanRepository plans, ApplicationEventPublisher events, TransactionTemplate tx) {
        this.plans = plans;
        this.events = events;
        this.tx = tx;
    }

    public List<PlanResponse> list() {
        return TenantContext.callAsSystem(() -> tx.execute(status ->
                plans.findAll(Sort.by("monthlyPrice")).stream().map(PlanResponses::of).toList()));
    }

    public PlanResponse create(PlanRequest request) {
        return TenantContext.callAsSystem(() -> tx.execute(status -> {
            String code = request.code().trim().toUpperCase();
            if (plans.existsByCodeIgnoreCase(code)) {
                throw new ApiException(ErrorCode.DUPLICATE_VALUE, "Já existe um plano com este código.",
                        List.of(new ErrorDetail("code", "Código já cadastrado.", "Unique")));
            }
            Plan saved = plans.saveAndFlush(new Plan(code, request.name().trim(), request.description(),
                    request.monthlyPrice(), request.yearlyPrice(), request.maxStores(), request.maxUsers(),
                    request.deliveryEnabled(), request.whatsappEnabled(), request.financeEnabled(),
                    request.advancedReports()));
            PlanResponse response = PlanResponses.of(saved);
            events.publishEvent(AuditEvent.of(AuditActions.PLAN_CREATED).entity("PLAN", saved.getId())
                    .change(null, response).build());
            return response;
        }));
    }

    public PlanResponse update(java.util.UUID id, PlanUpdateRequest request) {
        return TenantContext.callAsSystem(() -> tx.execute(status -> {
            Plan plan = plans.findById(id).orElseThrow(() -> new ResourceNotFoundException("Plano"));
            Versions.ensure(plan, request.version());
            PlanResponse before = PlanResponses.of(plan);
            plan.update(request.name().trim(), request.description(), request.monthlyPrice(), request.yearlyPrice(),
                    request.maxStores(), request.maxUsers(), request.deliveryEnabled(), request.whatsappEnabled(),
                    request.financeEnabled(), request.advancedReports(), request.active());
            PlanResponse after = PlanResponses.of(plans.saveAndFlush(plan));
            events.publishEvent(AuditEvent.of(AuditActions.PLAN_UPDATED).entity("PLAN", id)
                    .change(before, after).build());
            return after;
        }));
    }
}
