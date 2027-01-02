package br.com.liberdadefamilia.builder.internal;

import br.com.liberdadefamilia.billing.PlanKey;
import br.com.liberdadefamilia.billing.Plans;
import br.com.liberdadefamilia.builder.BuilderBoardChanged;
import br.com.liberdadefamilia.builder.BuilderBoardDeleted;
import br.com.liberdadefamilia.builder.domain.BoardDefinition;
import br.com.liberdadefamilia.builder.domain.BoardEvaluator;
import br.com.liberdadefamilia.builder.domain.BoardLimits;
import br.com.liberdadefamilia.builder.domain.BoardTemplates;
import br.com.liberdadefamilia.builder.domain.BoardValidator;
import br.com.liberdadefamilia.builder.domain.BoardValidator.ValidationException;
import br.com.liberdadefamilia.builder.domain.EvaluationResult;
import br.com.liberdadefamilia.builder.internal.BuilderViews.BindingSourcesView;
import br.com.liberdadefamilia.builder.internal.BuilderViews.BoardDetailView;
import br.com.liberdadefamilia.builder.internal.BuilderViews.BoardSummaryView;
import br.com.liberdadefamilia.builder.internal.BuilderViews.BoardsListView;
import br.com.liberdadefamilia.builder.internal.BuilderViews.BuilderTemplateView;
import br.com.liberdadefamilia.builder.internal.BuilderViews.BuilderTemplatesListView;
import br.com.liberdadefamilia.builder.internal.BuilderViews.CreateBoardRequest;
import br.com.liberdadefamilia.builder.internal.BuilderViews.UpdateBoardRequest;
import br.com.liberdadefamilia.workspace.WorkspaceMember;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/** Application service for Construtor boards: CRUD, freemium cap, optimistic locking, and evaluation (D5–D8). */
@Service
class BuilderBoardService {

    private final BuilderBoardRepository repository;
    private final BuilderBindingResolver bindingResolver;
    private final Plans plans;
    private final ApplicationEventPublisher events;
    private final JsonMapper json;
    private final Clock clock;

    BuilderBoardService(
            BuilderBoardRepository repository,
            BuilderBindingResolver bindingResolver,
            Plans plans,
            ApplicationEventPublisher events,
            JsonMapper json,
            Clock clock) {
        this.repository = repository;
        this.bindingResolver = bindingResolver;
        this.plans = plans;
        this.events = events;
        this.json = json;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    BindingSourcesView listBindingSources(WorkspaceMember member) {
        return bindingResolver.listSources(member);
    }

    @Transactional(readOnly = true)
    BoardsListView list(WorkspaceMember member) {
        UUID ws = member.workspaceId();
        List<BuilderBoardRepository.Row> rows = repository.list(ws);
        int activeCount =
                (int) rows.stream().filter(r -> r.archivedAt() == null).count();
        boolean freeCapped = isFreeBillingCapped(ws);
        boolean limitReached = freeCapped && activeCount >= BoardLimits.FREE_ACTIVE_BOARDS;
        boolean connectedAvailable = !freeCapped;
        List<BoardSummaryView> summaries = rows.stream().map(this::toSummary).toList();
        return new BoardsListView(
                summaries, activeCount, BoardLimits.FREE_ACTIVE_BOARDS, limitReached, connectedAvailable);
    }

    BuilderTemplatesListView templates() {
        List<BuilderTemplateView> list = BoardTemplates.all().stream()
                .map(t -> new BuilderTemplateView(
                        t.slug(),
                        t.title(),
                        t.description(),
                        t.category(),
                        t.educationalNotice(),
                        t.definition(),
                        BoardEvaluator.evaluate(t.definition())))
                .toList();
        return new BuilderTemplatesListView(list);
    }

    @Transactional(readOnly = true)
    BoardDetailView get(WorkspaceMember member, UUID id) {
        BuilderBoardRepository.Row row =
                repository.find(member.workspaceId(), id).orElseThrow(BuilderNotFoundException::new);
        return toDetail(row);
    }

    @Transactional
    BoardDetailView create(WorkspaceMember member, CreateBoardRequest request) {
        UUID ws = member.workspaceId();
        BoardTemplates.BoardTemplate template = null;
        if (request.templateSlug() != null && !request.templateSlug().isBlank()) {
            template = BoardTemplates.find(request.templateSlug())
                    .orElseThrow(() -> BuilderRejectedException.invalid("Modelo não encontrado."));
        }
        String rawTitle = request.title() != null && !request.title().isBlank()
                ? request.title()
                : template != null ? template.title() : null;
        String title = normalizeTitle(rawTitle);
        String description = normalizeDescription(
                request.description() != null
                        ? request.description()
                        : template != null ? template.description() : null);
        BoardDefinition definition = request.definition() != null
                ? request.definition()
                : template != null ? template.definition() : BoardDefinition.empty();
        BoardDefinition resolved = bindingResolver.resolveBindingsForWrite(member, definition, null);

        String definitionJson = validateAndSerialize(resolved);

        repository.lockFamily(ws);
        enforceCaps(ws);

        UUID id = repository.insert(
                ws,
                title,
                description,
                template != null ? template.slug() : null,
                definition.schemaVersion(),
                definitionJson,
                member.membershipId(),
                clock.instant());
        events.publishEvent(new BuilderBoardChanged(ws, id));
        return toDetail(repository.find(ws, id).orElseThrow());
    }

    @Transactional
    BoardDetailView update(WorkspaceMember member, UUID id, UpdateBoardRequest request) {
        UUID ws = member.workspaceId();
        BuilderBoardRepository.Row existing = repository.find(ws, id).orElseThrow(BuilderNotFoundException::new);
        String title = normalizeTitle(request.title());
        String description = normalizeDescription(request.description());
        BoardDefinition resolved = bindingResolver.resolveBindingsForWrite(
                member, request.definition(), deserialize(existing.definitionJson()));
        String definitionJson = validateAndSerialize(resolved);

        boolean updated =
                repository.update(ws, id, title, description, definitionJson, request.version(), clock.instant());
        if (!updated) {
            throw new BuilderConflictException();
        }
        events.publishEvent(new BuilderBoardChanged(ws, id));
        return toDetail(repository.find(ws, id).orElseThrow());
    }

    @Transactional
    BoardDetailView refreshBindings(WorkspaceMember member, UUID id) {
        UUID ws = member.workspaceId();
        BuilderBoardRepository.Row existing = repository.find(ws, id).orElseThrow(BuilderNotFoundException::new);
        BoardDefinition refreshed = bindingResolver.refreshAllBindings(member, deserialize(existing.definitionJson()));
        String definitionJson = validateAndSerialize(refreshed);

        boolean updated = repository.update(
                ws, id, existing.title(), existing.description(), definitionJson, existing.version(), clock.instant());
        if (!updated) {
            throw new BuilderConflictException();
        }
        events.publishEvent(new BuilderBoardChanged(ws, id));
        return toDetail(repository.find(ws, id).orElseThrow());
    }

    @Transactional
    BoardDetailView duplicate(WorkspaceMember member, UUID id) {
        UUID ws = member.workspaceId();
        BuilderBoardRepository.Row source = repository.find(ws, id).orElseThrow(BuilderNotFoundException::new);
        String copyTitle = buildCopyTitle(source.title());

        repository.lockFamily(ws);
        enforceCaps(ws);

        UUID newId = repository.insert(
                ws,
                copyTitle,
                source.description(),
                source.templateSlug(),
                source.schemaVersion(),
                source.definitionJson(),
                member.membershipId(),
                clock.instant());
        events.publishEvent(new BuilderBoardChanged(ws, newId));
        return toDetail(repository.find(ws, newId).orElseThrow());
    }

    @Transactional
    BoardDetailView archive(WorkspaceMember member, UUID id) {
        UUID ws = member.workspaceId();
        BuilderBoardRepository.Row existing = repository.find(ws, id).orElseThrow(BuilderNotFoundException::new);
        if (existing.archivedAt() == null && repository.archive(ws, id, clock.instant())) {
            events.publishEvent(new BuilderBoardChanged(ws, id));
        }
        return toDetail(repository.find(ws, id).orElseThrow());
    }

    @Transactional
    BoardDetailView unarchive(WorkspaceMember member, UUID id) {
        UUID ws = member.workspaceId();
        repository.lockFamily(ws);
        BuilderBoardRepository.Row existing = repository.find(ws, id).orElseThrow(BuilderNotFoundException::new);
        if (existing.archivedAt() != null) {
            if (isFreeBillingCapped(ws) && repository.countActive(ws) >= BoardLimits.FREE_ACTIVE_BOARDS) {
                throw new BuilderLimitReachedException();
            }
            if (repository.unarchive(ws, id, clock.instant())) {
                events.publishEvent(new BuilderBoardChanged(ws, id));
            }
        }
        return toDetail(repository.find(ws, id).orElseThrow());
    }

    @Transactional
    void delete(WorkspaceMember member, UUID id) {
        UUID ws = member.workspaceId();
        if (!repository.delete(ws, id)) {
            throw new BuilderNotFoundException();
        }
        events.publishEvent(new BuilderBoardDeleted(ws, id, member.userId()));
    }

    EvaluationResult evaluate(BoardDefinition definition) {
        validateAndSerialize(definition);
        return BoardEvaluator.evaluate(definition);
    }

    private void enforceCaps(UUID workspaceId) {
        if (repository.countTotal(workspaceId) >= BoardLimits.MAX_BOARDS_PER_WORKSPACE) {
            throw BuilderRejectedException.tooManyBoards();
        }
        if (isFreeBillingCapped(workspaceId) && repository.countActive(workspaceId) >= BoardLimits.FREE_ACTIVE_BOARDS) {
            throw new BuilderLimitReachedException();
        }
    }

    private boolean isFreeBillingCapped(UUID workspaceId) {
        return plans.legalSetEnabled() && plans.current(workspaceId).key() == PlanKey.FREE;
    }

    private String validateAndSerialize(BoardDefinition definition) {
        try {
            BoardValidator.validate(definition);
        } catch (ValidationException ex) {
            throw BuilderRejectedException.invalid(ex.getMessage());
        }
        String serialized = json.writeValueAsString(definition);
        if (serialized.getBytes(StandardCharsets.UTF_8).length > BoardLimits.MAX_DEFINITION_BYTES) {
            throw BuilderRejectedException.invalid("A definição do quadro excede o tamanho máximo de 256 KB.");
        }
        return serialized;
    }

    private BoardSummaryView toSummary(BuilderBoardRepository.Row row) {
        BoardDefinition def = deserialize(row.definitionJson());
        EvaluationResult evaluated = BoardEvaluator.evaluate(def);
        return new BoardSummaryView(
                row.id(),
                row.title(),
                row.description(),
                row.templateSlug(),
                def.variables() == null ? 0 : def.variables().size(),
                def.tables() == null ? 0 : def.tables().size(),
                def.summaries() == null ? 0 : def.summaries().size(),
                evaluated.hasErrors(),
                row.archivedAt(),
                row.version(),
                row.createdAt(),
                row.updatedAt());
    }

    private BoardDetailView toDetail(BuilderBoardRepository.Row row) {
        BoardDefinition def = deserialize(row.definitionJson());
        EvaluationResult evaluated = BoardEvaluator.evaluate(def);
        return new BoardDetailView(
                row.id(),
                row.title(),
                row.description(),
                row.templateSlug(),
                row.schemaVersion(),
                def,
                evaluated,
                row.archivedAt(),
                row.version(),
                row.createdAt(),
                row.updatedAt());
    }

    private BoardDefinition deserialize(String raw) {
        return json.readValue(raw, BoardDefinition.class);
    }

    private static String normalizeTitle(@Nullable String raw) {
        if (raw == null || raw.isBlank()) {
            throw BuilderRejectedException.invalid("Informe um título para o quadro.");
        }
        String trimmed = raw.trim();
        if (trimmed.length() > BoardLimits.MAX_LABEL_LENGTH) {
            throw BuilderRejectedException.invalid("O título pode ter no máximo 80 caracteres.");
        }
        return trimmed;
    }

    private static @Nullable String normalizeDescription(@Nullable String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.length() > 240) {
            throw BuilderRejectedException.invalid("A descrição pode ter no máximo 240 caracteres.");
        }
        return trimmed;
    }

    private static String buildCopyTitle(String original) {
        String suffix = " (cópia)";
        int maxBase = BoardLimits.MAX_LABEL_LENGTH - suffix.length();
        String base =
                original.length() > maxBase ? original.substring(0, maxBase).trim() : original;
        return base + suffix;
    }
}
