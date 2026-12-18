package com.slsmart.catalog.service;

import com.slsmart.catalog.domain.MeasureUnit;
import com.slsmart.catalog.domain.Product;
import com.slsmart.catalog.domain.ProductType;
import com.slsmart.catalog.domain.ProductVariant;
import com.slsmart.catalog.dto.CatalogImportResult;
import com.slsmart.catalog.dto.ProductRequest;
import com.slsmart.catalog.repository.ProductRepository;
import com.slsmart.catalog.service.CatalogWorkbook.Line;
import com.slsmart.shared.audit.AuditActions;
import com.slsmart.shared.audit.AuditEvent;
import com.slsmart.shared.exception.ApiException;
import com.slsmart.shared.exception.ErrorCode;
import com.slsmart.shared.exception.ErrorDetail;
import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.shared.validation.Gtin;
import com.slsmart.shared.validation.Normalizers;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Importação de produtos a partir de CSV/XLSX. Todas as linhas são validadas antes de gravar; se
 * houver erro, nada é persistido. Atualização casa pelo nome do produto; variações, pelo código ou
 * pelo nome. Variações, receitas, adicionais e combos que não estão na planilha são preservados.
 */
@Service
public class CatalogImportService {

    private final ProductRepository productRepository;
    private final ProductWriter writer;
    private final CategoryService categoryService;
    private final ApplicationEventPublisher events;

    public CatalogImportService(ProductRepository productRepository, ProductWriter writer,
                                CategoryService categoryService, ApplicationEventPublisher events) {
        this.productRepository = productRepository;
        this.writer = writer;
        this.categoryService = categoryService;
        this.events = events;
    }

    @Transactional
    public CatalogImportResult importFile(String fileName, byte[] content) {
        List<Line> lines = CatalogWorkbook.parse(fileName, content);
        List<ErrorDetail> errors = new ArrayList<>();
        List<ProductDraft> drafts = group(lines, errors);
        validateUniqueness(drafts, errors);
        if (!errors.isEmpty()) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "A planilha tem erros. Nada foi gravado.", errors);
        }

        int created = 0;
        int updated = 0;
        UUID tenantId = TenantContext.requireTenantId();
        for (ProductDraft draft : drafts) {
            try {
                var category = categoryService.findOrCreate(draft.category, draft.subcategory);
                Product existing = productRepository.findByTenantIdAndNameIgnoreCase(tenantId, draft.name).orElse(null);
                if (existing != null && existing.getType() == ProductType.COMBO) {
                    throw new ApiException(ErrorCode.BUSINESS_RULE_VIOLATION,
                            "O produto " + draft.name + " é um combo e não pode ser atualizado pela planilha.",
                            List.of(detail(draft.rows.get(0), "nome", "Combos são editados somente pela tela.")));
                }
                ProductRequest request = toRequest(draft, category.getId(), existing);
                if (existing == null) {
                    writer.create(request);
                    created++;
                } else {
                    writer.update(existing, request);
                    updated++;
                }
            } catch (ApiException ex) {
                throw new ApiException(ex.getErrorCode(), "A planilha tem erros. Nada foi gravado.",
                        remap(ex.getDetails(), draft));
            }
        }

        CatalogImportResult result = new CatalogImportResult(created, updated, lines.size());
        events.publishEvent(AuditEvent.of(AuditActions.CATALOG_IMPORTED)
                .entity("CATALOG", tenantId).change(null, result).build());
        return result;
    }

    // ---- Agrupamento ----------------------------------------------------------------------------

    private record VariantDraft(int rowNumber, String name, String code, BigDecimal salePrice, BigDecimal costPrice,
                                boolean active, List<String> barcodes) {
    }

    private static final class ProductDraft {
        private final String name;
        private final List<Integer> rows = new ArrayList<>();
        private String category;
        private String subcategory;
        private String description;
        private MeasureUnit unit = MeasureUnit.UN;
        private boolean sellable = true;
        private boolean trackStock;
        private BigDecimal minStock;
        private boolean ageRestricted;
        private boolean sendToKitchen;
        private String ncm;
        private String cest;
        private String cfop;
        private List<String> tags = List.of();
        private final List<VariantDraft> variants = new ArrayList<>();

        private ProductDraft(String name) {
            this.name = name;
        }
    }

    private static List<ProductDraft> group(List<Line> lines, List<ErrorDetail> errors) {
        Map<String, ProductDraft> drafts = new LinkedHashMap<>();
        for (Line line : lines) {
            String name = line.get(CatalogColumn.NOME);
            if (name.isEmpty()) {
                errors.add(detail(line.rowNumber(), "nome", "Informe o nome do produto."));
                continue;
            }
            ProductDraft draft = drafts.computeIfAbsent(name.toLowerCase(Locale.ROOT), key -> new ProductDraft(name));
            if (draft.rows.isEmpty()) {
                fillProduct(draft, line, errors);
            } else if (!sameProduct(draft, line)) {
                errors.add(detail(line.rowNumber(), "nome",
                        "Linhas do mesmo produto precisam ter a mesma categoria, unidade e atributos."));
            }
            draft.rows.add(line.rowNumber());
            addVariant(draft, line, errors);
        }
        return new ArrayList<>(drafts.values());
    }

    private static void fillProduct(ProductDraft draft, Line line, List<ErrorDetail> errors) {
        draft.category = line.get(CatalogColumn.CATEGORIA);
        if (draft.category.isEmpty()) {
            errors.add(detail(line.rowNumber(), "categoria", "Informe a categoria."));
        } else if (draft.category.length() > 80) {
            errors.add(detail(line.rowNumber(), "categoria", "Máximo de 80 caracteres."));
        }
        draft.subcategory = emptyToNull(line.get(CatalogColumn.SUBCATEGORIA));
        if (draft.subcategory != null && draft.subcategory.length() > 80) {
            errors.add(detail(line.rowNumber(), "subcategoria", "Máximo de 80 caracteres."));
        }
        draft.description = emptyToNull(line.get(CatalogColumn.DESCRICAO));
        try {
            draft.unit = CatalogValues.unit(line.get(CatalogColumn.UNIDADE)).orElse(MeasureUnit.UN);
        } catch (IllegalArgumentException ex) {
            errors.add(detail(line.rowNumber(), "unidade", ex.getMessage()));
        }
        try {
            draft.sellable = CatalogValues.bool(line.get(CatalogColumn.VENDAVEL)).orElse(true);
            draft.trackStock = CatalogValues.bool(line.get(CatalogColumn.CONTROLA_ESTOQUE)).orElse(false);
            draft.ageRestricted = CatalogValues.bool(line.get(CatalogColumn.MAIORIDADE)).orElse(false);
            draft.sendToKitchen = CatalogValues.bool(line.get(CatalogColumn.ENVIA_COZINHA)).orElse(false);
        } catch (IllegalArgumentException ex) {
            errors.add(detail(line.rowNumber(), "vendavel", ex.getMessage()));
        }
        try {
            draft.minStock = CatalogValues.decimal(line.get(CatalogColumn.ESTOQUE_MINIMO)).orElse(null);
        } catch (IllegalArgumentException ex) {
            errors.add(detail(line.rowNumber(), "estoque_minimo", ex.getMessage()));
        }
        draft.ncm = emptyToNull(line.get(CatalogColumn.NCM));
        draft.cest = emptyToNull(line.get(CatalogColumn.CEST));
        draft.cfop = emptyToNull(line.get(CatalogColumn.CFOP));
        draft.tags = CatalogValues.list(line.get(CatalogColumn.TAGS));
    }

    private static boolean sameProduct(ProductDraft draft, Line line) {
        String category = line.get(CatalogColumn.CATEGORIA);
        String subcategory = emptyToNull(line.get(CatalogColumn.SUBCATEGORIA));
        return (category.isEmpty() || category.equalsIgnoreCase(draft.category))
                && java.util.Objects.equals(subcategory == null ? null : subcategory.toLowerCase(Locale.ROOT),
                draft.subcategory == null ? null : draft.subcategory.toLowerCase(Locale.ROOT));
    }

    private static void addVariant(ProductDraft draft, Line line, List<ErrorDetail> errors) {
        BigDecimal price = null;
        BigDecimal cost = null;
        try {
            price = CatalogValues.decimal(line.get(CatalogColumn.PRECO)).orElse(null);
        } catch (IllegalArgumentException ex) {
            errors.add(detail(line.rowNumber(), "preco", ex.getMessage()));
        }
        if (price == null) {
            errors.add(detail(line.rowNumber(), "preco", "Informe o preço de venda."));
            price = BigDecimal.ZERO;
        }
        try {
            cost = CatalogValues.decimal(line.get(CatalogColumn.CUSTO)).orElse(null);
        } catch (IllegalArgumentException ex) {
            errors.add(detail(line.rowNumber(), "custo", ex.getMessage()));
        }
        boolean active = true;
        try {
            active = CatalogValues.bool(line.get(CatalogColumn.ATIVO)).orElse(true);
        } catch (IllegalArgumentException ex) {
            errors.add(detail(line.rowNumber(), "ativo", ex.getMessage()));
        }
        List<String> barcodes = new ArrayList<>();
        for (String raw : CatalogValues.list(line.get(CatalogColumn.CODIGOS_BARRAS))) {
            String barcode = Gtin.normalize(raw);
            if (!Gtin.isValid(barcode)) {
                errors.add(detail(line.rowNumber(), "codigos_barras",
                        "Código de barras inválido (EAN-8, EAN-13, UPC-A ou GTIN-14)."));
            } else {
                barcodes.add(barcode);
            }
        }
        String variantName = emptyToNull(line.get(CatalogColumn.VARIACAO));
        String code = emptyToNull(line.get(CatalogColumn.CODIGO));
        draft.variants.add(new VariantDraft(line.rowNumber(), variantName, code, price, cost, active, barcodes));
    }

    private static void validateUniqueness(List<ProductDraft> drafts, List<ErrorDetail> errors) {
        Set<String> codes = new HashSet<>();
        Set<String> barcodes = new HashSet<>();
        for (ProductDraft draft : drafts) {
            Set<String> variantNames = new HashSet<>();
            for (VariantDraft variant : draft.variants) {
                if (variant.name != null && !variantNames.add(variant.name.toLowerCase(Locale.ROOT))) {
                    errors.add(detail(variant.rowNumber, "variacao", "Variação repetida neste produto."));
                }
                if (variant.code != null) {
                    String key = variant.code.toLowerCase(Locale.ROOT);
                    if (!codes.add(key)) {
                        errors.add(detail(variant.rowNumber, "codigo", "Código interno repetido na planilha."));
                    }
                }
                for (String barcode : variant.barcodes) {
                    if (!barcodes.add(barcode)) {
                        errors.add(detail(variant.rowNumber, "codigos_barras", "Código de barras repetido na planilha."));
                    }
                }
            }
        }
    }

    // ---- Persistência ---------------------------------------------------------------------------

    private static ProductRequest toRequest(ProductDraft draft, UUID categoryId, Product existing) {
        List<ProductRequest.Variant> variants = new ArrayList<>();
        Set<UUID> covered = new HashSet<>();
        for (VariantDraft incoming : draft.variants) {
            ProductVariant matched = match(existing, incoming);
            if (matched != null) {
                covered.add(matched.getId());
            }
            variants.add(new ProductRequest.Variant(
                    matched == null ? null : matched.getId(),
                    incoming.name, incoming.code, incoming.salePrice, incoming.costPrice, incoming.active,
                    incoming.barcodes,
                    matched == null ? List.of() : keptRecipe(matched),
                    matched == null ? null : matched.getPurchaseUnit(),
                    matched == null ? null : matched.getPurchaseFactor()));
        }
        if (existing != null) {
            for (ProductVariant kept : existing.getVariants()) {
                if (covered.contains(kept.getId())) {
                    continue;
                }
                variants.add(new ProductRequest.Variant(kept.getId(), kept.getName(), kept.getCode(),
                        kept.getSalePrice(), kept.getCostPrice(), kept.isActive(),
                        kept.barcodeValues().stream().sorted().toList(),
                        keptRecipe(kept), kept.getPurchaseUnit(), kept.getPurchaseFactor()));
            }
        }
        List<ProductRequest.ComboItem> comboItems = existing == null || !existing.isCombo() ? List.of()
                : existing.getComboItems().stream()
                        .map(item -> new ProductRequest.ComboItem(item.getVariantId(), item.getQuantity()))
                        .toList();
        return new ProductRequest(categoryId, draft.name, draft.description,
                existing == null ? ProductType.STANDARD : existing.getType(),
                draft.unit, draft.sellable, draft.trackStock, draft.minStock, draft.ageRestricted,
                draft.sendToKitchen, existing == null ? null : existing.getKitchenStationCode(),
                existing != null && existing.isServiceFeeExempt(), draft.ncm, draft.cest,
                draft.cfop, draft.tags, variants, comboItems,
                existing == null ? List.of() : existing.addonGroupIds(),
                existing == null ? null : existing.getVersion());
    }

    private static ProductVariant match(Product existing, VariantDraft incoming) {
        if (existing == null) {
            return null;
        }
        if (incoming.code != null) {
            for (ProductVariant variant : existing.getVariants()) {
                if (incoming.code.equalsIgnoreCase(variant.getCode())) {
                    return variant;
                }
            }
        }
        for (ProductVariant variant : existing.getVariants()) {
            if (java.util.Objects.equals(lower(incoming.name), lower(variant.getName()))) {
                return variant;
            }
        }
        return null;
    }

    private static List<ErrorDetail> remap(List<ErrorDetail> details, ProductDraft draft) {
        if (details == null || details.isEmpty()) {
            return List.of(detail(draft.rows.get(0), "nome", "Não foi possível gravar este produto."));
        }
        List<ErrorDetail> remapped = new ArrayList<>();
        for (ErrorDetail detail : details) {
            int row = draft.rows.get(0);
            String field = detail.field();
            if (field != null && field.startsWith("variants[")) {
                int start = field.indexOf('[') + 1;
                int end = field.indexOf(']');
                if (end > start) {
                    try {
                        int index = Integer.parseInt(field.substring(start, end));
                        if (index < draft.variants.size()) {
                            row = draft.variants.get(index).rowNumber;
                        }
                    } catch (NumberFormatException ignored) {
                        // mantém a primeira linha do produto
                    }
                }
            }
            remapped.add(detail(row, field == null ? "nome" : field, detail.message()));
        }
        return remapped;
    }

    private static ErrorDetail detail(int row, String column, String message) {
        return new ErrorDetail("linha " + row + " (" + column + ")", message, "Import");
    }

    private static String emptyToNull(String value) {
        return Normalizers.text(value);
    }

    private static String lower(String value) {
        return value == null ? null : value.toLowerCase(Locale.ROOT);
    }


    /** A planilha não traz a ficha técnica: mantém a atual, com a unidade em que foi digitada (D-126). */
    private static List<ProductRequest.RecipeItem> keptRecipe(ProductVariant variant) {
        return variant.getRecipe().stream()
                .map(item -> item.getInputUnit() == null
                        ? new ProductRequest.RecipeItem(item.getIngredientVariantId(), item.getQuantity(), null)
                        : new ProductRequest.RecipeItem(item.getIngredientVariantId(), item.getInputQuantity(),
                                item.getInputUnit()))
                .toList();
    }
}
