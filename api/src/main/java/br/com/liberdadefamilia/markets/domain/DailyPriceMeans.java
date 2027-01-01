package br.com.liberdadefamilia.markets.domain;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;

/**
 * Shared daily price aggregation and percentage variation helpers used by both product history and basket inflation so
 * their {@code 12m} numbers always agree.
 */
public final class DailyPriceMeans {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final int HIGH_PRECISION_SCALE = 8;
    private static final int PERCENT_SCALE = 2;

    private DailyPriceMeans() {}

    /** A normalized unit price observed on a calendar date. */
    public record Observation(LocalDate observedOn, BigDecimal normalizedUnitPrice) {}

    /** The arithmetic mean of all compatible normalized prices recorded on {@code date}. */
    public record DailyPoint(LocalDate date, BigDecimal meanPrice) {}

    /** Groups observations by {@code observedOn}, ordered ascending, using {@link MathContext#DECIMAL128} for means. */
    public static List<DailyPoint> aggregateByDay(List<Observation> observations) {
        if (observations.isEmpty()) {
            return List.of();
        }
        Map<LocalDate, List<BigDecimal>> byDay = observations.stream()
                .collect(Collectors.groupingBy(
                        Observation::observedOn,
                        TreeMap::new,
                        Collectors.mapping(Observation::normalizedUnitPrice, Collectors.toList())));
        return byDay.entrySet().stream()
                .map(entry -> new DailyPoint(entry.getKey(), mean(entry.getValue())))
                .toList();
    }

    /**
     * Computes {@code ((lastMean - firstMean) / firstMean) * 100} using {@link MathContext#DECIMAL128} for division,
     * rounded to scale 8 ({@link RoundingMode#HALF_EVEN}). Returns {@code null} when {@code firstMean <= 0}.
     */
    public static @Nullable BigDecimal variationPercentHighPrecision(BigDecimal firstMean, BigDecimal lastMean) {
        if (firstMean.signum() <= 0) {
            return null;
        }
        return lastMean.subtract(firstMean)
                .divide(firstMean, MathContext.DECIMAL128)
                .multiply(HUNDRED)
                .setScale(HIGH_PRECISION_SCALE, RoundingMode.HALF_EVEN);
    }

    /**
     * Returns the rounded variation percentage (scale 2, {@link RoundingMode#HALF_EVEN}) between the first and last
     * daily points, or {@code null} when fewer than 2 distinct days exist or the first mean is not positive.
     */
    public static @Nullable BigDecimal variationPercentRounded(List<DailyPoint> dailyPoints) {
        if (dailyPoints.size() < 2) {
            return null;
        }
        BigDecimal highPrecision = variationPercentHighPrecision(
                dailyPoints.getFirst().meanPrice(), dailyPoints.getLast().meanPrice());
        return highPrecision == null ? null : highPrecision.setScale(PERCENT_SCALE, RoundingMode.HALF_EVEN);
    }

    private static BigDecimal mean(List<BigDecimal> values) {
        BigDecimal sum = BigDecimal.ZERO;
        for (BigDecimal value : values) {
            sum = sum.add(value);
        }
        return sum.divide(BigDecimal.valueOf(values.size()), MathContext.DECIMAL128);
    }
}
