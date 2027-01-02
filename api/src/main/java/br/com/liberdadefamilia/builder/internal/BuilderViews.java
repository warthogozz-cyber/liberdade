package br.com.liberdadefamilia.builder.internal;

import br.com.liberdadefamilia.builder.domain.BoardDefinition;
import br.com.liberdadefamilia.builder.domain.EvaluationResult;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Request and response views for the Construtor API (§5.6). */
final class BuilderViews {

    private BuilderViews() {}

    record BoardsListView(
            List<BoardSummaryView> boards,
            int activeCount,
            int freeLimit,
            boolean limitReached,
            boolean connectedVariablesAvailable) {}

    record BoardSummaryView(
            UUID id,
            String title,
            @Nullable String description,
            @Nullable String templateSlug,
            int variableCount,
            int tableCount,
            int summaryCount,
            boolean hasErrors,
            @Nullable Instant archivedAt,
            int version,
            Instant createdAt,
            Instant updatedAt) {}

    record BoardDetailView(
            UUID id,
            String title,
            @Nullable String description,
            @Nullable String templateSlug,
            int schemaVersion,
            BoardDefinition definition,
            EvaluationResult evaluated,
            @Nullable Instant archivedAt,
            int version,
            Instant createdAt,
            Instant updatedAt) {}

    record BuilderTemplatesListView(List<BuilderTemplateView> templates) {}

    record BuilderTemplateView(
            String slug,
            String title,
            String description,
            String category,
            boolean educationalNotice,
            BoardDefinition definition,
            EvaluationResult evaluated) {}

    record CreateBoardRequest(
            @Nullable @Size(max = 80) String title,
            @Nullable @Size(max = 240) String description,
            @Nullable String templateSlug,
            @Nullable BoardDefinition definition) {}

    record UpdateBoardRequest(
            @NotBlank @Size(max = 80) String title,
            @Nullable @Size(max = 240) String description,
            @NotNull BoardDefinition definition,
            int version) {}

    record EvaluateBoardRequest(@NotNull BoardDefinition definition) {}
}
