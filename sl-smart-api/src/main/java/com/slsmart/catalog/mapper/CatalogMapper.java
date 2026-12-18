package com.slsmart.catalog.mapper;

import com.slsmart.catalog.domain.Addon;
import com.slsmart.catalog.domain.AddonGroup;
import com.slsmart.catalog.domain.Category;
import com.slsmart.catalog.dto.AddonGroupResponse;
import com.slsmart.catalog.dto.CategoryResponse;
import com.slsmart.catalog.dto.VariantOption;
import com.slsmart.catalog.repository.VariantRef;
import com.slsmart.shared.mapper.SlSmartMapperConfig;
import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(config = SlSmartMapperConfig.class)
public interface CatalogMapper {

    default CategoryResponse toCategoryResponse(Category category, long productCount) {
        if (category == null) {
            return null;
        }
        return new CategoryResponse(
                category.getId(),
                category.getParentId(),
                category.getName(),
                category.getDescription(),
                category.getSortOrder(),
                category.isActive(),
                category.getKitchenStationCode(),
                category.isServiceFeeExempt(),
                productCount,
                category.getCreatedAt(),
                category.getUpdatedAt(),
                category.getVersion());
    }

    default AddonGroupResponse toAddonGroupResponse(AddonGroup group, long productCount) {
        if (group == null) {
            return null;
        }
        List<AddonGroupResponse.Option> options = group.getOptions() == null
                ? List.of()
                : group.getOptions().stream().map(this::toAddonOption).toList();
        return new AddonGroupResponse(
                group.getId(),
                group.getName(),
                group.getDescription(),
                group.getMinSelect(),
                group.getMaxSelect(),
                group.isActive(),
                options,
                productCount,
                group.getCreatedAt(),
                group.getUpdatedAt(),
                group.getVersion());
    }

    default AddonGroupResponse.Option toAddonOption(Addon addon) {
        if (addon == null) {
            return null;
        }
        return new AddonGroupResponse.Option(addon.getId(), addon.getName(), addon.getPrice(), addon.isActive(),
                addon.getIngredientVariantId(), addon.getIngredientQuantity(), null);
    }

    @Mapping(target = "displayName", expression = "java(ref.displayName())")
    @Mapping(target = "active", expression = "java(ref.usable())")
    VariantOption toVariantOption(VariantRef ref);
}
