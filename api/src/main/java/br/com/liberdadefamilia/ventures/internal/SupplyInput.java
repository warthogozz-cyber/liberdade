package br.com.liberdadefamilia.ventures.internal;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** A supply the caller sends. A known {@code id} keeps the supply row. */
record SupplyInput(
        @Nullable @Schema(nullable = true) UUID id,
        String name,
        SupplyKind kind,
        SupplyUnit unit,

        @Schema(type = "string", pattern = "^[0-9]+([.][0-9]{1,3})?$", example = "500")
        BigDecimal packageQuantity,

        @Schema(type = "string", pattern = "^[0-9]+([.][0-9]{1,2})?$", example = "29.90")
        BigDecimal packagePrice) {

    SupplyInput {
        if (name != null) {
            name = name.strip();
        }
    }
}
