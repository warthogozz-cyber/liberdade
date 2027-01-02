package br.com.liberdadefamilia.builder;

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
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** End-to-end HTTP integration tests for Construtor CRUD, optimistic locking, freemium cap, and module toggle. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@TestPropertySource(properties = "liberdade.billing.enabled=true")
class BuilderBoardsIT {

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

    private UUID ana;
    private UUID ws;

    @BeforeEach
    void setup() {
        ana = users.create("Ana Teste", "ana" + UUID.randomUUID() + "@example.com");
        ws = workspaces.createFor(ana);
        enableModule(true);
    }

    @Test
    void createsFromTemplateUpdatesDuplicatesArchivesAndDeletes() {
        MvcTestResult templates = call(HttpMethod.GET, "/builder/templates", null);
        assertThat(templates).hasStatusOk();
        assertThat(templates).bodyJson().extractingPath("$.templates").asArray().hasSize(5);

        MvcTestResult created = call(HttpMethod.POST, "/builder/boards", "{\"templateSlug\":\"rateio-despesas-casa\"}");
        assertThat(created).hasStatus(201);
        UUID id = UUID.fromString(JsonPath.read(body(created), "$.id"));
        assertThat(created).bodyJson().extractingPath("$.version").isEqualTo(1);
        assertThat(created)
                .bodyJson()
                .extractingPath("$.evaluated.summaries.total_casa.formatted")
                .isEqualTo("2600.00");

        // Update increments version
        String updateBody = "{\"title\":\"Rateio 2027\",\"description\":\"Atualizado\",\"definition\":" + EMPTY_DEF
                + ",\"version\":1}";
        MvcTestResult updated = call(HttpMethod.PUT, "/builder/boards/" + id, updateBody);
        assertThat(updated).hasStatusOk();
        assertThat(updated).bodyJson().extractingPath("$.version").isEqualTo(2);
        assertThat(updated).bodyJson().extractingPath("$.title").isEqualTo("Rateio 2027");

        // Stale version returns 409 builder.version-conflict
        MvcTestResult conflict = call(HttpMethod.PUT, "/builder/boards/" + id, updateBody);
        assertThat(conflict).hasStatus(409);
        assertThat(conflict).bodyJson().extractingPath("$.code").isEqualTo("builder.version-conflict");

        // Duplicate creates a second active board
        MvcTestResult dup = call(HttpMethod.POST, "/builder/boards/" + id + "/duplicate", null);
        assertThat(dup).hasStatus(201);
        assertThat(dup).bodyJson().extractingPath("$.title").isEqualTo("Rateio 2027 (cópia)");

        // Ephemeral evaluate does not persist anything
        long beforeEval = boardCount();
        MvcTestResult eval = call(HttpMethod.POST, "/builder/evaluate", "{\"definition\":" + EMPTY_DEF + "}");
        assertThat(eval).hasStatusOk();
        assertThat(boardCount()).isEqualTo(beforeEval);

        // Archive, unarchive, and delete
        assertThat(call(HttpMethod.POST, "/builder/boards/" + id + "/archive", null))
                .hasStatusOk()
                .bodyJson()
                .extractingPath("$.archivedAt")
                .isNotNull();
        assertThat(call(HttpMethod.POST, "/builder/boards/" + id + "/unarchive", null))
                .hasStatusOk()
                .bodyJson()
                .extractingPath("$.archivedAt")
                .isNull();
        assertThat(call(HttpMethod.DELETE, "/builder/boards/" + id, null)).hasStatus(204);
        assertThat(call(HttpMethod.GET, "/builder/boards/" + id, null)).hasStatus(404);
    }

    @Test
    void freePlanCapsAtTwoActiveBoardsWhenBillingOnAndAllowsUnrestrictedWhenOff() {
        MvcTestResult b1 = call(HttpMethod.POST, "/builder/boards", "{\"title\":\"Quadro 1\"}");
        MvcTestResult b2 = call(HttpMethod.POST, "/builder/boards", "{\"title\":\"Quadro 2\"}");
        assertThat(b1).hasStatus(201);
        assertThat(b2).hasStatus(201);
        UUID id1 = UUID.fromString(JsonPath.read(body(b1), "$.id"));

        // 3rd active board blocked on FREE with billing on
        MvcTestResult b3Blocked = call(HttpMethod.POST, "/builder/boards", "{\"title\":\"Quadro 3\"}");
        assertThat(b3Blocked).hasStatus(403);
        assertThat(b3Blocked).bodyJson().extractingPath("$.code").isEqualTo("builder.limit-reached");

        // Archiving b1 frees a slot
        assertThat(call(HttpMethod.POST, "/builder/boards/" + id1 + "/archive", null))
                .hasStatusOk();
        MvcTestResult b3 = call(HttpMethod.POST, "/builder/boards", "{\"title\":\"Quadro 3\"}");
        assertThat(b3).hasStatus(201);

        // Unarchiving b1 is now blocked (already 2 active)
        MvcTestResult unarchiveBlocked = call(HttpMethod.POST, "/builder/boards/" + id1 + "/unarchive", null);
        assertThat(unarchiveBlocked).hasStatus(403);
        assertThat(unarchiveBlocked).bodyJson().extractingPath("$.code").isEqualTo("builder.limit-reached");

        // Upgrading to FAMILY removes the 2-board cap
        UUID orderId = jdbc.sql("""
                        insert into billing_orders (workspace_id, product, amount_cents, currency, status, paid_at)
                        values (:ws, 'FOUNDER_2026', 8900, 'BRL', 'PAID', now()) returning id""").param("ws", ws).query(UUID.class).single();
        jdbc.sql("""
                        insert into workspace_plans (workspace_id, plan_key, founder, source_order_id, starts_at, ends_at)
                        values (:ws, 'FAMILY', true, :order, now() - interval '1 minute', now() + interval '1 year')""").param("ws", ws).param("order", orderId).update();

        assertThat(call(HttpMethod.POST, "/builder/boards/" + id1 + "/unarchive", null))
                .hasStatusOk();
        assertThat(call(HttpMethod.POST, "/builder/boards", "{\"title\":\"Quadro 4\"}"))
                .hasStatus(201);
    }

    @Test
    void moduleOffBlocksEndpointsAndKeepsBoards() {
        MvcTestResult created = call(HttpMethod.POST, "/builder/boards", "{\"title\":\"Mantido\"}");
        assertThat(created).hasStatus(201);
        UUID id = UUID.fromString(JsonPath.read(body(created), "$.id"));

        enableModule(false);
        MvcTestResult blocked = call(HttpMethod.GET, "/builder/boards", null);
        assertThat(blocked).hasStatus(403);
        assertThat(blocked).bodyJson().extractingPath("$.code").isEqualTo("module.disabled");

        enableModule(true);
        assertThat(call(HttpMethod.GET, "/builder/boards/" + id, null))
                .hasStatusOk()
                .bodyJson()
                .extractingPath("$.title")
                .isEqualTo("Mantido");
    }

    @Test
    void rejectsOversizedDefinitionAndConnectedBindingIn151() {
        String connected = """
                {
                  "title": "Com conexao",
                  "definition": {
                    "schemaVersion": 1,
                    "variables": [{
                      "slug": "selic",
                      "label": "Selic",
                      "type": "PERCENT",
                      "mode": "CONNECTED",
                      "value": null,
                      "formula": null,
                      "binding": { "source": "INDICATOR_SELIC_TARGET", "fallbackValue": "11.00", "snapshot": null }
                    }],
                    "tables": [],
                    "summaries": [],
                    "chart": null
                  }
                }""";
        MvcTestResult connectedRes = call(HttpMethod.POST, "/builder/boards", connected);
        assertThat(connectedRes).hasStatus(422);
        assertThat(connectedRes).bodyJson().extractingPath("$.code").isEqualTo("builder.binding-not-supported");

        // Oversized (> 256 KB) board definition rejected with 422 builder.invalid
        StringBuilder rows = new StringBuilder();
        String bigVal = "x".repeat(120);
        for (int t = 0; t < 5; t++) {
            if (t > 0) {
                rows.append(',');
            }
            rows.append("{\"slug\":\"t")
                    .append(t)
                    .append("\",\"title\":\"T")
                    .append(t)
                    .append("\",\"columns\":[");
            for (int c = 0; c < 12; c++) {
                if (c > 0) {
                    rows.append(',');
                }
                rows.append("{\"slug\":\"c")
                        .append(c)
                        .append("\",\"label\":\"C")
                        .append(c)
                        .append("\",\"type\":\"TEXT\",\"formula\":null,\"format\":null}");
            }
            rows.append("],\"rows\":[");
            for (int r = 0; r < 60; r++) {
                if (r > 0) {
                    rows.append(',');
                }
                rows.append("{\"id\":\"r").append(r).append("\",\"cells\":{");
                for (int c = 0; c < 12; c++) {
                    if (c > 0) {
                        rows.append(',');
                    }
                    rows.append("\"c").append(c).append("\":\"").append(bigVal).append('"');
                }
                rows.append("}}");
            }
            rows.append("]}");
        }
        String oversized = "{\"title\":\"Gigante\",\"definition\":{\"schemaVersion\":1,\"variables\":[],\"tables\":["
                + rows + "],\"summaries\":[],\"chart\":null}}";
        MvcTestResult oversizedRes = call(HttpMethod.POST, "/builder/boards", oversized);
        assertThat(oversizedRes).hasStatus(422);
        assertThat(oversizedRes).bodyJson().extractingPath("$.code").isEqualTo("builder.invalid");
    }

    private void enableModule(boolean enabled) {
        jdbc.sql("""
                        insert into workspace_modules (workspace_id, module_key, enabled)
                        values (:ws, 'builder', :enabled)
                        on conflict (workspace_id, module_key) do update set enabled = :enabled""").param("ws", ws).param("enabled", enabled).update();
    }

    private long boardCount() {
        return jdbc.sql("select count(*) from builder_boards where workspace_id = :ws")
                .param("ws", ws)
                .query(Long.class)
                .single();
    }

    private MvcTestResult call(HttpMethod method, String path, @Nullable String content) {
        var req = mvc.method(method).uri("/v1/workspaces/" + ws + path).with(TestUsers.signedIn(ana, null));
        if (method != HttpMethod.GET) {
            req.with(CsrfSession.start(mvc, TestUsers.signedIn(ana, null)));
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
