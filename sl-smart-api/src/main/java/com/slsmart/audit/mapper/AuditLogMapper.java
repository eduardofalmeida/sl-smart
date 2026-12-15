package com.slsmart.audit.mapper;

import com.slsmart.audit.domain.AuditLog;
import com.slsmart.audit.dto.AuditLogResponse;
import com.slsmart.shared.mapper.SlSmartMapperConfig;
import org.mapstruct.Mapper;

@Mapper(config = SlSmartMapperConfig.class)
public interface AuditLogMapper {

    AuditLogResponse toResponse(AuditLog log);
}
