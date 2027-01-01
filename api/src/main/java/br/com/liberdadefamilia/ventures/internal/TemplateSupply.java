package br.com.liberdadefamilia.ventures.internal;

import java.math.BigDecimal;

/** An example supply of a template, in reais. */
public record TemplateSupply(
        String name, SupplyKind kind, SupplyUnit unit, BigDecimal packageQuantity, BigDecimal packagePrice) {}
