package com.slsmart.catalog.repository;

import com.slsmart.catalog.domain.Product;
import com.slsmart.catalog.domain.ProductType;
import com.slsmart.catalog.domain.ProductVariant;
import com.slsmart.shared.validation.Normalizers;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.data.jpa.domain.Specification;

/** Filtros de produtos (listagem do catálogo e preços por loja). */
public final class ProductSpecifications {

    private ProductSpecifications() {
    }

    /**
     * @param categoryIds categorias aceitas (já expandidas com subcategorias) ou nulo para todas
     * @param search      trecho do nome do produto/variação, do código interno ou código de barras exato
     */
    public record Criteria(UUID tenantId, String search, Collection<UUID> categoryIds, ProductType type,
                           Boolean sellable, Boolean active, String tag) {
    }

    public static Specification<Product> matching(Criteria criteria) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("tenantId"), criteria.tenantId()));
            if (criteria.categoryIds() != null) {
                predicates.add(root.get("categoryId").in(criteria.categoryIds()));
            }
            if (criteria.type() != null) {
                predicates.add(cb.equal(root.get("type"), criteria.type()));
            }
            if (criteria.sellable() != null) {
                predicates.add(cb.equal(root.get("sellable"), criteria.sellable()));
            }
            if (criteria.active() != null) {
                predicates.add(cb.equal(root.get("active"), criteria.active()));
            }
            String tag = Normalizers.text(criteria.tag());
            if (tag != null) {
                Join<Object, Object> tags = root.join("tags");
                predicates.add(cb.equal(tags.get("tag"), tag.toLowerCase(Locale.ROOT)));
            }
            String pattern = likePattern(criteria.search());
            if (pattern != null) {
                Subquery<UUID> byVariant = query.subquery(UUID.class);
                Root<ProductVariant> variant = byVariant.from(ProductVariant.class);
                Join<Object, Object> barcodes = variant.join("barcodes", JoinType.LEFT);
                byVariant.select(variant.get("product").get("id")).where(
                        cb.equal(variant.get("tenantId"), criteria.tenantId()),
                        cb.or(cb.like(cb.lower(variant.get("code")), pattern),
                                cb.like(cb.lower(variant.get("name")), pattern),
                                cb.equal(barcodes.get("code"), criteria.search().trim())));
                predicates.add(cb.or(cb.like(cb.lower(root.get("name")), pattern), root.get("id").in(byVariant)));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    /** Padrão {@code LIKE} sem diferenciar maiúsculas, com curingas do usuário escapados. */
    public static String likePattern(String search) {
        String text = Normalizers.text(search);
        if (text == null) {
            return null;
        }
        String escaped = text.toLowerCase(Locale.ROOT).replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return "%" + escaped + "%";
    }
}
