package br.com.liberdadefamilia.markets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doReturn;

import br.com.liberdadefamilia.TestcontainersConfiguration;
import br.com.liberdadefamilia.billing.Plans;
import br.com.liberdadefamilia.support.CsrfSession;
import br.com.liberdadefamilia.support.TestUsers;
import br.com.liberdadefamilia.support.TestWorkspaces;
import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.util.ArrayList;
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
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** CRUD, limits, case-insensitive name uniqueness, and idempotent atomic apply for shopping list templates. */
@SpringBootTest
@AutoConfigureMockMvc
@RecordApplicationEvents
@Import(TestcontainersConfiguration.class)
class ShoppingListTemplatesIT {

    @Autowired
    MockMvcTester mvc;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    TestUsers users;

    @Autowired
    TestWorkspaces workspaces;

    @Autowired
    ApplicationEvents events;

    @MockitoSpyBean
    Plans plans;

    private UUID ana;
    private UUID ws;

    @BeforeEach
    void family() {
        doReturn(false).when(plans).legalSetEnabled();
        ana = users.create("Ana Teste", "ana@example.com");
        ws = workspaces.createFor(ana);
        jdbc.sql("insert into workspace_modules (workspace_id, module_key, enabled) values (:ws, 'markets', true)")
                .param("ws", ws)
                .update();
        events.clear();
    }

    @Test
    void crudAndLimitsEnforced() {
        UUID milk = product("Leite Exemplo");
        UUID bread = product("Pão Exemplo");

        MvcTestResult first = post("/v1/workspaces/" + ws + "/markets/list/templates", """
                {"name":"Zeta","items":[{"productId":"%s","quantity":"2"}]}""".formatted(milk));
        assertThat(first).hasStatus(201);
        UUID zetaId = UUID.fromString(JsonPath.read(body(first), "$.id"));

        MvcTestResult second = post("/v1/workspaces/" + ws + "/markets/list/templates", """
                {"name":"Alfa","items":[{"productId":"%s","quantity":"1"}]}""".formatted(bread));
        assertThat(second).hasStatus(201);

        MvcTestResult listed = get("/v1/workspaces/" + ws + "/markets/list/templates");
        assertThat(listed).hasStatus(200);
        assertThat(JsonPath.<List<String>>read(body(listed), "$.templates[*].name"))
                .containsExactly("Alfa", "Zeta");

        MvcTestResult updated =
                patch("/v1/workspaces/" + ws + "/markets/list/templates/" + zetaId, """
                {"name":"Beta","items":[{"productId":"%s","quantity":"3.5"},{"productId":"%s","quantity":"1"}]}""".formatted(bread, milk));
        assertThat(updated).hasStatus(200);
        assertThat(updated).bodyJson().extractingPath("$.name").isEqualTo("Beta");
        assertThat(updated).bodyJson().extractingPath("$.items.length()").isEqualTo(2);
        assertThat(updated).bodyJson().extractingPath("$.items[0].productId").isEqualTo(bread.toString());
        assertThat(updated).bodyJson().extractingPath("$.items[0].quantity").isEqualTo("3.5");

        assertThat(delete("/v1/workspaces/" + ws + "/markets/list/templates/" + zetaId))
                .hasStatus(204);
        assertThat(delete("/v1/workspaces/" + ws + "/markets/list/templates/" + zetaId))
                .hasStatus(404);

        // Enforce 20 templates max (1 already exists: "Alfa")
        for (int i = 0; i < 19; i++) {
            assertThat(post("/v1/workspaces/" + ws + "/markets/list/templates", """
                            {"name":"Modelo %02d","items":[]}""".formatted(i)))
                    .hasStatus(201);
        }
        MvcTestResult overLimit = post("/v1/workspaces/" + ws + "/markets/list/templates", """
                {"name":"Modelo 21","items":[]}""");
        assertThat(overLimit).hasStatus(422);
        assertThat(overLimit).bodyJson().extractingPath("$.code").isEqualTo("template.limit_reached");

        // Enforce 100 items max
        List<String> tooMany = new ArrayList<>();
        for (int i = 0; i < 101; i++) {
            tooMany.add("""
                    {"productId":"%s","quantity":"1"}""".formatted(product("Item " + i)));
        }
        MvcTestResult overItems = patch(
                "/v1/workspaces/" + ws + "/markets/list/templates/" + JsonPath.read(body(second), "$.id"),
                """
                {"items":[%s]}""".formatted(String.join(",", tooMany)));
        assertThat(overItems).hasStatus(422);
        assertThat(overItems).bodyJson().extractingPath("$.code").isEqualTo("template.too_many_items");
    }

    @Test
    void fromCurrentListCopiesActiveListAndRejectsEmptyOrItemsTogether() {
        MvcTestResult empty = post("/v1/workspaces/" + ws + "/markets/list/templates", """
                {"name":"Vazio","fromCurrentList":true}""");
        assertThat(empty).hasStatus(422);
        assertThat(empty).bodyJson().extractingPath("$.code").isEqualTo("template.items_invalid");

        UUID milk = product("Leite Exemplo");
        UUID coffee = product("Café Exemplo");
        listItem(milk, "2", 0, true);
        listItem(coffee, "1.5", 1, false);

        MvcTestResult both = post("/v1/workspaces/" + ws + "/markets/list/templates", """
                {"name":"Inválido","fromCurrentList":true,"items":[]}""");
        assertThat(both).hasStatus(422);
        assertThat(both).bodyJson().extractingPath("$.code").isEqualTo("template.items_invalid");

        MvcTestResult copied = post("/v1/workspaces/" + ws + "/markets/list/templates", """
                {"name":"Lista Atual","fromCurrentList":true}""");
        assertThat(copied).hasStatus(201);
        assertThat(copied).bodyJson().extractingPath("$.items.length()").isEqualTo(2);
        assertThat(copied).bodyJson().extractingPath("$.items[0].productId").isEqualTo(milk.toString());
        assertThat(copied).bodyJson().extractingPath("$.items[0].quantity").isEqualTo("2");
        assertThat(copied).bodyJson().extractingPath("$.items[1].productId").isEqualTo(coffee.toString());
        assertThat(copied).bodyJson().extractingPath("$.items[1].quantity").isEqualTo("1.5");
    }

    @Test
    void templateNameUniquenessIgnoresCaseAndOuterSpaces() {
        MvcTestResult first = post("/v1/workspaces/" + ws + "/markets/list/templates", """
                {"name":" Compra do mês ","items":[]}""");
        assertThat(first).hasStatus(201);

        MvcTestResult dup = post("/v1/workspaces/" + ws + "/markets/list/templates", """
                {"name":"compra do mês","items":[]}""");
        assertThat(dup).hasStatus(409);
        assertThat(dup).bodyJson().extractingPath("$.code").isEqualTo("template.name_taken");

        MvcTestResult other = post("/v1/workspaces/" + ws + "/markets/list/templates", """
                {"name":"Hortifruti","items":[]}""");
        assertThat(other).hasStatus(201);
        UUID otherId = UUID.fromString(JsonPath.read(body(other), "$.id"));

        MvcTestResult patchDup = patch("/v1/workspaces/" + ws + "/markets/list/templates/" + otherId, """
                {"name":"COMPRA DO MÊS"}""");
        assertThat(patchDup).hasStatus(409);
        assertThat(patchDup).bodyJson().extractingPath("$.code").isEqualTo("template.name_taken");
    }

    @Test
    void applyTemplateIsIdempotentAndAtomicAt300Items() {
        UUID existing = product("Já na lista");
        UUID newA = product("Novo A");
        UUID newB = product("Novo B");
        listItem(existing, "5", 0, true);

        MvcTestResult created =
                post("/v1/workspaces/" + ws + "/markets/list/templates", """
                {"name":"Cesta","items":[
                    {"productId":"%s","quantity":"1"},
                    {"productId":"%s","quantity":"2"},
                    {"productId":"%s","quantity":"3"}
                ]}""".formatted(existing, newA, newB));
        assertThat(created).hasStatus(201);
        UUID templateId = UUID.fromString(JsonPath.read(body(created), "$.id"));

        events.clear();
        MvcTestResult applied = post("/v1/workspaces/" + ws + "/markets/list/templates/" + templateId + "/apply", null);
        assertThat(applied).hasStatus(200);
        assertThat(applied).bodyJson().extractingPath("$.addedCount").isEqualTo(2);
        assertThat(applied).bodyJson().extractingPath("$.skippedCount").isEqualTo(1);
        assertThat(events.stream(ShoppingListChanged.class)).hasSize(1);

        // Existing item kept quantity 5 and stayed checked.
        assertThat(jdbc.sql("select quantity from shopping_list_items where workspace_id = :ws and product_id = :p")
                        .param("ws", ws)
                        .param("p", existing)
                        .query(BigDecimal.class)
                        .single())
                .isEqualByComparingTo("5");
        assertThat(jdbc.sql(
                                "select checked_at is not null from shopping_list_items where workspace_id = :ws and product_id = :p")
                        .param("ws", ws)
                        .param("p", existing)
                        .query(Boolean.class)
                        .single())
                .isTrue();

        // Second apply is idempotent and publishes no event.
        events.clear();
        MvcTestResult second = post("/v1/workspaces/" + ws + "/markets/list/templates/" + templateId + "/apply", null);
        assertThat(second).hasStatus(200);
        assertThat(second).bodyJson().extractingPath("$.addedCount").isEqualTo(0);
        assertThat(second).bodyJson().extractingPath("$.skippedCount").isEqualTo(3);
        assertThat(events.stream(ShoppingListChanged.class)).isEmpty();

        // Fill active list to 299 items, then apply a template with 2 new items -> 422 atomic rollback.
        for (int i = 0; i < 296; i++) {
            listItem(product("Filler " + i), "1", i + 10, false);
        }
        UUID extraA = product("Extra A");
        UUID extraB = product("Extra B");
        MvcTestResult overflowTemplate =
                post("/v1/workspaces/" + ws + "/markets/list/templates", """
                {"name":"Estoura","items":[
                    {"productId":"%s","quantity":"1"},
                    {"productId":"%s","quantity":"1"}
                ]}""".formatted(extraA, extraB));
        assertThat(overflowTemplate).hasStatus(201);
        UUID overflowId = UUID.fromString(JsonPath.read(body(overflowTemplate), "$.id"));

        MvcTestResult overflow =
                post("/v1/workspaces/" + ws + "/markets/list/templates/" + overflowId + "/apply", null);
        assertThat(overflow).hasStatus(422);
        assertThat(overflow).bodyJson().extractingPath("$.code").isEqualTo("list.full");
        assertThat(jdbc.sql("select count(*) from shopping_list_items where workspace_id = :ws")
                        .param("ws", ws)
                        .query(Long.class)
                        .single())
                .isEqualTo(299);
    }

    private UUID product(String name) {
        return jdbc.sql("insert into products (workspace_id, name) values (:ws, :name) returning id")
                .param("ws", ws)
                .param("name", name)
                .query(UUID.class)
                .single();
    }

    private void listItem(UUID product, String quantity, int position, boolean checked) {
        jdbc.sql("""
                        insert into shopping_list_items (workspace_id, product_id, quantity, position, checked_at)
                        values (:ws, :p, cast(:q as numeric), :pos, case when :checked then now() end)""")
                .param("ws", ws)
                .param("p", product)
                .param("q", quantity)
                .param("pos", position)
                .param("checked", checked)
                .update();
    }

    private MvcTestResult get(String uri) {
        return mvc.get().uri(uri).with(TestUsers.signedIn(ana, null)).exchange();
    }

    private MvcTestResult post(String uri, String json) {
        var session = TestUsers.signedIn(ana, null);
        var req = mvc.post().uri(uri).with(session).with(CsrfSession.start(mvc, session));
        if (json != null) {
            req.contentType(MediaType.APPLICATION_JSON).content(json);
        }
        return req.exchange();
    }

    private MvcTestResult patch(String uri, String json) {
        var session = TestUsers.signedIn(ana, null);
        return mvc.patch()
                .uri(uri)
                .with(session)
                .with(CsrfSession.start(mvc, session))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json)
                .exchange();
    }

    private MvcTestResult delete(String uri) {
        var session = TestUsers.signedIn(ana, null);
        return mvc.delete()
                .uri(uri)
                .with(session)
                .with(CsrfSession.start(mvc, session))
                .exchange();
    }

    private static String body(MvcTestResult result) {
        return new String(result.getResponse().getContentAsByteArray(), java.nio.charset.StandardCharsets.UTF_8);
    }
}
