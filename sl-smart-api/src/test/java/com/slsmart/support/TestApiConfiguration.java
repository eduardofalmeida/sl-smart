package com.slsmart.support;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Lazy;

@TestConfiguration(proxyBeanMethods = false)
public class TestApiConfiguration {

    @Bean
    @Lazy
    TestApi testApi(TestRestTemplate rest, ObjectMapper objectMapper) {
        return new TestApi(rest, objectMapper);
    }
}
