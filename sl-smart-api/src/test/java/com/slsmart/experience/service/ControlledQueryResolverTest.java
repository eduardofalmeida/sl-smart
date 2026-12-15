package com.slsmart.experience.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.slsmart.shared.exception.BusinessRuleException;
import org.junit.jupiter.api.Test;

class ControlledQueryResolverTest {

    private final ControlledQueryResolver resolver = new ControlledQueryResolver();

    @Test
    void prefersKeyAndMapsPrompt() {
        assertThat(resolver.resolve("dre", "qualquer")).isEqualTo("DRE");
        assertThat(resolver.resolve(null, "estoque baixo na loja")).isEqualTo("LOW_STOCK");
        assertThat(resolver.resolve(null, "curva abc de margem")).isEqualTo("MARGIN_ABC");
        assertThatThrownBy(() -> resolver.resolve(null, "quero hackear o banco"))
                .isInstanceOf(BusinessRuleException.class);
    }
}
