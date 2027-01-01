package br.com.liberdadefamilia.ventures;

import br.com.liberdadefamilia.shared.Money;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** A product of a project as the data export carries it. */
public record ExportedVentureProduct(
        UUID id,
        String name,
        Money unitVariableCost,
        Money unitPrice,
        int plannedUnitsMonth,
        int position,
        String costMode,
        @Nullable Integer recipeYield,
        BigDecimal lossPercent,
        int labourMinutes,
        List<ExportedRecipeLine> recipeLines) {}
