package com.slsmart.catalog.service;

import com.slsmart.catalog.domain.Category;
import com.slsmart.catalog.domain.Product;
import com.slsmart.catalog.domain.ProductType;
import com.slsmart.catalog.domain.ProductVariant;
import com.slsmart.catalog.repository.CategoryRepository;
import com.slsmart.catalog.repository.ProductRepository;
import com.slsmart.shared.audit.AuditActions;
import com.slsmart.shared.audit.AuditEvent;
import com.slsmart.shared.tenant.TenantContext;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Exportação e modelo da planilha de produtos (CSV/XLSX). Combos ficam de fora (D-026). */
@Service
public class CatalogExportService {

    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final ApplicationEventPublisher events;

    public CatalogExportService(ProductRepository productRepository, CategoryRepository categoryRepository,
                                ApplicationEventPublisher events) {
        this.productRepository = productRepository;
        this.categoryRepository = categoryRepository;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public CatalogWorkbook.FileContent export(String format) {
        UUID tenantId = TenantContext.requireTenantId();
        Map<UUID, Category> categories = categoryRepository.findAllByTenantId(tenantId, Sort.by("name")).stream()
                .collect(Collectors.toMap(Category::getId, category -> category));
        List<Product> products = productRepository.findAllWithVariants(tenantId, ProductType.STANDARD).stream()
                .sorted(Comparator.comparing(Product::getName, String.CASE_INSENSITIVE_ORDER))
                .toList();
        List<Map<CatalogColumn, String>> rows = new ArrayList<>();
        for (Product product : products) {
            List<ProductVariant> variants = product.getVariants().stream()
                    .sorted(Comparator.comparingInt(ProductVariant::getSortOrder))
                    .toList();
            for (ProductVariant variant : variants) {
                rows.add(toRow(product, variant, categories));
            }
        }
        CatalogWorkbook.FileContent file = CatalogWorkbook.write(rows, format);
        events.publishEvent(AuditEvent.of(AuditActions.CATALOG_EXPORTED)
                .entity("CATALOG", tenantId).change(null, Map.of("rows", rows.size(), "format", file.fileName()))
                .build());
        return file;
    }

    public CatalogWorkbook.FileContent template(String format) {
        return CatalogWorkbook.write(CatalogWorkbook.exampleRows(), format);
    }

    private static Map<CatalogColumn, String> toRow(Product product, ProductVariant variant,
                                                    Map<UUID, Category> categories) {
        Category category = categories.get(product.getCategoryId());
        Category parent = category != null && category.getParentId() != null
                ? categories.get(category.getParentId()) : null;
        Map<CatalogColumn, String> row = new EnumMap<>(CatalogColumn.class);
        row.put(CatalogColumn.CATEGORIA, parent != null ? parent.getName() : (category == null ? "" : category.getName()));
        row.put(CatalogColumn.SUBCATEGORIA, parent != null && category != null ? category.getName() : "");
        row.put(CatalogColumn.NOME, product.getName());
        row.put(CatalogColumn.DESCRICAO, text(product.getDescription()));
        row.put(CatalogColumn.UNIDADE, product.getUnit().name());
        row.put(CatalogColumn.VENDAVEL, flag(product.isSellable()));
        row.put(CatalogColumn.CONTROLA_ESTOQUE, flag(product.isTrackStock()));
        row.put(CatalogColumn.ESTOQUE_MINIMO, product.getMinStock() == null ? "" : product.getMinStock().toPlainString());
        row.put(CatalogColumn.MAIORIDADE, flag(product.isAgeRestricted()));
        row.put(CatalogColumn.ENVIA_COZINHA, flag(product.isSendToKitchen()));
        row.put(CatalogColumn.NCM, text(product.getNcm()));
        row.put(CatalogColumn.CEST, text(product.getCest()));
        row.put(CatalogColumn.CFOP, text(product.getCfop()));
        row.put(CatalogColumn.TAGS, String.join(";", product.tagValues().stream().sorted().toList()));
        row.put(CatalogColumn.VARIACAO, text(variant.getName()));
        row.put(CatalogColumn.CODIGO, text(variant.getCode()));
        row.put(CatalogColumn.PRECO, variant.getSalePrice().toPlainString());
        row.put(CatalogColumn.CUSTO, variant.getCostPrice() == null ? "" : variant.getCostPrice().toPlainString());
        row.put(CatalogColumn.CODIGOS_BARRAS, String.join(";", variant.barcodeValues().stream().sorted().toList()));
        row.put(CatalogColumn.ATIVO, flag(variant.isActive() && product.isActive()));
        return row;
    }

    private static String flag(boolean value) {
        return value ? "sim" : "nao";
    }

    private static String text(String value) {
        return value == null ? "" : value;
    }
}
