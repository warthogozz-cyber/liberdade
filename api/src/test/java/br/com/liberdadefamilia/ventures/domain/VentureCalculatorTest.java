package br.com.liberdadefamilia.ventures.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class VentureCalculatorTest {

    private static CostLine cost(String amount) {
        return new CostLine(new BigDecimal(amount));
    }

    private static ProductLine product(String cost, String price, int units) {
        return new ProductLine(new BigDecimal(cost), new BigDecimal(price), units);
    }

    private static VentureFigures calc(List<CostLine> initial, List<CostLine> fixed, ProductLine... products) {
        return VentureCalculator.calculate(initial, fixed, List.of(products));
    }

    private static String s(BigDecimal value) {
        return value.toPlainString();
    }

    @Test
    void prdExample() {
        VentureFigures f = calc(List.of(cost("800.00")), List.of(cost("270.00")), product("1.80", "4.50", 300));

        ProductFigures p = f.products().get(0);
        assertThat(s(p.margin())).isEqualTo("2.70");
        assertThat(s(p.marginPercent())).isEqualTo("60.0");
        assertThat(p.priceCoversCost()).isTrue();
        assertThat(f.breakEven().state()).isEqualTo(BreakEvenState.OK);
        assertThat(p.breakEvenUnits()).isEqualTo(100L);
        assertThat(s(f.breakEven().revenue())).isEqualTo("450.00");
        assertThat(s(f.breakEven().weightedMarginPercent())).isEqualTo("60.0");
        assertThat(s(f.plannedRevenue())).isEqualTo("1350.00");
        assertThat(s(f.plannedCost())).isEqualTo("810.00");
        assertThat(s(f.totalMargin())).isEqualTo("810.00");
        assertThat(s(f.monthlyProfit())).isEqualTo("540.00");
        assertThat(f.paybackState()).isEqualTo(PaybackState.MONTHS);
        assertThat(f.paybackMonths()).isEqualTo(2L);
        assertThat(f.roiState()).isEqualTo(RoiState.OK);
        assertThat(s(f.roi12mPercent())).isEqualTo("710.0");
        assertThat(s(f.initialInvestment())).isEqualTo("800.00");
        assertThat(s(f.fixedMonthly())).isEqualTo("270.00");
    }

    @Test
    void breakEvenRoundsUp() {
        VentureFigures f = calc(List.of(), List.of(cost("100.00")), product("1.00", "4.00", 0));

        assertThat(f.products().get(0).breakEvenUnits()).isEqualTo(34L);
        assertThat(s(f.breakEven().revenue())).isEqualTo("136.00");
    }

    @Test
    void singleProductIgnoresPlannedUnits() {
        VentureFigures f = calc(List.of(cost("800.00")), List.of(cost("270.00")), product("1.80", "4.50", 0));

        assertThat(f.products().get(0).breakEvenUnits()).isEqualTo(100L);
        assertThat(s(f.breakEven().revenue())).isEqualTo("450.00");
        assertThat(s(f.monthlyProfit())).isEqualTo("-270.00");
        assertThat(f.paybackState()).isEqualTo(PaybackState.NEVER);
        assertThat(f.paybackMonths()).isNull();
    }

    @Test
    void twoProductsUseTheMix() {
        VentureFigures f =
                calc(List.of(), List.of(cost("300.00")), product("2.00", "5.00", 100), product("1.00", "2.00", 100));

        assertThat(s(f.totalMargin())).isEqualTo("400.00");
        assertThat(s(f.plannedRevenue())).isEqualTo("700.00");
        assertThat(s(f.breakEven().weightedMarginPercent())).isEqualTo("57.1");
        assertThat(s(f.breakEven().revenue())).isEqualTo("525.00");
        assertThat(f.products().get(0).breakEvenUnits()).isEqualTo(75L);
        assertThat(f.products().get(1).breakEvenUnits()).isEqualTo(75L);
    }

    @Test
    void negativeMarginProductInMix() {
        VentureFigures f =
                calc(List.of(), List.of(cost("100.00")), product("1.00", "3.00", 100), product("5.00", "4.00", 50));

        ProductFigures b = f.products().get(1);
        assertThat(b.priceCoversCost()).isFalse();
        assertThat(s(b.margin())).isEqualTo("-1.00");
        assertThat(s(f.totalMargin())).isEqualTo("150.00");
        assertThat(f.products().get(0).breakEvenUnits()).isEqualTo(67L);
        assertThat(b.breakEvenUnits()).isEqualTo(34L);
    }

    @Test
    void mixWithoutPlannedUnits() {
        VentureFigures f =
                calc(List.of(), List.of(cost("100.00")), product("1.00", "3.00", 0), product("1.00", "2.00", 0));

        assertThat(f.breakEven().state()).isEqualTo(BreakEvenState.NEEDS_PLANNED_UNITS);
        assertThat(f.breakEven().revenue()).isNull();
        assertThat(f.breakEven().weightedMarginPercent()).isNull();
        assertThat(f.products()).allSatisfy(p -> assertThat(p.breakEvenUnits()).isNull());
    }

    @Test
    void totalMarginNotPositive() {
        VentureFigures f =
                calc(List.of(), List.of(cost("100.00")), product("1.00", "2.00", 10), product("5.00", "4.00", 10));

        assertThat(s(f.totalMargin())).isEqualTo("0.00");
        assertThat(f.breakEven().state()).isEqualTo(BreakEvenState.NO_BREAK_EVEN);
        assertThat(f.paybackState()).isEqualTo(PaybackState.NEVER);
    }

    @Test
    void singleProductPriceBelowCost() {
        VentureFigures f = calc(List.of(), List.of(cost("100.00")), product("5.00", "4.00", 10));

        assertThat(f.breakEven().state()).isEqualTo(BreakEvenState.NO_BREAK_EVEN);
        assertThat(f.products().get(0).priceCoversCost()).isFalse();
        assertThat(f.products().get(0).breakEvenUnits()).isNull();
    }

    @Test
    void noProducts() {
        VentureFigures f = calc(List.of(cost("50.00")), List.of(cost("120.00")));

        assertThat(f.breakEven().state()).isEqualTo(BreakEvenState.NO_PRODUCTS);
        assertThat(f.products()).isEmpty();
        assertThat(s(f.monthlyProfit())).isEqualTo("-120.00");
    }

    @Test
    void zeroFixedCosts() {
        VentureFigures f = calc(List.of(), List.of(), product("1.80", "4.50", 300));

        assertThat(f.products().get(0).breakEvenUnits()).isEqualTo(0L);
        assertThat(s(f.breakEven().revenue())).isEqualTo("0.00");
    }

    @Test
    void zeroInvestment() {
        VentureFigures f = calc(List.of(), List.of(cost("270.00")), product("1.80", "4.50", 300));

        assertThat(f.roiState()).isEqualTo(RoiState.NO_INVESTMENT);
        assertThat(f.roi12mPercent()).isNull();
        assertThat(f.paybackMonths()).isEqualTo(1L);
    }

    @Test
    void paybackAtLeastOneMonth() {
        VentureFigures f = calc(List.of(cost("100.00")), List.of(cost("270.00")), product("1.80", "4.50", 300));

        assertThat(s(f.monthlyProfit())).isEqualTo("540.00");
        assertThat(f.paybackMonths()).isEqualTo(1L);
    }

    @Test
    void negativeRoiIsReported() {
        VentureFigures f = calc(List.of(cost("10000.00")), List.of(cost("1250.00")), product("0.00", "4.50", 300));

        assertThat(s(f.monthlyProfit())).isEqualTo("100.00");
        assertThat(s(f.roi12mPercent())).isEqualTo("-88.0");
    }

    @Test
    void roundsHalfEven() {
        VentureFigures a = calc(List.of(cost("0.125")), List.of(cost("0.135")), product("87.75", "100", 1));
        VentureFigures b = calc(List.of(), List.of(), product("87.65", "100", 1));

        assertThat(s(a.products().get(0).marginPercent())).isEqualTo("12.2");
        assertThat(s(b.products().get(0).marginPercent())).isEqualTo("12.4");
        assertThat(s(a.initialInvestment())).isEqualTo("0.12");
        assertThat(s(a.fixedMonthly())).isEqualTo("0.14");
    }

    @Test
    void singleProductZeroMarginDoesNotCoverCost() {
        VentureFigures f = calc(List.of(), List.of(cost("100.00")), product("4.00", "4.00", 10));

        assertThat(f.breakEven().state()).isEqualTo(BreakEvenState.NO_BREAK_EVEN);
        assertThat(f.products().get(0).priceCoversCost()).isFalse();
    }

    @Test
    void mixProductWithZeroMarginDoesNotCoverCost() {
        VentureFigures f =
                calc(List.of(), List.of(cost("100.00")), product("1.00", "3.00", 100), product("4.00", "4.00", 50));

        assertThat(f.products().get(0).priceCoversCost()).isTrue();
        assertThat(f.products().get(1).priceCoversCost()).isFalse();
    }

    @Test
    void mixWithZeroFixedCosts() {
        VentureFigures f = calc(List.of(), List.of(), product("2.00", "5.00", 100), product("1.00", "2.00", 100));

        assertThat(f.breakEven().state()).isEqualTo(BreakEvenState.OK);
        assertThat(s(f.breakEven().revenue())).isEqualTo("0.00");
        assertThat(f.products()).allSatisfy(p -> assertThat(p.breakEvenUnits()).isEqualTo(0L));
    }

    @Test
    void maximumInputsDoNotOverflow() {
        List<CostLine> twenty = java.util.Collections.nCopies(20, cost("999999999.99"));

        VentureFigures payback = calc(twenty, List.of(), product("0.00", "0.01", 1));
        assertThat(s(payback.monthlyProfit())).isEqualTo("0.01");
        assertThat(payback.paybackMonths()).isEqualTo(1_999_999_999_980L);

        VentureFigures mix = calc(List.of(), twenty, product("0.01", "0.02", 1), product("1.00", "1.00", 1_000_000));
        assertThat(s(mix.totalMargin())).isEqualTo("0.01");
        assertThat(mix.products().get(0).breakEvenUnits()).isEqualTo(1_999_999_999_980L);
        assertThat(mix.products().get(1).breakEvenUnits()).isEqualTo(1_999_999_999_980_000_000L);
    }

    @Test
    void withoutFeeAndLabourFiguresAreUnchanged() {
        List<CostLine> initial = List.of(cost("800.00"));
        List<CostLine> fixed = List.of(cost("270.00"));
        List<ProductLine> products = List.of(product("1.80", "4.50", 300));

        VentureFigures old = VentureCalculator.calculate(initial, fixed, products);
        VentureFigures withNone = VentureCalculator.calculate(initial, fixed, products, Pricing.NONE);

        assertThat(withNone).isEqualTo(old);
        assertThat(s(withNone.cardFee())).isEqualTo("0.00");
        assertThat(withNone.profitPayingLabour()).isNull();
        assertThat(withNone.products().get(0).marginPayingLabour()).isNull();
        assertThat(s(withNone.products().get(0).labourPerUnit())).isEqualTo("0.0000");

        List<CostLine> mixFixed = List.of(cost("300.00"));
        List<ProductLine> mixProducts = List.of(product("2.00", "5.00", 100), product("1.00", "2.00", 100));
        assertThat(VentureCalculator.calculate(List.of(), mixFixed, mixProducts, Pricing.NONE))
                .isEqualTo(VentureCalculator.calculate(List.of(), mixFixed, mixProducts));
    }

    @Test
    void cardFeeIsASeparateCost() {
        Pricing pricing = new Pricing(BigDecimal.ZERO, new BigDecimal("3.0"), new BigDecimal("50.0"));
        VentureFigures f = VentureCalculator.calculate(
                List.of(), List.of(cost("500.00")), List.of(product("10.00", "30.00", 100)), pricing);

        assertThat(s(f.plannedRevenue())).isEqualTo("3000.00");
        assertThat(s(f.cardFee())).isEqualTo("90.00");
        assertThat(s(f.plannedCost())).isEqualTo("1590.00");
        assertThat(s(f.monthlyProfit())).isEqualTo("1410.00");
        assertThat(s(f.products().get(0).margin())).isEqualTo("19.10");
        assertThat(f.products().get(0).breakEvenUnits()).isEqualTo(27L);
    }

    @Test
    void labourDoesNotMoveBreakEvenButShowsTheSurplus() {
        Pricing pricing = new Pricing(new BigDecimal("15"), new BigDecimal("3.0"), new BigDecimal("50.0"));
        ProductLine line =
                new ProductLine(new BigDecimal("10.00"), new BigDecimal("30.00"), 100, new BigDecimal("2.8125"));

        VentureFigures f = VentureCalculator.calculate(List.of(), List.of(cost("500.00")), List.of(line), pricing);

        assertThat(f.products().get(0).breakEvenUnits()).isEqualTo(27L);
        assertThat(s(f.products().get(0).marginPayingLabour())).isEqualTo("16.2875");
        assertThat(s(f.profitPayingLabour())).isEqualTo("1128.75");
    }

    @Test
    void suggestionAndPriceMarginPerProduct() {
        Pricing pricing = new Pricing(new BigDecimal("15"), new BigDecimal("3.0"), new BigDecimal("50.0"));
        ProductLine line =
                new ProductLine(new BigDecimal("11.46"), new BigDecimal("29.90"), 10, new BigDecimal("2.8125"));

        VentureFigures f = VentureCalculator.calculate(List.of(), List.of(), List.of(line), pricing);
        ProductFigures p = f.products().get(0);

        assertThat(s(p.suggestedPrice())).isEqualTo("30.50");
        assertThat(s(p.priceMarginPercent())).isEqualTo("49.3");
    }

    @Test
    void noSuggestionWhenFeeAndMarginReachHundred() {
        Pricing pricing = new Pricing(BigDecimal.ZERO, new BigDecimal("10.0"), new BigDecimal("90.0"));
        VentureFigures f =
                VentureCalculator.calculate(List.of(), List.of(), List.of(product("10.00", "30.00", 10)), pricing);

        assertThat(f.products().get(0).suggestedPrice()).isNull();
    }

    @Test
    void monthlyVentureRemainsUnchanged() {
        List<CostLine> initial = List.of(cost("800.00"));
        List<CostLine> fixed = List.of(cost("270.00"));
        List<ProductLine> products = List.of(product("1.80", "4.50", 300));
        Pricing pricing = new Pricing(new BigDecimal("15.00"), new BigDecimal("3.0"), new BigDecimal("50.0"));

        VentureFigures implicit = VentureCalculator.calculate(initial, fixed, products, pricing);
        VentureFigures explicit = VentureCalculator.calculate(initial, fixed, products, pricing, PeriodKind.MONTHLY);

        assertThat(explicit).isEqualTo(implicit);
        assertThat(explicit.periodKind()).isEqualTo(PeriodKind.MONTHLY);
        assertThat(explicit.investmentPerUnit()).isNull();
        assertThat(explicit.paybackUnits()).isNull();
    }

    @Test
    void christmasSeasonBreakEvenIs19Units() {
        Pricing pricing = new Pricing(new BigDecimal("15.00"), new BigDecimal("3.0"), new BigDecimal("50.0"));
        ProductLine chocotone =
                new ProductLine(new BigDecimal("11.5800"), new BigDecimal("33.00"), 100, new BigDecimal("3.7500"));

        VentureFigures f = VentureCalculator.calculate(
                List.of(cost("260.00")), List.of(cost("120.00")), List.of(chocotone), pricing, PeriodKind.SEASON);

        assertThat(f.periodKind()).isEqualTo(PeriodKind.SEASON);
        assertThat(s(f.plannedRevenue())).isEqualTo("3300.00");
        assertThat(s(f.cardFee())).isEqualTo("99.00");
        assertThat(s(f.plannedCost())).isEqualTo("1637.00");
        assertThat(s(f.monthlyProfit())).isEqualTo("1663.00");
        assertThat(s(f.profitPayingLabour())).isEqualTo("1288.00");
        assertThat(f.products().get(0).breakEvenUnits()).isEqualTo(19L);
        assertThat(s(f.breakEven().revenue())).isEqualTo("627.00");
        assertThat(s(f.investmentPerUnit())).isEqualTo("2.60");
        assertThat(s(f.roi12mPercent())).isEqualTo("639.6");
        assertThat(f.paybackState()).isEqualTo(PaybackState.UNITS);
        assertThat(f.paybackUnits()).isEqualTo(19L);
        assertThat(f.paybackMonths()).isNull();
    }

    @Test
    void seasonAt50And150Percent() {
        Pricing pricing = new Pricing(new BigDecimal("15.00"), new BigDecimal("3.0"), new BigDecimal("50.0"));
        ProductLine p50 =
                new ProductLine(new BigDecimal("11.5800"), new BigDecimal("33.00"), 50, new BigDecimal("3.7500"));
        ProductLine p150 =
                new ProductLine(new BigDecimal("11.5800"), new BigDecimal("33.00"), 150, new BigDecimal("3.7500"));

        VentureFigures f50 = VentureCalculator.calculate(
                List.of(cost("260.00")), List.of(cost("120.00")), List.of(p50), pricing, PeriodKind.SEASON);
        VentureFigures f150 = VentureCalculator.calculate(
                List.of(cost("260.00")), List.of(cost("120.00")), List.of(p150), pricing, PeriodKind.SEASON);

        assertThat(s(f50.monthlyProfit())).isEqualTo("641.50");
        assertThat(s(f50.profitPayingLabour())).isEqualTo("454.00");
        assertThat(s(f50.investmentPerUnit())).isEqualTo("5.20");
        assertThat(f50.paybackUnits()).isEqualTo(19L);

        assertThat(s(f150.monthlyProfit())).isEqualTo("2684.50");
        assertThat(s(f150.profitPayingLabour())).isEqualTo("2122.00");
        assertThat(s(f150.investmentPerUnit())).isEqualTo("1.73");
        assertThat(f150.paybackUnits()).isEqualTo(19L);
    }

    @Test
    void seasonBelowBreakEvenNeverPaysBack() {
        Pricing pricing = new Pricing(new BigDecimal("15.00"), new BigDecimal("3.0"), new BigDecimal("50.0"));
        ProductLine p15 =
                new ProductLine(new BigDecimal("11.5800"), new BigDecimal("33.00"), 15, new BigDecimal("3.7500"));

        VentureFigures f = VentureCalculator.calculate(
                List.of(cost("260.00")), List.of(cost("120.00")), List.of(p15), pricing, PeriodKind.SEASON);

        assertThat(s(f.monthlyProfit())).isEqualTo("-73.55");
        assertThat(f.paybackState()).isEqualTo(PaybackState.NEVER);
        assertThat(f.paybackUnits()).isNull();
        assertThat(f.products().get(0).breakEvenUnits()).isEqualTo(19L);
    }

    @Test
    void seasonWithZeroPlannedUnitsDoesNotDivideByZero() {
        Pricing pricing = new Pricing(new BigDecimal("15.00"), new BigDecimal("3.0"), new BigDecimal("50.0"));
        ProductLine single =
                new ProductLine(new BigDecimal("11.5800"), new BigDecimal("33.00"), 0, new BigDecimal("3.7500"));

        VentureFigures f1 = VentureCalculator.calculate(
                List.of(cost("260.00")), List.of(cost("120.00")), List.of(single), pricing, PeriodKind.SEASON);
        assertThat(f1.investmentPerUnit()).isNull();
        assertThat(f1.paybackState()).isEqualTo(PaybackState.NEVER);
        assertThat(f1.paybackUnits()).isNull();
        assertThat(f1.products().get(0).breakEvenUnits()).isEqualTo(19L);

        VentureFigures f2 = VentureCalculator.calculate(
                List.of(cost("260.00")),
                List.of(cost("120.00")),
                List.of(product("10.00", "30.00", 0), product("5.00", "15.00", 0)),
                Pricing.NONE,
                PeriodKind.SEASON);
        assertThat(f2.breakEven().state()).isEqualTo(BreakEvenState.NEEDS_PLANNED_UNITS);
        assertThat(f2.investmentPerUnit()).isNull();
        assertThat(f2.paybackState()).isEqualTo(PaybackState.NEVER);
        assertThat(f2.paybackUnits()).isNull();
    }

    @Test
    void seasonWithMultipleProductsWeightsBreakEven() {
        VentureFigures f = VentureCalculator.calculate(
                List.of(cost("200.00")),
                List.of(cost("100.00")),
                List.of(product("2.00", "5.00", 100), product("1.00", "2.00", 100)),
                Pricing.NONE,
                PeriodKind.SEASON);

        // base = 300, totalMargin = 400, rev = 700
        assertThat(s(f.breakEven().revenue())).isEqualTo("525.00");
        assertThat(f.products().get(0).breakEvenUnits()).isEqualTo(75L);
        assertThat(f.products().get(1).breakEvenUnits()).isEqualTo(75L);
        assertThat(f.paybackState()).isEqualTo(PaybackState.UNITS);
        assertThat(f.paybackUnits()).isEqualTo(150L);
        assertThat(s(f.investmentPerUnit())).isEqualTo("1.00");
    }

    @Test
    void seasonWithoutInvestmentHasNoRoi() {
        VentureFigures f = VentureCalculator.calculate(
                List.of(),
                List.of(cost("100.00")),
                List.of(product("10.00", "30.00", 100)),
                Pricing.NONE,
                PeriodKind.SEASON);

        assertThat(f.roiState()).isEqualTo(RoiState.NO_INVESTMENT);
        assertThat(f.roi12mPercent()).isNull();
        assertThat(s(f.investmentPerUnit())).isEqualTo("0.00");
    }
}
