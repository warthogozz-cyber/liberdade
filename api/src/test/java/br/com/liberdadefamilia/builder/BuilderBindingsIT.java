package br.com.liberdadefamilia.builder;

import static br.com.liberdadefamilia.workspace.Role.VIEWER;
import static br.com.liberdadefamilia.workspace.Role.YOUTH;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doReturn;

import br.com.liberdadefamilia.TestcontainersConfiguration;
import br.com.liberdadefamilia.billing.Plans;
import br.com.liberdadefamilia.support.CsrfSession;
import br.com.liberdadefamilia.support.TestUsers;
import br.com.liberdadefamilia.support.TestWorkspaces;
import com.jayway.jsonpath.JsonPath;
import java.io.UnsupportedEncodingException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** Integration tests for Construtor connected variable bindings, FAMILY gate, downgrade preservation, and authz. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@TestPropertySource(properties = "liberdade.billing.enabled=true")
class BuilderBindingsIT {

    @Autowired
    MockMvcTester mvc;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    TestUsers users;

    @Autowired
    TestWorkspaces workspaces;

    @MockitoSpyBean
    Plans plans;

    private UUID ana;
    private UUID anaMember;
    private UUID vera;
    private UUID leo;
    private UUID ws;

    @BeforeEach
    void setup() {
        jdbc.sql("delete from indicator_points").update();
        ana = users.create("Ana Teste", "ana-" + UUID.randomUUID() + "@example.com");
        vera = users.create("Vera Leitora", "vera-" + UUID.randomUUID() + "@example.com");
        leo = users.create("Leo Jovem", "leo-" + UUID.randomUUID() + "@example.com");
        ws = workspaces.createFor(ana);
        anaMember = workspaces.membershipOf(ws, ana);
        workspaces.addMember(ws, vera, VIEWER);
        workspaces.addMember(ws, leo, YOUTH);
        setModule("builder", true);
    }

    @AfterEach
    void tearDown() {
        Mockito.reset(plans);
    }

    @Test
    void resolvesAllEightSourcesWhenModulesOnAndFamilyOpen() {
        grantFamilyPlan();
        setModule("indicators", true);
        setModule("planning", true);
        seedIndicators();
        seedLedgerAndReserve();

        MvcTestResult sourcesRes = call(ana, HttpMethod.GET, "/builder/bindings/sources", null);
        assertThat(sourcesRes).hasStatusOk();
        String sourcesJson = body(sourcesRes);
        assertThat(JsonPath.<Boolean>read(sourcesJson, "$.planAllowed")).isTrue();
        List<Map<String, Object>> items = JsonPath.read(sourcesJson, "$.sources");
        assertThat(items).hasSize(8);
        assertThat(items).allSatisfy(item -> assertThat(item.get("status")).isEqualTo("AVAILABLE"));

        String createPayload = """
                {
                  "title": "Quadro conectado",
                  "definition": {
                    "schemaVersion": 1,
                    "variables": [
                      {
                        "slug": "selic",
                        "label": "Selic",
                        "type": "PERCENT",
                        "mode": "CONNECTED",
                        "value": null,
                        "formula": null,
                        "binding": { "source": "INDICATOR_SELIC_TARGET", "fallbackValue": "10.00", "snapshot": null }
                      },
                      {
                        "slug": "receita_mes",
                        "label": "Receita do mês",
                        "type": "MONEY",
                        "mode": "CONNECTED",
                        "value": null,
                        "formula": null,
                        "binding": { "source": "LEDGER_MONTH_INCOME", "fallbackValue": "0", "snapshot": null }
                      },
                      {
                        "slug": "reserva",
                        "label": "Reserva",
                        "type": "MONEY",
                        "mode": "CONNECTED",
                        "value": null,
                        "formula": null,
                        "binding": { "source": "PLANNING_RESERVE_BALANCE", "fallbackValue": "0", "snapshot": null }
                      }
                    ],
                    "tables": [],
                    "summaries": [
                      { "slug": "total", "label": "Total", "formula": "receita_mes + reserva", "format": "MONEY" }
                    ],
                    "chart": null
                  }
                }""";

        MvcTestResult createRes = call(ana, HttpMethod.POST, "/builder/boards", createPayload);
        assertThat(createRes).hasStatus(201);
        String createdJson = body(createRes);
        String boardId = JsonPath.read(createdJson, "$.id");
        assertThat(JsonPath.<Boolean>read(createdJson, "$.evaluated.hasOfficialIndicators"))
                .isTrue();
        assertThat(JsonPath.<String>read(createdJson, "$.evaluated.variables.selic.formatted"))
                .isEqualTo("15.00");
        assertThat(JsonPath.<String>read(createdJson, "$.evaluated.variables.receita_mes.formatted"))
                .isEqualTo("5000.00");
        assertThat(JsonPath.<String>read(createdJson, "$.evaluated.variables.reserva.formatted"))
                .isEqualTo("12000.00");
        assertThat(JsonPath.<String>read(createdJson, "$.evaluated.summaries.total.formatted"))
                .isEqualTo("17000.00");
        assertThat(JsonPath.<String>read(createdJson, "$.definition.variables[0].binding.snapshot.sourceName"))
                .isEqualTo("Banco Central do Brasil");

        // Refresh increments version and keeps values resolved
        MvcTestResult refreshRes = call(ana, HttpMethod.POST, "/builder/boards/" + boardId + "/refresh-bindings", null);
        assertThat(refreshRes).hasStatusOk();
        assertThat(JsonPath.<Integer>read(body(refreshRes), "$.version")).isEqualTo(2);
    }

    @Test
    void freePlanBlocksNewBindingsWhenBillingOnAndPreservesExistingOnDowngrade() {
        setModule("indicators", true);
        seedIndicators();

        // FREE + billing ON: /bindings/sources reports planAllowed = false, POST with CONNECTED -> 403 plan.required
        MvcTestResult freeSources = call(ana, HttpMethod.GET, "/builder/bindings/sources", null);
        assertThat(freeSources).hasStatusOk();
        assertThat(JsonPath.<Boolean>read(body(freeSources), "$.planAllowed")).isFalse();

        String connectedCreate = """
                {
                  "title": "Com Selic",
                  "definition": {
                    "schemaVersion": 1,
                    "variables": [
                      {
                        "slug": "selic",
                        "label": "Selic",
                        "type": "PERCENT",
                        "mode": "CONNECTED",
                        "value": null,
                        "formula": null,
                        "binding": { "source": "INDICATOR_SELIC_TARGET", "fallbackValue": "10.00", "snapshot": null }
                      },
                      {
                        "slug": "extra",
                        "label": "Extra",
                        "type": "NUMBER",
                        "mode": "MANUAL",
                        "value": "1",
                        "formula": null,
                        "binding": null
                      }
                    ],
                    "tables": [],
                    "summaries": [],
                    "chart": null
                  }
                }""";

        MvcTestResult blockedCreate = call(ana, HttpMethod.POST, "/builder/boards", connectedCreate);
        assertThat(blockedCreate).hasStatus(403);
        assertThat(blockedCreate).bodyJson().extractingPath("$.code").isEqualTo("plan.required");

        // Upgrade to FAMILY, create board with connected variable, then downgrade back to FREE
        grantFamilyPlan();
        MvcTestResult created = call(ana, HttpMethod.POST, "/builder/boards", connectedCreate);
        assertThat(created).hasStatus(201);
        String createdJson = body(created);
        String boardId = JsonPath.read(createdJson, "$.id");
        revokeFamilyPlan();

        // Refresh is blocked on FREE
        MvcTestResult blockedRefresh =
                call(ana, HttpMethod.POST, "/builder/boards/" + boardId + "/refresh-bindings", null);
        assertThat(blockedRefresh).hasStatus(403);
        assertThat(blockedRefresh).bodyJson().extractingPath("$.code").isEqualTo("plan.required");

        // Updating title + manual variable while keeping existing connected binding untouched succeeds and preserves
        // snapshot
        String downgradeEdit = """
                {
                  "title": "Com Selic (editado no FREE)",
                  "description": null,
                  "version": 1,
                  "definition": {
                    "schemaVersion": 1,
                    "variables": [
                      {
                        "slug": "selic",
                        "label": "Selic",
                        "type": "PERCENT",
                        "mode": "CONNECTED",
                        "value": null,
                        "formula": null,
                        "binding": { "source": "INDICATOR_SELIC_TARGET", "fallbackValue": "10.00", "snapshot": null }
                      },
                      {
                        "slug": "extra",
                        "label": "Extra",
                        "type": "NUMBER",
                        "mode": "MANUAL",
                        "value": "2",
                        "formula": null,
                        "binding": null
                      }
                    ],
                    "tables": [],
                    "summaries": [],
                    "chart": null
                  }
                }""";

        MvcTestResult edited = call(ana, HttpMethod.PUT, "/builder/boards/" + boardId, downgradeEdit);
        assertThat(edited).hasStatusOk();
        assertThat(JsonPath.<String>read(body(edited), "$.definition.variables[0].binding.snapshot.value"))
                .isEqualTo("15.00");

        // With billing OFF, FREE plan is unrestricted
        doReturn(false).when(plans).legalSetEnabled();
        MvcTestResult billingOffSources = call(ana, HttpMethod.GET, "/builder/bindings/sources", null);
        assertThat(billingOffSources).hasStatusOk();
        assertThat(JsonPath.<Boolean>read(body(billingOffSources), "$.planAllowed"))
                .isTrue();
    }

    @Test
    void degradesGracefullyWhenIndicatorsOrPlanningModuleIsOff() {
        grantFamilyPlan();
        setModule("indicators", true);
        setModule("planning", false);
        seedIndicators();

        String payload = """
                {
                  "title": "Selic conectada",
                  "definition": {
                    "schemaVersion": 1,
                    "variables": [
                      {
                        "slug": "selic",
                        "label": "Selic",
                        "type": "PERCENT",
                        "mode": "CONNECTED",
                        "value": null,
                        "formula": null,
                        "binding": { "source": "INDICATOR_SELIC_TARGET", "fallbackValue": "10.00", "snapshot": null }
                      }
                    ],
                    "tables": [],
                    "summaries": [],
                    "chart": null
                  }
                }""";
        MvcTestResult created = call(ana, HttpMethod.POST, "/builder/boards", payload);
        assertThat(created).hasStatus(201);
        String boardId = JsonPath.read(body(created), "$.id");

        // Turn indicators module OFF -> /bindings/sources reports MODULE_OFF and refresh preserves last snapshot with
        // unavailable=true
        setModule("indicators", false);
        MvcTestResult sourcesRes = call(ana, HttpMethod.GET, "/builder/bindings/sources", null);
        assertThat(sourcesRes).hasStatusOk();
        assertThat(JsonPath.<String>read(body(sourcesRes), "$.sources[0].status"))
                .isEqualTo("MODULE_OFF");

        MvcTestResult refreshed = call(ana, HttpMethod.POST, "/builder/boards/" + boardId + "/refresh-bindings", null);
        assertThat(refreshed).hasStatusOk();
        String refreshedJson = body(refreshed);
        assertThat(JsonPath.<String>read(refreshedJson, "$.definition.variables[0].binding.snapshot.value"))
                .isEqualTo("15.00");
        assertThat(JsonPath.<Boolean>read(refreshedJson, "$.definition.variables[0].binding.snapshot.unavailable"))
                .isTrue();
    }

    @Test
    void youthGets403AndViewerCannotRefreshBindings() {
        grantFamilyPlan();
        MvcTestResult created = call(
                ana,
                HttpMethod.POST,
                "/builder/boards",
                "{\"title\":\"Quadro simples\",\"definition\":{\"schemaVersion\":1,\"variables\":[],\"tables\":[],\"summaries\":[],\"chart\":null}}");
        assertThat(created).hasStatus(201);
        String boardId = JsonPath.read(body(created), "$.id");

        assertThat(call(leo, HttpMethod.GET, "/builder/bindings/sources", null)).hasStatus(403);
        assertThat(call(leo, HttpMethod.POST, "/builder/boards/" + boardId + "/refresh-bindings", null))
                .hasStatus(403);

        assertThat(call(vera, HttpMethod.GET, "/builder/bindings/sources", null))
                .hasStatusOk();
        assertThat(call(vera, HttpMethod.POST, "/builder/boards/" + boardId + "/refresh-bindings", null))
                .hasStatus(403);
    }

    private void grantFamilyPlan() {
        jdbc.sql("""
                        insert into workspace_plans (workspace_id, plan_key, founder, starts_at, ends_at)
                        values (:ws, 'FAMILY', true, now() - interval '1 minute', now() + interval '1 year')""").param("ws", ws).update();
    }

    private void revokeFamilyPlan() {
        jdbc.sql("delete from workspace_plans where workspace_id = :ws")
                .param("ws", ws)
                .update();
    }

    private void setModule(String key, boolean enabled) {
        jdbc.sql("""
                        insert into workspace_modules (workspace_id, module_key, enabled)
                        values (:ws, :key, :enabled)
                        on conflict (workspace_id, module_key) do update set enabled = :enabled""")
                .param("ws", ws)
                .param("key", key)
                .param("enabled", enabled)
                .update();
    }

    private void seedIndicators() {
        LocalDate ref = LocalDate.now(ZoneId.of("America/Sao_Paulo"));
        Instant now = Instant.now();
        insertPoint("SELIC_TARGET", ref, "15.000000", now);
        insertPoint("CDI", ref, "14.900000", now);
        insertPoint("IPCA_12M", ref, "4.250000", now);
    }

    private void insertPoint(String code, LocalDate refDate, String value, Instant fetchedAt) {
        jdbc.sql("""
                        insert into indicator_points (series_code, ref_date, value, fetched_at, source_url)
                        values (:code, :refDate, :value, :fetchedAt, 'https://api.bcb.gov.br/dados/serie')
                        on conflict (series_code, ref_date) do update set value = :value, fetched_at = :fetchedAt""")
                .param("code", code)
                .param("refDate", refDate)
                .param("value", new BigDecimal(value))
                .param("fetchedAt", Timestamp.from(fetchedAt))
                .update();
    }

    private void seedLedgerAndReserve() {
        LocalDate today = LocalDate.now(ZoneId.of("America/Sao_Paulo"));
        UUID wallet = jdbc.sql("select id from accounts where workspace_id = :ws limit 1")
                .param("ws", ws)
                .query(UUID.class)
                .single();
        UUID reserveAccount = jdbc.sql("""
                        insert into accounts (workspace_id, name, type, currency, initial_balance, is_reserve)
                        values (:ws, 'Reserva', 'SAVINGS', 'BRL', 12000.00, true)
                        returning id""").param("ws", ws).query(UUID.class).single();
        UUID incomeCat = jdbc.sql("select id from categories where workspace_id = :ws and kind = 'INCOME' limit 1")
                .param("ws", ws)
                .query(UUID.class)
                .single();
        UUID expenseCat = jdbc.sql("select id from categories where workspace_id = :ws and kind = 'EXPENSE' limit 1")
                .param("ws", ws)
                .query(UUID.class)
                .single();
        jdbc.sql("""
                        insert into transactions
                            (id, workspace_id, kind, amount, currency, occurred_on, account_id, category_id, status, member_id, created_by)
                        values
                            (:id1, :ws, 'INCOME', 5000.00, 'BRL', :day, :wallet, :incCat, 'CONFIRMED', :member, :member),
                            (:id2, :ws, 'EXPENSE', 1500.00, 'BRL', :day, :wallet, :expCat, 'CONFIRMED', :member, :member)""")
                .param("id1", UUID.randomUUID())
                .param("id2", UUID.randomUUID())
                .param("ws", ws)
                .param("day", today)
                .param("wallet", wallet)
                .param("incCat", incomeCat)
                .param("expCat", expenseCat)
                .param("member", anaMember)
                .update();
        jdbc.sql("update workspaces set manual_monthly_cost = 3000.00 where id = :ws")
                .param("ws", ws)
                .update();
        assertThat(reserveAccount).isNotNull();
    }

    private MvcTestResult call(UUID user, HttpMethod method, String path, @Nullable String content) {
        var req = mvc.method(method).uri("/v1/workspaces/" + ws + path).with(TestUsers.signedIn(user, null));
        if (method != HttpMethod.GET) {
            req.with(CsrfSession.start(mvc, TestUsers.signedIn(user, null)));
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
