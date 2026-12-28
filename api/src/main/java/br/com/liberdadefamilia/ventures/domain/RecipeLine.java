package br.com.liberdadefamilia.ventures.domain;

import java.math.BigDecimal;

/** One supply used in a recipe cost sheet: quantity used, package size, package price and batch/unit scope. */
public record RecipeLine(BigDecimal quantity, BigDecimal packageQuantity, BigDecimal packagePrice, RecipePer per) {}
