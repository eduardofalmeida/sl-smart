package com.slsmart.catalog.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.slsmart.catalog.domain.Category;
import com.slsmart.catalog.domain.MeasureUnit;
import com.slsmart.catalog.domain.Product;
import com.slsmart.catalog.domain.ProductDetails;
import com.slsmart.catalog.domain.ProductType;
import com.slsmart.catalog.domain.ProductVariant;
import com.slsmart.catalog.dto.CatalogImportResult;
import com.slsmart.catalog.dto.ProductRequest;
import com.slsmart.catalog.repository.ProductRepository;
import com.slsmart.shared.exception.ApiException;
import com.slsmart.shared.exception.ErrorCode;
import com.slsmart.shared.exception.ErrorDetail;
import com.slsmart.shared.tenant.TenantContext;
import com.slsmart.support.CatalogFixtures;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

@ExtendWith(MockitoExtension.class)
class CatalogImportServiceTest {

    private static final String HEADER = "categoria,subcategoria,nome,unidade,vendavel,controla_estoque,"
            + "estoque_minimo,maioridade,envia_cozinha,variacao,codigo,preco,custo,codigos_barras,ativo";

    @Mock
    private ProductRepository productRepository;
    @Mock
    private ProductWriter writer;
    @Mock
    private CategoryService categoryService;
    @Mock
    private ApplicationEventPublisher events;

    private CatalogImportService service;
    private final UUID tenantId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        service = new CatalogImportService(productRepository, writer, categoryService, events);
        TenantContext.enterTenant(tenantId);
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    @Test
    void rejectsRowErrorsWithoutPersisting() {
        String barcode = CatalogFixtures.ean13();
        String csv = HEADER + """

                , , ,KG,talvez,sim,abc,sim,nao,Lata,DUP,abc,xyz,123,talvez
                Bebidas,,Pilsen,UN,sim,nao,,nao,nao,Lata,DUP,9.90,,%s,sim
                Bebidas,,Pilsen,UN,sim,nao,,nao,nao,Lata,OUTRO,9.90,,%s,sim
                Destilados,,Pilsen,UN,sim,nao,,nao,nao,Garrafa,GIN,12.00,,,sim
                %s,,Longo,UN,sim,nao,,nao,nao,,X,1.00,,,sim
                Bebidas,%s,Outro,UN,sim,nao,,nao,nao,,Y,1.00,,,sim
                """.formatted(barcode, barcode, "C".repeat(81), "S".repeat(81));

        assertThatThrownBy(() -> service.importFile("produtos.csv", csv.getBytes(StandardCharsets.UTF_8)))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.VALIDATION_ERROR);
    }

    @Test
    void remapsWriterErrorsToSpreadsheetRows() {
        Category category = new Category(tenantId, null, "Bebidas", null, 0);
        when(categoryService.findOrCreate("Bebidas", null)).thenReturn(category);
        when(productRepository.findByTenantIdAndNameIgnoreCase(tenantId, "Pilsen")).thenReturn(Optional.empty());
        when(writer.create(any())).thenThrow(new ApiException(ErrorCode.VALIDATION_ERROR, "inválido",
                List.of(new ErrorDetail("variants[0].salePrice", "Preço inválido.", "Min"),
                        new ErrorDetail("variants[x].code", "Campo ilegível.", "Format"),
                        new ErrorDetail("variants[9].name", "Índice inexistente.", "Index"),
                        new ErrorDetail(null, "Sem campo.", "Generic"))));

        assertThatThrownBy(() -> service.importFile("produtos.csv", csv("Bebidas,,Pilsen,UN,sim,nao,,nao,nao,Lata,A,9.90,,,")))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException error = (ApiException) ex;
                    assertThat(error.getMessage()).contains("Nada foi gravado");
                    assertThat(error.getDetails()).extracting(ErrorDetail::field)
                            .anyMatch(field -> field.contains("linha"));
                });
    }

    @Test
    void remapsEmptyWriterDetailsAndRejectsComboUpdates() {
        Category category = new Category(tenantId, null, "Combos", null, 0);
        when(categoryService.findOrCreate("Combos", null)).thenReturn(category);
        when(categoryService.findOrCreate("Bebidas", null)).thenReturn(new Category(tenantId, null, "Bebidas", null, 0));

        Product combo = mock(Product.class);
        when(combo.getType()).thenReturn(ProductType.COMBO);
        when(productRepository.findByTenantIdAndNameIgnoreCase(tenantId, "Combo X")).thenReturn(Optional.of(combo));

        assertThatThrownBy(() -> service.importFile("produtos.csv", csv("Combos,,Combo X,UN,sim,nao,,nao,nao,,C,20.00,,,")))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getDetails().get(0).message())
                        .contains("Combos são editados somente pela tela"));

        Product standard = mock(Product.class);
        when(standard.getType()).thenReturn(ProductType.STANDARD);
        when(productRepository.findByTenantIdAndNameIgnoreCase(tenantId, "Pilsen")).thenReturn(Optional.of(standard));
        when(writer.update(eq(standard), any())).thenThrow(new ApiException(ErrorCode.BUSINESS_RULE_VIOLATION, "falha"));

        assertThatThrownBy(() -> service.importFile("produtos.csv", csv("Bebidas,,Pilsen,UN,sim,nao,,nao,nao,,P,9.90,,,")))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getDetails().get(0).field()).contains("nome"));
    }

    @Test
    void createsAndUpdatesMatchingVariantsByCodeOrNameAndKeepsTheRest() {
        Category category = new Category(tenantId, null, "Bebidas", null, 0);
        when(categoryService.findOrCreate("Bebidas", "Cervejas")).thenReturn(category);
        when(productRepository.findByTenantIdAndNameIgnoreCase(tenantId, "Pilsen")).thenReturn(Optional.empty());
        when(writer.create(any())).thenReturn(mock(Product.class));

        CatalogImportResult created = service.importFile("produtos.csv",
                csv("Bebidas,Cervejas,Pilsen,UN,sim,nao,,nao,nao,Lata,CERV-LATA,9.90,5.40,"
                        + CatalogFixtures.ean13() + ",sim"));
        assertThat(created.createdProducts()).isEqualTo(1);
        verify(writer).create(any());

        Product existing = new Product(tenantId, ProductType.STANDARD, details(category.getId(), "Pilsen"));
        ProductVariant lata = existing.addVariant();
        lata.update("Lata", "OLD-CODE", new BigDecimal("8.00"), null, true, 0);
        ProductVariant garrafa = existing.addVariant();
        garrafa.update("Garrafa", "GAR", new BigDecimal("12.00"), null, true, 1);
        when(productRepository.findByTenantIdAndNameIgnoreCase(tenantId, "Pilsen")).thenReturn(Optional.of(existing));
        ArgumentCaptor<ProductRequest> captor = ArgumentCaptor.forClass(ProductRequest.class);
        when(writer.update(eq(existing), captor.capture())).thenReturn(existing);

        CatalogImportResult updated = service.importFile("produtos.csv",
                csv("Bebidas,Cervejas,Pilsen,UN,sim,nao,,nao,nao,Lata,,10.50,,,sim"));
        assertThat(updated.updatedProducts()).isEqualTo(1);
        List<ProductRequest.Variant> variants = captor.getValue().variants();
        assertThat(variants).extracting(ProductRequest.Variant::name).contains("Lata", "Garrafa");
        assertThat(variants.stream().filter(v -> "Lata".equals(v.name())).findFirst().orElseThrow().id())
                .isEqualTo(lata.getId());
    }

    private ProductDetails details(UUID categoryId, String name) {
        return new ProductDetails(categoryId, name, null, MeasureUnit.UN, true, false, null, false, false, null, null,
                null);
    }

    private static byte[] csv(String row) {
        return (HEADER + "\n" + row + "\n").getBytes(StandardCharsets.UTF_8);
    }
}
