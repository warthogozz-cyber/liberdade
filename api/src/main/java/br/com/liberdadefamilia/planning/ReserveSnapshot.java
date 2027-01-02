package br.com.liberdadefamilia.planning;

import java.math.BigDecimal;
import org.jspecify.annotations.Nullable;

/** Public read-only snapshot of a family's emergency reserve settings and balance. */
public record ReserveSnapshot(
        BigDecimal balance,
        @Nullable BigDecimal averageMonthlyCost,
        String costSource,
        int targetMonths,
        String currency) {}
