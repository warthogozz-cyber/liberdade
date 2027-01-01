package br.com.liberdadefamilia.markets.domain;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.liberdadefamilia.markets.domain.UnitNormalizer.Dimension;
import br.com.liberdadefamilia.markets.domain.UnitNormalizer.NormalizedPrice;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class UnitNormalizerTest {

    @Test
    void mapsDimensionsAndCanonicalUnits() {
        assertThat(UnitNormalizer.dimensionOf(ProductUnit.G)).isEqualTo(Dimension.MASS);
        assertThat(UnitNormalizer.dimensionOf(ProductUnit.KG)).isEqualTo(Dimension.MASS);
        assertThat(UnitNormalizer.dimensionOf(ProductUnit.ML)).isEqualTo(Dimension.VOLUME);
        assertThat(UnitNormalizer.dimensionOf(ProductUnit.L)).isEqualTo(Dimension.VOLUME);
        assertThat(UnitNormalizer.dimensionOf(ProductUnit.UN)).isEqualTo(Dimension.EXACT);
        assertThat(UnitNormalizer.dimensionOf(ProductUnit.CX)).isEqualTo(Dimension.EXACT);
        assertThat(UnitNormalizer.dimensionOf(ProductUnit.PCT)).isEqualTo(Dimension.EXACT);
        assertThat(UnitNormalizer.dimensionOf(ProductUnit.DZ)).isEqualTo(Dimension.EXACT);

        assertThat(UnitNormalizer.canonicalUnit(ProductUnit.G)).isEqualTo(ProductUnit.KG);
        assertThat(UnitNormalizer.canonicalUnit(ProductUnit.KG)).isEqualTo(ProductUnit.KG);
        assertThat(UnitNormalizer.canonicalUnit(ProductUnit.ML)).isEqualTo(ProductUnit.L);
        assertThat(UnitNormalizer.canonicalUnit(ProductUnit.L)).isEqualTo(ProductUnit.L);
        assertThat(UnitNormalizer.canonicalUnit(ProductUnit.UN)).isEqualTo(ProductUnit.UN);
        assertThat(UnitNormalizer.canonicalUnit(ProductUnit.CX)).isEqualTo(ProductUnit.CX);
        assertThat(UnitNormalizer.canonicalUnit(ProductUnit.PCT)).isEqualTo(ProductUnit.PCT);
        assertThat(UnitNormalizer.canonicalUnit(ProductUnit.DZ)).isEqualTo(ProductUnit.DZ);
    }

    @Test
    void compatibilityChecksOnlySameDimension() {
        assertThat(UnitNormalizer.compatible(ProductUnit.G, ProductUnit.KG)).isTrue();
        assertThat(UnitNormalizer.compatible(ProductUnit.KG, ProductUnit.G)).isTrue();
        assertThat(UnitNormalizer.compatible(ProductUnit.ML, ProductUnit.L)).isTrue();
        assertThat(UnitNormalizer.compatible(ProductUnit.L, ProductUnit.ML)).isTrue();
        assertThat(UnitNormalizer.compatible(ProductUnit.UN, ProductUnit.UN)).isTrue();
        assertThat(UnitNormalizer.compatible(ProductUnit.KG, ProductUnit.L)).isFalse();
        assertThat(UnitNormalizer.compatible(ProductUnit.G, ProductUnit.UN)).isFalse();
        assertThat(UnitNormalizer.compatible(ProductUnit.CX, ProductUnit.PCT)).isFalse();
        assertThat(UnitNormalizer.compatible(ProductUnit.DZ, ProductUnit.UN)).isFalse();
    }

    @Test
    void convertsWithoutIntermediateRounding() {
        NormalizedPrice grams = UnitNormalizer.normalizePrice(new BigDecimal("0.0375"), ProductUnit.G);
        assertThat(grams.unitPrice()).isEqualByComparingTo("37.5000");
        assertThat(grams.unit()).isEqualTo(ProductUnit.KG);
        assertThat(grams.converted()).isTrue();

        NormalizedPrice milliliters = UnitNormalizer.normalizePrice(new BigDecimal("0.0049"), ProductUnit.ML);
        assertThat(milliliters.unitPrice()).isEqualByComparingTo("4.9000");
        assertThat(milliliters.unit()).isEqualTo(ProductUnit.L);
        assertThat(milliliters.converted()).isTrue();

        assertThat(UnitNormalizer.normalizeQuantity(new BigDecimal("500"), ProductUnit.G))
                .isEqualByComparingTo("0.5");
        assertThat(UnitNormalizer.normalizeQuantity(new BigDecimal("250"), ProductUnit.ML))
                .isEqualByComparingTo("0.25");
        assertThat(UnitNormalizer.normalizeQuantity(new BigDecimal("1.5"), ProductUnit.KG))
                .isEqualByComparingTo("1.5");
        assertThat(UnitNormalizer.normalizeQuantity(new BigDecimal("2"), ProductUnit.L))
                .isEqualByComparingTo("2");
    }

    @Test
    void exactUnitsStayUntouched() {
        BigDecimal price = new BigDecimal("12.3456");
        BigDecimal qty = new BigDecimal("3");
        for (ProductUnit unit : new ProductUnit[] {
            ProductUnit.UN, ProductUnit.CX, ProductUnit.PCT, ProductUnit.DZ, ProductUnit.KG, ProductUnit.L
        }) {
            NormalizedPrice normalized = UnitNormalizer.normalizePrice(price, unit);
            assertThat(normalized.converted()).isFalse();
            assertThat(normalized.unit()).isEqualTo(unit);
            assertThat(normalized.unitPrice()).isSameAs(price);
            assertThat(UnitNormalizer.normalizeQuantity(qty, unit)).isSameAs(qty);
        }
    }
}
