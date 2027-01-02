package br.com.liberdadefamilia.markets.internal;

import br.com.liberdadefamilia.indicators.InflationReference;
import br.com.liberdadefamilia.indicators.InflationSnapshot;
import br.com.liberdadefamilia.markets.domain.BasketInflationCalculator;
import br.com.liberdadefamilia.markets.domain.ProductUnit;
import br.com.liberdadefamilia.markets.internal.MarketViews.BasketInflationView;
import br.com.liberdadefamilia.markets.internal.MarketViews.InflationProductView;
import br.com.liberdadefamilia.markets.internal.MarketViews.IpcaStatus;
import br.com.liberdadefamilia.workspace.ModuleKey;
import br.com.liberdadefamilia.workspace.Modules;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Computes the family's 12-month personal basket variation beside the official {@code IPCA_12M}. */
@Service
class BasketInflationService {

    private static final ZoneId ZONE = ZoneId.of("America/Sao_Paulo");
    private static final String WINDOW_12M = "12m";

    private final PriceRepository prices;
    private final Modules modules;
    private final InflationReference inflationReference;
    private final Clock clock;

    BasketInflationService(
            PriceRepository prices, Modules modules, InflationReference inflationReference, Clock clock) {
        this.prices = prices;
        this.modules = modules;
        this.inflationReference = inflationReference;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    BasketInflationView inflation(UUID workspaceId, String window) {
        if (!WINDOW_12M.equals(window)) {
            throw HistoryException.invalidWindow();
        }
        LocalDate periodEnd = LocalDate.now(clock.withZone(ZONE));
        LocalDate periodStart = periodEnd.minusMonths(12);
        BasketInflationCalculator.Result result = computeInRange(workspaceId, periodStart, periodEnd);

        IpcaStatus ipcaStatus;
        InflationSnapshot ipca12m = null;
        if (!modules.isEnabled(workspaceId, ModuleKey.INDICATORS)) {
            ipcaStatus = IpcaStatus.MODULE_OFF;
        } else {
            Optional<InflationSnapshot> latest = inflationReference.latestIpca12m();
            if (latest.isEmpty()) {
                ipcaStatus = IpcaStatus.UNAVAILABLE;
            } else {
                ipca12m = latest.get();
                ipcaStatus = ipca12m.stale() ? IpcaStatus.STALE : IpcaStatus.OK;
            }
        }

        List<InflationProductView> products = result.products().stream()
                .map(each -> new InflationProductView(
                        each.productId(),
                        each.productName(),
                        each.canonicalUnit(),
                        each.firstDate(),
                        each.firstPrice().toPlainString(),
                        each.lastDate(),
                        each.lastPrice().toPlainString(),
                        each.spanDays(),
                        each.variationPercent().toPlainString()))
                .toList();

        return new BasketInflationView(
                WINDOW_12M,
                periodStart,
                periodEnd,
                result.status(),
                result.methodology(),
                result.personalVariationPercent() == null
                        ? null
                        : result.personalVariationPercent().toPlainString(),
                result.comparableCount(),
                result.requiredCount(),
                result.excludedShortSpanCount(),
                result.incompatibleProductCount(),
                ipcaStatus,
                ipca12m,
                products);
    }

    BasketInflationCalculator.Result compute12m(UUID workspaceId) {
        LocalDate periodEnd = LocalDate.now(clock.withZone(ZONE));
        LocalDate periodStart = periodEnd.minusMonths(12);
        return computeInRange(workspaceId, periodStart, periodEnd);
    }

    private BasketInflationCalculator.Result computeInRange(
            UUID workspaceId, LocalDate periodStart, LocalDate periodEnd) {
        List<PriceRepository.WorkspacePriceRow> rows =
                prices.workspacePricesInWindow(workspaceId, periodStart, periodEnd);
        return BasketInflationCalculator.compute(groupByProduct(rows));
    }

    private static List<BasketInflationCalculator.ProductSample> groupByProduct(
            List<PriceRepository.WorkspacePriceRow> rows) {
        Map<UUID, BasketInflationCalculator.ProductSample> samples = new LinkedHashMap<>();
        for (PriceRepository.WorkspacePriceRow row : rows) {
            BasketInflationCalculator.ProductSample existing = samples.computeIfAbsent(
                    row.productId(),
                    id -> new BasketInflationCalculator.ProductSample(
                            id, row.productName(), ProductUnit.valueOf(row.productUnit()), new ArrayList<>()));
            existing.entries()
                    .add(new BasketInflationCalculator.PriceEntry(
                            row.observedOn(), row.unitPrice(), ProductUnit.valueOf(row.unit())));
        }
        return List.copyOf(samples.values());
    }
}
