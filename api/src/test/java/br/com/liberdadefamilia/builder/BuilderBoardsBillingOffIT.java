package br.com.liberdadefamilia.builder;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.liberdadefamilia.TestcontainersConfiguration;
import br.com.liberdadefamilia.support.CsrfSession;
import br.com.liberdadefamilia.support.TestUsers;
import br.com.liberdadefamilia.support.TestWorkspaces;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

/** With billing off, FREE families are not capped at 2 active Construtor boards (D5). */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@TestPropertySource(properties = "liberdade.billing.enabled=false")
class BuilderBoardsBillingOffIT {

    @Autowired
    MockMvcTester mvc;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    TestUsers users;

    @Autowired
    TestWorkspaces workspaces;

    @Test
    void freeFamilyCreatesMoreThanTwoBoardsWhenBillingIsOff() {
        UUID ana = users.create("Ana Teste", "ana" + UUID.randomUUID() + "@example.com");
        UUID ws = workspaces.createFor(ana);
        jdbc.sql("insert into workspace_modules (workspace_id, module_key, enabled) values (:ws, 'builder', true)")
                .param("ws", ws)
                .update();

        for (int i = 1; i <= 3; i++) {
            var res = mvc.post()
                    .uri("/v1/workspaces/" + ws + "/builder/boards")
                    .with(TestUsers.signedIn(ana, null))
                    .with(CsrfSession.start(mvc, TestUsers.signedIn(ana, null)))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"title\":\"Quadro " + i + "\"}")
                    .exchange();
            assertThat(res).hasStatus(201);
        }

        var list = mvc.get()
                .uri("/v1/workspaces/" + ws + "/builder/boards")
                .with(TestUsers.signedIn(ana, null))
                .exchange();
        assertThat(list).hasStatusOk();
        assertThat(list).bodyJson().extractingPath("$.activeCount").isEqualTo(3);
        assertThat(list).bodyJson().extractingPath("$.limitReached").isEqualTo(false);
        assertThat(list)
                .bodyJson()
                .extractingPath("$.connectedVariablesAvailable")
                .isEqualTo(true);
    }
}
