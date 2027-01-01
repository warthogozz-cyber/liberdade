package br.com.liberdadefamilia.ventures.domain;

import java.math.BigDecimal;

/** Hourly labour rate, card fee percent and target margin percent applied to a project's figures. */
public record Pricing(BigDecimal hourlyRate, BigDecimal cardFeePercent, BigDecimal targetMarginPercent) {

    public static final Pricing NONE = new Pricing(BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("50.0"));
}
