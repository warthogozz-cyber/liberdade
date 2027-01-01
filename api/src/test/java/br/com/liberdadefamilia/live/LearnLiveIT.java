package br.com.liberdadefamilia.live;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.liberdadefamilia.TestcontainersConfiguration;
import br.com.liberdadefamilia.learn.LearnProgressChanged;
import br.com.liberdadefamilia.live.internal.LiveStreams;
import br.com.liberdadefamilia.support.CsrfSession;
import br.com.liberdadefamilia.support.Eventually;
import br.com.liberdadefamilia.support.SseStreams;
import br.com.liberdadefamilia.support.TestIds;
import br.com.liberdadefamilia.support.TestUsers;
import br.com.liberdadefamilia.support.TestWorkspaces;
import br.com.liberdadefamilia.workspace.MemberProfileChanged;
import br.com.liberdadefamilia.workspace.Role;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.transaction.support.TransactionTemplate;

/** The learn-progress live notice reaches only the member who changed progress, and only while learn is on. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class LearnLiveIT {

    private static final Duration WAIT = Duration.ofSeconds(5);
    private static final String NOTICE = "{\"entity\":\"learn-progress\"}";

    @Autowired
    MockMvc mockMvc;

    @Autowired
    MockMvcTester mvc;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    TestUsers users;

    @Autowired
    TestWorkspaces workspaces;

    @Autowired
    LiveStreams streams;

    @Autowired
    ApplicationEventPublisher events;

    @Autowired
    TransactionTemplate tx;

    private UUID ana;
    private UUID bia;
    private UUID ws;
    private UUID anaMembership;
    private CsrfSession anaSession;
    private CsrfSession biaSession;

    @BeforeEach
    void family() {
        ana = users.create("Ana Teste", "ana" + UUID.randomUUID() + "@example.com");
        bia = users.create("Bia Teste", "bia" + UUID.randomUUID() + "@example.com");
        ws = workspaces.createFor(ana);
        anaMembership = workspaces.membershipOf(ws, ana);
        workspaces.addMember(ws, bia, Role.ADULT, "Bia");
        anaSession = CsrfSession.start(mvc, TestUsers.signedIn(ana, null));
        biaSession = CsrfSession.start(mvc, TestUsers.signedIn(bia, null));
    }

    @AfterEach
    void closeEverything() {
        streams.all().forEach(streams::close);
    }

    private void learn(boolean enabled) {
        jdbc.sql("""
                        insert into workspace_modules (workspace_id, module_key, enabled, updated_by)
                        values (:ws, 'learn', :enabled, :ana)
                        on conflict (workspace_id, module_key) do update set enabled = :enabled""")
                .param("ws", ws)
                .param("enabled", enabled)
                .param("ana", ana)
                .update();
    }

    private void marker(MvcResult... receivers) {
        tx.executeWithoutResult(status -> events.publishEvent(new MemberProfileChanged(ws, TestIds.v7())));
        Eventually.within(WAIT, () -> {
            for (MvcResult receiver : receivers) {
                assertThat(SseStreams.changes(receiver)).anyMatch(change -> change.contains("\"members\""));
            }
        });
    }

    @Test
    void progressChangedReachesOnlySameMember() throws Exception {
        MvcResult owner = SseStreams.open(mockMvc, ws, anaSession, TestUsers.signedIn(ana, null));
        MvcResult adult = SseStreams.open(mockMvc, ws, biaSession, TestUsers.signedIn(bia, null));

        // Module off sends nothing.
        learn(false);
        tx.executeWithoutResult(status -> events.publishEvent(new LearnProgressChanged(ws, anaMembership)));
        marker(owner, adult);
        assertThat(SseStreams.changes(owner)).doesNotContain(NOTICE);
        assertThat(SseStreams.changes(adult)).doesNotContain(NOTICE);

        // Module on sends only to the member whose progress changed.
        learn(true);
        tx.executeWithoutResult(status -> events.publishEvent(new LearnProgressChanged(ws, anaMembership)));
        Eventually.within(WAIT, () -> assertThat(SseStreams.changes(owner)).contains(NOTICE));
        marker(owner, adult);
        assertThat(SseStreams.changes(adult)).doesNotContain(NOTICE);
    }
}
