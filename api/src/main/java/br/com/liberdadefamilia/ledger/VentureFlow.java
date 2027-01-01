package br.com.liberdadefamilia.ledger;

import java.math.BigDecimal;
import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/** One confirmed, not deleted transaction on a venture in chronological order, for season payback calculation. */
public record VentureFlow(
        LocalDate occurredOn,
        TransactionKind kind,
        BigDecimal amount,
        @Nullable Integer quantity) {}
