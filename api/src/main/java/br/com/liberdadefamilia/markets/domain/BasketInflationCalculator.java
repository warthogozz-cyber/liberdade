package br.com.liberdadefamilia.markets.domain;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Pure equal-weight basket inflation calculator over compatible normalized price observations. No Spring, JDBC or
 * network dependencies.
 */
public final class BasketInflationCalculator {

    public static final int MIN_COMPARABLE_PRODUCTS = 3;
    public static final int MIN_SPAN_DAYS = 30;
    public static final String EQUAL_WEIGHT_MEAN = "EQUAL_WEIGHT_MEAN";

    private static final int PRICE_SCALE = 4;
    private static final int PERCENT_SCALE = 2;

    private BasketInflationCalculator() {}

    /** Whether the family has enough eligible products to compute an aggregate variation. */
    public enum Status {
        OK,
        INSUFFICIENT_DATA
    }

    /** All recorded prices for one product inside the evaluation window. */
    public record ProductSample(
            UUID productId, String productName, ProductUnit productUnit, List<PriceEntry> entries) {}

    /** One recorded unit price and its original unit. */
    public record PriceEntry(LocalDate observedOn, BigDecimal unitPrice, ProductUnit unit) {}

    /** Variation summary of one eligible product. */
    public record ProductResult(
            UUID productId,
            String productName,
            ProductUnit canonicalUnit,
            LocalDate firstDate,
            BigDecimal firstPrice,
            LocalDate lastDate,
            BigDecimal lastPrice,
            long spanDays,
            BigDecimal variationPercent) {}

    /** Aggregate basket inflation result. */
    public record Result(
            Status status,
            @Nullable String methodology,
            @Nullable BigDecimal personalVariationPercent,
            int comparableCount,
            int requiredCount,
            int excludedShortSpanCount,
            int incompatibleProductCount,
            List<ProductResult> products) {}

    public static Result compute(List<ProductSample> samples) {
        List<ProductResult> products = new ArrayList<>();
        List<BigDecimal> highPrecisionVariations = new ArrayList<>();
        int excludedShortSpanCount = 0;
        int incompatibleProductCount = 0;

        for (ProductSample sample : samples) {
            ProductUnit canonicalUnit = UnitNormalizer.canonicalUnit(sample.productUnit());
            List<DailyPriceMeans.Observation> compatible = new ArrayList<>();
            boolean hadIncompatible = false;

            for (PriceEntry entry : sample.entries()) {
                if (!UnitNormalizer.compatible(sample.productUnit(), entry.unit())) {
                    hadIncompatible = true;
                    continue;
                }
                BigDecimal normalized = UnitNormalizer.normalizePrice(entry.unitPrice(), entry.unit())
                        .unitPrice();
                compatible.add(new DailyPriceMeans.Observation(entry.observedOn(), normalized));
            }
            if (hadIncompatible) {
                incompatibleProductCount++;
            }

            List<DailyPriceMeans.DailyPoint> daily = DailyPriceMeans.aggregateByDay(compatible);
            if (daily.size() < 2) {
                continue;
            }
            DailyPriceMeans.DailyPoint first = daily.getFirst();
            DailyPriceMeans.DailyPoint last = daily.getLast();
            long spanDays = ChronoUnit.DAYS.between(first.date(), last.date());
            if (spanDays < MIN_SPAN_DAYS) {
                excludedShortSpanCount++;
                continue;
            }

            BigDecimal highPrecision =
                    DailyPriceMeans.variationPercentHighPrecision(first.meanPrice(), last.meanPrice());
            if (highPrecision == null) {
                continue;
            }
            highPrecisionVariations.add(highPrecision);
            products.add(new ProductResult(
                    sample.productId(),
                    sample.productName(),
                    canonicalUnit,
                    first.date(),
                    first.meanPrice().setScale(PRICE_SCALE, RoundingMode.HALF_EVEN),
                    last.date(),
                    last.meanPrice().setScale(PRICE_SCALE, RoundingMode.HALF_EVEN),
                    spanDays,
                    highPrecision.setScale(PERCENT_SCALE, RoundingMode.HALF_EVEN)));
        }

        products.sort(Comparator.comparing(ProductResult::productName).thenComparing(ProductResult::productId));

        if (products.size() < MIN_COMPARABLE_PRODUCTS) {
            return new Result(
                    Status.INSUFFICIENT_DATA,
                    null,
                    null,
                    products.size(),
                    MIN_COMPARABLE_PRODUCTS,
                    excludedShortSpanCount,
                    incompatibleProductCount,
                    List.copyOf(products));
        }

        BigDecimal sum = BigDecimal.ZERO;
        for (BigDecimal variation : highPrecisionVariations) {
            sum = sum.add(variation);
        }
        BigDecimal meanVariation = sum.divide(
                        BigDecimal.valueOf(highPrecisionVariations.size()), MathContext.DECIMAL128)
                .setScale(PERCENT_SCALE, RoundingMode.HALF_EVEN);

        return new Result(
                Status.OK,
                EQUAL_WEIGHT_MEAN,
                meanVariation,
                products.size(),
                MIN_COMPARABLE_PRODUCTS,
                excludedShortSpanCount,
                incompatibleProductCount,
                List.copyOf(products));
    }
}
