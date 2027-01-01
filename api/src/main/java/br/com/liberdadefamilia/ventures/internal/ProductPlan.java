package br.com.liberdadefamilia.ventures.internal;

import java.math.BigDecimal;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** Normalized product input shared by PUT and simulation. */
record ProductPlan(
        CostMode costMode,
        @Nullable BigDecimal unitVariableCost,
        BigDecimal unitPrice,
        int plannedUnitsMonth,
        int recipeYield,
        BigDecimal lossPercent,
        int labourMinutes,
        List<RecipeLineInput> lines) {

    ProductPlan {
        lines = List.copyOf(lines);
    }
}
