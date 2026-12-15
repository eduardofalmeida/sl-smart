package com.slsmart.sales.dto;

import com.slsmart.catalog.dto.AddonGroupResponse;
import com.slsmart.catalog.dto.StoreItem;
import java.util.List;

public record PosItemResponse(StoreItem item, List<AddonGroupResponse> addonGroups) {
}
