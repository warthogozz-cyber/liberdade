package br.com.liberdadefamilia.markets.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Totals the shopping list at each chosen market. Only the items that can be compared fairly count: priced at every
 * chosen market, in the same unit or in convertible units of the same dimension matching the product unit. Money stays
 * in {@link BigDecimal} and is rounded once, at the end.
 */
public final class ComparisonCalculator {

    private static final int TOTAL_SCALE = 2;

    private ComparisonCalculator() {}

    /** A list item: its quantity, the last price at the markets that have one, and the product's own unit. */
    public record ItemPrices(
            UUID productId,
            BigDecimal quantity,
            Map<UUID, PricePoint> byMarket,
            @Nullable ProductUnit productUnit) {
        public ItemPrices(UUID productId, BigDecimal quantity, Map<UUID, PricePoint> byMarket) {
            this(productId, quantity, byMarket, null);
        }
    }

    /** The last price of a product at a market. */
    public record PricePoint(BigDecimal unitPrice, ProductUnit unit, LocalDate observedOn) {}

    /**
     * {@code totals} and {@code missing} have an entry for every chosen market; {@code common} and
     * {@code unitMismatch} hold product ids.
     */
    public record Comparison(
            Map<UUID, BigDecimal> totals,
            Map<UUID, Integer> missing,
            int commonCount,
            Set<UUID> common,
            Set<UUID> unitMismatch) {}

    /**
     * Compares the items at the markets. With no market, nothing is common.
     *
     * @param items the list, with the prices each product has
     * @param markets the chosen markets, in the order to answer
     */
    public static Comparison compute(List<ItemPrices> items, List<UUID> markets) {
        Map<UUID, BigDecimal> sums = new LinkedHashMap<>();
        Map<UUID, Integer> missing = new LinkedHashMap<>();
        for (UUID market : markets) {
            sums.put(market, BigDecimal.ZERO);
            missing.put(market, 0);
        }
        Set<UUID> common = new LinkedHashSet<>();
        Set<UUID> mismatch = new LinkedHashSet<>();
        if (!markets.isEmpty()) {
            for (ItemPrices item : items) {
                boolean complete = true;
                Set<ProductUnit> units = new HashSet<>();
                for (UUID market : markets) {
                    PricePoint point = item.byMarket().get(market);
                    if (point == null) {
                        complete = false;
                        missing.merge(market, 1, Integer::sum);
                    } else {
                        units.add(point.unit());
                    }
                }
                if (!complete) {
                    continue;
                }
                boolean convert = false;
                if (units.size() > 1) {
                    if (!convertible(units, item.productUnit())) {
                        mismatch.add(item.productId());
                        continue;
                    }
                    convert = true;
                }
                common.add(item.productId());
                BigDecimal quantity = convert
                        ? UnitNormalizer.normalizeQuantity(item.quantity(), item.productUnit())
                        : item.quantity();
                for (UUID market : markets) {
                    PricePoint point = item.byMarket().get(market);
                    BigDecimal unitPrice = convert
                            ? UnitNormalizer.normalizePrice(point.unitPrice(), point.unit())
                                    .unitPrice()
                            : point.unitPrice();
                    BigDecimal line = unitPrice.multiply(quantity);
                    sums.merge(market, line, BigDecimal::add);
                }
            }
        }
        Map<UUID, BigDecimal> totals = new LinkedHashMap<>();
        sums.forEach((market, sum) -> totals.put(market, sum.setScale(TOTAL_SCALE, RoundingMode.HALF_EVEN)));
        return new Comparison(totals, missing, common.size(), common, mismatch);
    }

    /** Neutral split across exactly two markets over the common items only. */
    public record SplitTwoMarkets(
            Set<UUID> firstIds,
            BigDecimal firstSubtotal,
            Set<UUID> secondIds,
            BigDecimal secondSubtotal,
            Set<UUID> tiedIds,
            BigDecimal tiedSubtotal,
            BigDecimal combinedTotal,
            BigDecimal differenceVsFirst,
            BigDecimal differenceVsSecond) {}

    /**
     * Splits the common items between two markets by lower exact line cost (normalized when convertible). Returns
     * {@code null} when there are not exactly two markets or no common items. Differences are computed from the
     * rounded totals displayed in {@code comparison}.
     */
    public static @Nullable SplitTwoMarkets computeSplit(
            List<ItemPrices> items, List<UUID> markets, Comparison comparison) {
        if (markets.size() != 2 || comparison.commonCount() == 0) {
            return null;
        }
        UUID first = markets.get(0);
        UUID second = markets.get(1);
        Set<UUID> firstIds = new LinkedHashSet<>();
        Set<UUID> secondIds = new LinkedHashSet<>();
        Set<UUID> tiedIds = new LinkedHashSet<>();
        BigDecimal firstRaw = BigDecimal.ZERO;
        BigDecimal secondRaw = BigDecimal.ZERO;
        BigDecimal tiedRaw = BigDecimal.ZERO;
        BigDecimal combinedRaw = BigDecimal.ZERO;

        for (ItemPrices item : items) {
            if (!comparison.common().contains(item.productId())) {
                continue;
            }
            PricePoint pointA = item.byMarket().get(first);
            PricePoint pointB = item.byMarket().get(second);
            if (pointA == null || pointB == null) {
                continue;
            }
            boolean convert = pointA.unit() != pointB.unit();
            BigDecimal quantity =
                    convert ? UnitNormalizer.normalizeQuantity(item.quantity(), item.productUnit()) : item.quantity();
            BigDecimal priceA = convert
                    ? UnitNormalizer.normalizePrice(pointA.unitPrice(), pointA.unit())
                            .unitPrice()
                    : pointA.unitPrice();
            BigDecimal priceB = convert
                    ? UnitNormalizer.normalizePrice(pointB.unitPrice(), pointB.unit())
                            .unitPrice()
                    : pointB.unitPrice();
            BigDecimal costA = priceA.multiply(quantity);
            BigDecimal costB = priceB.multiply(quantity);
            int cmp = costA.compareTo(costB);
            if (cmp < 0) {
                firstIds.add(item.productId());
                firstRaw = firstRaw.add(costA);
                combinedRaw = combinedRaw.add(costA);
            } else if (cmp > 0) {
                secondIds.add(item.productId());
                secondRaw = secondRaw.add(costB);
                combinedRaw = combinedRaw.add(costB);
            } else {
                tiedIds.add(item.productId());
                tiedRaw = tiedRaw.add(costA);
                combinedRaw = combinedRaw.add(costA);
            }
        }
        BigDecimal combinedTotal = combinedRaw.setScale(TOTAL_SCALE, RoundingMode.HALF_EVEN);
        BigDecimal totalFirst = comparison.totals().getOrDefault(first, BigDecimal.ZERO);
        BigDecimal totalSecond = comparison.totals().getOrDefault(second, BigDecimal.ZERO);
        return new SplitTwoMarkets(
                firstIds,
                firstRaw.setScale(TOTAL_SCALE, RoundingMode.HALF_EVEN),
                secondIds,
                secondRaw.setScale(TOTAL_SCALE, RoundingMode.HALF_EVEN),
                tiedIds,
                tiedRaw.setScale(TOTAL_SCALE, RoundingMode.HALF_EVEN),
                combinedTotal,
                totalFirst.subtract(combinedTotal),
                totalSecond.subtract(combinedTotal));
    }

    private static boolean convertible(Set<ProductUnit> units, @Nullable ProductUnit productUnit) {
        if (productUnit == null) {
            return false;
        }
        UnitNormalizer.Dimension dimension = UnitNormalizer.dimensionOf(productUnit);
        if (dimension == UnitNormalizer.Dimension.EXACT) {
            return false;
        }
        for (ProductUnit unit : units) {
            if (UnitNormalizer.dimensionOf(unit) != dimension) {
                return false;
            }
        }
        return true;
    }
}
