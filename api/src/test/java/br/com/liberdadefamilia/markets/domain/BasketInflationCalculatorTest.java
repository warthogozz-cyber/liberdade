package br.com.liberdadefamilia.markets.domain;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.liberdadefamilia.markets.domain.BasketInflationCalculator.PriceEntry;
import br.com.liberdadefamilia.markets.domain.BasketInflationCalculator.ProductResult;
import br.com.liberdadefamilia.markets.domain.BasketInflationCalculator.ProductSample;
import br.com.liberdadefamilia.markets.domain.BasketInflationCalculator.Result;
import br.com.liberdadefamilia.markets.domain.BasketInflationCalculator.Status;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class BasketInflationCalculatorTest {

    private static final LocalDate DAY_0 = LocalDate.of(2026, 6, 1);

    private static ProductSample sample(String name, ProductUnit unit, List<PriceEntry> entries) {
        return new ProductSample(UUID.randomUUID(), name, unit, entries);
    }

    private static PriceEntry entry(LocalDate date, String price, ProductUnit unit) {
        return new PriceEntry(date, new BigDecimal(price), unit);
    }

    @Test
    void threePricesSameDayUseDecimal128MeanWithoutArithmeticException() {
        List<DailyPriceMeans.Observation> obs = List.of(
                new DailyPriceMeans.Observation(DAY_0, new BigDecimal("10.00")),
                new DailyPriceMeans.Observation(DAY_0, new BigDecimal("10.00")),
                new DailyPriceMeans.Observation(DAY_0, new BigDecimal("10.01")),
                new DailyPriceMeans.Observation(DAY_0.plusDays(35), new BigDecimal("11.00")));

        List<DailyPriceMeans.DailyPoint> daily = DailyPriceMeans.aggregateByDay(obs);

        assertThat(daily).hasSize(2);
        assertThat(daily.getFirst().meanPrice()).isGreaterThan(new BigDecimal("10.0033333"));
        assertThat(daily.getFirst().meanPrice()).isLessThan(new BigDecimal("10.0033334"));

        BigDecimal rounded = DailyPriceMeans.variationPercentRounded(daily);
        BigDecimal highPrec = DailyPriceMeans.variationPercentHighPrecision(
                daily.getFirst().meanPrice(), daily.getLast().meanPrice());
        assertThat(highPrec).isNotNull();
        assertThat(rounded).isEqualByComparingTo("9.96");

        Result result = BasketInflationCalculator.compute(List.of(
                sample(
                        "Arroz",
                        ProductUnit.KG,
                        List.of(
                                entry(DAY_0, "10.00", ProductUnit.KG),
                                entry(DAY_0, "10.00", ProductUnit.KG),
                                entry(DAY_0, "10.01", ProductUnit.KG),
                                entry(DAY_0.plusDays(35), "11.00", ProductUnit.KG))),
                sample(
                        "Feijao",
                        ProductUnit.KG,
                        List.of(
                                entry(DAY_0, "8.00", ProductUnit.KG),
                                entry(DAY_0.plusDays(35), "8.00", ProductUnit.KG))),
                sample(
                        "Leite",
                        ProductUnit.L,
                        List.of(
                                entry(DAY_0, "5.00", ProductUnit.L),
                                entry(DAY_0.plusDays(35), "5.00", ProductUnit.L)))));
        assertThat(result.status()).isEqualTo(Status.OK);
        ProductResult arroz = result.products().getFirst();
        assertThat(arroz.variationPercent()).isEqualByComparingTo("9.96");
    }

    @Test
    void fewerThanThreeEligibleReturnsInsufficientData() {
        Result result = BasketInflationCalculator.compute(List.of(
                sample(
                        "Arroz",
                        ProductUnit.KG,
                        List.of(
                                entry(DAY_0, "10.00", ProductUnit.KG),
                                entry(DAY_0.plusDays(40), "11.00", ProductUnit.KG))),
                sample(
                        "Feijao",
                        ProductUnit.KG,
                        List.of(
                                entry(DAY_0, "8.00", ProductUnit.KG),
                                entry(DAY_0.plusDays(40), "8.80", ProductUnit.KG)))));

        assertThat(result.status()).isEqualTo(Status.INSUFFICIENT_DATA);
        assertThat(result.methodology()).isNull();
        assertThat(result.personalVariationPercent()).isNull();
        assertThat(result.comparableCount()).isEqualTo(2);
        assertThat(result.requiredCount()).isEqualTo(3);
    }

    @Test
    void excludesShortSpanUnder30Days() {
        Result result = BasketInflationCalculator.compute(List.of(
                sample(
                        "Curto",
                        ProductUnit.KG,
                        List.of(
                                entry(DAY_0, "10.00", ProductUnit.KG),
                                entry(DAY_0.plusDays(29), "15.00", ProductUnit.KG))),
                sample(
                        "Exato",
                        ProductUnit.KG,
                        List.of(
                                entry(DAY_0, "10.00", ProductUnit.KG),
                                entry(DAY_0.plusDays(30), "11.00", ProductUnit.KG)))));

        assertThat(result.excludedShortSpanCount()).isEqualTo(1);
        assertThat(result.comparableCount()).isEqualTo(1);
        assertThat(result.products()).extracting(ProductResult::productName).containsExactly("Exato");
    }

    @Test
    void excludesIncompatibleUnitsFromAggregation() {
        Result result = BasketInflationCalculator.compute(List.of(
                sample(
                        "Banana",
                        ProductUnit.KG,
                        List.of(
                                entry(DAY_0, "2.00", ProductUnit.UN),
                                entry(DAY_0, "0.0100", ProductUnit.G),
                                entry(DAY_0.plusDays(40), "12.00", ProductUnit.KG)))));

        assertThat(result.incompatibleProductCount()).isEqualTo(1);
        assertThat(result.comparableCount()).isEqualTo(1);
        ProductResult banana = result.products().getFirst();
        assertThat(banana.canonicalUnit()).isEqualTo(ProductUnit.KG);
        assertThat(banana.firstPrice()).isEqualByComparingTo("10.0000");
        assertThat(banana.lastPrice()).isEqualByComparingTo("12.0000");
        assertThat(banana.variationPercent()).isEqualByComparingTo("20.00");
    }

    @Test
    void computesEqualWeightSimpleMeanWithHalfEven() {
        Result result = BasketInflationCalculator.compute(List.of(
                sample(
                        "A",
                        ProductUnit.UN,
                        List.of(
                                entry(DAY_0, "10.00", ProductUnit.UN),
                                entry(DAY_0.plusDays(35), "11.00", ProductUnit.UN))),
                sample(
                        "B",
                        ProductUnit.UN,
                        List.of(
                                entry(DAY_0, "10.00", ProductUnit.UN),
                                entry(DAY_0.plusDays(35), "12.00", ProductUnit.UN))),
                sample(
                        "C",
                        ProductUnit.UN,
                        List.of(
                                entry(DAY_0, "10.00", ProductUnit.UN),
                                entry(DAY_0.plusDays(35), "10.00", ProductUnit.UN)))));

        assertThat(result.status()).isEqualTo(Status.OK);
        assertThat(result.methodology()).isEqualTo("EQUAL_WEIGHT_MEAN");
        assertThat(result.personalVariationPercent()).isEqualByComparingTo("10.00");
        assertThat(result.comparableCount()).isEqualTo(3);
    }

    @Test
    void normalizesGramsAndKilogramsAcrossHistory() {
        Result result = BasketInflationCalculator.compute(List.of(
                sample(
                        "Cafe",
                        ProductUnit.G,
                        List.of(
                                entry(DAY_0, "0.0200", ProductUnit.G),
                                entry(DAY_0.plusDays(40), "22.00", ProductUnit.KG)))));

        assertThat(result.comparableCount()).isEqualTo(1);
        ProductResult cafe = result.products().getFirst();
        assertThat(cafe.canonicalUnit()).isEqualTo(ProductUnit.KG);
        assertThat(cafe.firstPrice()).isEqualByComparingTo("20.0000");
        assertThat(cafe.lastPrice()).isEqualByComparingTo("22.0000");
        assertThat(cafe.variationPercent()).isEqualByComparingTo("10.00");
    }

    @Test
    void handlesZeroFirstMeanAndSingleDayAndEmptySamples() {
        assertThat(DailyPriceMeans.variationPercentHighPrecision(BigDecimal.ZERO, BigDecimal.TEN)).isNull();
        assertThat(DailyPriceMeans.variationPercentRounded(
                        List.of(new DailyPriceMeans.DailyPoint(DAY_0, BigDecimal.TEN))))
                .isNull();
        Result empty = BasketInflationCalculator.compute(List.of());
        assertThat(empty.status()).isEqualTo(Status.INSUFFICIENT_DATA);
        assertThat(empty.comparableCount()).isZero();
        assertThat(empty.excludedShortSpanCount()).isZero();
        assertThat(empty.incompatibleProductCount()).isZero();
        assertThat(empty.products()).isEmpty();
    }
}
