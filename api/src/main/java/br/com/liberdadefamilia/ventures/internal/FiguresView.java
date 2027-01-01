package br.com.liberdadefamilia.ventures.internal;

import br.com.liberdadefamilia.shared.Money;
import br.com.liberdadefamilia.ventures.domain.BreakEven;
import br.com.liberdadefamilia.ventures.domain.PaybackState;
import br.com.liberdadefamilia.ventures.domain.PeriodKind;
import br.com.liberdadefamilia.ventures.domain.ProductFigures;
import br.com.liberdadefamilia.ventures.domain.RoiState;
import br.com.liberdadefamilia.ventures.domain.VentureFigures;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Currency;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The figures of a project as the API answers them (D9): money as {@link Money}, percentages as text with 1 decimal,
 * and no number where the state says there is none.
 */
record FiguresView(
        PeriodKind periodKind,
        Money initialInvestment,
        Money fixedMonthly,
        Money plannedRevenue,
        Money cardFee,
        Money plannedCost,
        Money totalMargin,
        Money monthlyProfit,

        @Nullable @Schema(nullable = true, requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        Money profitPayingLabour,

        @Nullable @Schema(nullable = true, requiredMode = Schema.RequiredMode.NOT_REQUIRED, example = "710.0")
        String roi12mPercent,

        RoiState roiState,

        @Nullable @Schema(nullable = true, requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        Long paybackMonths,

        @Nullable @Schema(nullable = true, requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        Long paybackUnits,

        @Nullable @Schema(nullable = true, requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        Money investmentPerUnit,

        PaybackState paybackState,
        BreakEvenView breakEven,
        List<ProductFiguresView> products) {

    static FiguresView of(VentureFigures figures, Currency currency) {
        BreakEven breakEven = figures.breakEven();
        return new FiguresView(
                figures.periodKind(),
                money(figures.initialInvestment(), currency),
                money(figures.fixedMonthly(), currency),
                money(figures.plannedRevenue(), currency),
                money(figures.cardFee(), currency),
                money(figures.plannedCost(), currency),
                money(figures.totalMargin(), currency),
                money(figures.monthlyProfit(), currency),
                figures.profitPayingLabour() == null ? null : money(figures.profitPayingLabour(), currency),
                text(figures.roi12mPercent()),
                figures.roiState(),
                figures.paybackMonths(),
                figures.paybackUnits(),
                figures.investmentPerUnit() == null ? null : money(figures.investmentPerUnit(), currency),
                figures.paybackState(),
                new BreakEvenView(
                        breakEven.state(),
                        breakEven.revenue() == null ? null : money(breakEven.revenue(), currency),
                        text(breakEven.weightedMarginPercent())),
                figures.products().stream()
                        .map(product -> productOf(product, currency))
                        .toList());
    }

    private static ProductFiguresView productOf(ProductFigures product, Currency currency) {
        return new ProductFiguresView(
                money(product.unitCost(), currency),
                money(product.margin(), currency),
                product.marginPercent().toPlainString(),
                product.priceCoversCost(),
                product.breakEvenUnits(),
                money(product.labourPerUnit(), currency),
                product.marginPayingLabour() == null ? null : money(product.marginPayingLabour(), currency),
                product.suggestedPrice() == null ? null : money(product.suggestedPrice(), currency),
                product.priceMarginPercent().toPlainString());
    }

    private static Money money(BigDecimal value, Currency currency) {
        return Money.of(value.setScale(2, RoundingMode.HALF_EVEN), currency);
    }

    private static @Nullable String text(@Nullable BigDecimal percent) {
        return percent == null ? null : percent.toPlainString();
    }
}
