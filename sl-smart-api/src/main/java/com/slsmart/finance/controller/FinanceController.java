package com.slsmart.finance.controller;

import com.slsmart.finance.domain.AccountStatus;
import com.slsmart.finance.dto.AccountPayableResponse;
import com.slsmart.finance.dto.AccountReceivableResponse;
import com.slsmart.finance.dto.AccountRequest;
import com.slsmart.finance.dto.CashFlowResponse;
import com.slsmart.finance.dto.CommissionResponse;
import com.slsmart.finance.dto.CommissionSettingsRequest;
import com.slsmart.finance.dto.CommissionSettingsResponse;
import com.slsmart.finance.dto.CostCenterResponse;
import com.slsmart.finance.dto.DreResponse;
import com.slsmart.finance.dto.FinanceReadingResponse;
import com.slsmart.finance.dto.FinancialCategoryResponse;
import com.slsmart.finance.dto.NamedCatalogRequest;
import com.slsmart.finance.dto.PartyOption;
import com.slsmart.finance.service.AccountService;
import com.slsmart.finance.service.FinanceCatalogService;
import com.slsmart.finance.service.FinanceQueryService;
import com.slsmart.shared.web.PageResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/finance")
@Tag(name = "Financeiro", description = "Contas, fluxo de caixa, DRE, categorias e comissões")
public class FinanceController {

    private final AccountService accounts;
    private final FinanceCatalogService catalog;
    private final FinanceQueryService queries;

    public FinanceController(AccountService accounts, FinanceCatalogService catalog, FinanceQueryService queries) {
        this.accounts = accounts;
        this.catalog = catalog;
        this.queries = queries;
    }

    @GetMapping("/categories")
    @PreAuthorize("hasAuthority('FINANCE_VIEW')")
    public List<FinancialCategoryResponse> categories() {
        return catalog.listCategories();
    }

    @PostMapping("/categories")
    @PreAuthorize("hasAuthority('FINANCE_MANAGE')")
    public ResponseEntity<FinancialCategoryResponse> createCategory(@Valid @RequestBody NamedCatalogRequest request) {
        FinancialCategoryResponse created = catalog.createCategory(request);
        return ResponseEntity.created(URI.create("/api/v1/finance/categories/" + created.id())).body(created);
    }

    @PostMapping("/categories/{id}/activate")
    @PreAuthorize("hasAuthority('FINANCE_MANAGE')")
    public FinancialCategoryResponse activateCategory(@PathVariable UUID id) {
        return catalog.toggleCategory(id, true);
    }

    @PostMapping("/categories/{id}/deactivate")
    @PreAuthorize("hasAuthority('FINANCE_MANAGE')")
    public FinancialCategoryResponse deactivateCategory(@PathVariable UUID id) {
        return catalog.toggleCategory(id, false);
    }

    @GetMapping("/cost-centers")
    @PreAuthorize("hasAuthority('FINANCE_VIEW')")
    public List<CostCenterResponse> costCenters() {
        return catalog.listCostCenters();
    }

    @PostMapping("/cost-centers")
    @PreAuthorize("hasAuthority('FINANCE_MANAGE')")
    public ResponseEntity<CostCenterResponse> createCostCenter(@Valid @RequestBody NamedCatalogRequest request) {
        CostCenterResponse created = catalog.createCostCenter(request);
        return ResponseEntity.created(URI.create("/api/v1/finance/cost-centers/" + created.id())).body(created);
    }

    @PostMapping("/cost-centers/{id}/activate")
    @PreAuthorize("hasAuthority('FINANCE_MANAGE')")
    public CostCenterResponse activateCostCenter(@PathVariable UUID id) {
        return catalog.toggleCostCenter(id, true);
    }

    @PostMapping("/cost-centers/{id}/deactivate")
    @PreAuthorize("hasAuthority('FINANCE_MANAGE')")
    public CostCenterResponse deactivateCostCenter(@PathVariable UUID id) {
        return catalog.toggleCostCenter(id, false);
    }

    @GetMapping("/receivables")
    @PreAuthorize("hasAuthority('FINANCE_VIEW')")
    public PageResponse<AccountReceivableResponse> receivables(@RequestParam(required = false) AccountStatus status,
                                                               @RequestParam(required = false) String search,
                                                               @RequestParam(defaultValue = "false") boolean overdue,
                                                               @ParameterObject Pageable pageable) {
        return accounts.listReceivables(status, search, overdue, pageable);
    }

    @PostMapping("/receivables")
    @PreAuthorize("hasAuthority('FINANCE_MANAGE')")
    public ResponseEntity<AccountReceivableResponse> createReceivable(@Valid @RequestBody AccountRequest request) {
        AccountReceivableResponse created = accounts.createReceivable(request);
        return ResponseEntity.created(URI.create("/api/v1/finance/receivables/" + created.id())).body(created);
    }

    @PostMapping("/receivables/{id}/settle")
    @PreAuthorize("hasAuthority('FINANCE_MANAGE')")
    public AccountReceivableResponse settleReceivable(@PathVariable UUID id) {
        return accounts.settleReceivable(id);
    }

    @PostMapping("/receivables/{id}/reconcile")
    @PreAuthorize("hasAuthority('FINANCE_MANAGE')")
    public AccountReceivableResponse reconcileReceivable(@PathVariable UUID id) {
        return accounts.reconcileReceivable(id);
    }

    @GetMapping("/payables")
    @PreAuthorize("hasAuthority('FINANCE_VIEW')")
    public PageResponse<AccountPayableResponse> payables(@RequestParam(required = false) AccountStatus status,
                                                         @RequestParam(required = false) String search,
                                                         @RequestParam(defaultValue = "false") boolean overdue,
                                                         @ParameterObject Pageable pageable) {
        return accounts.listPayables(status, search, overdue, pageable);
    }

    @PostMapping("/payables")
    @PreAuthorize("hasAuthority('FINANCE_MANAGE')")
    public ResponseEntity<AccountPayableResponse> createPayable(@Valid @RequestBody AccountRequest request) {
        AccountPayableResponse created = accounts.createPayable(request);
        return ResponseEntity.created(URI.create("/api/v1/finance/payables/" + created.id())).body(created);
    }

    @PostMapping("/payables/{id}/settle")
    @PreAuthorize("hasAuthority('FINANCE_MANAGE')")
    public AccountPayableResponse settlePayable(@PathVariable UUID id) {
        return accounts.settlePayable(id);
    }

    @PostMapping("/payables/{id}/reconcile")
    @PreAuthorize("hasAuthority('FINANCE_MANAGE')")
    public AccountPayableResponse reconcilePayable(@PathVariable UUID id) {
        return accounts.reconcilePayable(id);
    }

    @GetMapping("/commissions")
    @PreAuthorize("hasAuthority('FINANCE_VIEW')")
    public PageResponse<CommissionResponse> commissions(@RequestParam(required = false) AccountStatus status,
                                                        @RequestParam(required = false) String search,
                                                        @ParameterObject Pageable pageable) {
        return accounts.listCommissions(status, search, pageable);
    }

    @GetMapping("/supplier-options")
    @PreAuthorize("hasAuthority('FINANCE_VIEW')")
    public List<PartyOption> supplierOptions() {
        return accounts.supplierOptions();
    }

    @PostMapping("/commissions/{id}/settle")
    @PreAuthorize("hasAuthority('FINANCE_MANAGE')")
    public CommissionResponse settleCommission(@PathVariable UUID id) {
        return accounts.settleCommission(id);
    }

    @GetMapping("/settings")
    @PreAuthorize("hasAuthority('FINANCE_VIEW')")
    public CommissionSettingsResponse settings() {
        return queries.settings();
    }

    @PutMapping("/settings")
    @PreAuthorize("hasAuthority('FINANCE_MANAGE')")
    public CommissionSettingsResponse updateSettings(@Valid @RequestBody CommissionSettingsRequest request) {
        return queries.updateSettings(request);
    }

    @GetMapping("/reading")
    @PreAuthorize("hasAuthority('FINANCE_VIEW')")
    public FinanceReadingResponse reading(@RequestParam Instant from, @RequestParam Instant to,
                                          @RequestParam(defaultValue = "false") boolean allStores) {
        return queries.reading(from, to, allStores);
    }

    @GetMapping("/cash-flow")
    @PreAuthorize("hasAuthority('FINANCE_VIEW')")
    public CashFlowResponse cashFlow(@RequestParam Instant from, @RequestParam Instant to,
                                     @RequestParam(defaultValue = "false") boolean allStores) {
        return queries.cashFlow(from, to, allStores);
    }

    @GetMapping("/dre")
    @PreAuthorize("hasAuthority('FINANCE_VIEW')")
    public DreResponse dre(@RequestParam Instant from, @RequestParam Instant to,
                           @RequestParam(defaultValue = "false") boolean allStores) {
        return queries.dre(from, to, allStores);
    }
}
