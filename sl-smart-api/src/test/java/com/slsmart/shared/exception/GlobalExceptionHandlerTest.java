package com.slsmart.shared.exception;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.slsmart.shared.config.ClockConfig;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Valid;
import jakarta.validation.Validator;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@WebMvcTest(controllers = GlobalExceptionHandlerTest.ProbeController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import({GlobalExceptionHandler.class, ProblemDetailFactory.class, ClockConfig.class,
        GlobalExceptionHandlerTest.ProbeController.class})
class GlobalExceptionHandlerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void beanValidationErrorsListEveryInvalidField() throws Exception {
        mockMvc.perform(post("/probe/body").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"\",\"quantity\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.type").value("urn:slsmart:problem:validation-error"))
                .andExpect(jsonPath("$.title").value("Dados inválidos"))
                .andExpect(jsonPath("$.path").value("/probe/body"))
                .andExpect(jsonPath("$.instance").value("/probe/body"))
                .andExpect(jsonPath("$.timestamp").exists())
                .andExpect(jsonPath("$.details", hasSize(2)))
                .andExpect(jsonPath("$.details[?(@.field == 'name')].code").value("NotBlank"))
                .andExpect(jsonPath("$.details[?(@.field == 'quantity')].code").value("Positive"));
    }

    @Test
    void malformedJsonIsReportedWithoutParserInternals() throws Exception {
        mockMvc.perform(post("/probe/body").contentType(MediaType.APPLICATION_JSON).content("{invalido"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"))
                .andExpect(jsonPath("$.detail", not(containsString("Jackson"))));
    }

    @Test
    void methodParameterValidationIsReported() throws Exception {
        mockMvc.perform(get("/probe/param").param("page", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.details[0].field").value("page"));
    }

    @Test
    void constraintViolationsFromServicesReportLeafFieldNames() throws Exception {
        mockMvc.perform(get("/probe/service-validation"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.details", hasSize(2)))
                .andExpect(jsonPath("$.details[?(@.field == 'name')].code").value("NotBlank"));
    }

    @Test
    void typeMismatchIsReportedAsValidationError() throws Exception {
        mockMvc.perform(get("/probe/items/nao-e-numero"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.details[0].field").value("id"));
    }

    @Test
    void resourceNotFoundMapsTo404() throws Exception {
        mockMvc.perform(get("/probe/not-found"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"))
                .andExpect(jsonPath("$.detail").value("Produto não encontrado(a)."));
    }

    @Test
    void businessRuleViolationMapsTo422WithDetails() throws Exception {
        mockMvc.perform(get("/probe/business"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("BUSINESS_RULE_VIOLATION"))
                .andExpect(jsonPath("$.detail").value("Caixa fechado."))
                .andExpect(jsonPath("$.details[0].code").value("CASH_SESSION_CLOSED"));
    }

    @Test
    void dataIntegrityViolationMapsTo409WithoutSqlDetails() throws Exception {
        mockMvc.perform(get("/probe/integrity"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"))
                .andExpect(jsonPath("$.detail", not(containsString("duplicate key"))));
    }

    @Test
    void optimisticLockingMapsTo409ConcurrentModification() throws Exception {
        mockMvc.perform(get("/probe/optimistic"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONCURRENT_MODIFICATION"));
    }

    @Test
    void accessDeniedMapsTo403() throws Exception {
        mockMvc.perform(get("/probe/forbidden"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void unexpectedErrorsHideInternalMessage() throws Exception {
        mockMvc.perform(get("/probe/boom"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.detail", not(containsString("senha-do-banco"))));
    }

    @Test
    void unsupportedMethodMapsTo405() throws Exception {
        mockMvc.perform(put("/probe/boom"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"));
    }

    @Test
    void unsupportedMediaTypeMapsTo415() throws Exception {
        mockMvc.perform(post("/probe/body").contentType(MediaType.TEXT_PLAIN).content("texto"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_MEDIA_TYPE"));
    }

    record ProbeRequest(@NotBlank String name, @Positive int quantity) {
    }

    @RestController
    @RequestMapping("/probe")
    static class ProbeController {

        private final Validator validator;

        ProbeController(Validator validator) {
            this.validator = validator;
        }

        @GetMapping("/service-validation")
        String serviceValidation() {
            Set<ConstraintViolation<ProbeRequest>> violations = validator.validate(new ProbeRequest(" ", -1));
            throw new ConstraintViolationException(violations);
        }

        @PostMapping("/body")
        String body(@Valid @RequestBody ProbeRequest request) {
            return request.name();
        }

        @GetMapping("/param")
        String param(@RequestParam @Min(0) int page) {
            return String.valueOf(page);
        }

        @GetMapping("/items/{id}")
        String item(@PathVariable long id) {
            return String.valueOf(id);
        }

        @GetMapping("/not-found")
        String notFound() {
            throw new ResourceNotFoundException("Produto");
        }

        @GetMapping("/business")
        String business() {
            throw new BusinessRuleException("Caixa fechado.",
                    List.of(new ErrorDetail(null, "Abra o caixa antes de vender.", "CASH_SESSION_CLOSED")));
        }

        @GetMapping("/integrity")
        String integrity() {
            throw new DataIntegrityViolationException("ERROR: duplicate key value violates unique constraint");
        }

        @GetMapping("/optimistic")
        String optimistic() {
            throw new OptimisticLockingFailureException("versão divergente");
        }

        @GetMapping("/forbidden")
        String forbidden() {
            throw new AccessDeniedException("negado");
        }

        @GetMapping("/boom")
        String boom() {
            throw new IllegalStateException("falha ao conectar com senha-do-banco");
        }
    }
}
