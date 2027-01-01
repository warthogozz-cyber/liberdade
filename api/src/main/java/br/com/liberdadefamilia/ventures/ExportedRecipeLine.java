package br.com.liberdadefamilia.ventures;

import java.math.BigDecimal;
import java.util.UUID;

/** A line of a product's recipe cost sheet as the data export carries it. */
public record ExportedRecipeLine(UUID supplyId, BigDecimal quantity, String per, int position) {}
