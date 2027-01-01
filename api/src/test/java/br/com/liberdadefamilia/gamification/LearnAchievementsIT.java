package br.com.liberdadefamilia.gamification;

import static br.com.liberdadefamilia.workspace.Role.VIEWER;
import static br.com.liberdadefamilia.workspace.Role.YOUTH;
import static org.assertj.core.api.Assertions.assertThat;

import br.com.liberdadefamilia.TestcontainersConfiguration;
import br.com.liberdadefamilia.gamification.domain.AchievementKey;
import br.com.liberdadefamilia.support.CsrfSession;
import br.com.liberdadefamilia.support.TestUsers;
import br.com.liberdadefamilia.support.TestWorkspaces;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class LearnAchievementsIT {

    private static final List<String> TRACK_LESSONS = List.of(
            "olhar-entradas-e-saidas",
            "separar-fixos-e-variaveis",
            "definir-limites-simples",
            "prever-contas-do-ano",
            "revisao-de-10-minutos");

    @Autowired
    MockMvcTester mvc;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    TestUsers users;

    @Autowired
    TestWorkspaces workspaces;

    private UUID ana;
    private UUID ws;

    @BeforeEach
    void setup() {
        ana = users.create("Ana Teste", "ana@example.com");
        ws = workspaces.createFor(ana);
    }

    @Test
    void grantsFirstLessonAndFirstTrackOnAfterCommit() {
        toggle(ana, ws, "learn", true);
        toggle(ana, ws, "gamification", true);
        UUID member = workspaces.membershipOf(ws, ana);

        assertThat(complete(ana, ws, "organizar-o-mes", TRACK_LESSONS.getFirst()))
                .hasStatusOk();
        assertThat(earned(ws, member)).containsExactly(AchievementKey.FIRST_LESSON.name());
        assertThat(isSilent(ws, member, AchievementKey.FIRST_LESSON.name())).isFalse();

        for (String lesson : TRACK_LESSONS.subList(1, TRACK_LESSONS.size())) {
            assertThat(complete(ana, ws, "organizar-o-mes", lesson)).hasStatusOk();
        }
        assertThat(earned(ws, member))
                .containsExactlyInAnyOrder(
                        AchievementKey.FIRST_LESSON.name(), AchievementKey.FIRST_TRACK_COMPLETED.name());
        assertThat(isSilent(ws, member, AchievementKey.FIRST_TRACK_COMPLETED.name()))
                .isFalse();
    }

    @Test
    void youthAndViewerEarnLearnAchievements() {
        UUID leo = users.create("Leo Teste", "leo@example.com");
        UUID vera = users.create("Vera Teste", "vera@example.com");
        UUID leoMember = workspaces.addMember(ws, leo, YOUTH);
        UUID veraMember = workspaces.addMember(ws, vera, VIEWER);
        toggle(ana, ws, "learn", true);
        toggle(ana, ws, "gamification", true);

        for (String lesson : TRACK_LESSONS) {
            assertThat(complete(leo, ws, "organizar-o-mes", lesson)).hasStatusOk();
            assertThat(complete(vera, ws, "organizar-o-mes", lesson)).hasStatusOk();
        }
        assertThat(earned(ws, leoMember))
                .containsExactlyInAnyOrder(
                        AchievementKey.FIRST_LESSON.name(), AchievementKey.FIRST_TRACK_COMPLETED.name());
        assertThat(earned(ws, veraMember))
                .containsExactlyInAnyOrder(
                        AchievementKey.FIRST_LESSON.name(), AchievementKey.FIRST_TRACK_COMPLETED.name());
    }

    @Test
    void silentGrantWhenReEnablingModule() {
        UUID member = workspaces.membershipOf(ws, ana);
        toggle(ana, ws, "learn", true);
        assertThat(complete(ana, ws, "organizar-o-mes", TRACK_LESSONS.getFirst()))
                .hasStatusOk();
        assertThat(earned(ws, member)).isEmpty();

        toggle(ana, ws, "gamification", true);
        assertThat(earned(ws, member)).containsExactly(AchievementKey.FIRST_LESSON.name());
        assertThat(isSilent(ws, member, AchievementKey.FIRST_LESSON.name())).isTrue();

        // Completing the rest while learn is on then toggling learn off/on grants silently.
        toggle(ana, ws, "gamification", false);
        for (String lesson : TRACK_LESSONS.subList(1, TRACK_LESSONS.size())) {
            assertThat(complete(ana, ws, "organizar-o-mes", lesson)).hasStatusOk();
        }
        toggle(ana, ws, "learn", false);
        toggle(ana, ws, "gamification", true);
        assertThat(earned(ws, member)).containsExactly(AchievementKey.FIRST_LESSON.name());

        toggle(ana, ws, "learn", true);
        assertThat(earned(ws, member))
                .containsExactlyInAnyOrder(
                        AchievementKey.FIRST_LESSON.name(), AchievementKey.FIRST_TRACK_COMPLETED.name());
        assertThat(isSilent(ws, member, AchievementKey.FIRST_TRACK_COMPLETED.name()))
                .isTrue();
    }

    @Test
    void earnedStayVisibleWhenLearnIsTurnedOff() {
        toggle(ana, ws, "learn", true);
        toggle(ana, ws, "gamification", true);
        assertThat(complete(ana, ws, "organizar-o-mes", TRACK_LESSONS.getFirst()))
                .hasStatusOk();

        toggle(ana, ws, "learn", false);
        MvcTestResult result = mvc.get()
                .uri("/v1/workspaces/" + ws + "/gamification/achievements")
                .with(TestUsers.signedIn(ana, null))
                .exchange();
        assertThat(result).hasStatusOk();
        String json = body(result);
        List<String> keys = JsonPath.read(json, "$.items[*].key");
        assertThat(keys).contains(AchievementKey.FIRST_LESSON.name());
        assertThat(keys).doesNotContain(AchievementKey.FIRST_TRACK_COMPLETED.name());
    }

    private void toggle(UUID caller, UUID workspaceId, String key, boolean enabled) {
        MvcTestResult result = mvc.put()
                .uri("/v1/workspaces/" + workspaceId + "/modules/" + key)
                .with(TestUsers.signedIn(caller, null))
                .with(CsrfSession.start(mvc, TestUsers.signedIn(caller, null)))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"enabled\":" + enabled + "}")
                .exchange();
        assertThat(result).hasStatusOk();
    }

    private MvcTestResult complete(UUID caller, UUID workspaceId, String track, String lesson) {
        return mvc.put()
                .uri("/v1/workspaces/" + workspaceId + "/learn/tracks/" + track + "/lessons/" + lesson)
                .with(TestUsers.signedIn(caller, null))
                .with(CsrfSession.start(mvc, TestUsers.signedIn(caller, null)))
                .exchange();
    }

    private List<String> earned(UUID workspaceId, UUID membershipId) {
        return jdbc.sql("""
                        select achievement_key from achievements
                        where workspace_id = :ws and membership_id = :member""")
                .param("ws", workspaceId)
                .param("member", membershipId)
                .query(String.class)
                .list();
    }

    private boolean isSilent(UUID workspaceId, UUID membershipId, String key) {
        return jdbc.sql("""
                        select silent from achievements
                        where workspace_id = :ws and membership_id = :member and achievement_key = :key""")
                .param("ws", workspaceId)
                .param("member", membershipId)
                .param("key", key)
                .query(Boolean.class)
                .single();
    }

    private static String body(MvcTestResult result) {
        try {
            return result.getResponse().getContentAsString();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
