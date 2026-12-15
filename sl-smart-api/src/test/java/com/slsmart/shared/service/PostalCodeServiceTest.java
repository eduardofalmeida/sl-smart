package com.slsmart.shared.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withBadRequest;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.slsmart.shared.exception.ApiException;
import com.slsmart.shared.exception.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class PostalCodeServiceTest {

    private MockRestServiceServer server;
    private PostalCodeService service;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://viacep.com.br");
        server = MockRestServiceServer.bindTo(builder).build();
        service = new PostalCodeService(builder.build());
    }

    @Test
    void preencheLogradouroBairroCidadeEUf() {
        server.expect(requestTo("https://viacep.com.br/ws/01310100/json/"))
                .andRespond(withSuccess("""
                        {"logradouro":"Avenida Paulista","complemento":"de 612 ao fim","bairro":"Bela Vista","localidade":"São Paulo","uf":"SP"}
                        """, MediaType.APPLICATION_JSON));

        var address = service.lookup("01310-100");

        assertThat(address.zipCode()).isEqualTo("01310-100");
        assertThat(address.street()).isEqualTo("Avenida Paulista");
        assertThat(address.complement()).isEqualTo("de 612 ao fim");
        assertThat(address.district()).isEqualTo("Bela Vista");
        assertThat(address.city()).isEqualTo("São Paulo");
        assertThat(address.state()).isEqualTo("SP");
    }

    @Test
    void cepInexistente() {
        server.expect(requestTo("https://viacep.com.br/ws/00000000/json/"))
                .andRespond(withSuccess("{\"erro\":\"true\"}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> service.lookup("00000000"))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.RESOURCE_NOT_FOUND);
    }

    @Test
    void cepRecusadoPeloServico() {
        server.expect(requestTo("https://viacep.com.br/ws/12345678/json/")).andRespond(withBadRequest());

        assertThatThrownBy(() -> service.lookup("12345678"))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.RESOURCE_NOT_FOUND);
    }

    @Test
    void servicoIndisponivel() {
        server.expect(requestTo("https://viacep.com.br/ws/01310100/json/")).andRespond(withServerError());

        assertThatThrownBy(() -> service.lookup("01310100"))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.SERVICE_UNAVAILABLE);
    }

    @Test
    void exigeOitoDigitos() {
        assertThatThrownBy(() -> service.lookup("123"))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION_ERROR);
    }
}
