package br.com.liberdadefamilia.builder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.liberdadefamilia.TestcontainersConfiguration;
import br.com.liberdadefamilia.support.TestUsers;
import br.com.liberdadefamilia.support.TestWorkspaces;
import br.com.liberdadefamilia.workspace.Role;
import br.com.liberdadefamilia.workspace.internal.FamilyPurgeJob;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;

/** The V70 schema: builder_boards constraints, created_by ON DELETE SET NULL, FamilyPurgeJob cascade, and checks. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class BuilderSchemaIT {

    private static final String MINIMAL_DEF =
            "{\"schemaVersion\":1,\"variables\":[],\"tables\":[],\"summaries\":[],\"chart\":null}";

    @Autowired
    JdbcClient jdbc;

    @Autowired
    TestUsers users;

    @Autowired
    TestWorkspaces workspaces;

    @Autowired
    FamilyPurgeJob purgeJob;

    private UUID ownerId;
    private UUID workspaceId;
    private UUID memberId;

    @BeforeEach
    void family() {
        ownerId = users.create("Ana Teste", "ana@example.com");
        workspaceId = workspaces.createFor(ownerId);
        memberId = membershipId(workspaceId, ownerId);
    }

    @Test
    void workspaceModulesAcceptsBuilderAndAuditAcceptsBoard() {
        assertThatCode(() -> jdbc.sql("""
                        insert into workspace_modules (workspace_id, module_key, enabled)
                        values (:ws, 'builder', true)""").param("ws", workspaceId).update())
                .doesNotThrowAnyException();

        assertThatThrownBy(() -> jdbc.sql("""
                        insert into workspace_modules (workspace_id, module_key, enabled)
                        values (:ws, 'unknown', true)""").param("ws", workspaceId).update())
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThatCode(() -> jdbc.sql("""
                        insert into audit_events (workspace_id, actor_user_id, action, target_type, target_id, metadata)
                        values (:ws, :actor, 'builder.board_deleted', 'BOARD', :target, '{}'::jsonb)""")
                        .param("ws", workspaceId)
                        .param("actor", ownerId)
                        .param("target", UUID.randomUUID())
                        .update())
                .doesNotThrowAnyException();

        assertThatThrownBy(() -> jdbc.sql("""
                        insert into audit_events (workspace_id, actor_user_id, action, target_type, target_id, metadata)
                        values (:ws, :actor, 'builder.board_deleted', 'UNKNOWN', :target, '{}'::jsonb)""")
                        .param("ws", workspaceId)
                        .param("actor", ownerId)
                        .param("target", UUID.randomUUID())
                        .update())
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void boardChecksEnforceTitleSlugSchemaAndVersion() {
        assertThatThrownBy(() -> insertBoard(workspaceId, "   ", null, null, 1, 1, memberId))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> insertBoard(workspaceId, "a".repeat(81), null, null, 1, 1, memberId))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> insertBoard(workspaceId, "Ok", "d".repeat(241), null, 1, 1, memberId))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> insertBoard(workspaceId, "Ok", null, "Bad_Slug", 1, 1, memberId))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> insertBoard(workspaceId, "Ok", null, "a".repeat(65), 1, 1, memberId))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> insertBoard(workspaceId, "Ok", null, null, 2, 1, memberId))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> insertBoard(workspaceId, "Ok", null, null, 1, 0, memberId))
                .isInstanceOf(DataIntegrityViolationException.class);

        assertThatCode(() -> insertBoard(workspaceId, "Rateio da casa", "Descrição", "rateio-despesas-casa", 1, 1, memberId))
                .doesNotThrowAnyException();
    }

    @Test
    void deletingCreatorSetsCreatedByNullAndKeepsBoard() {
        UUID adult = users.create("Carlos Teste", "carlos@example.com");
        workspaces.addMember(workspaceId, adult, Role.ADULT);
        UUID adultMember = membershipId(workspaceId, adult);

        UUID boardId = insertBoard(workspaceId, "Viagem", null, "viagem-em-familia", 1, 1, adultMember);

        jdbc.sql("delete from memberships where workspace_id = :ws and id = :member")
                .param("ws", workspaceId)
                .param("member", adultMember)
                .update();

        long keptWithNullCreator = jdbc.sql(
                        "select count(*) from builder_boards where id = :id and created_by is null")
                .param("id", boardId)
                .query(Long.class)
                .single();
        assertThat(keptWithNullCreator).isEqualTo(1);
    }

    @Test
    void familyPurgeJobCascadesBuilderBoards() {
        insertBoard(workspaceId, "Reforma", null, "reforma-ou-obra", 1, 1, memberId);
        OffsetDateTime expired = OffsetDateTime.ofInstant(Instant.now().minus(31, ChronoUnit.DAYS), ZoneOffset.UTC);
        jdbc.sql("update workspaces set deletion_requested_at = :at where id = :ws")
                .param("at", expired)
                .param("ws", workspaceId)
                .update();

        purgeJob.purge();

        long count = jdbc.sql("select count(*) from builder_boards where workspace_id = :ws")
                .param("ws", workspaceId)
                .query(Long.class)
                .single();
        assertThat(count).isZero();
    }

    private UUID insertBoard(
            UUID ws,
            String title,
            String description,
            String templateSlug,
            int schemaVersion,
            int version,
            UUID createdBy) {
        return jdbc.sql("""
                        insert into builder_boards
                            (workspace_id, title, description, template_slug, schema_version, definition, version, created_by)
                        values (:ws, :title, :desc, :slug, :schemaVersion, cast(:def as jsonb), :version, :createdBy)
                        returning id""")
                .param("ws", ws)
                .param("title", title)
                .param("desc", description)
                .param("slug", templateSlug)
                .param("schemaVersion", schemaVersion)
                .param("def", MINIMAL_DEF)
                .param("version", version)
                .param("createdBy", createdBy)
                .query(UUID.class)
                .single();
    }

    private UUID membershipId(UUID ws, UUID userId) {
        return jdbc.sql("select id from memberships where workspace_id = :ws and user_id = :user")
                .param("ws", ws)
                .param("user", userId)
                .query(UUID.class)
                .single();
    }
}
