package br.com.liberdadefamilia.ventures.internal;

import br.com.liberdadefamilia.shared.Money;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

/** A supply saved on a project; {@code packageQuantity} is formatted with 3 decimals. */
record SupplyView(
        UUID id,
        String name,
        SupplyKind kind,
        SupplyUnit unit,

        @Schema(example = "500.000") String packageQuantity,

        Money packagePrice) {}
