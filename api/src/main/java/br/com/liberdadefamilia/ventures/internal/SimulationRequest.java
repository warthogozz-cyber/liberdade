package br.com.liberdadefamilia.ventures.internal;

import br.com.liberdadefamilia.ventures.domain.PeriodKind;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** The numbers on the project form, to see the figures before saving (D9). Lists may be empty; nothing is stored. */
record SimulationRequest(
        List<SimulationCost> initialItems,
        List<SimulationCost> fixedItems,
        List<SimulationProduct> products,

        @Nullable
        @Schema(
                nullable = true,
                requiredMode = Schema.RequiredMode.NOT_REQUIRED,
                type = "string",
                pattern = "^[0-9]+([.][0-9]{1,2})?$",
                example = "15.00")
        BigDecimal hourlyRate,

        @Nullable
        @Schema(
                nullable = true,
                requiredMode = Schema.RequiredMode.NOT_REQUIRED,
                type = "string",
                pattern = "^[0-9]+([.][0-9])?$",
                example = "3.0")
        BigDecimal cardFeePercent,

        @Nullable
        @Schema(
                nullable = true,
                requiredMode = Schema.RequiredMode.NOT_REQUIRED,
                type = "string",
                pattern = "^[0-9]+([.][0-9])?$",
                example = "50.0")
        BigDecimal targetMarginPercent,

        @Nullable @Schema(nullable = true, requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        List<SupplyInput> supplies,

        @Nullable @Schema(nullable = true, requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        PeriodKind periodKind) {

    /** A cost line: a decimal text such as "12.50". */
    record SimulationCost(
            @Schema(type = "string", pattern = "^[0-9]+([.][0-9]{1,2})?$", example = "12.50")
            BigDecimal amount) {}

    /** A product: amounts are decimal texts such as "4.50". */
    record SimulationProduct(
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

        /** {@code plannedUnits} always wins when both fields are sent, regardless of JSON key order (D2). */
        @Nullable
        Integer resolvedPlannedUnits() {
            return plannedUnits != null ? plannedUnits : plannedUnitsMonth;
        }
    }
}
