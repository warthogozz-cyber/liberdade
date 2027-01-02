package br.com.liberdadefamilia.builder.internal;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Persistence for {@code builder_boards}. Every query filters by {@code workspace_id} (ADR-0008). */
@Component
class BuilderBoardRepository {

    private static final String COLUMNS = """
            id, title, description, template_slug, schema_version, definition::text as definition_json,
            archived_at, version, created_by, created_at, updated_at""";

    private final JdbcClient jdbc;

    BuilderBoardRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    record Row(
            UUID id,
            String title,
            @Nullable String description,
            @Nullable String templateSlug,
            int schemaVersion,
            String definitionJson,
            @Nullable Instant archivedAt,
            int version,
            @Nullable UUID createdBy,
            Instant createdAt,
            Instant updatedAt) {}

    /** Holds a per-family advisory lock until commit so concurrent board creations respect the cap (D5). */
    void lockFamily(UUID workspaceId) {
        jdbc.sql("select pg_advisory_xact_lock(hashtextextended('builder:' || :workspaceId::text, 0))")
                .param("workspaceId", workspaceId)
                .query()
                .listOfRows();
    }

    int countActive(UUID workspaceId) {
        return jdbc.sql("""
                        select count(*) from builder_boards
                        where workspace_id = :workspaceId and archived_at is null""")
                .param("workspaceId", workspaceId)
                .query(Integer.class)
                .single();
    }

    int countTotal(UUID workspaceId) {
        return jdbc.sql("select count(*) from builder_boards where workspace_id = :workspaceId")
                .param("workspaceId", workspaceId)
                .query(Integer.class)
                .single();
    }

    List<Row> list(UUID workspaceId) {
        return jdbc.sql("select " + COLUMNS + """
                         from builder_boards
                        where workspace_id = :workspaceId
                        order by (archived_at is not null), updated_at desc, id desc""")
                .param("workspaceId", workspaceId)
                .query(BuilderBoardRepository::mapRow)
                .list();
    }

    List<Row> listCreatedBy(UUID workspaceId, UUID membershipId) {
        return jdbc.sql("select " + COLUMNS + """
                         from builder_boards
                        where workspace_id = :workspaceId and created_by = :membershipId
                        order by created_at asc, id asc""")
                .param("workspaceId", workspaceId)
                .param("membershipId", membershipId)
                .query(BuilderBoardRepository::mapRow)
                .list();
    }

    Optional<Row> find(UUID workspaceId, UUID id) {
        return jdbc.sql("select " + COLUMNS + """
                         from builder_boards
                        where workspace_id = :workspaceId and id = :id""")
                .param("workspaceId", workspaceId)
                .param("id", id)
                .query(BuilderBoardRepository::mapRow)
                .optional();
    }

    UUID insert(
            UUID workspaceId,
            String title,
            @Nullable String description,
            @Nullable String templateSlug,
            int schemaVersion,
            String definitionJson,
            UUID createdBy,
            Instant now) {
        OffsetDateTime ts = OffsetDateTime.ofInstant(now, ZoneOffset.UTC);
        return jdbc.sql("""
                        insert into builder_boards
                            (workspace_id, title, description, template_slug, schema_version, definition,
                             version, created_by, created_at, updated_at)
                        values (:ws, :title, :desc, :slug, :schemaVersion, cast(:def as jsonb),
                                1, :createdBy, :now, :now)
                        returning id""")
                .param("ws", workspaceId)
                .param("title", title)
                .param("desc", description)
                .param("slug", templateSlug)
                .param("schemaVersion", schemaVersion)
                .param("def", definitionJson)
                .param("createdBy", createdBy)
                .param("now", ts)
                .query(UUID.class)
                .single();
    }

    boolean update(
            UUID workspaceId,
            UUID id,
            String title,
            @Nullable String description,
            String definitionJson,
            int expectedVersion,
            Instant now) {
        OffsetDateTime ts = OffsetDateTime.ofInstant(now, ZoneOffset.UTC);
        int rows = jdbc.sql("""
                        update builder_boards
                        set title = :title,
                            description = :desc,
                            definition = cast(:def as jsonb),
                            version = version + 1,
                            updated_at = :now
                        where workspace_id = :ws and id = :id and version = :version""")
                .param("title", title)
                .param("desc", description)
                .param("def", definitionJson)
                .param("now", ts)
                .param("ws", workspaceId)
                .param("id", id)
                .param("version", expectedVersion)
                .update();
        return rows == 1;
    }

    boolean archive(UUID workspaceId, UUID id, Instant now) {
        OffsetDateTime ts = OffsetDateTime.ofInstant(now, ZoneOffset.UTC);
        int rows = jdbc.sql("""
                        update builder_boards
                        set archived_at = :now,
                            version = version + 1,
                            updated_at = :now
                        where workspace_id = :ws and id = :id and archived_at is null""")
                .param("now", ts)
                .param("ws", workspaceId)
                .param("id", id)
                .update();
        return rows == 1;
    }

    boolean unarchive(UUID workspaceId, UUID id, Instant now) {
        OffsetDateTime ts = OffsetDateTime.ofInstant(now, ZoneOffset.UTC);
        int rows = jdbc.sql("""
                        update builder_boards
                        set archived_at = null,
                            version = version + 1,
                            updated_at = :now
                        where workspace_id = :ws and id = :id and archived_at is not null""")
                .param("now", ts)
                .param("ws", workspaceId)
                .param("id", id)
                .update();
        return rows == 1;
    }

    boolean delete(UUID workspaceId, UUID id) {
        int rows = jdbc.sql("delete from builder_boards where workspace_id = :ws and id = :id")
                .param("ws", workspaceId)
                .param("id", id)
                .update();
        return rows == 1;
    }

    private static Row mapRow(ResultSet rs, int rowNum) throws SQLException {
        return new Row(
                rs.getObject("id", UUID.class),
                rs.getString("title"),
                rs.getString("description"),
                rs.getString("template_slug"),
                rs.getInt("schema_version"),
                rs.getString("definition_json"),
                toInstant(rs.getObject("archived_at", OffsetDateTime.class)),
                rs.getInt("version"),
                rs.getObject("created_by", UUID.class),
                toInstant(rs.getObject("created_at", OffsetDateTime.class)),
                toInstant(rs.getObject("updated_at", OffsetDateTime.class)));
    }

    private static @Nullable Instant toInstant(@Nullable OffsetDateTime odt) {
        return odt == null ? null : odt.toInstant();
    }
}
