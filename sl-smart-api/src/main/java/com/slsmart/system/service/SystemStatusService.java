package com.slsmart.system.service;

import com.slsmart.system.dto.SystemStatusResponse;
import java.time.Clock;
import java.time.Instant;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.info.BuildProperties;
import org.springframework.stereotype.Service;

@Service
public class SystemStatusService {

    static final String APPLICATION_NAME = "SL Smart API";
    static final String UNKNOWN_VERSION = "dev";

    private final Clock clock;
    private final String version;

    public SystemStatusService(Clock clock, ObjectProvider<BuildProperties> buildProperties) {
        this.clock = clock;
        BuildProperties build = buildProperties.getIfAvailable();
        this.version = build != null && build.getVersion() != null ? build.getVersion() : UNKNOWN_VERSION;
    }

    public SystemStatusResponse currentStatus() {
        return new SystemStatusResponse(APPLICATION_NAME, version, Instant.now(clock));
    }
}
