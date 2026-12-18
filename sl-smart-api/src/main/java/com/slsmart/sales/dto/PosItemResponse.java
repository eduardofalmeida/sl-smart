package com.slsmart.sales.dto;

import com.slsmart.catalog.dto.AddonGroupResponse;
import com.slsmart.catalog.dto.StoreItem;
import java.util.List;

/**
 * Item do PDV com grupos de adicionais e os ingredientes da ficha técnica, usados como atalhos de
 * observação ("Sem cebola"). Retirar ingrediente não muda a baixa de estoque (D-126).
 */
public record PosItemResponse(StoreItem item, List<AddonGroupResponse> addonGroups, List<String> ingredients) {
}
