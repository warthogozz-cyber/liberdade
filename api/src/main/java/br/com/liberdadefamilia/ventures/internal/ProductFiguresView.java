package br.com.liberdadefamilia.ventures.internal;

import br.com.liberdadefamilia.shared.Money;
import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.Nullable;

/** What one product gives: unit cost, margin, labour, suggested price and break-even units. */
record ProductFiguresView(
        Money unitCost,
        Money margin,

        @Schema(example = "60.0") String marginPercent,

        boolean priceCoversCost,

        @Nullable @Schema(nullable = true, requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        Long breakEvenUnits,

        Money labourPerUnit,

        @Nullable @Schema(nullable = true, requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        Money marginPayingLabour,

        @Nullable @Schema(nullable = true, requiredMode = Schema.RequiredMode.NOT_REQUIRED)
        Money suggestedPrice,

        @Schema(example = "49.3") String priceMarginPercent) {}
