package br.com.liberdadefamilia.ventures.domain;

import static br.com.liberdadefamilia.ventures.domain.RecipePer.BATCH;
import static br.com.liberdadefamilia.ventures.domain.RecipePer.UNIT;
import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class RecipeCalculatorTest {

    private static RecipeLine line(String quantity, String packageQuantity, String packagePrice, RecipePer per) {
        return new RecipeLine(
                new BigDecimal(quantity), new BigDecimal(packageQuantity), new BigDecimal(packagePrice), per);
    }

    private static List<RecipeLine> sketchLines() {
        return List.of(
                line("250", "500", "29.90", BATCH),
                line("500", "1000", "6.00", BATCH),
                line("500", "1000", "44.10", BATCH),
                line("1", "25", "24.00", UNIT));
    }

    @Test
    void lineCostIsQuantityTimesPricePerMeasure() {
        assertThat(RecipeCalculator.lineCost(line("250", "500", "29.90", BATCH)))
                .isEqualByComparingTo("14.95");
    }

    @Test
    void unitCostAppliesLossOnlyToBatchLines() {
        assertThat(RecipeCalculator.unitCost(sketchLines(), 4, new BigDecimal("5.0")))
                .isEqualTo(new BigDecimal("11.4600"));
    }

    @Test
    void labourPerUnitSplitsTheMinutesByTheYield() {
        assertThat(RecipeCalculator.labourPerUnit(new BigDecimal("15"), 45, 4)).isEqualTo(new BigDecimal("2.8125"));
    }

    @Test
    void suggestedPriceRoundsUpToFiftyCents() {
        assertThat(RecipeCalculator.suggestedPrice(
                        new BigDecimal("14.2725"), new BigDecimal("3.0"), new BigDecimal("50.0")))
                .contains(new BigDecimal("30.50"));
    }

    @Test
    void suggestedPriceOnAnExactMultipleStays() {
        assertThat(RecipeCalculator.suggestedPrice(new BigDecimal("10"), BigDecimal.ZERO, new BigDecimal("50.0")))
                .contains(new BigDecimal("20.00"));
    }

    @Test
    void noSuggestionWhenFeeAndMarginReachHundred() {
        assertThat(RecipeCalculator.suggestedPrice(BigDecimal.ONE, new BigDecimal("10.0"), new BigDecimal("90.0")))
                .isEmpty();
    }

    @Test
    void marginOfTheChosenPrice() {
        assertThat(RecipeCalculator.priceMarginPercent(
                        new BigDecimal("29.90"), new BigDecimal("3.0"), new BigDecimal("14.2725")))
                .isEqualTo(new BigDecimal("49.3"));
    }

    @Test
    void zeroLossAndOnlyUnitLines() {
        List<RecipeLine> onlyUnit = List.of(line("2", "10", "5.00", UNIT), line("1", "25", "24.00", UNIT));

        assertThat(RecipeCalculator.unitCost(onlyUnit, 4, BigDecimal.ZERO)).isEqualTo(new BigDecimal("1.9600"));
        assertThat(RecipeCalculator.unitCost(onlyUnit, 1, BigDecimal.ZERO)).isEqualTo(new BigDecimal("1.9600"));
    }
}
