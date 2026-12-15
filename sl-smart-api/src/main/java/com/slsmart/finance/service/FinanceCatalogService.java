package com.slsmart.finance.service;

import com.slsmart.finance.domain.CategoryKind;
import com.slsmart.finance.domain.CostCenter;
import com.slsmart.finance.domain.FinancialCategory;
import com.slsmart.finance.dto.CostCenterResponse;
import com.slsmart.finance.dto.FinancialCategoryResponse;
import com.slsmart.finance.dto.NamedCatalogRequest;
import com.slsmart.finance.repository.CostCenterRepository;
import com.slsmart.finance.repository.FinancialCategoryRepository;
import com.slsmart.shared.exception.ApiException;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.exception.ErrorCode;
import com.slsmart.shared.exception.ErrorDetail;
import com.slsmart.shared.tenant.CrossTenantGuard;
import com.slsmart.shared.tenant.TenantContext;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FinanceCatalogService {

    private final FinancialCategoryRepository categories;
    private final CostCenterRepository costCenters;
    private final CrossTenantGuard crossTenantGuard;

    public FinanceCatalogService(FinancialCategoryRepository categories, CostCenterRepository costCenters,
                                 CrossTenantGuard crossTenantGuard) {
        this.categories = categories;
        this.costCenters = costCenters;
        this.crossTenantGuard = crossTenantGuard;
    }

    @Transactional(readOnly = true)
    public List<FinancialCategoryResponse> listCategories() {
        seedIfEmpty();
        return categories.findByTenantIdOrderByNameAsc(TenantContext.requireTenantId()).stream()
                .map(this::toCategory).toList();
    }

    @Transactional
    public FinancialCategoryResponse createCategory(NamedCatalogRequest request) {
        if (request.kind() == null) {
            throw new BusinessRuleException("Informe o tipo da categoria.");
        }
        UUID tenantId = TenantContext.requireTenantId();
        String code = request.code().trim().toUpperCase();
        if (categories.existsByTenantIdAndCodeIgnoreCase(tenantId, code)) {
            throw duplicate("code", "Já existe uma categoria com este código.");
        }
        return toCategory(categories.saveAndFlush(new FinancialCategory(tenantId, code, request.name().trim(),
                request.kind())));
    }

    @Transactional
    public FinancialCategoryResponse toggleCategory(UUID id, boolean active) {
        FinancialCategory category = categories.findByIdAndTenantId(id, TenantContext.requireTenantId())
                .orElseThrow(() -> crossTenantGuard.notFound("FINANCIAL_CATEGORY", id, "Categoria financeira"));
        if (active) {
            category.activate();
        } else {
            category.deactivate();
        }
        return toCategory(categories.saveAndFlush(category));
    }

    @Transactional(readOnly = true)
    public List<CostCenterResponse> listCostCenters() {
        seedIfEmpty();
        return costCenters.findByTenantIdOrderByNameAsc(TenantContext.requireTenantId()).stream()
                .map(this::toCenter).toList();
    }

    @Transactional
    public CostCenterResponse createCostCenter(NamedCatalogRequest request) {
        UUID tenantId = TenantContext.requireTenantId();
        String code = request.code().trim().toUpperCase();
        if (costCenters.existsByTenantIdAndCodeIgnoreCase(tenantId, code)) {
            throw duplicate("code", "Já existe um centro de custo com este código.");
        }
        return toCenter(costCenters.saveAndFlush(new CostCenter(tenantId, code, request.name().trim())));
    }

    @Transactional
    public CostCenterResponse toggleCostCenter(UUID id, boolean active) {
        CostCenter center = costCenters.findByIdAndTenantId(id, TenantContext.requireTenantId())
                .orElseThrow(() -> crossTenantGuard.notFound("COST_CENTER", id, "Centro de custo"));
        if (active) {
            center.activate();
        } else {
            center.deactivate();
        }
        return toCenter(costCenters.saveAndFlush(center));
    }

    FinancialCategory requireCategory(UUID id) {
        FinancialCategory category = categories.findByIdAndTenantId(id, TenantContext.requireTenantId())
                .orElseThrow(() -> crossTenantGuard.notFound("FINANCIAL_CATEGORY", id, "Categoria financeira"));
        if (!category.isActive()) {
            throw new BusinessRuleException("A categoria financeira está inativa.");
        }
        return category;
    }

    FinancialCategory requireByCode(String code) {
        seedIfEmpty();
        return categories.findByTenantIdAndCode(TenantContext.requireTenantId(), code)
                .orElseThrow(() -> new BusinessRuleException("Categoria financeira \"" + code + "\" não cadastrada."));
    }

    CostCenter requireCostCenter(UUID id) {
        CostCenter center = costCenters.findByIdAndTenantId(id, TenantContext.requireTenantId())
                .orElseThrow(() -> crossTenantGuard.notFound("COST_CENTER", id, "Centro de custo"));
        if (!center.isActive()) {
            throw new BusinessRuleException("O centro de custo está inativo.");
        }
        return center;
    }

    CostCenter requireCenterByCode(String code) {
        seedIfEmpty();
        return costCenters.findByTenantIdAndCode(TenantContext.requireTenantId(), code)
                .orElseThrow(() -> new BusinessRuleException("Centro de custo \"" + code + "\" não cadastrado."));
    }

    private void seedIfEmpty() {
        UUID tenantId = TenantContext.requireTenantId();
        if (categories.countByTenantId(tenantId) == 0) {
            categories.save(new FinancialCategory(tenantId, "VENDAS", "Vendas", CategoryKind.INCOME));
            categories.save(new FinancialCategory(tenantId, "OUTRAS", "Outras receitas", CategoryKind.INCOME));
            categories.save(new FinancialCategory(tenantId, "CMV", "Custo das mercadorias", CategoryKind.COGS));
            categories.save(new FinancialCategory(tenantId, "OPERACAO", "Despesas operacionais", CategoryKind.EXPENSE));
            categories.save(new FinancialCategory(tenantId, "COMISSAO", "Comissões", CategoryKind.EXPENSE));
            categories.save(new FinancialCategory(tenantId, "TAXAS", "Taxas de operadoras", CategoryKind.EXPENSE));
            categories.flush();
        }
        if (costCenters.countByTenantId(tenantId) == 0) {
            costCenters.save(new CostCenter(tenantId, "OPERACAO", "Operação"));
            costCenters.save(new CostCenter(tenantId, "ADMINISTRATIVO", "Administrativo"));
            costCenters.save(new CostCenter(tenantId, "MARKETING", "Marketing"));
            costCenters.flush();
        }
    }

    private FinancialCategoryResponse toCategory(FinancialCategory category) {
        return new FinancialCategoryResponse(category.getId(), category.getCode(), category.getName(),
                category.getKind(), category.isActive(), category.getVersion());
    }

    private CostCenterResponse toCenter(CostCenter center) {
        return new CostCenterResponse(center.getId(), center.getCode(), center.getName(), center.isActive(),
                center.getVersion());
    }

    private static ApiException duplicate(String field, String message) {
        return new ApiException(ErrorCode.DUPLICATE_VALUE, message, List.of(new ErrorDetail(field, message, "Duplicate")));
    }
}
