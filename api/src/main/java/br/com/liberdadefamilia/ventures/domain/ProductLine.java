package br.com.liberdadefamilia.ventures.domain;

import java.math.BigDecimal;

/** A product the project sells: unit cost, unit price, planned sales per month and labour per unit. */
public record ProductLine(
        BigDecimal unitVariableCost, BigDecimal unitPrice, int plannedUnitsMonth, BigDecimal labourPerUnit) {

    public ProductLine(BigDecimal unitVariableCost, BigDecimal unitPrice, int plannedUnitsMonth) {
        this(unitVariableCost, unitPrice, plannedUnitsMonth, BigDecimal.ZERO);
    }
}
