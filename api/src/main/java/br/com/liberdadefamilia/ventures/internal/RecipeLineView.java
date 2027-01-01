package br.com.liberdadefamilia.ventures.internal;

import br.com.liberdadefamilia.ventures.domain.RecipePer;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.UUID;

/** One saved line of a product's recipe cost sheet; {@code quantity} is formatted with 3 decimals. */
record RecipeLineView(
        UUID id,
        UUID supplyId,

        @Schema(pattern = "^\\d{1,15}(\\.\\d{1,4})?$", example = "250.000")
        String quantity,

        RecipePer per) {}
