package com.slsmart.catalog.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.slsmart.catalog.dto.PurchasePackaging;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class UnitConversionTest {

    @Test
    void convertsMassVolumeAndCount() {
        assertThat(UnitConversion.convert(new BigDecimal("50"), MeasureUnit.ML, MeasureUnit.L)).get()
                .satisfies(value -> assertThat(value).isEqualByComparingTo("0.05"));
        assertThat(UnitConversion.convert(new BigDecimal("0.15"), MeasureUnit.KG, MeasureUnit.G)).get()
                .satisfies(value -> assertThat(value).isEqualByComparingTo("150"));
        assertThat(UnitConversion.convert(new BigDecimal("150"), MeasureUnit.G, MeasureUnit.KG)).get()
                .satisfies(value -> assertThat(value).isEqualByComparingTo("0.15"));
        assertThat(UnitConversion.convert(new BigDecimal("1.5"), MeasureUnit.L, MeasureUnit.ML)).get()
                .satisfies(value -> assertThat(value).isEqualByComparingTo("1500"));
        assertThat(UnitConversion.convert(new BigDecimal("2"), MeasureUnit.DZ, MeasureUnit.UN)).get()
                .satisfies(value -> assertThat(value).isEqualByComparingTo("24"));
        assertThat(UnitConversion.convert(new BigDecimal("6"), MeasureUnit.UN, MeasureUnit.DZ)).get()
                .satisfies(value -> assertThat(value).isEqualByComparingTo("0.5"));
        assertThat(UnitConversion.convert(BigDecimal.ONE, MeasureUnit.CX, MeasureUnit.CX)).contains(BigDecimal.ONE);
    }

    @Test
    void rejectsUnrelatedUnits() {
        assertThat(UnitConversion.convert(BigDecimal.ONE, MeasureUnit.ML, MeasureUnit.UN)).isEmpty();
        assertThat(UnitConversion.convert(BigDecimal.ONE, MeasureUnit.G, MeasureUnit.L)).isEmpty();
        assertThat(UnitConversion.convert(BigDecimal.ONE, MeasureUnit.CX, MeasureUnit.UN)).isEmpty();
        assertThat(UnitConversion.convert(BigDecimal.ONE, MeasureUnit.KG, MeasureUnit.ML)).isEmpty();
        assertThat(UnitConversion.convert(BigDecimal.ONE, MeasureUnit.L, MeasureUnit.KG)).isEmpty();
        assertThat(UnitConversion.convert(BigDecimal.ONE, MeasureUnit.DZ, MeasureUnit.KG)).isEmpty();
        assertThat(UnitConversion.convert(BigDecimal.ONE, MeasureUnit.UN, MeasureUnit.KG)).isEmpty();
    }

    @Test
    void invoiceUnitMatchesPackaging() {
        PurchasePackaging box = new PurchasePackaging(MeasureUnit.CX, new BigDecimal("12"), MeasureUnit.UN);
        assertThat(box.matchesInvoiceUnit("CX")).isTrue();
        assertThat(box.matchesInvoiceUnit(" cxa ")).isTrue();
        assertThat(box.matchesInvoiceUnit("CX12")).isTrue();
        assertThat(box.matchesInvoiceUnit("UN")).isFalse();
        assertThat(box.matchesInvoiceUnit(null)).isFalse();
        PurchasePackaging pack = new PurchasePackaging(MeasureUnit.PCT, new BigDecimal("6"), MeasureUnit.UN);
        assertThat(pack.matchesInvoiceUnit("FD")).isTrue();
        assertThat(new PurchasePackaging(MeasureUnit.DZ, new BigDecimal("12"), MeasureUnit.UN).matchesInvoiceUnit("DZ"))
                .isTrue();
    }
}
