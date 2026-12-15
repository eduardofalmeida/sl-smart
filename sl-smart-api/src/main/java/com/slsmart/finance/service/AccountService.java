package com.slsmart.finance.service;

import com.slsmart.customers.domain.Customer;
import com.slsmart.customers.service.CustomerLedgerService;
import com.slsmart.customers.service.CustomerService;
import com.slsmart.finance.domain.AccountPayable;
import com.slsmart.finance.domain.AccountReceivable;
import com.slsmart.finance.domain.AccountStatus;
import com.slsmart.finance.domain.Commission;
import com.slsmart.finance.dto.AccountPayableResponse;
import com.slsmart.finance.dto.AccountReceivableResponse;
import com.slsmart.finance.dto.AccountRequest;
import com.slsmart.finance.dto.CommissionResponse;
import com.slsmart.finance.dto.CostCenterResponse;
import com.slsmart.finance.dto.FinancialCategoryResponse;
import com.slsmart.finance.dto.PartyOption;
import com.slsmart.finance.repository.AccountPayableRepository;
import com.slsmart.finance.repository.AccountReceivableRepository;
import com.slsmart.finance.repository.CommissionRepository;
import com.slsmart.identity.domain.AppUser;
import com.slsmart.identity.repository.AppUserRepository;
import com.slsmart.inventory.service.SupplierService;
import com.slsmart.shared.audit.AuditActions;
import com.slsmart.shared.audit.AuditEvent;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.tenant.CrossTenantGuard;
import com.slsmart.shared.tenant.StoreContext;
import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.shared.validation.Normalizers;
import com.slsmart.shared.web.PageResponse;
import com.slsmart.shared.web.Pageables;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountService {

    private static final Map<String, String> SORTS = Map.of("dueDate", "dueDate", "createdAt", "createdAt");

    private final AccountReceivableRepository receivables;
    private final AccountPayableRepository payables;
    private final CommissionRepository commissions;
    private final FinanceCatalogService catalog;
    private final CustomerService customers;
    private final CustomerLedgerService ledger;
    private final SupplierService suppliers;
    private final CrossTenantGuard crossTenantGuard;
    private final ApplicationEventPublisher events;
    private final Clock clock;
    private final AppUserRepository users;

    public AccountService(AccountReceivableRepository receivables, AccountPayableRepository payables,
                          CommissionRepository commissions, FinanceCatalogService catalog, CustomerService customers,
                          CustomerLedgerService ledger, SupplierService suppliers, CrossTenantGuard crossTenantGuard,
                          ApplicationEventPublisher events, Clock clock, AppUserRepository users) {
        this.receivables = receivables;
        this.payables = payables;
        this.commissions = commissions;
        this.catalog = catalog;
        this.customers = customers;
        this.ledger = ledger;
        this.suppliers = suppliers;
        this.crossTenantGuard = crossTenantGuard;
        this.events = events;
        this.clock = clock;
        this.users = users;
    }

    @Transactional(readOnly = true)
    public PageResponse<AccountReceivableResponse> listReceivables(AccountStatus status, String search, boolean overdue,
                                                                   Pageable pageable) {
        UUID storeId = StoreContext.requireStoreId();
        Pageable page = Pageables.sanitize(pageable, SORTS, Sort.by("dueDate"));
        String pattern = like(search);
        var result = pattern == null && !overdue
                ? (status == null ? receivables.findByStoreId(storeId, page)
                : receivables.findByStoreIdAndStatus(storeId, status, page))
                : receivables.filter(storeId, status, overdue, today(), pattern, page);
        Labels labels = labels();
        Map<UUID, String> customerNames = customers.names(result.getContent().stream()
                .map(AccountReceivable::getCustomerId).toList());
        return PageResponse.of(result, account -> toReceivable(account, labels, customerNames));
    }

    @Transactional(readOnly = true)
    public PageResponse<AccountPayableResponse> listPayables(AccountStatus status, String search, boolean overdue,
                                                             Pageable pageable) {
        UUID storeId = StoreContext.requireStoreId();
        Pageable page = Pageables.sanitize(pageable, SORTS, Sort.by("dueDate"));
        String pattern = like(search);
        var result = pattern == null && !overdue
                ? (status == null ? payables.findByStoreId(storeId, page)
                : payables.findByStoreIdAndStatus(storeId, status, page))
                : payables.filter(storeId, status, overdue, today(), pattern, page);
        Labels labels = labels();
        Map<UUID, String> supplierNames = suppliers.names(result.getContent().stream()
                .map(AccountPayable::getSupplierId).toList());
        return PageResponse.of(result, account -> toPayable(account, labels, supplierNames));
    }

    @Transactional(readOnly = true)
    public List<PartyOption> supplierOptions() {
        return suppliers.activeNames().stream().map(supplier -> new PartyOption(supplier.id(), supplier.name())).toList();
    }

    @Transactional
    public AccountReceivableResponse createReceivable(AccountRequest request) {
        if (request.customerId() == null) {
            throw new BusinessRuleException("Informe o cliente da conta a receber.");
        }
        Customer customer = customers.requireActive(request.customerId());
        var category = catalog.requireCategory(request.categoryId());
        UUID costCenterId = request.costCenterId() == null ? null : catalog.requireCostCenter(request.costCenterId()).getId();
        AccountReceivable account = receivables.saveAndFlush(new AccountReceivable(
                TenantContext.requireTenantId(), StoreContext.requireStoreId(), customer.getId(), category.getId(),
                costCenterId, null, request.description().trim(), request.amount(), request.dueDate(),
                request.recurrenceIntervalDays(), Normalizers.text(request.attachmentName()),
                Normalizers.text(request.notes())));
        events.publishEvent(AuditEvent.of(AuditActions.ACCOUNT_RECEIVABLE_CREATED).entity("ACCOUNT_RECEIVABLE",
                account.getId()).change(null, toReceivable(account)).build());
        return toReceivable(account);
    }

    @Transactional
    public AccountPayableResponse createPayable(AccountRequest request) {
        if (request.supplierId() != null) {
            suppliers.requireActive(request.supplierId());
        }
        var category = catalog.requireCategory(request.categoryId());
        UUID costCenterId = request.costCenterId() == null ? null : catalog.requireCostCenter(request.costCenterId()).getId();
        AccountPayable account = payables.saveAndFlush(new AccountPayable(
                TenantContext.requireTenantId(), StoreContext.requireStoreId(), request.supplierId(), category.getId(),
                costCenterId, null, request.description().trim(), request.amount(), request.dueDate(),
                request.recurrenceIntervalDays(), Normalizers.text(request.attachmentName()),
                Normalizers.text(request.notes())));
        events.publishEvent(AuditEvent.of(AuditActions.ACCOUNT_PAYABLE_CREATED).entity("ACCOUNT_PAYABLE", account.getId())
                .change(null, toPayable(account)).build());
        return toPayable(account);
    }

    @Transactional
    public AccountReceivableResponse settleReceivable(UUID id) {
        AccountReceivable account = loadReceivable(id);
        Instant now = clock.instant();
        account.settle(account.getAmount(), now);
        if (account.getSaleId() != null) {
            ledger.pay(customers.requireActive(account.getCustomerId()), account.getSaleId(), account.getId(),
                    account.getAmount(), "Baixa da conta " + account.getId());
        }
        AccountReceivable saved = receivables.saveAndFlush(account);
        if (saved.getRecurrenceIntervalDays() != null) {
            LocalDate nextDue = saved.getDueDate().plusDays(saved.getRecurrenceIntervalDays());
            receivables.save(new AccountReceivable(saved.getTenantId(), saved.getStoreId(), saved.getCustomerId(),
                    saved.getCategoryId(), saved.getCostCenterId(), null, saved.getDescription(), saved.getAmount(),
                    nextDue, saved.getRecurrenceIntervalDays(), saved.getAttachmentName(), saved.getNotes()));
        }
        events.publishEvent(AuditEvent.of(AuditActions.ACCOUNT_RECEIVABLE_SETTLED).entity("ACCOUNT_RECEIVABLE", id)
                .build());
        return toReceivable(saved);
    }

    @Transactional
    public AccountPayableResponse settlePayable(UUID id) {
        AccountPayable account = loadPayable(id);
        account.settle(account.getAmount(), clock.instant());
        AccountPayable saved = payables.saveAndFlush(account);
        if (saved.getRecurrenceIntervalDays() != null) {
            LocalDate nextDue = saved.getDueDate().plusDays(saved.getRecurrenceIntervalDays());
            payables.save(new AccountPayable(saved.getTenantId(), saved.getStoreId(), saved.getSupplierId(),
                    saved.getCategoryId(), saved.getCostCenterId(), null, saved.getDescription(), saved.getAmount(),
                    nextDue, saved.getRecurrenceIntervalDays(), saved.getAttachmentName(), saved.getNotes()));
        }
        events.publishEvent(AuditEvent.of(AuditActions.ACCOUNT_PAYABLE_SETTLED).entity("ACCOUNT_PAYABLE", id).build());
        return toPayable(saved);
    }

    @Transactional
    public AccountReceivableResponse reconcileReceivable(UUID id) {
        AccountReceivable account = loadReceivable(id);
        account.reconcile(clock.instant());
        return toReceivable(receivables.saveAndFlush(account));
    }

    @Transactional
    public AccountPayableResponse reconcilePayable(UUID id) {
        AccountPayable account = loadPayable(id);
        account.reconcile(clock.instant());
        return toPayable(payables.saveAndFlush(account));
    }

    @Transactional(readOnly = true)
    public PageResponse<CommissionResponse> listCommissions(AccountStatus status, String search, Pageable pageable) {
        UUID storeId = StoreContext.requireStoreId();
        Pageable page = Pageables.sanitize(pageable, SORTS, Sort.by(Sort.Direction.DESC, "createdAt"));
        String pattern = like(search);
        var result = pattern == null
                ? (status == null ? commissions.findByStoreId(storeId, page)
                : commissions.findByStoreIdAndStatus(storeId, status, page))
                : commissions.filter(storeId, status, pattern, page);
        Map<UUID, String> operatorNames = operatorNames(result.getContent().stream().map(Commission::getOperatorId).toList());
        return PageResponse.of(result, commission -> toCommission(commission, operatorNames));
    }

    @Transactional
    public CommissionResponse settleCommission(UUID id) {
        Commission commission = commissions.findByIdAndTenantId(id, TenantContext.requireTenantId())
                .orElseThrow(() -> crossTenantGuard.notFound("COMMISSION", id, "Comissão"));
        commission.settle(clock.instant());
        events.publishEvent(AuditEvent.of(AuditActions.COMMISSION_SETTLED).entity("COMMISSION", id).build());
        return toCommission(commissions.saveAndFlush(commission));
    }

    AccountReceivable createFromSale(Customer customer, UUID saleId, java.math.BigDecimal amount, String description) {
        return receivables.findBySaleId(saleId).orElseGet(() -> receivables.saveAndFlush(new AccountReceivable(
                TenantContext.requireTenantId(), StoreContext.requireStoreId(), customer.getId(),
                catalog.requireByCode("VENDAS").getId(), catalog.requireCenterByCode("OPERACAO").getId(), saleId,
                description, amount, LocalDate.ofInstant(clock.instant(), ZoneOffset.UTC).plusDays(30), null, null,
                null)));
    }

    void cancelReceivableForSale(UUID saleId) {
        receivables.findBySaleId(saleId).ifPresent(account -> {
            if (account.open()) {
                account.cancel();
                receivables.save(account);
            }
        });
    }

    AccountPayable createFromPurchase(UUID supplierId, UUID purchaseOrderId, java.math.BigDecimal amount,
                                      String description) {
        return payables.saveAndFlush(new AccountPayable(TenantContext.requireTenantId(), StoreContext.requireStoreId(),
                supplierId, catalog.requireByCode("CMV").getId(), catalog.requireCenterByCode("OPERACAO").getId(),
                purchaseOrderId, description, amount,
                LocalDate.ofInstant(clock.instant(), ZoneOffset.UTC).plusDays(30), null, null, null));
    }

    private AccountReceivable loadReceivable(UUID id) {
        return receivables.findByIdAndTenantId(id, TenantContext.requireTenantId())
                .orElseThrow(() -> crossTenantGuard.notFound("ACCOUNT_RECEIVABLE", id, "Conta a receber"));
    }

    private AccountPayable loadPayable(UUID id) {
        return payables.findByIdAndTenantId(id, TenantContext.requireTenantId())
                .orElseThrow(() -> crossTenantGuard.notFound("ACCOUNT_PAYABLE", id, "Conta a pagar"));
    }

    private AccountReceivableResponse toReceivable(AccountReceivable account) {
        return toReceivable(account, labels(), customers.names(List.of(account.getCustomerId())));
    }

    private AccountReceivableResponse toReceivable(AccountReceivable account, Labels labels, Map<UUID, String> customerNames) {
        return new AccountReceivableResponse(account.getId(), account.getStoreId(), account.getCustomerId(),
                account.getCategoryId(), account.getCostCenterId(), account.getSaleId(), account.getDescription(),
                account.getAmount(), account.getPaidAmount(), account.getDueDate(), account.getStatus(),
                account.getSettledAt(), account.getReconciledAt(), account.getRecurrenceIntervalDays(),
                account.getAttachmentName(), account.getNotes(), account.getCreatedAt(), account.getVersion(),
                customerNames.get(account.getCustomerId()), labels.categories.get(account.getCategoryId()),
                labels.centers.get(account.getCostCenterId()));
    }

    private AccountPayableResponse toPayable(AccountPayable account) {
        List<UUID> supplierIds = account.getSupplierId() == null ? List.of() : List.of(account.getSupplierId());
        return toPayable(account, labels(), suppliers.names(supplierIds));
    }

    private AccountPayableResponse toPayable(AccountPayable account, Labels labels, Map<UUID, String> supplierNames) {
        return new AccountPayableResponse(account.getId(), account.getStoreId(), account.getSupplierId(),
                account.getCategoryId(), account.getCostCenterId(), account.getPurchaseOrderId(),
                account.getDescription(), account.getAmount(), account.getPaidAmount(), account.getDueDate(),
                account.getStatus(), account.getSettledAt(), account.getReconciledAt(),
                account.getRecurrenceIntervalDays(), account.getAttachmentName(), account.getNotes(),
                account.getCreatedAt(), account.getVersion(),
                account.getSupplierId() == null ? null : supplierNames.get(account.getSupplierId()),
                labels.categories.get(account.getCategoryId()), labels.centers.get(account.getCostCenterId()));
    }

    private CommissionResponse toCommission(Commission commission) {
        return toCommission(commission, operatorNames(List.of(commission.getOperatorId())));
    }

    private CommissionResponse toCommission(Commission commission, Map<UUID, String> operatorNames) {
        return new CommissionResponse(commission.getId(), commission.getStoreId(), commission.getSaleId(),
                commission.getOperatorId(), commission.getAmount(), commission.getStatus(), commission.getSettledAt(),
                commission.getCreatedAt(), commission.getVersion(), operatorNames.get(commission.getOperatorId()));
    }

    private Labels labels() {
        Map<UUID, String> categories = new HashMap<>();
        for (FinancialCategoryResponse category : catalog.listCategories()) {
            categories.put(category.id(), category.name());
        }
        Map<UUID, String> centers = new HashMap<>();
        for (CostCenterResponse center : catalog.listCostCenters()) {
            centers.put(center.id(), center.name());
        }
        return new Labels(categories, centers);
    }

    private Map<UUID, String> operatorNames(Collection<UUID> ids) {
        List<UUID> present = ids.stream().filter(Objects::nonNull).distinct().toList();
        if (present.isEmpty()) {
            return Map.of();
        }
        UUID tenantId = TenantContext.requireTenantId();
        Map<UUID, String> names = new HashMap<>();
        for (AppUser user : users.findAllById(present)) {
            if (tenantId.equals(user.getTenantId())) {
                names.put(user.getId(), user.getFullName());
            }
        }
        return names;
    }

    private LocalDate today() {
        return LocalDate.now(clock.withZone(ZoneOffset.UTC));
    }

    private static String like(String search) {
        if (search == null || search.isBlank()) {
            return null;
        }
        return "%" + search.trim().toLowerCase() + "%";
    }

    private record Labels(Map<UUID, String> categories, Map<UUID, String> centers) {
    }
}
