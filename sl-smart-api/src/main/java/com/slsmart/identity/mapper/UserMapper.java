package com.slsmart.identity.mapper;

import com.slsmart.identity.domain.AppUser;
import com.slsmart.identity.dto.UserResponse;
import com.slsmart.shared.mapper.SlSmartMapperConfig;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.mapstruct.Context;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(config = SlSmartMapperConfig.class)
public interface UserMapper {

    @Mapping(target = "roles", expression = "java(sorted(user.roleCodes()))")
    @Mapping(target = "storeIds", expression = "java(sortedIds(user.storeIds()))")
    @Mapping(target = "permissionOverrides", expression = "java(user.overrides())")
    @Mapping(target = "effectivePermissions", expression = "java(sorted(effectivePermissions))")
    @Mapping(target = "mustChangePassword", source = "user.credentials.mustChangePassword")
    @Mapping(target = "locked", expression = "java(user.getCredentials().isLocked(now))")
    @Mapping(target = "lastLoginAt", source = "user.credentials.lastLoginAt")
    @Mapping(target = "hasOperationPin", expression = "java(user.hasOperationPin())")
    UserResponse toResponse(AppUser user, Collection<String> effectivePermissions, @Context Instant now);

    default List<String> sorted(Collection<String> values) {
        return values.stream().sorted().toList();
    }

    default List<UUID> sortedIds(Collection<UUID> values) {
        return values.stream().sorted().toList();
    }
}
