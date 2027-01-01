package br.com.liberdadefamilia.markets;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** One reusable shopping list template and its ordered items in a family data export. */
public record ExportedListTemplate(
        UUID id, String name, Instant createdAt, Instant updatedAt, List<ExportedListTemplateItem> items) {}
