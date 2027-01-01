package br.com.liberdadefamilia.ventures.domain;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/** The figures of a project: totals, break-even, payback and the 12 month return. */
public final class VentureCalculator {

    private static final MathContext MC = new MathContext(20, RoundingMode.HALF_EVEN);
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final BigDecimal TWELVE = BigDecimal.valueOf(12);

    private VentureCalculator() {}

    public static VentureFigures calculate(List<CostLine> initial, List<CostLine> fixed, List<ProductLine> products) {
        return calculate(initial, fixed, products, Pricing.NONE);
    }

    public static VentureFigures calculate(
            List<CostLine> initial, List<CostLine> fixed, List<ProductLine> products, Pricing pricing) {
        return calculate(initial, fixed, products, pricing, PeriodKind.MONTHLY);
    }

    public static VentureFigures calculate(
            List<CostLine> initial,
            List<CostLine> fixed,
            List<ProductLine> products,
            Pricing pricing,
            PeriodKind periodKind) {
        boolean season = periodKind == PeriodKind.SEASON;
        BigDecimal initialInvestment = sum(initial);
        BigDecimal fixedMonthly = sum(fixed);
        BigDecimal baseToRecover = season ? initialInvestment.add(fixedMonthly) : fixedMonthly;
        BigDecimal feeRate = pricing.cardFeePercent().divide(HUNDRED, MC);
        boolean hasHourlyRate = pricing.hourlyRate().signum() > 0;

        BigDecimal revenue = BigDecimal.ZERO;
        BigDecimal variableCost = BigDecimal.ZERO;
        BigDecimal totalMargin = BigDecimal.ZERO;
        BigDecimal totalLabour = BigDecimal.ZERO;
        long plannedTotal = 0;
        for (ProductLine p : products) {
            BigDecimal planned = BigDecimal.valueOf(p.plannedUnitsMonth());
            revenue = revenue.add(planned.multiply(p.unitPrice()));
            variableCost = variableCost.add(planned.multiply(p.unitVariableCost()));
            totalMargin = totalMargin.add(planned.multiply(margin(p, feeRate)));
            totalLabour = totalLabour.add(planned.multiply(p.labourPerUnit()));
            plannedTotal += p.plannedUnitsMonth();
        }
        BigDecimal cardFee = revenue.multiply(feeRate, MC);
        BigDecimal plannedCost = variableCost.add(cardFee).add(baseToRecover);
        BigDecimal profit = revenue.subtract(plannedCost);
        BigDecimal profitPayingLabour = hasHourlyRate ? money(profit.subtract(totalLabour)) : null;

        BreakEvenState state;
        BigDecimal breakEvenRevenue = null;
        BigDecimal weighted = null;
        Long[] breakEvenUnits = new Long[products.size()];
        if (products.isEmpty()) {
            state = BreakEvenState.NO_PRODUCTS;
        } else if (products.size() == 1) {
            ProductLine p = products.get(0);
            BigDecimal margin = margin(p, feeRate);
            if (margin.signum() <= 0) {
                state = BreakEvenState.NO_BREAK_EVEN;
            } else {
                state = BreakEvenState.OK;
                BigDecimal needed = baseToRecover.divide(margin, 0, RoundingMode.CEILING);
                breakEvenUnits[0] = needed.longValueExact();
                breakEvenRevenue = needed.multiply(p.unitPrice());
                weighted = percent(margin, p.unitPrice());
            }
        } else if (plannedTotal == 0) {
            state = BreakEvenState.NEEDS_PLANNED_UNITS;
        } else if (totalMargin.signum() <= 0) {
            state = BreakEvenState.NO_BREAK_EVEN;
        } else {
            state = BreakEvenState.OK;
            breakEvenRevenue = baseToRecover.multiply(revenue).divide(totalMargin, MC);
            weighted = percent(totalMargin, revenue);
            for (int i = 0; i < breakEvenUnits.length; i++) {
                breakEvenUnits[i] = BigDecimal.valueOf(products.get(i).plannedUnitsMonth())
                        .multiply(baseToRecover)
                        .divide(totalMargin, 0, RoundingMode.CEILING)
                        .longValueExact();
            }
        }

        List<ProductFigures> productFigures = new ArrayList<>();
        for (int i = 0; i < products.size(); i++) {
            ProductLine p = products.get(i);
            BigDecimal margin = margin(p, feeRate);
            BigDecimal unitCost = scale4(p.unitVariableCost());
            BigDecimal labour = scale4(p.labourPerUnit());
            BigDecimal marginPayingLabour = hasHourlyRate ? scale4(margin.subtract(labour)) : null;
            BigDecimal baseCost = p.unitVariableCost().add(labour);
            BigDecimal suggestedPrice = RecipeCalculator.suggestedPrice(
                            baseCost, pricing.cardFeePercent(), pricing.targetMarginPercent())
                    .orElse(null);
            BigDecimal priceMargin =
                    RecipeCalculator.priceMarginPercent(p.unitPrice(), pricing.cardFeePercent(), baseCost);
            productFigures.add(new ProductFigures(
                    unitCost,
                    money(margin),
                    percent1(percent(margin, p.unitPrice())),
                    margin.signum() > 0,
                    breakEvenUnits[i],
                    labour,
                    marginPayingLabour,
                    suggestedPrice,
                    priceMargin));
        }

        Long payback = null;
        Long paybackUnits = null;
        PaybackState paybackState = PaybackState.NEVER;
        if (season) {
            if (state == BreakEvenState.OK && plannedTotal > 0) {
                long neededTotal = products.size() == 1
                        ? breakEvenUnits[0]
                        : BigDecimal.valueOf(plannedTotal)
                                .multiply(baseToRecover)
                                .divide(totalMargin, 0, RoundingMode.CEILING)
                                .longValueExact();
                if (plannedTotal >= neededTotal) {
                    paybackState = PaybackState.UNITS;
                    paybackUnits = neededTotal;
                }
            }
        } else if (profit.signum() > 0) {
            paybackState = PaybackState.MONTHS;
            payback = Math.max(
                    1, initialInvestment.divide(profit, 0, RoundingMode.CEILING).longValueExact());
        }

        BigDecimal roi = null;
        RoiState roiState = RoiState.NO_INVESTMENT;
        if (initialInvestment.signum() != 0) {
            roiState = RoiState.OK;
            if (season) {
                roi = percent1(profit.divide(initialInvestment, MC).multiply(HUNDRED));
            } else {
                roi = percent1(TWELVE.multiply(profit)
                        .subtract(initialInvestment)
                        .divide(initialInvestment, MC)
                        .multiply(HUNDRED));
            }
        }

        BigDecimal investmentPerUnit = season && plannedTotal > 0
                ? money(initialInvestment.divide(BigDecimal.valueOf(plannedTotal), MC))
                : null;

        BreakEven breakEven = new BreakEven(
                state,
                breakEvenRevenue == null ? null : money(breakEvenRevenue),
                weighted == null ? null : percent1(weighted));
        return new VentureFigures(
                money(initialInvestment),
                money(fixedMonthly),
                money(revenue),
                money(cardFee),
                money(plannedCost),
                money(totalMargin),
                money(profit),
                profitPayingLabour,
                roi,
                roiState,
                payback,
                paybackState,
                breakEven,
                productFigures,
                periodKind,
                investmentPerUnit,
                paybackUnits);
    }

    private static BigDecimal sum(List<CostLine> lines) {
        BigDecimal total = BigDecimal.ZERO;
        for (CostLine line : lines) {
            total = total.add(line.amount());
        }
        return total;
    }

    private static BigDecimal margin(ProductLine p, BigDecimal feeRate) {
        BigDecimal netFactor = BigDecimal.ONE.subtract(feeRate);
        return p.unitPrice().multiply(netFactor, MC).subtract(p.unitVariableCost());
    }

    private static BigDecimal percent(BigDecimal part, BigDecimal whole) {
        return part.divide(whole, MC).multiply(HUNDRED);
    }

    private static BigDecimal money(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_EVEN);
    }

    private static BigDecimal scale4(BigDecimal value) {
        return value.setScale(4, RoundingMode.HALF_EVEN);
    }

    private static BigDecimal percent1(BigDecimal value) {
        return value.setScale(1, RoundingMode.HALF_EVEN);
    }
}
