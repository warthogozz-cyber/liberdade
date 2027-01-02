package br.com.liberdadefamilia.audit;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.liberdadefamilia.TestcontainersConfiguration;
import br.com.liberdadefamilia.support.CsrfSession;
import br.com.liberdadefamilia.support.TestUsers;
import br.com.liberdadefamilia.support.TestWorkspaces;
import com.jayway.jsonpath.JsonPath;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** Permanent deletion of a Construtor board is audited as BOARD with empty metadata; creates/edits are not (D7). */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class BuilderAuditIT {

    private record Row(
            String action, String targetType, @Nullable UUID targetId, UUID actorUserId, String metadata) {}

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
    void family() {
        ana = users.create("Ana Teste", "ana" + UUID.randomUUID() + "@example.com");
        ws = workspaces.createFor(ana);
        jdbc.sql("insert into workspace_modules (workspace_id, module_key, enabled) values (:ws, 'builder', true)")
                .param("ws", ws)
                .update();
    }

    @Test
    void auditsBoardDeletionWithoutSensitiveMetadata() {
        MvcTestResult created = send(HttpMethod.POST, "/builder/boards", "{\"templateSlug\":\"rateio-despesas-casa\"}");
        assertThat(created).hasStatus(201);
        UUID boardId = UUID.fromString(JsonPath.read(body(created), "$.id"));

        MvcTestResult updated = send(
                HttpMethod.PUT,
                "/builder/boards/" + boardId,
                "{\"title\":\"Rateio privado\",\"description\":null,\"definition\":{\"schemaVersion\":1,\"variables\":[],\"tables\":[],\"summaries\":[],\"chart\":null},\"version\":1}");
        assertThat(updated).hasStatus(200);
        assertThat(rows()).isEmpty();

        assertThat(send(HttpMethod.DELETE, "/builder/boards/" + boardId, null)).hasStatus(204);

        List<Row> auditRows = rows();
        assertThat(auditRows).hasSize(1);
        Row row = auditRows.get(0);
        assertThat(row.action()).isEqualTo("builder.board_deleted");
        assertThat(row.targetType()).isEqualTo("BOARD");
        assertThat(row.targetId()).isEqualTo(boardId);
        assertThat(row.actorUserId()).isEqualTo(ana);
        assertThat(row.metadata()).isEqualTo("{}");
    }

    private List<Row> rows() {
        return jdbc.sql("""
                        select action, target_type, target_id, actor_user_id, metadata::text as metadata
                        from audit_events
                        where workspace_id = :ws and action like 'builder.%'
                        order by occurred_at, id""")
                .param("ws", ws)
                .query((rs, i) -> new Row(
                        rs.getString("action"),
                        rs.getString("target_type"),
                        rs.getObject("target_id", UUID.class),
                        rs.getObject("actor_user_id", UUID.class),
                        rs.getString("metadata")))
                .list();
    }

    private MvcTestResult send(HttpMethod method, String path, @Nullable String body) {
        var req = mvc.method(method).uri("/v1/workspaces/" + ws + path).with(TestUsers.signedIn(ana, null));
        if (method != HttpMethod.GET) {
            req.with(CsrfSession.start(mvc, TestUsers.signedIn(ana, null)));
        }
        if (body != null) {
            req.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return req.exchange();
    }

    private static String body(MvcTestResult result) {
        try {
            return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }
}
