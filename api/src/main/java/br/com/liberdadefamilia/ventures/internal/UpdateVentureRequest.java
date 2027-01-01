package br.com.liberdadefamilia.ventures.internal;

import br.com.liberdadefamilia.ventures.domain.PeriodKind;
import br.com.liberdadefamilia.ventures.domain.VentureType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Replaces the project's name, type, period, start day and all of its items, supplies and products at once: what does
 * not come is removed, and the order of each list is the position. {@code version} is the one the caller read.
 */
record UpdateVentureRequest(
        @NotNull Long version,
        @NotNull String name,
        @NotNull VentureType type,
        @Nullable @Schema(nullable = true) LocalDate startedOn,
        @NotNull List<CostItemInput> initialItems,
        @NotNull List<CostItemInput> fixedItems,
        @NotNull List<ProductInput> products,

        @Nullable @Schema(nullable = true, type = "string", pattern = "^[0-9]+([.][0-9]{1,2})?$", example = "15.00")
        BigDecimal hourlyRate,

        @Nullable @Schema(nullable = true, type = "string", pattern = "^[0-9]+([.][0-9])?$", example = "3.0")
        BigDecimal cardFeePercent,

        @Nullable @Schema(nullable = true, type = "string", pattern = "^[0-9]+([.][0-9])?$", example = "50.0")
        BigDecimal targetMarginPercent,

        @Nullable @Schema(nullable = true) List<SupplyInput> supplies,

        @Nullable @Schema(nullable = true, requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        PeriodKind periodKind,

        @Nullable @Schema(nullable = true, requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        LocalDate seasonStartsOn,

        @Nullable @Schema(nullable = true, requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        LocalDate seasonEndsOn) {

    UpdateVentureRequest {
        if (name != null) {
            name = name.strip();
        }
    }
}
