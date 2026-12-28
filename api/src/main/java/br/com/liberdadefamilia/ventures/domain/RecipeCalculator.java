package br.com.liberdadefamilia.ventures.domain;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.List;
import java.util.Optional;

/** Pure arithmetic for the recipe cost sheet, labour per unit, suggested price and chosen-price margin. */
public final class RecipeCalculator {

    private static final MathContext MC = new MathContext(20, RoundingMode.HALF_EVEN);
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final BigDecimal SIXTY = BigDecimal.valueOf(60);
    private static final BigDecimal TWO = BigDecimal.valueOf(2);

    private RecipeCalculator() {}

    /** Cost of a single recipe line: {@code quantity * (packagePrice / packageQuantity)} without rounding. */
    public static BigDecimal lineCost(RecipeLine line) {
        return line.quantity().multiply(line.packagePrice().divide(line.packageQuantity(), MC), MC);
    }

    /** Unit variable cost: batch lines carry the loss and are split by yield; unit lines are added as-is. */
    public static BigDecimal unitCost(List<RecipeLine> lines, int recipeYield, BigDecimal lossPercent) {
        BigDecimal batch = BigDecimal.ZERO;
        BigDecimal unit = BigDecimal.ZERO;
        for (RecipeLine line : lines) {
            BigDecimal cost = lineCost(line);
            if (line.per() == RecipePer.BATCH) {
                batch = batch.add(cost);
            } else {
                unit = unit.add(cost);
            }
        }
        BigDecimal lossFactor = BigDecimal.ONE.add(lossPercent.divide(HUNDRED, MC));
        BigDecimal batchPerUnit =
                batch.multiply(lossFactor, MC).divide(BigDecimal.valueOf(recipeYield), MC);
        return batchPerUnit.add(unit).setScale(4, RoundingMode.HALF_EVEN);
    }

    /** Labour cost per unit: {@code hourlyRate * minutes / 60 / recipeYield}, rounded to 4 decimals. */
    public static BigDecimal labourPerUnit(BigDecimal hourlyRate, int minutes, int recipeYield) {
        return hourlyRate
                .multiply(BigDecimal.valueOf(minutes), MC)
                .divide(SIXTY, MC)
                .divide(BigDecimal.valueOf(recipeYield), MC)
                .setScale(4, RoundingMode.HALF_EVEN);
    }

    /** Suggested price rounded up to the next multiple of 0.50; empty when fee + margin reaches 100%. */
    public static Optional<BigDecimal> suggestedPrice(
            BigDecimal baseCost, BigDecimal cardFeePercent, BigDecimal targetMarginPercent) {
        BigDecimal divisor = BigDecimal.ONE
                .subtract(cardFeePercent.divide(HUNDRED, MC))
                .subtract(targetMarginPercent.divide(HUNDRED, MC));
        if (divisor.signum() <= 0) {
            return Optional.empty();
        }
        BigDecimal raw = baseCost.divide(divisor, MC);
        BigDecimal rounded =
                raw.multiply(TWO).setScale(0, RoundingMode.CEILING).divide(TWO, 2, RoundingMode.UNNECESSARY);
        return Optional.of(rounded);
    }

    /** Margin percent of the chosen price after card fee and base cost, rounded to 1 decimal. */
    public static BigDecimal priceMarginPercent(BigDecimal price, BigDecimal cardFeePercent, BigDecimal baseCost) {
        BigDecimal netFactor = BigDecimal.ONE.subtract(cardFeePercent.divide(HUNDRED, MC));
        return price.multiply(netFactor, MC)
                .subtract(baseCost)
                .divide(price, MC)
                .multiply(HUNDRED)
                .setScale(1, RoundingMode.HALF_EVEN);
    }
}
