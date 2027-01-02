package br.com.liberdadefamilia.builder;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** One Construtor board exported in LGPD family and personal archives (Task 8). */
public record ExportedBoard(
        UUID id,
        String title,
        @Nullable String description,
        @Nullable String templateSlug,
        int schemaVersion,
        Object definition,
        int variableCount,
        int tableCount,
        int summaryCount,
        @Nullable Instant archivedAt,
        Instant createdAt,
        Instant updatedAt) {}
