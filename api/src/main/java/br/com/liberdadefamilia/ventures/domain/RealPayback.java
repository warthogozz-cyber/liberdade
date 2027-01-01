package br.com.liberdadefamilia.ventures.domain;

import java.math.BigDecimal;
import org.jspecify.annotations.Nullable;

/**
 * The payback measured on what really happened. {@code investment} is the lowest point of the running result;
 * {@code months} is present when paid back in a monthly venture; {@code units} when paid back at a known unit in a
 * season venture; {@code missing} only when not yet.
 */
public record RealPayback(
        RealPaybackState state,
        @Nullable BigDecimal investment,
        @Nullable Integer months,
        @Nullable BigDecimal missing,
        @Nullable Integer units) {

    public RealPayback(
            RealPaybackState state,
            @Nullable BigDecimal investment,
            @Nullable Integer months,
            @Nullable BigDecimal missing) {
        this(state, investment, months, missing, null);
    }
}
