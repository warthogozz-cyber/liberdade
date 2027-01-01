package br.com.liberdadefamilia.ventures.internal;

import br.com.liberdadefamilia.ledger.VentureProductSale;
import br.com.liberdadefamilia.shared.Money;
import br.com.liberdadefamilia.ventures.domain.ActualVsPlannedResult;
import br.com.liberdadefamilia.ventures.domain.Comparison;
import br.com.liberdadefamilia.ventures.domain.MonthRow;
import br.com.liberdadefamilia.ventures.domain.PaybackState;
import br.com.liberdadefamilia.ventures.domain.PeriodKind;
import br.com.liberdadefamilia.ventures.domain.RealPayback;
import br.com.liberdadefamilia.ventures.domain.RealPaybackState;
import br.com.liberdadefamilia.ventures.domain.VentureFigures;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Currency;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * What really happened in a project against what it planned (D4): money as {@link Money}, the last months newest
 * first, the sums over the whole period, the product sales breakdown, and the real payback. A planned figure is absent
 * outside the planned period.
 */
record ActualVsPlannedView(
        PeriodKind periodKind,

        @Nullable @Schema(nullable = true, requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        LocalDate seasonStartsOn,

        @Nullable @Schema(nullable = true, requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        LocalDate seasonEndsOn,

        List<MonthView> months,
        TotalsView totals,
        PlannedView planned,
        RealView real,
        List<ProductSaleView> productSales,
        Money otherIncome,
        String currency) {

    record ProductSaleView(
            UUID productId,
            String productName,
            int unitsSold,

            @Nullable @Schema(nullable = true, requiredMode = Schema.RequiredMode.NOT_REQUIRED)
            Integer plannedUnits,

            Money revenue) {}

    record MonthView(
            YearMonth month,
            Money income,
            Money expense,
            Money result,

            @Nullable @Schema(nullable = true, requiredMode = Schema.RequiredMode.NOT_REQUIRED)
            Money plannedIncome,

            @Nullable @Schema(nullable = true, requiredMode = Schema.RequiredMode.NOT_REQUIRED)
            Money plannedCost,

            @Nullable @Schema(nullable = true, requiredMode = Schema.RequiredMode.NOT_REQUIRED)
            Money plannedResult,

            @Nullable @Schema(nullable = true, requiredMode = Schema.RequiredMode.NOT_REQUIRED)
            Comparison comparison,

            @Nullable @Schema(nullable = true, requiredMode = Schema.RequiredMode.NOT_REQUIRED)
            Money difference,

            List<ProductSaleView> productSales,
            Money otherIncome) {}

    record TotalsView(
            Money income,
            Money expense,
            Money result,

            @Nullable @Schema(nullable = true, requiredMode = Schema.RequiredMode.NOT_REQUIRED)
            Money plannedIncome,

            @Nullable @Schema(nullable = true, requiredMode = Schema.RequiredMode.NOT_REQUIRED)
            Money plannedCost,

            @Nullable @Schema(nullable = true, requiredMode = Schema.RequiredMode.NOT_REQUIRED)
            Money plannedResult,

            @Nullable @Schema(nullable = true, requiredMode = Schema.RequiredMode.NOT_REQUIRED)
            Comparison comparison,

            @Nullable @Schema(nullable = true, requiredMode = Schema.RequiredMode.NOT_REQUIRED)
            Money difference) {}

    record PlannedView(
            Money initialInvestment,

            @Nullable @Schema(nullable = true, requiredMode = Schema.RequiredMode.NOT_REQUIRED)
            Long paybackMonths,

            @Nullable @Schema(nullable = true, requiredMode = Schema.RequiredMode.NOT_REQUIRED)
            Long paybackUnits,

            PaybackState paybackState) {}

    record RealView(
            RealPaybackState state,

            @Nullable @Schema(nullable = true, requiredMode = Schema.RequiredMode.NOT_REQUIRED)
            Money investment,

            @Nullable @Schema(nullable = true, requiredMode = Schema.RequiredMode.NOT_REQUIRED)
            Integer months,

            @Nullable @Schema(nullable = true, requiredMode = Schema.RequiredMode.NOT_REQUIRED)
            Integer units,

            @Nullable @Schema(nullable = true, requiredMode = Schema.RequiredMode.NOT_REQUIRED)
            Money missing) {}

    static ActualVsPlannedView of(
            PeriodKind periodKind,
            @Nullable LocalDate seasonStartsOn,
            @Nullable LocalDate seasonEndsOn,
            List<StoredVenture.Product> products,
            List<VentureProductSale> sales,
            ActualVsPlannedResult result,
            VentureFigures planned,
            Currency currency,
            YearMonth cutoffMonth) {
        Map<YearMonth, Map<UUID, VentureProductSale>> byMonth = new HashMap<>();
        Map<UUID, Integer> totalUnits = new HashMap<>();
        Map<UUID, BigDecimal> totalRevenue = new HashMap<>();
        for (VentureProductSale sale : sales) {
            if (sale.month().isAfter(cutoffMonth)) {
                continue;
            }
            byMonth.computeIfAbsent(sale.month(), ignored -> new HashMap<>()).put(sale.productId(), sale);
            totalUnits.merge(sale.productId(), sale.units(), Integer::sum);
            totalRevenue.merge(sale.productId(), sale.revenue(), BigDecimal::add);
        }

        ActualVsPlannedResult.Totals totals = result.totals();
        RealPayback real = result.real();
        boolean isSeason = periodKind == PeriodKind.SEASON;
        List<MonthView> months = result.months().stream()
                .map(row -> monthOf(row, products, byMonth.getOrDefault(row.month(), Map.of()), isSeason, currency))
                .toList();

        int plannedMonths = (int) result.months().stream()
                .filter(row -> row.plannedResult() != null)
                .count();
        List<ProductSaleView> totalProductSales = products.stream()
                .map(product -> {
                    @Nullable Integer plannedUnits;
                    if (isSeason) {
                        plannedUnits = product.plannedUnitsMonth();
                    } else if (plannedMonths > 0) {
                        plannedUnits = product.plannedUnitsMonth() * plannedMonths;
                    } else {
                        plannedUnits = null;
                    }
                    return new ProductSaleView(
                            product.id(),
                            product.name(),
                            totalUnits.getOrDefault(product.id(), 0),
                            plannedUnits,
                            Money.of(round2(totalRevenue.getOrDefault(product.id(), BigDecimal.ZERO)), currency));
                })
                .toList();
        BigDecimal summedProductRevenue = totalProductSales.stream()
                .map(item -> item.revenue().amount())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        Money otherIncome = Money.of(round2(totals.income().subtract(summedProductRevenue)), currency);

        return new ActualVsPlannedView(
                periodKind,
                seasonStartsOn,
                seasonEndsOn,
                months,
                new TotalsView(
                        money(totals.income(), currency),
                        money(totals.expense(), currency),
                        money(totals.result(), currency),
                        money(totals.plannedIncome(), currency),
                        money(totals.plannedCost(), currency),
                        money(totals.plannedResult(), currency),
                        totals.comparison(),
                        money(totals.difference(), currency)),
                new PlannedView(
                        Money.of(planned.initialInvestment(), currency),
                        planned.paybackMonths(),
                        planned.paybackUnits(),
                        planned.paybackState()),
                new RealView(
                        real.state(),
                        money(real.investment(), currency),
                        real.months(),
                        real.units(),
                        money(real.missing(), currency)),
                totalProductSales,
                otherIncome,
                currency.getCurrencyCode());
    }

    private static MonthView monthOf(
            MonthRow row,
            List<StoredVenture.Product> products,
            Map<UUID, VentureProductSale> monthSales,
            boolean isSeason,
            Currency currency) {
        boolean inPlan = !isSeason && row.plannedResult() != null;
        List<ProductSaleView> productSales = products.stream()
                .map(product -> {
                    VentureProductSale sale = monthSales.get(product.id());
                    return new ProductSaleView(
                            product.id(),
                            product.name(),
                            sale == null ? 0 : sale.units(),
                            inPlan ? product.plannedUnitsMonth() : null,
                            Money.of(round2(sale == null ? BigDecimal.ZERO : sale.revenue()), currency));
                })
                .toList();
        BigDecimal summed =
                productSales.stream().map(item -> item.revenue().amount()).reduce(BigDecimal.ZERO, BigDecimal::add);
        Money otherIncome = Money.of(round2(row.income().subtract(summed)), currency);
        return new MonthView(
                row.month(),
                Money.of(row.income(), currency),
                Money.of(row.expense(), currency),
                Money.of(row.result(), currency),
                money(row.plannedIncome(), currency),
                money(row.plannedCost(), currency),
                money(row.plannedResult(), currency),
                row.comparison(),
                money(row.difference(), currency),
                productSales,
                otherIncome);
    }

    private static BigDecimal round2(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_EVEN);
    }

    private static @Nullable Money money(@Nullable BigDecimal amount, Currency currency) {
        return amount == null ? null : Money.of(amount, currency);
    }
}
