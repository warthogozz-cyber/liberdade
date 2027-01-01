package br.com.liberdadefamilia.ventures;

import br.com.liberdadefamilia.shared.Money;
import java.math.BigDecimal;
import java.util.UUID;

/** A supply (ingredient, packaging or other cost) of a project as the data export carries it. */
public record ExportedVentureSupply(
        UUID id,
        String name,
        String kind,
        String unit,
        BigDecimal packageQuantity,
        Money packagePrice,
        int position) {}
