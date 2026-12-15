package com.slsmart.tenant.mapper;

import com.slsmart.shared.dto.AddressMapper;
import com.slsmart.shared.mapper.SlSmartMapperConfig;
import com.slsmart.tenant.domain.Store;
import com.slsmart.tenant.domain.Tenant;
import com.slsmart.tenant.dto.CompanyResponse;
import com.slsmart.tenant.dto.StoreResponse;
import com.slsmart.tenant.dto.StoreSummary;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(config = SlSmartMapperConfig.class, uses = AddressMapper.class)
public interface TenantMapper {

    CompanyResponse toCompanyResponse(Tenant tenant);

    @Mapping(target = "logoUrl", ignore = true)
    @Mapping(target = "logoThumbnailUrl", ignore = true)
    StoreResponse toStoreResponse(Store store);

    @Mapping(target = "logoUrl", ignore = true)
    StoreSummary toStoreSummary(Store store);
}
