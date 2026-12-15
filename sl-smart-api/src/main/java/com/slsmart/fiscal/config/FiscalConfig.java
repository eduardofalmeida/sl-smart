package com.slsmart.fiscal.config;

import com.slsmart.fiscal.provider.FiscalProvider;
import com.slsmart.fiscal.provider.MockFiscalProvider;
import com.slsmart.fiscal.provider.NoneFiscalProvider;
import com.slsmart.fiscal.provider.PreparedFiscalProvider;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class FiscalConfig {

    @Bean
    FiscalProvider fiscalProvider(FiscalProperties properties, Clock clock) {
        return switch (properties.provider().toLowerCase()) {
            case "mock" -> new MockFiscalProvider(clock);
            case "nfce" -> new PreparedFiscalProvider("nfce");
            case "sat" -> new PreparedFiscalProvider("sat");
            case "nfe" -> new PreparedFiscalProvider("nfe");
            default -> new NoneFiscalProvider();
        };
    }
}
