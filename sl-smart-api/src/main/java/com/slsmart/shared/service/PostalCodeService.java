package com.slsmart.shared.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.slsmart.shared.exception.ApiException;
import com.slsmart.shared.exception.ErrorCode;
import com.slsmart.shared.postal.PostalAddress;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

@Service
public class PostalCodeService {

    private final RestClient viaCep;

    public PostalCodeService(@Qualifier("viaCepClient") RestClient viaCep) {
        this.viaCep = viaCep;
    }

    public PostalAddress lookup(String raw) {
        String digits = raw == null ? "" : raw.replaceAll("\\D", "");
        if (digits.length() != 8) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "Informe um CEP com 8 dígitos.");
        }
        JsonNode body;
        try {
            body = viaCep.get().uri("/ws/{cep}/json/", digits).retrieve().body(JsonNode.class);
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 400) {
                throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "CEP não encontrado.");
            }
            throw unavailable();
        } catch (RestClientException ex) {
            throw unavailable();
        }
        if (body == null || erro(body)) {
            throw new ApiException(ErrorCode.RESOURCE_NOT_FOUND, "CEP não encontrado.");
        }
        return new PostalAddress(
                digits.substring(0, 5) + "-" + digits.substring(5),
                text(body, "logradouro"),
                text(body, "complemento"),
                text(body, "bairro"),
                text(body, "localidade"),
                text(body, "uf"));
    }

    private static boolean erro(JsonNode body) {
        JsonNode flag = body.get("erro");
        if (flag == null || flag.isNull()) {
            return false;
        }
        return flag.asBoolean(false) || "true".equalsIgnoreCase(flag.asText());
    }

    private static String text(JsonNode body, String field) {
        JsonNode value = body.get(field);
        if (value == null || value.isNull()) {
            return "";
        }
        return value.asText("").trim();
    }

    private static ApiException unavailable() {
        return new ApiException(ErrorCode.SERVICE_UNAVAILABLE, "Não foi possível consultar o CEP agora.");
    }
}
