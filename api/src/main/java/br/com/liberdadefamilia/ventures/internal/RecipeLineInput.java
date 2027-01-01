package br.com.liberdadefamilia.ventures.internal;

import br.com.liberdadefamilia.ventures.domain.RecipePer;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** One line in a product's recipe cost sheet, pointing to a supply by its index in {@code supplies} (D1). */
record RecipeLineInput(
        @Nullable @Schema(nullable = true) UUID id,
        int supplyIndex,

        @Schema(type = "string", pattern = "^\\d{1,15}(\\.\\d{1,4})?$", example = "250")
        BigDecimal quantity,

        RecipePer per) {}
