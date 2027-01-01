package br.com.liberdadefamilia.markets.internal;

import br.com.liberdadefamilia.markets.domain.DailyPriceMeans;
import br.com.liberdadefamilia.markets.domain.ProductUnit;
import br.com.liberdadefamilia.markets.domain.UnitNormalizer;
import br.com.liberdadefamilia.markets.internal.MarketViews.HistoryPointView;
import br.com.liberdadefamilia.markets.internal.MarketViews.HistorySummaryView;
import br.com.liberdadefamilia.markets.internal.MarketViews.ProductHistoryView;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Builds chronological price histories normalized to the product's canonical unit. */
@Service
class ProductHistoryService {

    private static final ZoneId ZONE = ZoneId.of("America/Sao_Paulo");
    private static final int PRICE_SCALE = 4;
    private static final String WINDOW_90D = "90d";
    private static final String WINDOW_12M = "12m";

    private final ProductRepository products;
    private final PriceRepository prices;
    private final Clock clock;

    ProductHistoryService(ProductRepository products, PriceRepository prices, Clock clock) {
        this.products = products;
        this.prices = prices;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    ProductHistoryView history(UUID workspaceId, UUID productId, String window) {
        LocalDate today = LocalDate.now(clock.withZone(ZONE));
        LocalDate from = switch (window) {
            case WINDOW_90D -> today.minusDays(90);
            case WINDOW_12M -> today.minusMonths(12);
            default -> throw HistoryException.invalidWindow();
        };

        ProductRepository.ProductRow product =
                products.find(workspaceId, productId).orElseThrow(ProductNotFoundException::new);
        ProductUnit productUnit = ProductUnit.valueOf(product.unit());
        ProductUnit canonicalUnit = UnitNormalizer.canonicalUnit(productUnit);

        List<PriceRepository.HistoryPriceRow> rows = prices.historyForProduct(workspaceId, productId, from, today);
        List<HistoryPointView> points = new ArrayList<>(rows.size());
        List<DailyPriceMeans.Observation> compatible = new ArrayList<>();
        boolean hasIncompatibleUnits = false;

        for (PriceRepository.HistoryPriceRow row : rows) {
            ProductUnit rowUnit = ProductUnit.valueOf(row.unit());
            ProductUnit normalizedUnit = null;
            String normalizedPrice = null;
            if (UnitNormalizer.compatible(productUnit, rowUnit)) {
                BigDecimal normalized =
                        UnitNormalizer.normalizePrice(row.unitPrice(), rowUnit).unitPrice();
                compatible.add(new DailyPriceMeans.Observation(row.observedOn(), normalized));
                normalizedUnit = canonicalUnit;
                normalizedPrice = formatPrice(normalized);
            } else {
                hasIncompatibleUnits = true;
            }
            points.add(new HistoryPointView(
                    row.observedOn(),
                    row.marketRef(),
                    row.marketName(),
                    rowUnit,
                    formatPrice(row.unitPrice()),
                    normalizedUnit,
                    normalizedPrice,
                    row.quantity() == null ? null : formatPrice(row.quantity()),
                    row.hasReceipt() ? "RECEIPT" : "QUICK"));
        }

        return new ProductHistoryView(
                product.id(),
                product.name(),
                productUnit,
                canonicalUnit,
                window,
                hasIncompatibleUnits,
                summarize(compatible),
                points);
    }

    private static @Nullable HistorySummaryView summarize(List<DailyPriceMeans.Observation> compatible) {
        if (compatible.isEmpty()) {
            return null;
        }
        List<DailyPriceMeans.DailyPoint> daily = DailyPriceMeans.aggregateByDay(compatible);
        BigDecimal min = compatible.getFirst().normalizedUnitPrice();
        BigDecimal max = min;
        for (DailyPriceMeans.Observation obs : compatible) {
            if (obs.normalizedUnitPrice().compareTo(min) < 0) {
                min = obs.normalizedUnitPrice();
            }
            if (obs.normalizedUnitPrice().compareTo(max) > 0) {
                max = obs.normalizedUnitPrice();
            }
        }
        BigDecimal variation = DailyPriceMeans.variationPercentRounded(daily);
        return new HistorySummaryView(
                daily.getFirst().date(),
                daily.getLast().date(),
                formatPrice(daily.getFirst().meanPrice()),
                formatPrice(daily.getLast().meanPrice()),
                formatPrice(min),
                formatPrice(max),
                variation == null ? null : variation.toPlainString());
    }

    private static String formatPrice(BigDecimal value) {
        return value.setScale(PRICE_SCALE, RoundingMode.HALF_EVEN).toPlainString();
    }
}
