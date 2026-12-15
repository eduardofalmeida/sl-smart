package com.slsmart.shared.web;

import com.slsmart.shared.postal.PostalAddress;
import com.slsmart.shared.service.PostalCodeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/public/cep")
@Tag(name = "CEP", description = "Consulta pública de endereço pelo CEP")
public class PostalCodeController {

    private final PostalCodeService postalCodes;

    public PostalCodeController(PostalCodeService postalCodes) {
        this.postalCodes = postalCodes;
    }

    @GetMapping("/{cep}")
    @Operation(summary = "Endereço correspondente ao CEP")
    public PostalAddress lookup(@PathVariable String cep) {
        return postalCodes.lookup(cep);
    }
}
