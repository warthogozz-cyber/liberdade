package br.com.liberdadefamilia.indicators;

import java.time.Instant;
import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/** Public read-only snapshot of an interest rate indicator ({@code SELIC_TARGET} or {@code CDI}). */
public record RateSnapshot(
        String code,
        String value,
        LocalDate referenceDate,
        String sourceName,
        @Nullable String sourceUrl,
        @Nullable Instant updatedAt,
        boolean stale) {}
