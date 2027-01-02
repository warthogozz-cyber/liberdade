package br.com.liberdadefamilia.builder;

import static br.com.liberdadefamilia.workspace.Role.ADULT;
import static br.com.liberdadefamilia.workspace.Role.VIEWER;
import static br.com.liberdadefamilia.workspace.Role.YOUTH;
import static org.assertj.core.api.Assertions.assertThat;

import br.com.liberdadefamilia.TestcontainersConfiguration;
import br.com.liberdadefamilia.support.CsrfSession;
import br.com.liberdadefamilia.support.TestUsers;
import br.com.liberdadefamilia.support.TestWorkspaces;
import com.jayway.jsonpath.JsonPath;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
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

/** Authorization matrix for Construtor: YOUTH gets 403 everywhere; VIEWER reads and evaluates only. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class BuilderAuthzIT {

    private static final String EMPTY_DEF =
            "{\"schemaVersion\":1,\"variables\":[],\"tables\":[],\"summaries\":[],\"chart\":null}";

    @Autowired
    MockMvcTester mvc;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    TestUsers users;

    @Autowired
    TestWorkspaces workspaces;

    private UUID owner;
    private UUID adult;
    private UUID youth;
    private UUID viewer;
    private UUID ws;
    private UUID boardId;

    @BeforeEach
    void setup() {
        owner = users.create("Ana Teste", "ana" + UUID.randomUUID() + "@example.com");
        adult = users.create("Bia Teste", "bia" + UUID.randomUUID() + "@example.com");
        youth = users.create("Leo Teste", "leo" + UUID.randomUUID() + "@example.com");
        viewer = users.create("Vera Teste", "vera" + UUID.randomUUID() + "@example.com");
        ws = workspaces.createFor(owner);
        workspaces.addMember(ws, adult, ADULT);
        workspaces.addMember(ws, youth, YOUTH);
        workspaces.addMember(ws, viewer, VIEWER);
        jdbc.sql("insert into workspace_modules (workspace_id, module_key, enabled) values (:ws, 'builder', true)")
                .param("ws", ws)
                .update();
        MvcTestResult created =
                call(owner, HttpMethod.POST, "/builder/boards", "{\"templateSlug\":\"rateio-despesas-casa\"}");
        assertThat(created).hasStatus(201);
        boardId = UUID.fromString(JsonPath.read(body(created), "$.id"));
    }

    @Test
    void youthGets403OnAllBuilderEndpoints() {
        String evalBody = "{\"definition\":" + EMPTY_DEF + "}";
        String updateBody = "{\"title\":\"X\",\"description\":null,\"definition\":" + EMPTY_DEF + ",\"version\":1}";
        assertThat(call(youth, HttpMethod.GET, "/builder/boards", null)).hasStatus(403);
        assertThat(call(youth, HttpMethod.GET, "/builder/templates", null)).hasStatus(403);
        assertThat(call(youth, HttpMethod.GET, "/builder/boards/" + boardId, null))
                .hasStatus(403);
        assertThat(call(youth, HttpMethod.POST, "/builder/evaluate", evalBody)).hasStatus(403);
        assertThat(call(youth, HttpMethod.POST, "/builder/boards", "{\"title\":\"Novo\"}"))
                .hasStatus(403);
        assertThat(call(youth, HttpMethod.PUT, "/builder/boards/" + boardId, updateBody))
                .hasStatus(403);
        assertThat(call(youth, HttpMethod.POST, "/builder/boards/" + boardId + "/duplicate", null))
                .hasStatus(403);
        assertThat(call(youth, HttpMethod.POST, "/builder/boards/" + boardId + "/archive", null))
                .hasStatus(403);
        assertThat(call(youth, HttpMethod.POST, "/builder/boards/" + boardId + "/unarchive", null))
                .hasStatus(403);
        assertThat(call(youth, HttpMethod.DELETE, "/builder/boards/" + boardId, null))
                .hasStatus(403);
    }

    @Test
    void viewerReadsAndEvaluatesButCannotMutate() {
        String evalBody = "{\"definition\":" + EMPTY_DEF + "}";
        String updateBody = "{\"title\":\"X\",\"description\":null,\"definition\":" + EMPTY_DEF + ",\"version\":1}";
        assertThat(call(viewer, HttpMethod.GET, "/builder/boards", null)).hasStatus(200);
        assertThat(call(viewer, HttpMethod.GET, "/builder/templates", null)).hasStatus(200);
        assertThat(call(viewer, HttpMethod.GET, "/builder/boards/" + boardId, null))
                .hasStatus(200);
        assertThat(call(viewer, HttpMethod.POST, "/builder/evaluate", evalBody)).hasStatus(200);

        assertThat(call(viewer, HttpMethod.POST, "/builder/boards", "{\"title\":\"Novo\"}"))
                .hasStatus(403);
        assertThat(call(viewer, HttpMethod.PUT, "/builder/boards/" + boardId, updateBody))
                .hasStatus(403);
        assertThat(call(viewer, HttpMethod.POST, "/builder/boards/" + boardId + "/duplicate", null))
                .hasStatus(403);
        assertThat(call(viewer, HttpMethod.POST, "/builder/boards/" + boardId + "/archive", null))
                .hasStatus(403);
        assertThat(call(viewer, HttpMethod.POST, "/builder/boards/" + boardId + "/unarchive", null))
                .hasStatus(403);
        assertThat(call(viewer, HttpMethod.DELETE, "/builder/boards/" + boardId, null))
                .hasStatus(403);
    }

    private MvcTestResult call(UUID caller, HttpMethod method, String path, @Nullable String content) {
        var req = mvc.method(method).uri("/v1/workspaces/" + ws + path).with(TestUsers.signedIn(caller, null));
        if (method != HttpMethod.GET) {
            req.with(CsrfSession.start(mvc, TestUsers.signedIn(caller, null)));
        }
        if (content != null) {
            req.contentType(MediaType.APPLICATION_JSON).content(content);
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
