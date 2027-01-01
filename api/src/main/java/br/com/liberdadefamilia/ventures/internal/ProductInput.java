package br.com.liberdadefamilia.ventures.internal;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** A product the caller sends. A known {@code id} keeps the product; amounts are decimal texts such as "4.50". */
record ProductInput(
        @Nullable @Schema(nullable = true) UUID id,
        String name,

        @Nullable
        @Schema(
                nullable = true,
                requiredMode = Schema.RequiredMode.NOT_REQUIRED,
                type = "string",
                pattern = "^[0-9]+([.][0-9]{1,2})?$",
                example = "1.80")
        BigDecimal unitVariableCost,

        @Schema(type = "string", pattern = "^[0-9]+([.][0-9]{1,2})?$", example = "4.50")
        BigDecimal unitPrice,

        @Nullable @Schema(nullable = true, requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        Integer plannedUnits,

        @Deprecated
        @Nullable
        @Schema(nullable = true, requiredMode = Schema.RequiredMode.NOT_REQUIRED, deprecated = true)
        Integer plannedUnitsMonth,

        @Nullable @Schema(nullable = true, requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        CostMode costMode,

        @Nullable @Schema(nullable = true, requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        Integer recipeYield,

        @Nullable
        @Schema(
                nullable = true,
                requiredMode = Schema.RequiredMode.NOT_REQUIRED,
                type = "string",
                pattern = "^[0-9]+([.][0-9])?$",
                example = "5.0")
        BigDecimal lossPercent,

        @Nullable @Schema(nullable = true, requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        Integer labourMinutes,

        @Nullable @Schema(nullable = true, requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        List<RecipeLineInput> recipeLines) {

    ProductInput {
        if (name != null) {
            name = name.strip();
        }
    }

    /** {@code plannedUnits} always wins when both fields are sent, regardless of JSON key order (D2). */
    @Nullable
    Integer resolvedPlannedUnits() {
        return plannedUnits != null ? plannedUnits : plannedUnitsMonth;
    }
}
