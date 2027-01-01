package br.com.liberdadefamilia.markets.domain;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.liberdadefamilia.markets.domain.ComparisonCalculator.Comparison;
import br.com.liberdadefamilia.markets.domain.ComparisonCalculator.ItemPrices;
import br.com.liberdadefamilia.markets.domain.ComparisonCalculator.PricePoint;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ComparisonCalculatorTest {

    private static final UUID A = UUID.randomUUID();
    private static final UUID B = UUID.randomUUID();
    private static final UUID C = UUID.randomUUID();
    private static final LocalDate DAY = LocalDate.of(2026, 11, 20);

    private static PricePoint point(String price, ProductUnit unit) {
        return new PricePoint(new BigDecimal(price), unit, DAY);
    }

    private static ItemPrices item(String quantity, Map<UUID, PricePoint> byMarket) {
        return new ItemPrices(UUID.randomUUID(), new BigDecimal(quantity), byMarket);
    }

    private static Map<UUID, PricePoint> prices(Object... marketAndPrice) {
        Map<UUID, PricePoint> map = new HashMap<>();
        for (int i = 0; i < marketAndPrice.length; i += 2) {
            map.put((UUID) marketAndPrice[i], point((String) marketAndPrice[i + 1], ProductUnit.UN));
        }
        return map;
    }

    @Test
    void onlyCommonItemsCount() {
        ItemPrices one = item("1", prices(A, "5.00", B, "6.00"));
        ItemPrices two = item("1", prices(A, "2.00", B, "1.50"));
        ItemPrices three = item("1", prices(A, "9.00"));

        Comparison result = ComparisonCalculator.compute(List.of(one, two, three), List.of(A, B));

        assertThat(result.totals().get(A)).isEqualByComparingTo("7.00");
        assertThat(result.totals().get(B)).isEqualByComparingTo("7.50");
        assertThat(result.missing().get(B)).isEqualTo(1);
        assertThat(result.missing().get(A)).isZero();
        assertThat(result.commonCount()).isEqualTo(2);
        assertThat(result.common()).containsExactlyInAnyOrder(one.productId(), two.productId());
    }

    @Test
    void multipliesQuantity() {
        List<ItemPrices> items =
                List.of(item("2", prices(A, "4.99", B, "1.00")), item("1.5", prices(A, "10.00", B, "1.00")));

        Comparison result = ComparisonCalculator.compute(items, List.of(A, B));

        assertThat(result.totals().get(A)).isEqualTo(new BigDecimal("24.98"));
    }

    @Test
    void unitMismatchLeftOut() {
        Map<UUID, PricePoint> mixed = Map.of(A, point("5.00", ProductUnit.KG), B, point("4.00", ProductUnit.UN));
        ItemPrices odd = item("1", mixed);
        ItemPrices fine = item("1", prices(A, "1.00", B, "2.00"));

        Comparison result = ComparisonCalculator.compute(List.of(odd, fine), List.of(A, B));

        assertThat(result.unitMismatch()).containsExactly(odd.productId());
        assertThat(result.common()).containsExactly(fine.productId());
        assertThat(result.commonCount()).isEqualTo(1);
        assertThat(result.totals().get(A)).isEqualByComparingTo("1.00");
        assertThat(result.missing().get(A)).isZero();
    }

    @Test
    void roundsOnlyAtTheEnd() {
        List<ItemPrices> items = List.of(
                item("1", prices(A, "0.3333", B, "1")),
                item("1", prices(A, "0.3333", B, "1")),
                item("1", prices(A, "0.3333", B, "1")));

        Comparison result = ComparisonCalculator.compute(items, List.of(A, B));

        assertThat(result.totals().get(A)).isEqualTo(new BigDecimal("1.00"));
    }

    @Test
    void threeMarkets() {
        ItemPrices all = item("1", prices(A, "1.00", B, "2.00", C, "3.00"));
        ItemPrices two = item("1", prices(A, "1.00", B, "2.00"));

        Comparison result = ComparisonCalculator.compute(List.of(all, two), List.of(A, B, C));

        assertThat(result.common()).containsExactly(all.productId());
        assertThat(result.missing().get(C)).isEqualTo(1);
        assertThat(result.totals().get(C)).isEqualByComparingTo("3.00");
    }

    @Test
    void normalizesGramsAndKilogramsWhenProductUnitMatchesDimension() {
        ItemPrices rice = new ItemPrices(
                UUID.randomUUID(),
                new BigDecimal("500"),
                Map.of(A, point("0.0400", ProductUnit.G), B, point("35.0000", ProductUnit.KG)),
                ProductUnit.G);

        Comparison result = ComparisonCalculator.compute(List.of(rice), List.of(A, B));

        assertThat(result.common()).containsExactly(rice.productId());
        assertThat(result.unitMismatch()).isEmpty();
        assertThat(result.totals().get(A)).isEqualTo(new BigDecimal("20.00"));
        assertThat(result.totals().get(B)).isEqualTo(new BigDecimal("17.50"));
    }

    @Test
    void normalizesMillilitersAndLiters() {
        ItemPrices juice = new ItemPrices(
                UUID.randomUUID(),
                new BigDecimal("2"),
                Map.of(A, point("0.0065", ProductUnit.ML), B, point("6.0000", ProductUnit.L)),
                ProductUnit.L);

        Comparison result = ComparisonCalculator.compute(List.of(juice), List.of(A, B));

        assertThat(result.common()).containsExactly(juice.productId());
        assertThat(result.unitMismatch()).isEmpty();
        assertThat(result.totals().get(A)).isEqualTo(new BigDecimal("13.00"));
        assertThat(result.totals().get(B)).isEqualTo(new BigDecimal("12.00"));
    }

    @Test
    void fractionalUnitPriceNormalizedWithoutRounding() {
        ItemPrices cheese = new ItemPrices(
                UUID.randomUUID(),
                new BigDecimal("500"),
                Map.of(A, point("0.0375", ProductUnit.G), B, point("38.0000", ProductUnit.KG)),
                ProductUnit.G);

        Comparison result = ComparisonCalculator.compute(List.of(cheese), List.of(A, B));

        assertThat(result.common()).containsExactly(cheese.productId());
        assertThat(result.totals().get(A)).isEqualTo(new BigDecimal("18.75"));
        assertThat(result.totals().get(B)).isEqualTo(new BigDecimal("19.00"));
    }

    @Test
    void sameLiteralUnitKeepsOriginalCalculation() {
        ItemPrices asGrams = new ItemPrices(
                UUID.randomUUID(),
                new BigDecimal("500"),
                Map.of(A, point("0.0400", ProductUnit.G), B, point("0.0500", ProductUnit.G)),
                ProductUnit.G);
        ItemPrices asUnit = new ItemPrices(
                UUID.randomUUID(),
                new BigDecimal("500"),
                Map.of(A, point("0.0400", ProductUnit.G), B, point("0.0500", ProductUnit.G)),
                ProductUnit.UN);

        Comparison result = ComparisonCalculator.compute(List.of(asGrams, asUnit), List.of(A, B));

        assertThat(result.commonCount()).isEqualTo(2);
        assertThat(result.unitMismatch()).isEmpty();
        assertThat(result.totals().get(A)).isEqualTo(new BigDecimal("40.00"));
        assertThat(result.totals().get(B)).isEqualTo(new BigDecimal("50.00"));
    }

    @Test
    void productUnitOutsideDimensionStaysMismatch() {
        ItemPrices odd = new ItemPrices(
                UUID.randomUUID(),
                new BigDecimal("2"),
                Map.of(A, point("0.0400", ProductUnit.G), B, point("35.0000", ProductUnit.KG)),
                ProductUnit.UN);

        Comparison result = ComparisonCalculator.compute(List.of(odd), List.of(A, B));

        assertThat(result.unitMismatch()).containsExactly(odd.productId());
        assertThat(result.common()).isEmpty();
        assertThat(result.totals().get(A)).isEqualTo(new BigDecimal("0.00"));
        assertThat(result.totals().get(B)).isEqualTo(new BigDecimal("0.00"));
    }

    @Test
    void crossDimensionStillMismatch() {
        ItemPrices kgVsL = new ItemPrices(
                UUID.randomUUID(),
                new BigDecimal("1"),
                Map.of(A, point("10.00", ProductUnit.KG), B, point("9.00", ProductUnit.L)),
                ProductUnit.KG);
        ItemPrices lVsCx = new ItemPrices(
                UUID.randomUUID(),
                new BigDecimal("1"),
                Map.of(A, point("6.00", ProductUnit.L), B, point("24.00", ProductUnit.CX)),
                ProductUnit.L);

        Comparison result = ComparisonCalculator.compute(List.of(kgVsL, lVsCx), List.of(A, B));

        assertThat(result.unitMismatch()).containsExactlyInAnyOrder(kgVsL.productId(), lVsCx.productId());
        assertThat(result.common()).isEmpty();
    }

    @Test
    void splitComparisonHandlesTiesAndConsistentRoundedDifferences() {
        ItemPrices cheaperInA = item("1", prices(A, "4.004", B, "6.00"));
        ItemPrices cheaperInB = item("1", prices(A, "9.00", B, "5.004"));
        ItemPrices tied = item("1", prices(A, "3.004", B, "3.004"));
        // 4.004 + 5.004 + 3.004 = 12.012 -> rounded HALF_EVEN = 12.01
        // sum(rounded) would be 4.00 + 5.00 + 3.00 = 12.00
        // A total: 4.004 + 9.00 + 3.004 = 16.008 -> 16.01 -> diff = 16.01 - 12.01 = 4.00
        // B total: 6.00 + 5.004 + 3.004 = 14.008 -> 14.01 -> diff = 14.01 - 12.01 = 2.00
        List<ItemPrices> items = List.of(cheaperInA, cheaperInB, tied);

        Comparison comparison = ComparisonCalculator.compute(items, List.of(A, B));
        ComparisonCalculator.SplitTwoMarkets split =
                ComparisonCalculator.computeSplit(items, List.of(A, B), comparison);

        assertThat(split).isNotNull();
        assertThat(split.firstIds()).containsExactly(cheaperInA.productId());
        assertThat(split.secondIds()).containsExactly(cheaperInB.productId());
        assertThat(split.tiedIds()).containsExactly(tied.productId());
        assertThat(split.firstSubtotal()).isEqualTo(new BigDecimal("4.00"));
        assertThat(split.secondSubtotal()).isEqualTo(new BigDecimal("5.00"));
        assertThat(split.tiedSubtotal()).isEqualTo(new BigDecimal("3.00"));
        assertThat(split.combinedTotal()).isEqualTo(new BigDecimal("12.01"));
        assertThat(split.differenceVsFirst())
                .isEqualTo(comparison.totals().get(A).subtract(split.combinedTotal()));
        assertThat(split.differenceVsSecond())
                .isEqualTo(comparison.totals().get(B).subtract(split.combinedTotal()));
        assertThat(split.differenceVsFirst()).isEqualTo(new BigDecimal("4.00"));
        assertThat(split.differenceVsSecond()).isEqualTo(new BigDecimal("2.00"));
    }

    @Test
    void splitComparisonUsesNormalizedUnitPrices() {
        ItemPrices cheese = new ItemPrices(
                UUID.randomUUID(),
                new BigDecimal("500"),
                Map.of(A, point("0.0400", ProductUnit.G), B, point("35.0000", ProductUnit.KG)),
                ProductUnit.G);
        Comparison comparison = ComparisonCalculator.compute(List.of(cheese), List.of(A, B));

        ComparisonCalculator.SplitTwoMarkets split =
                ComparisonCalculator.computeSplit(List.of(cheese), List.of(A, B), comparison);

        assertThat(split).isNotNull();
        assertThat(split.firstIds()).isEmpty();
        assertThat(split.secondIds()).containsExactly(cheese.productId());
        assertThat(split.tiedIds()).isEmpty();
        assertThat(split.secondSubtotal()).isEqualTo(new BigDecimal("17.50"));
        assertThat(split.combinedTotal()).isEqualTo(new BigDecimal("17.50"));
        assertThat(split.differenceVsFirst()).isEqualTo(new BigDecimal("2.50"));
        assertThat(split.differenceVsSecond()).isEqualTo(new BigDecimal("0.00"));
    }

    @Test
    void splitComparisonNullForThreeMarketsOrNoCommon() {
        ItemPrices all = item("1", prices(A, "1.00", B, "2.00", C, "3.00"));
        Comparison three = ComparisonCalculator.compute(List.of(all), List.of(A, B, C));
        assertThat(ComparisonCalculator.computeSplit(List.of(all), List.of(A, B, C), three))
                .isNull();

        ItemPrices onlyA = item("1", prices(A, "5.00"));
        Comparison none = ComparisonCalculator.compute(List.of(onlyA), List.of(A, B));
        assertThat(ComparisonCalculator.computeSplit(List.of(onlyA), List.of(A, B), none))
                .isNull();
    }
}
