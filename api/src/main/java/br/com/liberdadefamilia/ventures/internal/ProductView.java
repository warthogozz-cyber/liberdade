package br.com.liberdadefamilia.ventures.internal;

import br.com.liberdadefamilia.shared.Money;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** A product of a project. {@code isExample} is true while it still holds the model's values. */
record ProductView(
        UUID id,
        String name,
        Money unitVariableCost,
        Money unitPrice,
        int plannedUnits,
        boolean isExample,
        CostMode costMode,
        @Nullable @Schema(nullable = true) Integer recipeYield,
        @Schema(example = "5.0") String lossPercent,
        int labourMinutes,
        List<RecipeLineView> recipeLines,
        int salesCount) {}
