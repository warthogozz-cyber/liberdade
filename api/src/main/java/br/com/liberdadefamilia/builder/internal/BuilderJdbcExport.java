package br.com.liberdadefamilia.builder.internal;

import br.com.liberdadefamilia.builder.BuilderExport;
import br.com.liberdadefamilia.builder.ExportedBoard;
import br.com.liberdadefamilia.builder.domain.BoardDefinition;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/** JDBC implementation of {@link BuilderExport}. Ignores whether the module is enabled so LGPD exports are complete. */
@Component
class BuilderJdbcExport implements BuilderExport {

    private final BuilderBoardRepository repository;
    private final JsonMapper json;

    BuilderJdbcExport(BuilderBoardRepository repository, JsonMapper json) {
        this.repository = repository;
        this.json = json;
    }

    @Override
    public List<ExportedBoard> boards(UUID workspaceId) {
        return repository.list(workspaceId).stream().map(this::toExported).toList();
    }

    @Override
    public List<ExportedBoard> boardsCreatedBy(UUID workspaceId, UUID membershipId) {
        return repository.listCreatedBy(workspaceId, membershipId).stream()
                .map(this::toExported)
                .toList();
    }

    private ExportedBoard toExported(BuilderBoardRepository.Row row) {
        BoardDefinition def = json.readValue(row.definitionJson(), BoardDefinition.class);
        return new ExportedBoard(
                row.id(),
                row.title(),
                row.description(),
                row.templateSlug(),
                row.schemaVersion(),
                def,
                def.variables() == null ? 0 : def.variables().size(),
                def.tables() == null ? 0 : def.tables().size(),
                def.summaries() == null ? 0 : def.summaries().size(),
                row.archivedAt(),
                row.createdAt(),
                row.updatedAt());
    }
}
