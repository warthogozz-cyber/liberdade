package br.com.liberdadefamilia.ledger;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.UUID;

/** Confirmed, not deleted product sales summed for one month and product of a venture. */
public record VentureProductSale(YearMonth month, UUID productId, int units, BigDecimal revenue) {}
