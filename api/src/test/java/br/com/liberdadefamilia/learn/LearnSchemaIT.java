package br.com.liberdadefamilia.learn;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import br.com.liberdadefamilia.TestcontainersConfiguration;
import br.com.liberdadefamilia.support.TestUsers;
import br.com.liberdadefamilia.support.TestWorkspaces;
import br.com.liberdadefamilia.workspace.Role;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;

/** The V60 schema: learning_lesson_progress constraints, composite FK, cascades, and workspace_modules key. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class LearnSchemaIT {

    @Autowired
    JdbcClient jdbc;

    @Autowired
    TestUsers users;

    @Autowired
    TestWorkspaces workspaces;

    private UUID workspaceId;
    private UUID memberId;

    @BeforeEach
    void family() {
        UUID owner = users.create("Ana Teste", "ana@example.com");
        workspaceId = workspaces.createFor(owner);
        memberId = membershipId(workspaceId, owner);
    }

    @Test
    void workspaceModulesAcceptsLearnAndRejectsUnknown() {
        assertThatCode(() -> jdbc.sql("""
                        insert into workspace_modules (workspace_id, module_key, enabled)
                        values (:ws, 'learn', true)""").param("ws", workspaceId).update()).doesNotThrowAnyException();
        assertThatThrownBy(() -> jdbc.sql("""
                        insert into workspace_modules (workspace_id, module_key, enabled)
                        values (:ws, 'unknown', true)""").param("ws", workspaceId).update())
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void slugChecksEnforceFormat() {
        String tooLong = "a".repeat(65);
        for (String bad : new String[] {"Organizar", "a_b", "", tooLong}) {
            assertThatThrownBy(() -> insertProgress(workspaceId, memberId, bad, "valid-lesson"))
                    .as("track_slug=%s", bad)
                    .isInstanceOf(DataIntegrityViolationException.class);
            assertThatThrownBy(() -> insertProgress(workspaceId, memberId, "valid-track", bad))
                    .as("lesson_slug=%s", bad)
                    .isInstanceOf(DataIntegrityViolationException.class);
        }
        assertThatCode(() -> insertProgress(workspaceId, memberId, "organizar-o-mes", "olhar-entradas-e-saidas"))
                .doesNotThrowAnyException();
    }

    @Test
    void compositeFkBlocksMismatchedWorkspace() {
        UUID otherOwner = users.create("Bia Teste", "bia@example.com");
        UUID otherWs = workspaces.createFor(otherOwner);
        UUID otherMember = membershipId(otherWs, otherOwner);

        assertThatThrownBy(() -> insertProgress(workspaceId, otherMember, "organizar-o-mes", "olhar-entradas-e-saidas"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void deletingMembershipOrWorkspaceCascades() {
        UUID adult = users.create("Carlos Teste", "carlos@example.com");
        workspaces.addMember(workspaceId, adult, Role.ADULT);
        UUID adultMember = membershipId(workspaceId, adult);

        insertProgress(workspaceId, adultMember, "organizar-o-mes", "olhar-entradas-e-saidas");
        insertProgress(workspaceId, memberId, "organizar-o-mes", "separar-fixos-e-variaveis");

        jdbc.sql("delete from memberships where workspace_id = :ws and id = :member")
                .param("ws", workspaceId)
                .param("member", adultMember)
                .update();
        assertThat(countFor(workspaceId, adultMember)).isZero();
        assertThat(countFor(workspaceId, memberId)).isEqualTo(1);

        jdbc.sql("delete from workspaces where id = :ws")
                .param("ws", workspaceId)
                .update();
        assertThat(countFor(workspaceId, memberId)).isZero();
    }

    @Test
    void primaryKeyPreventsDuplicateLesson() {
        insertProgress(workspaceId, memberId, "organizar-o-mes", "olhar-entradas-e-saidas");

        assertThatThrownBy(() -> insertProgress(workspaceId, memberId, "organizar-o-mes", "olhar-entradas-e-saidas"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private void insertProgress(UUID ws, UUID member, String track, String lesson) {
        jdbc.sql("""
                        insert into learning_lesson_progress (workspace_id, membership_id, track_slug, lesson_slug)
                        values (:ws, :member, :track, :lesson)""")
                .param("ws", ws)
                .param("member", member)
                .param("track", track)
                .param("lesson", lesson)
                .update();
    }

    private UUID membershipId(UUID ws, UUID userId) {
        return jdbc.sql("select id from memberships where workspace_id = :ws and user_id = :user")
                .param("ws", ws)
                .param("user", userId)
                .query(UUID.class)
                .single();
    }

    private long countFor(UUID ws, UUID member) {
        return jdbc.sql("""
                        select count(*) from learning_lesson_progress
                        where workspace_id = :ws and membership_id = :member""")
                .param("ws", ws)
                .param("member", member)
                .query(Long.class)
                .single();
    }
}
