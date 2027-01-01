package br.com.liberdadefamilia.markets;

import java.math.BigDecimal;
import java.util.UUID;

/** One item of a reusable shopping list template in a family data export. */
public record ExportedListTemplateItem(UUID productId, BigDecimal quantity, int position) {}
