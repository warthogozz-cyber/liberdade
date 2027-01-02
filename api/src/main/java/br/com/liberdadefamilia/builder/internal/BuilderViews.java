package br.com.liberdadefamilia.builder.internal;

import br.com.liberdadefamilia.builder.domain.BoardDefinition;
import br.com.liberdadefamilia.builder.domain.EvaluationResult;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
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
            @Nullable @Schema(nullable = true) String description,
            @Nullable @Schema(nullable = true) String templateSlug,
            int variableCount,
            int tableCount,
            int summaryCount,
            boolean hasErrors,
            @Nullable @Schema(nullable = true) Instant archivedAt,
            int version,
            Instant createdAt,
            Instant updatedAt) {}

    record BoardDetailView(
            UUID id,
            String title,
            @Nullable @Schema(nullable = true) String description,
            @Nullable @Schema(nullable = true) String templateSlug,
            int schemaVersion,
            BoardDefinition definition,
            EvaluationResult evaluated,
            @Nullable @Schema(nullable = true) Instant archivedAt,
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
            @Nullable @Schema(nullable = true) @Size(max = 80)
            String title,

            @Nullable @Schema(nullable = true) @Size(max = 240)
            String description,

            @Nullable @Schema(nullable = true) String templateSlug,
            @Nullable BoardDefinition definition) {}

    record UpdateBoardRequest(
            @NotBlank @Size(max = 80) String title,

            @Nullable @Schema(nullable = true) @Size(max = 240)
            String description,

            @NotNull BoardDefinition definition,
            @NotNull Integer version) {}

    record EvaluateBoardRequest(@NotNull BoardDefinition definition) {}

    enum BindingSourceStatus {
        AVAILABLE,
        MODULE_OFF,
        PLAN_REQUIRED,
        NO_DATA
    }

    record BindingSourceItem(
            BoardDefinition.BindingSource source,
            BoardDefinition.ValueType type,
            BindingSourceStatus status,
            @Nullable @Schema(nullable = true) String value,
            @Nullable @Schema(nullable = true) LocalDate referenceDate,
            @Nullable @Schema(nullable = true) String sourceName,
            @Nullable @Schema(nullable = true) String sourceUrl,
            @Nullable @Schema(nullable = true) Instant updatedAt,
            boolean stale) {}

    record BindingSourcesView(boolean planAllowed, List<BindingSourceItem> sources) {}
}
