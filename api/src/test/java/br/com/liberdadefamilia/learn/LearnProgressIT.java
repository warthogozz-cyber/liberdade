package br.com.liberdadefamilia.learn;

import static br.com.liberdadefamilia.workspace.Role.ADULT;
import static br.com.liberdadefamilia.workspace.Role.VIEWER;
import static br.com.liberdadefamilia.workspace.Role.YOUTH;
import static org.assertj.core.api.Assertions.assertThat;

import br.com.liberdadefamilia.TestcontainersConfiguration;
import br.com.liberdadefamilia.support.CsrfSession;
import br.com.liberdadefamilia.support.TestUsers;
import br.com.liberdadefamilia.support.TestWorkspaces;
import br.com.liberdadefamilia.workspace.MemberRemoved;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.event.EventListener;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, LearnProgressIT.EventProbeConfig.class})
class LearnProgressIT {

    @TestConfiguration(proxyBeanMethods = false)
    static class EventProbeConfig {

        @Bean
        EventProbe eventProbe() {
            return new EventProbe();
        }
    }

    static class EventProbe {

        final List<LearnLessonCompleted> completed = new CopyOnWriteArrayList<>();
        final List<LearnProgressChanged> changed = new CopyOnWriteArrayList<>();

        @EventListener
        void on(LearnLessonCompleted event) {
            completed.add(event);
        }

        @EventListener
        void on(LearnProgressChanged event) {
            changed.add(event);
        }

        void clear() {
            completed.clear();
            changed.clear();
        }
    }

    @Autowired
    MockMvcTester mvc;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    TestUsers users;

    @Autowired
    TestWorkspaces workspaces;

    @Autowired
    EventProbe probe;

    @Autowired
    ApplicationEventPublisher events;

    private UUID ana;
    private UUID bia;
    private UUID ws;

    @BeforeEach
    void setup() {
        probe.clear();
        ana = users.create("Ana Teste", "ana@example.com");
        bia = users.create("Bia Teste", "bia@example.com");
        ws = workspaces.createFor(ana);
        workspaces.addMember(ws, bia, ADULT);
        toggleLearn(ana, ws, true);
    }

    @Test
    void putIsIdempotentAndDoesNotRepublishEvent() {
        MvcTestResult first = put(ana, ws, "organizar-o-mes", "olhar-entradas-e-saidas");
        assertThat(first).hasStatusOk();
        String firstCompletedAt = JsonPath.read(body(first), "$.completedAt");
        assertThat(JsonPath.<String>read(body(first), "$.trackSlug")).isEqualTo("organizar-o-mes");
        assertThat(JsonPath.<String>read(body(first), "$.lessonSlug")).isEqualTo("olhar-entradas-e-saidas");
        assertThat(probe.completed.stream().filter(e -> e.workspaceId().equals(ws)))
                .hasSize(1);
        assertThat(probe.changed.stream().filter(e -> e.workspaceId().equals(ws)))
                .hasSize(1);

        probe.clear();
        MvcTestResult second = put(ana, ws, "organizar-o-mes", "olhar-entradas-e-saidas");
        assertThat(second).hasStatusOk();
        assertThat(JsonPath.<String>read(body(second), "$.completedAt")).isEqualTo(firstCompletedAt);
        assertThat(probe.completed.stream().filter(e -> e.workspaceId().equals(ws)))
                .isEmpty();
        assertThat(probe.changed.stream().filter(e -> e.workspaceId().equals(ws)))
                .isEmpty();
    }

    @Test
    void deleteIsIdempotentAndOnlyPublishesWhenDeleted() {
        assertThat(put(ana, ws, "organizar-o-mes", "olhar-entradas-e-saidas")).hasStatusOk();
        probe.clear();

        assertThat(delete(ana, ws, "organizar-o-mes", "olhar-entradas-e-saidas"))
                .hasStatus(204);
        assertThat(probe.changed.stream().filter(e -> e.workspaceId().equals(ws)))
                .hasSize(1);

        probe.clear();
        assertThat(delete(ana, ws, "organizar-o-mes", "olhar-entradas-e-saidas"))
                .hasStatus(204);
        assertThat(probe.changed.stream().filter(e -> e.workspaceId().equals(ws)))
                .isEmpty();
    }

    @Test
    void unknownSlugReturns404() {
        MvcTestResult badPut = put(ana, ws, "organizar-o-mes", "inexistente");
        assertThat(badPut).hasStatus(404);
        assertThat(badPut).bodyJson().extractingPath("$.code").isEqualTo("learn.not-found");

        MvcTestResult badDelete = delete(ana, ws, "trilha-inexistente", "olhar-entradas-e-saidas");
        assertThat(badDelete).hasStatus(404);
        assertThat(badDelete).bodyJson().extractingPath("$.code").isEqualTo("learn.not-found");
    }

    @Test
    void progressIsIsolatedPerMember() {
        assertThat(put(ana, ws, "organizar-o-mes", "olhar-entradas-e-saidas")).hasStatusOk();

        MvcTestResult anaProgress = get(ana, ws);
        assertThat(anaProgress).hasStatusOk();
        assertThat(JsonPath.<Integer>read(body(anaProgress), "$.totalLessons")).isEqualTo(25);
        assertThat(JsonPath.<Integer>read(body(anaProgress), "$.totalCompleted"))
                .isEqualTo(1);

        MvcTestResult biaProgress = get(bia, ws);
        assertThat(biaProgress).hasStatusOk();
        assertThat(JsonPath.<Integer>read(body(biaProgress), "$.totalCompleted"))
                .isEqualTo(0);

        assertThat(delete(bia, ws, "organizar-o-mes", "olhar-entradas-e-saidas"))
                .hasStatus(204);
        assertThat(JsonPath.<Integer>read(body(get(ana, ws)), "$.totalCompleted"))
                .isEqualTo(1);
    }

    @Test
    void moduleOffBlocksEndpointsAndKeepsRows() {
        assertThat(put(ana, ws, "organizar-o-mes", "olhar-entradas-e-saidas")).hasStatusOk();
        toggleLearn(ana, ws, false);

        assertThat(get(ana, ws)).hasStatus(403);
        assertThat(put(ana, ws, "organizar-o-mes", "separar-fixos-e-variaveis")).hasStatus(403);
        assertThat(delete(ana, ws, "organizar-o-mes", "olhar-entradas-e-saidas"))
                .hasStatus(403);

        toggleLearn(ana, ws, true);
        assertThat(JsonPath.<Integer>read(body(get(ana, ws)), "$.totalCompleted"))
                .isEqualTo(1);
    }

    @Test
    void youthAndViewerCanSaveOwnProgress() {
        UUID leo = users.create("Leo Teste", "leo@example.com");
        UUID vera = users.create("Vera Teste", "vera@example.com");
        workspaces.addMember(ws, leo, YOUTH);
        workspaces.addMember(ws, vera, VIEWER);

        assertThat(put(leo, ws, "mesada-e-jovens", "combinar-a-mesada")).hasStatusOk();
        assertThat(put(vera, ws, "reserva-de-emergencia", "para-que-serve")).hasStatusOk();
        assertThat(JsonPath.<Integer>read(body(get(leo, ws)), "$.totalCompleted"))
                .isEqualTo(1);
        assertThat(JsonPath.<Integer>read(body(get(vera, ws)), "$.totalCompleted"))
                .isEqualTo(1);
    }

    @Test
    void memberRemovedDeletesProgress() {
        UUID biaMembership = workspaces.membershipOf(ws, bia);
        assertThat(put(bia, ws, "organizar-o-mes", "olhar-entradas-e-saidas")).hasStatusOk();
        assertThat(put(ana, ws, "organizar-o-mes", "olhar-entradas-e-saidas")).hasStatusOk();

        events.publishEvent(new MemberRemoved(ws, biaMembership, ana, MemberRemoved.Reason.BY_OWNER));

        assertThat(jdbc.sql("""
                        select count(*) from learning_lesson_progress
                        where workspace_id = :ws and membership_id = :member""")
                        .param("ws", ws)
                        .param("member", biaMembership)
                        .query(Long.class)
                        .single())
                .isZero();
        assertThat(JsonPath.<Integer>read(body(get(ana, ws)), "$.totalCompleted"))
                .isEqualTo(1);
    }

    private void toggleLearn(UUID caller, UUID workspaceId, boolean enabled) {
        MvcTestResult result = mvc.put()
                .uri("/v1/workspaces/" + workspaceId + "/modules/learn")
                .with(TestUsers.signedIn(caller, null))
                .with(CsrfSession.start(mvc, TestUsers.signedIn(caller, null)))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"enabled\":" + enabled + "}")
                .exchange();
        assertThat(result).hasStatusOk();
    }

    private MvcTestResult get(UUID caller, UUID workspaceId) {
        return mvc.get()
                .uri("/v1/workspaces/" + workspaceId + "/learn/progress")
                .with(TestUsers.signedIn(caller, null))
                .exchange();
    }

    private MvcTestResult put(UUID caller, UUID workspaceId, String track, String lesson) {
        return mvc.put()
                .uri("/v1/workspaces/" + workspaceId + "/learn/tracks/" + track + "/lessons/" + lesson)
                .with(TestUsers.signedIn(caller, null))
                .with(CsrfSession.start(mvc, TestUsers.signedIn(caller, null)))
                .exchange();
    }

    private MvcTestResult delete(UUID caller, UUID workspaceId, String track, String lesson) {
        return mvc.delete()
                .uri("/v1/workspaces/" + workspaceId + "/learn/tracks/" + track + "/lessons/" + lesson)
                .with(TestUsers.signedIn(caller, null))
                .with(CsrfSession.start(mvc, TestUsers.signedIn(caller, null)))
                .exchange();
    }

    private static String body(MvcTestResult result) {
        try {
            return result.getResponse().getContentAsString();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
