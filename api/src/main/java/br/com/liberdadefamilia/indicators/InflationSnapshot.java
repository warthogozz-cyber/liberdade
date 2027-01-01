package br.com.liberdadefamilia.indicators;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/** Read-only snapshot of the latest {@code IPCA_12M} value exposed to other modules without leaking internals. */
public record InflationSnapshot(
        String code,
        String value,
        LocalDate referenceDate,
        String sourceName,
        String sourceRef,
        @Nullable @Schema(nullable = true) String sourceUrl,
        @Nullable @Schema(nullable = true) Instant updatedAt,
        boolean stale) {}
