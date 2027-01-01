package br.com.liberdadefamilia.ventures.internal;

import java.math.BigDecimal;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** A product of a template: manual unit cost or recipe cost sheet, unit price and planned units. */
public record TemplateProduct(
        String name,
        BigDecimal unitVariableCost,
        BigDecimal unitPrice,
        int plannedUnits,
        CostMode costMode,
        @Nullable Integer recipeYield,
        BigDecimal lossPercent,
        int labourMinutes,
        List<TemplateRecipeLine> recipeLines) {

    public TemplateProduct(String name, BigDecimal unitVariableCost, BigDecimal unitPrice, int plannedUnits) {
        this(
                name,
                unitVariableCost,
                unitPrice,
                plannedUnits,
                CostMode.MANUAL,
                null,
                VentureValidation.DEFAULT_LOSS_PERCENT,
                0,
                List.of());
    }

    public TemplateProduct {
        recipeLines = List.copyOf(recipeLines);
    }
}
