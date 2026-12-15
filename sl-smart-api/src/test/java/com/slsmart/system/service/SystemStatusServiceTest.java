package com.slsmart.system.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.slsmart.system.dto.SystemStatusResponse;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Properties;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.info.BuildProperties;

class SystemStatusServiceTest {

    private static final Instant NOW = Instant.parse("2026-10-30T19:00:00Z");
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);

    @Test
    void reportsBuildVersionAndServerTime() {
        Properties props = new Properties();
        props.setProperty("version", "1.2.3");
        SystemStatusService service = new SystemStatusService(clock, provider(new BuildProperties(props)));

        SystemStatusResponse status = service.currentStatus();

        assertThat(status.application()).isEqualTo("SL Smart API");
        assertThat(status.version()).isEqualTo("1.2.3");
        assertThat(status.serverTime()).isEqualTo(NOW);
    }

    @Test
    void fallsBackToDevVersionWithoutBuildInfo() {
        SystemStatusService service = new SystemStatusService(clock, provider(null));

        assertThat(service.currentStatus().version()).isEqualTo("dev");
    }

    @SuppressWarnings("unchecked")
    private static ObjectProvider<BuildProperties> provider(BuildProperties value) {
        ObjectProvider<BuildProperties> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(value);
        return provider;
    }
}
