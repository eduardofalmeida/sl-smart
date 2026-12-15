package com.slsmart.fiscal.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "slsmart.fiscal")
public record FiscalProperties(
        @DefaultValue("none") String provider,
        @DefaultValue("") String certificatePath) {
}
