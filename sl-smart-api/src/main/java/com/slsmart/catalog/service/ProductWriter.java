package com.slsmart.catalog.service;

import com.slsmart.catalog.domain.AddonGroup;
import com.slsmart.catalog.domain.Category;
import com.slsmart.catalog.domain.MeasureUnit;
import com.slsmart.catalog.domain.Product;
import com.slsmart.catalog.domain.ProductDetails;
import com.slsmart.catalog.domain.ProductType;
import com.slsmart.catalog.domain.ProductVariant;
import com.slsmart.catalog.domain.RecipeLine;
import com.slsmart.catalog.domain.UnitConversion;
import com.slsmart.catalog.dto.ProductRequest;
import com.slsmart.catalog.repository.ProductRepository;
import com.slsmart.catalog.repository.ProductVariantRepository;
import com.slsmart.catalog.repository.VariantRef;
import com.slsmart.shared.exception.ApiException;
import com.slsmart.shared.exception.BusinessRuleException;
import com.slsmart.shared.exception.ErrorCode;
import com.slsmart.shared.exception.ErrorDetail;
import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.shared.validation.Gtin;
import com.slsmart.shared.validation.Normalizers;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/**
 * Validação e gravação do agregado de produto. Executa na transação de quem chama (sem
 * {@code @Transactional} próprio), o que permite à importação tratar erros linha a linha.
 *
 * <p>Regras principais:
 * <ul>
 *   <li>nome único na empresa; código interno e códigos de barras (GTIN válido) únicos na empresa;</li>
 *   <li>produtos com mais de uma variação exigem nome em todas, sem repetição;</li>
 *   <li>combos têm uma única variação, ao menos um componente, não controlam estoque e não aceitam receita;</li>
 *   <li>componentes de combo e ingredientes de receita são variações ativas de produtos comuns de outro
 *       produto; ingredientes não podem ter receita própria (sem receitas aninhadas);</li>
 *   <li>insumos (não vendáveis) não têm adicionais;</li>
 *   <li>variações usadas em receitas, combos ou promoções não podem ser removidas.</li>
 * </ul>
 */
@Component
public class ProductWriter {

    private static final String INVALID = "Um ou mais campos estão inválidos.";

    private final ProductRepository repository;
    private final ProductVariantRepository variantRepository;
    private final CategoryService categoryService;
    private final AddonGroupService addonGroupService;

    public ProductWriter(ProductRepository repository, ProductVariantRepository variantRepository,
                         CategoryService categoryService, AddonGroupService addonGroupService) {
        this.repository = repository;
        this.variantRepository = variantRepository;
        this.categoryService = categoryService;
        this.addonGroupService = addonGroupService;
    }

    public Product create(ProductRequest request) {
        UUID tenantId = TenantContext.requireTenantId();
        ProductType type = request.type() == null ? ProductType.STANDARD : request.type();
        Plan plan = plan(request, type, null);
        Product product = new Product(tenantId, type, plan.details());
        apply(product, plan);
        return repository.saveAndFlush(product);
    }

    public Product update(Product product, ProductRequest request) {
        if (request.type() != null && request.type() != product.getType()) {
            throw invalid(List.of(new ErrorDetail("type", "O tipo do produto não pode ser alterado.", "Immutable")));
        }
        Plan plan = plan(request, product.getType(), product);
        release(product, plan);
        product.update(plan.details());
        apply(product, plan);
        product.markUpdated();
        return repository.saveAndFlush(product);
    }

    /** Impede desativar produtos usados por combos ou receitas de outros produtos ativos. */
    public void ensureCanDeactivate(Product product) {
        List<UUID> variantIds = product.getVariants().stream().map(ProductVariant::getId).toList();
        List<String> users = new ArrayList<>();
        users.addAll(variantRepository.combosUsing(product.getTenantId(), variantIds));
        users.addAll(variantRepository.productsUsingAsIngredient(product.getTenantId(), variantIds, product.getId()));
        if (!users.isEmpty()) {
            throw new BusinessRuleException("O produto é usado em combos ou receitas: "
                    + String.join(", ", users.stream().distinct().sorted().toList())
                    + ". Remova-o desses produtos antes de desativá-lo.");
        }
    }

    // ---- Planejamento (validação completa antes de alterar qualquer dado) ----------------------

    private record VariantPlan(ProductVariant existing, String name, String code, BigDecimal salePrice,
                               BigDecimal costPrice, boolean active, List<String> barcodes,
                               LinkedHashMap<UUID, RecipeLine> recipe, MeasureUnit purchaseUnit,
                               BigDecimal purchaseFactor) {
    }

    private record Plan(ProductDetails details, List<String> tags, List<VariantPlan> variants,
                        List<ProductVariant> removed, LinkedHashMap<UUID, BigDecimal> comboItems,
                        List<UUID> addonGroupIds) {
    }

    private Plan plan(ProductRequest request, ProductType type, Product existing) {
        UUID tenantId = TenantContext.requireTenantId();
        UUID productId = existing == null ? null : existing.getId();
        List<ErrorDetail> errors = new ArrayList<>();

        String name = request.name().trim();
        if (repository.nameInUse(tenantId, name, productId)) {
            throw new ApiException(ErrorCode.DUPLICATE_VALUE, "Já existe um produto com este nome.",
                    List.of(new ErrorDetail("name", "Nome já utilizado.", "Unique")));
        }
        Category category = categoryService.require(request.categoryId(), "categoryId");
        boolean categoryChanged = existing == null || !existing.getCategoryId().equals(category.getId());
        if (categoryChanged && !category.isActive()) {
            errors.add(new ErrorDetail("categoryId", "A categoria está inativa.", "Inactive"));
        }

        boolean combo = type == ProductType.COMBO;
        boolean sellable = !Boolean.FALSE.equals(request.sellable());
        boolean trackStock = Boolean.TRUE.equals(request.trackStock());
        if (combo && !sellable) {
            errors.add(new ErrorDetail("sellable", "Combos são sempre vendáveis.", "Combo"));
        }
        if (combo && trackStock) {
            errors.add(new ErrorDetail("trackStock",
                    "Combos não controlam estoque próprio; o estoque é dos componentes.", "Combo"));
        }
        if (request.minStock() != null && !trackStock) {
            errors.add(new ErrorDetail("minStock", "Estoque mínimo exige controle de estoque.", "TrackStock"));
        }
        List<UUID> addonGroupIds = distinct(request.addonGroupIds());
        if (!sellable && !addonGroupIds.isEmpty()) {
            errors.add(new ErrorDetail("addonGroupIds", "Insumos não podem ter adicionais.", "NotSellable"));
        }

        ProductDetails details = new ProductDetails(category.getId(), name, Normalizers.text(request.description()),
                request.unit(), sellable, trackStock, request.minStock(), Boolean.TRUE.equals(request.ageRestricted()),
                Boolean.TRUE.equals(request.sendToKitchen()), digits(request.ncm()), digits(request.cest()),
                digits(request.cfop()), CatalogValues.stationCode(request.kitchenStationCode()),
                Boolean.TRUE.equals(request.serviceFeeExempt()));

        List<VariantPlan> variants = planVariants(tenantId, request, combo, existing, errors);
        List<ProductVariant> removed = removedVariants(existing, request);
        checkRemovals(tenantId, removed, errors);
        LinkedHashMap<UUID, BigDecimal> comboItems = planComboItems(tenantId, request, combo, productId, errors);
        planAddonGroups(addonGroupIds, existing, errors);

        if (!errors.isEmpty()) {
            throw invalid(errors);
        }
        return new Plan(details, normalizeTags(request.tags()), variants, removed, comboItems, addonGroupIds);
    }

    private List<VariantPlan> planVariants(UUID tenantId, ProductRequest request, boolean combo, Product existing,
                                           List<ErrorDetail> errors) {
        List<ProductRequest.Variant> requested = request.variants();
        UUID productId = existing == null ? null : existing.getId();
        if (combo && requested.size() != 1) {
            errors.add(new ErrorDetail("variants", "Combos têm uma única variação.", "Combo"));
        }
        boolean multiple = requested.size() > 1;
        Set<String> names = new HashSet<>();
        Set<String> codes = new HashSet<>();
        Set<String> barcodes = new HashSet<>();
        Set<UUID> ids = new HashSet<>();
        List<VariantPlan> plans = new ArrayList<>();
        boolean anyActive = false;

        for (int i = 0; i < requested.size(); i++) {
            ProductRequest.Variant variant = requested.get(i);
            String path = "variants[" + i + "]";
            ProductVariant current = null;
            if (variant.id() != null) {
                current = existing == null ? null : existing.findVariant(variant.id()).orElse(null);
                if (current == null || !ids.add(variant.id())) {
                    errors.add(new ErrorDetail(path + ".id", "Variação não pertence a este produto.", "NotFound"));
                }
            }
            String variantName = Normalizers.text(variant.name());
            if (multiple && variantName == null) {
                errors.add(new ErrorDetail(path + ".name", "Informe o nome de cada variação.", "NotBlank"));
            }
            if (variantName != null && !names.add(variantName.toLowerCase(Locale.ROOT))) {
                errors.add(new ErrorDetail(path + ".name", "Variação repetida.", "Unique"));
            }
            String code = Normalizers.text(variant.code());
            if (code != null) {
                if (!codes.add(code.toLowerCase(Locale.ROOT))) {
                    errors.add(new ErrorDetail(path + ".code", "Código repetido.", "Unique"));
                } else if (variantRepository.codeInUseByOtherProduct(tenantId, code, productId)) {
                    errors.add(new ErrorDetail(path + ".code", "Código já usado em outro produto.", "Unique"));
                }
            }
            List<String> variantBarcodes = new ArrayList<>();
            List<String> rawBarcodes = variant.barcodes() == null ? List.of() : variant.barcodes();
            for (int b = 0; b < rawBarcodes.size(); b++) {
                String barcode = Gtin.normalize(rawBarcodes.get(b));
                String barcodePath = path + ".barcodes[" + b + "]";
                if (!Gtin.isValid(barcode)) {
                    errors.add(new ErrorDetail(barcodePath, "Código de barras inválido (EAN-8, EAN-13, UPC-A ou GTIN-14).",
                            "Gtin"));
                } else if (!barcodes.add(barcode)) {
                    errors.add(new ErrorDetail(barcodePath, "Código de barras repetido.", "Unique"));
                } else {
                    variantBarcodes.add(barcode);
                }
            }
            boolean active = !Boolean.FALSE.equals(variant.active());
            anyActive |= active;
            LinkedHashMap<UUID, RecipeLine> recipe = planRecipe(tenantId, variant, combo, productId, current, path, errors);
            if ((variant.purchaseUnit() == null) != (variant.purchaseFactor() == null)) {
                errors.add(new ErrorDetail(path + ".purchaseFactor",
                        "Informe a unidade de compra e quantas unidades vêm nela.", "Packaging"));
            }
            plans.add(new VariantPlan(current, variantName, code, variant.salePrice(), variant.costPrice(), active,
                    variantBarcodes, recipe, variant.purchaseUnit(), variant.purchaseFactor()));
        }
        if (!anyActive) {
            errors.add(new ErrorDetail("variants", "Mantenha ao menos uma variação ativa.", "Active"));
        }
        if (!barcodes.isEmpty()) {
            for (String used : variantRepository.barcodesInUseByOtherProducts(tenantId, barcodes, productId)) {
                errors.add(new ErrorDetail("variants", "Código de barras " + used + " já usado em outro produto.",
                        "Unique"));
            }
        }
        return plans;
    }

    private LinkedHashMap<UUID, RecipeLine> planRecipe(UUID tenantId, ProductRequest.Variant variant, boolean combo,
                                                       UUID productId, ProductVariant current, String path,
                                                       List<ErrorDetail> errors) {
        LinkedHashMap<UUID, RecipeLine> recipe = new LinkedHashMap<>();
        List<ProductRequest.RecipeItem> items = variant.recipe() == null ? List.of() : variant.recipe();
        if (items.isEmpty()) {
            return recipe;
        }
        if (combo) {
            errors.add(new ErrorDetail(path + ".recipe", "Combos não têm ficha técnica; use os componentes.", "Combo"));
            return recipe;
        }
        Map<UUID, VariantRef> refs = refs(tenantId, items.stream().map(ProductRequest.RecipeItem::ingredientVariantId).toList());
        Set<UUID> nested = refs.isEmpty() ? Set.of() : new HashSet<>(variantRepository.withRecipe(tenantId, refs.keySet()));
        for (int r = 0; r < items.size(); r++) {
            ProductRequest.RecipeItem item = items.get(r);
            String itemPath = path + ".recipe[" + r + "].ingredientVariantId";
            VariantRef ref = refs.get(item.ingredientVariantId());
            if (ref == null) {
                errors.add(new ErrorDetail(itemPath, "Ingrediente não encontrado.", "NotFound"));
            } else if (ref.productId().equals(productId)) {
                errors.add(new ErrorDetail(itemPath, "O produto não pode ser ingrediente de si mesmo.", "Self"));
            } else if (ref.productType() != ProductType.STANDARD) {
                errors.add(new ErrorDetail(itemPath, "Combos não podem ser ingredientes.", "Combo"));
            } else if (nested.contains(ref.variantId())) {
                errors.add(new ErrorDetail(itemPath, "O ingrediente " + ref.displayName()
                        + " tem ficha técnica própria; receitas aninhadas não são permitidas.", "Nested"));
            } else if (!ref.usable() && !alreadyInRecipe(current, ref.variantId())) {
                errors.add(new ErrorDetail(itemPath, "O ingrediente " + ref.displayName() + " está inativo.", "Inactive"));
            } else if (recipe.containsKey(ref.variantId())) {
                errors.add(new ErrorDetail(itemPath, "Ingrediente repetido.", "Unique"));
            } else {
                RecipeLine line = recipeLine(item, ref.unit());
                if (line == null) {
                    errors.add(new ErrorDetail(path + ".recipe[" + r + "].unit", "Não é possível converter "
                            + item.unit() + " para " + ref.unit() + " (unidade de " + ref.displayName() + ").",
                            "Unit"));
                } else if (line.quantity().signum() <= 0) {
                    errors.add(new ErrorDetail(path + ".recipe[" + r + "].quantity",
                            "Quantidade pequena demais depois da conversão.", "Unit"));
                } else {
                    recipe.put(ref.variantId(), line);
                }
            }
        }
        if (current != null && !recipe.isEmpty()) {
            List<String> users = variantRepository.productsUsingAsIngredient(tenantId, List.of(current.getId()), productId);
            if (!users.isEmpty()) {
                errors.add(new ErrorDetail(path + ".recipe", "Esta variação é ingrediente de " + String.join(", ", users)
                        + "; ela não pode ter ficha técnica (receitas aninhadas).", "Nested"));
            }
        }
        return recipe;
    }

    private LinkedHashMap<UUID, BigDecimal> planComboItems(UUID tenantId, ProductRequest request, boolean combo,
                                                           UUID productId, List<ErrorDetail> errors) {
        LinkedHashMap<UUID, BigDecimal> items = new LinkedHashMap<>();
        List<ProductRequest.ComboItem> requested = request.comboItems() == null ? List.of() : request.comboItems();
        if (!combo) {
            if (!requested.isEmpty()) {
                errors.add(new ErrorDetail("comboItems", "Somente combos têm componentes.", "Combo"));
            }
            return items;
        }
        if (requested.isEmpty()) {
            errors.add(new ErrorDetail("comboItems", "Informe os produtos que compõem o combo.", "NotEmpty"));
            return items;
        }
        Map<UUID, VariantRef> refs = refs(tenantId, requested.stream().map(ProductRequest.ComboItem::variantId).toList());
        for (int i = 0; i < requested.size(); i++) {
            ProductRequest.ComboItem item = requested.get(i);
            String path = "comboItems[" + i + "].variantId";
            VariantRef ref = refs.get(item.variantId());
            if (ref == null) {
                errors.add(new ErrorDetail(path, "Produto não encontrado.", "NotFound"));
            } else if (ref.productId().equals(productId) || ref.productType() != ProductType.STANDARD) {
                errors.add(new ErrorDetail(path, "Combos não podem conter outros combos.", "Combo"));
            } else if (!ref.usable()) {
                errors.add(new ErrorDetail(path, "O produto " + ref.displayName() + " está inativo.", "Inactive"));
            } else if (items.putIfAbsent(ref.variantId(), item.quantity()) != null) {
                errors.add(new ErrorDetail(path, "Produto repetido no combo.", "Unique"));
            }
        }
        return items;
    }

    private void planAddonGroups(List<UUID> ids, Product existing, List<ErrorDetail> errors) {
        Map<UUID, AddonGroup> groups = addonGroupService.requireAll(ids, "addonGroupIds");
        Set<UUID> current = existing == null ? Set.of() : Set.copyOf(existing.addonGroupIds());
        for (UUID id : ids) {
            AddonGroup group = groups.get(id);
            if (!group.isActive() && !current.contains(id)) {
                errors.add(new ErrorDetail("addonGroupIds", "O grupo " + group.getName() + " está inativo.", "Inactive"));
            }
        }
    }

    private static List<ProductVariant> removedVariants(Product existing, ProductRequest request) {
        if (existing == null) {
            return List.of();
        }
        Set<UUID> kept = request.variants().stream().map(ProductRequest.Variant::id).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        return existing.getVariants().stream().filter(v -> !kept.contains(v.getId())).toList();
    }

    private void checkRemovals(UUID tenantId, List<ProductVariant> removed, List<ErrorDetail> errors) {
        if (removed.isEmpty()) {
            return;
        }
        List<UUID> ids = removed.stream().map(ProductVariant::getId).toList();
        Set<String> users = new LinkedHashSet<>();
        users.addAll(variantRepository.productsUsingAsIngredient(tenantId, ids, null));
        users.addAll(variantRepository.combosUsing(tenantId, ids));
        List<String> rules = variantRepository.priceRulesTargeting(tenantId, ids);
        if (!users.isEmpty()) {
            errors.add(new ErrorDetail("variants", "Variação removida é usada em: " + String.join(", ", users)
                    + ". Desative-a em vez de removê-la.", "InUse"));
        }
        if (!rules.isEmpty()) {
            errors.add(new ErrorDetail("variants", "Variação removida é alvo das promoções: " + String.join(", ", rules)
                    + ".", "InUse"));
        }
    }

    // ---- Aplicação ------------------------------------------------------------------------------

    /**
     * Etapa 1: remove as variações excluídas e libera nomes, códigos e códigos de barras que mudam de
     * variação, para que a etapa 2 não viole os índices únicos (o Hibernate executa inclusões antes de
     * atualizações e exclusões).
     */
    private void release(Product product, Plan plan) {
        boolean changed = false;
        for (VariantPlan variant : plan.variants()) {
            ProductVariant current = variant.existing();
            if (current == null) {
                continue;
            }
            boolean nameChanged = !Objects.equals(lower(current.getName()), lower(variant.name()));
            boolean codeChanged = !Objects.equals(lower(current.getCode()), lower(variant.code()));
            if (nameChanged || codeChanged) {
                current.releaseIdentifiers(nameChanged, codeChanged);
                changed = true;
            }
            Set<String> keep = new HashSet<>(variant.barcodes());
            if (!keep.containsAll(current.barcodeValues())) {
                current.replaceBarcodes(current.barcodeValues().stream().filter(keep::contains).toList());
                changed = true;
            }
        }
        for (ProductVariant removed : plan.removed()) {
            removed.clearChildren();
            changed = true;
        }
        if (changed) {
            repository.saveAndFlush(product);
        }
        if (!plan.removed().isEmpty()) {
            plan.removed().forEach(product::removeVariant);
            repository.saveAndFlush(product);
        }
    }

    /** Etapa 2: grava o estado final do agregado. */
    private static void apply(Product product, Plan plan) {
        product.replaceTags(plan.tags());
        int order = 0;
        for (VariantPlan plannedVariant : plan.variants()) {
            ProductVariant variant = plannedVariant.existing() == null ? product.addVariant() : plannedVariant.existing();
            variant.update(plannedVariant.name(), plannedVariant.code(), plannedVariant.salePrice(),
                    plannedVariant.costPrice(), plannedVariant.active(), order++);
            variant.replaceBarcodes(plannedVariant.barcodes());
            variant.replaceRecipe(plannedVariant.recipe());
            variant.configurePurchase(plannedVariant.purchaseUnit(), plannedVariant.purchaseFactor());
        }
        product.getVariants().sort((a, b) -> Integer.compare(a.getSortOrder(), b.getSortOrder()));
        product.replaceComboItems(plan.comboItems());
        product.replaceAddonGroups(plan.addonGroupIds());
    }

    // ---- Auxiliares -----------------------------------------------------------------------------

    private Map<UUID, VariantRef> refs(UUID tenantId, List<UUID> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        return variantRepository.findRefs(tenantId, new HashSet<>(ids)).stream()
                .collect(Collectors.toMap(VariantRef::variantId, Function.identity()));
    }

    /** Converte a quantidade digitada para a unidade do insumo (D-126); nulo quando não há conversão. */
    static RecipeLine recipeLine(ProductRequest.RecipeItem item, MeasureUnit ingredientUnit) {
        if (item.unit() == null || item.unit() == ingredientUnit || ingredientUnit == null) {
            return RecipeLine.of(item.quantity());
        }
        return UnitConversion.convert(item.quantity(), item.unit(), ingredientUnit)
                .map(converted -> new RecipeLine(converted, item.unit(), item.quantity()))
                .orElse(null);
    }

    private static boolean alreadyInRecipe(ProductVariant current, UUID ingredientId) {
        return current != null && current.getRecipe().stream()
                .anyMatch(item -> item.getIngredientVariantId().equals(ingredientId));
    }

    static List<String> normalizeTags(List<String> tags) {
        if (tags == null) {
            return List.of();
        }
        return tags.stream().map(Normalizers::text).filter(Objects::nonNull)
                .map(tag -> tag.toLowerCase(Locale.ROOT).replaceAll("\\s+", " "))
                .distinct().toList();
    }

    private static List<UUID> distinct(List<UUID> ids) {
        return ids == null ? List.of() : ids.stream().filter(Objects::nonNull).distinct().toList();
    }

    private static String digits(String value) {
        String text = Normalizers.text(value);
        return text == null ? null : text.replaceAll("[^0-9]", "");
    }

    private static String lower(String value) {
        return value == null ? null : value.toLowerCase(Locale.ROOT);
    }

    private static ApiException invalid(List<ErrorDetail> errors) {
        return new ApiException(ErrorCode.VALIDATION_ERROR, INVALID, errors);
    }
}
