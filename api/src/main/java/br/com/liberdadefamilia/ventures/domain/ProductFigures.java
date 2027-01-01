package br.com.liberdadefamilia.ventures.domain;

import java.math.BigDecimal;
import org.jspecify.annotations.Nullable;

public record ProductFigures(
        BigDecimal unitCost,
        BigDecimal margin,
        BigDecimal marginPercent,
        boolean priceCoversCost,
        @Nullable Long breakEvenUnits,
        BigDecimal labourPerUnit,
        @Nullable BigDecimal marginPayingLabour,
        @Nullable BigDecimal suggestedPrice,
        BigDecimal priceMarginPercent) {}
