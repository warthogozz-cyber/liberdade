package br.com.liberdadefamilia.ventures;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doReturn;

import br.com.liberdadefamilia.TestcontainersConfiguration;
import br.com.liberdadefamilia.billing.Plans;
import br.com.liberdadefamilia.support.CsrfSession;
import br.com.liberdadefamilia.support.TestClock;
import br.com.liberdadefamilia.support.TestIds;
import br.com.liberdadefamilia.support.TestLedger;
import br.com.liberdadefamilia.support.TestUsers;
import br.com.liberdadefamilia.support.TestWorkspaces;
import br.com.liberdadefamilia.workspace.Role;
import com.jayway.jsonpath.JsonPath;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** Creating, reading, editing and deleting a project, the input limits and the Grátis plan limit. */
@SpringBootTest
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
@Import({TestcontainersConfiguration.class, VenturesIT.Config.class})
class VenturesIT {

    private static final String LIMIT_DETAIL =
            "No plano Grátis, a família tem 1 projeto ativo. Encerre um, ou veja o" + " plano Família em Mais > Plano.";

    @TestConfiguration(proxyBeanMethods = false)
    static class Config {

        @Bean
        @Primary
        TestClock testClock() {
            return new TestClock();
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
    TestClock clock;

    @Autowired
    TestLedger ledger;

    @MockitoSpyBean
    Plans plans;

    private UUID ana;
    private UUID ws;

    @BeforeEach
    void family() {
        clock.freeze(Instant.parse("2026-11-20T12:00:00Z"));
        ana = users.create("Ana Teste", "ana@example.com");
        ws = workspaces.createFor(ana);
        modules(true);
    }

    @AfterEach
    void releaseClock() {
        clock.release();
    }

    @Test
    void createBlankHasGenericSteps() {
        var result = create("{\"name\":\"Meu projeto\",\"type\":\"OTHER\"}");

        assertThat(result).hasStatus(201);
        assertThat(result).bodyJson().extractingPath("$.status").isEqualTo("PLANNING");
        assertThat(result).bodyJson().extractingPath("$.steps.length()").isEqualTo(3);
        assertThat(result).bodyJson().extractingPath("$.initialItems.length()").isEqualTo(0);
        assertThat(result).bodyJson().extractingPath("$.products.length()").isEqualTo(0);
        assertThat(result).bodyJson().extractingPath("$.currency").isEqualTo("BRL");
        assertThat(result).bodyJson().extractingPath("$.templateKey").isNull();
    }

    @Test
    void createFromFoodSweets() {
        var result = create("{\"templateKey\":\"food-sweets\",\"name\":\"Doces da Ana\"}");

        assertThat(result).hasStatus(201);
        assertThat(result).bodyJson().extractingPath("$.type").isEqualTo("FOOD");
        assertThat(result).bodyJson().extractingPath("$.templateKey").isEqualTo("food-sweets");
        assertThat(result).bodyJson().extractingPath("$.steps.length()").isEqualTo(6);
        assertThat(result).bodyJson().extractingPath("$.initialItems.length()").isEqualTo(3);
        assertThat(result)
                .bodyJson()
                .extractingPath("$.initialItems[0].isExample")
                .isEqualTo(true);
        assertThat(result)
                .bodyJson()
                .extractingPath("$.initialItems[0].amount.amount")
                .isEqualTo("350.00");
        assertThat(result).bodyJson().extractingPath("$.fixedItems.length()").isEqualTo(4);
        assertThat(result).bodyJson().extractingPath("$.products[0].isExample").isEqualTo(true);
        assertThat(result)
                .bodyJson()
                .extractingPath("$.products[0].unitPrice.amount")
                .isEqualTo("4.50");
        assertThat(result)
                .bodyJson()
                .extractingPath("$.figures.monthlyProfit.amount")
                .isEqualTo("540.00");
        assertThat(result)
                .bodyJson()
                .extractingPath("$.figures.initialInvestment.amount")
                .isEqualTo("800.00");
        assertThat(result)
                .bodyJson()
                .extractingPath("$.figures.breakEven.state")
                .isEqualTo("OK");
    }

    @Test
    void unknownTemplateIs422() {
        var result = create("{\"templateKey\":\"x\",\"name\":\"Doces\"}");

        assertThat(result).hasStatus(422);
        assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("venture.template-unknown");
    }

    @Test
    void nonBrlFamilyGetsNoValues() {
        jdbc.sql("update workspaces set base_currency = 'USD' where id = :ws")
                .param("ws", ws)
                .update();

        var result = create("{\"templateKey\":\"food-sweets\",\"name\":\"Sweets\"}");

        assertThat(result).hasStatus(201);
        assertThat(result).bodyJson().extractingPath("$.type").isEqualTo("FOOD");
        assertThat(result).bodyJson().extractingPath("$.currency").isEqualTo("USD");
        assertThat(result).bodyJson().extractingPath("$.steps.length()").isEqualTo(6);
        assertThat(result).bodyJson().extractingPath("$.initialItems.length()").isEqualTo(0);
        assertThat(result).bodyJson().extractingPath("$.fixedItems.length()").isEqualTo(0);
        assertThat(result).bodyJson().extractingPath("$.products.length()").isEqualTo(0);
    }

    @Test
    void editingAnExampleClearsTheBadge() {
        var created = create("{\"templateKey\":\"food-sweets\",\"name\":\"Doces\"}");
        String item = read(created, "$.initialItems[0].id");
        String item2 = read(created, "$.initialItems[1].id");
        String item3 = read(created, "$.initialItems[2].id");
        String product = read(created, "$.products[0].id");

        var updated = update(id(created), """
                {"version":0,"name":"Doces","type":"FOOD","startedOn":null,
                 "initialItems":[{"id":"%s","name":"Panelas e utensílios","amount":"350.00"},
                                 {"id":"%s","name":"Batedeira","amount":"300.00"},
                                 {"id":"%s","name":"Embalagens e forminhas iniciais","amount":"150.00"}],
                 "fixedItems":[],
                 "products":[{"id":"%s","name":"Brigadeiro gourmet","unitVariableCost":"1.80","unitPrice":"5.00",
                              "plannedUnitsMonth":300}]}""".formatted(item, item2, item3, product));

        assertThat(updated).hasStatus(200);
        assertThat(updated)
                .bodyJson()
                .extractingPath("$.initialItems[0].isExample")
                .isEqualTo(true);
        assertThat(updated).bodyJson().extractingPath("$.products[0].isExample").isEqualTo(false);
        assertThat(updated)
                .bodyJson()
                .extractingPath("$.products[0].unitPrice.amount")
                .isEqualTo("5.00");
        assertThat(updated).bodyJson().extractingPath("$.version").isEqualTo(1);
    }

    @Test
    void putReplacesItemsInOrder() {
        var created = create("{\"templateKey\":\"food-sweets\",\"name\":\"Doces\"}");
        String keep = read(created, "$.initialItems[2].id");

        var updated = update(id(created), """
                {"version":0,"name":"Doces","type":"FOOD","startedOn":null,
                 "initialItems":[{"name":"Novo","amount":"10.00"},{"id":"%s","name":"Embalagens","amount":"150.00"}],
                 "fixedItems":[],"products":[]}""".formatted(keep));

        assertThat(updated).hasStatus(200);
        assertThat(updated).bodyJson().extractingPath("$.initialItems.length()").isEqualTo(2);
        assertThat(updated).bodyJson().extractingPath("$.initialItems[0].name").isEqualTo("Novo");
        assertThat(updated).bodyJson().extractingPath("$.initialItems[1].id").isEqualTo(keep);
        assertThat(updated).bodyJson().extractingPath("$.fixedItems.length()").isEqualTo(0);
        assertThat(updated).bodyJson().extractingPath("$.products.length()").isEqualTo(0);
    }

    @Test
    void staleVersionIs409() {
        UUID venture = id(create("{\"name\":\"Doces\",\"type\":\"OTHER\"}"));
        assertThat(update(venture, blankUpdate(0, "Um"))).hasStatus(200);

        var stale = update(venture, blankUpdate(0, "Dois"));

        assertThat(stale).hasStatus(409);
        assertThat(stale).bodyJson().extractingPath("$.code").isEqualTo("venture.version-conflict");
    }

    @Test
    void stalePutAfterActivationIs409NotStartedOnInvalid() {
        UUID venture = id(create("{\"name\":\"Doces\",\"type\":\"OTHER\"}"));
        assertThat(status(venture, "{\"version\":0,\"status\":\"ACTIVE\",\"on\":null}"))
                .hasStatus(200);

        var stale = update(venture, blankUpdate(0, "Dois"));

        assertThat(stale).hasStatus(409);
        assertThat(stale).bodyJson().extractingPath("$.code").isEqualTo("venture.version-conflict");
    }

    @Test
    void limitsAre422() {
        UUID venture = id(create("{\"name\":\"Doces\",\"type\":\"OTHER\"}"));
        String twentyOne =
                String.join(",", java.util.Collections.nCopies(21, "{\"name\":\"Item\",\"amount\":\"10.00\"}"));
        String eleven = String.join(
                ",",
                java.util.Collections.nCopies(
                        11,
                        "{\"name\":\"P\",\"unitVariableCost\":\"1.00\",\"unitPrice\":\"2.00\",\"plannedUnitsMonth\":1}"));

        assertInvalid(update(venture, withLists(0, "Doces", twentyOne, "")));
        assertInvalid(update(venture, withLists(0, "Doces", "", eleven)));
        assertInvalid(update(venture, blankUpdate(0, "x".repeat(41))));
        assertInvalid(update(venture, withLists(0, "Doces", "{\"name\":\"I\",\"amount\":\"1000000000.00\"}", "")));
        assertInvalid(update(venture, withLists(0, "Doces", "{\"name\":\"I\",\"amount\":\"1.234\"}", "")));
        assertInvalid(update(venture, withLists(0, "Doces", "{\"name\":\"I\",\"amount\":\"0.00\"}", "")));
        assertInvalid(update(venture, withLists(0, "Doces", "{\"name\":\"\",\"amount\":\"1.00\"}", "")));
        assertInvalid(create("{\"name\":\"" + "y".repeat(41) + "\",\"type\":\"OTHER\"}"));
    }

    @Test
    void aResultTooBigForMoneyIs422AndNothingIsStored() {
        UUID venture = id(create("{\"name\":\"Doces\",\"type\":\"OTHER\"}"));
        String product =
                "{\"name\":\"P\",\"unitVariableCost\":\"0.00\",\"unitPrice\":\"999999999.99\",\"plannedUnitsMonth\":1000000}";

        assertInvalid(update(venture, withLists(0, "Outro", "", product + "," + product)));

        assertThat(jdbc.sql("select version from ventures where id = :id")
                        .param("id", venture)
                        .query(Long.class)
                        .single())
                .isZero();
        assertThat(jdbc.sql("select name from ventures where id = :id")
                        .param("id", venture)
                        .query(String.class)
                        .single())
                .isEqualTo("Doces");
    }

    @Test
    void aWhitespaceOnlyNameIs422() {
        UUID venture = id(create("{\"name\":\"Doces\",\"type\":\"OTHER\"}"));

        assertInvalid(update(venture, blankUpdate(0, "   ")));
        assertInvalid(create("{\"name\":\"  \",\"type\":\"OTHER\"}"));
    }

    @Test
    void startedOnRules() {
        UUID venture = id(create("{\"name\":\"Doces\",\"type\":\"OTHER\"}"));

        var planningWithStart = update(venture, startedOn(0, "\"2026-11-10\""));
        assertThat(planningWithStart).hasStatus(422);
        assertThat(planningWithStart).bodyJson().extractingPath("$.code").isEqualTo("venture.started-on-invalid");

        var activated = status(venture, "{\"version\":0,\"status\":\"ACTIVE\",\"on\":\"2026-11-10\"}");
        assertThat(activated).hasStatus(200);

        var withoutStart = update(venture, startedOn(1, "null"));
        assertThat(withoutStart).hasStatus(422);
        assertThat(withoutStart).bodyJson().extractingPath("$.code").isEqualTo("venture.started-on-invalid");

        var future = update(venture, startedOn(1, "\"2026-11-21\""));
        assertThat(future).hasStatus(422);
        assertThat(future).bodyJson().extractingPath("$.code").isEqualTo("venture.started-on-invalid");

        assertThat(update(venture, startedOn(1, "\"2026-11-05\""))).hasStatus(200);
    }

    @Test
    void freeFamilySecondVentureIsLimited() {
        assertThat(create("{\"name\":\"Primeiro\",\"type\":\"OTHER\"}")).hasStatus(201);

        var second = create("{\"templateKey\":\"food-sweets\",\"name\":\"Segundo\"}");

        assertThat(second).hasStatus(403);
        assertThat(second).bodyJson().extractingPath("$.code").isEqualTo("venture.limit-reached");
        assertThat(second).bodyJson().extractingPath("$.detail").isEqualTo(LIMIT_DETAIL);
        var list = send(HttpMethod.GET, "/ventures", null);
        assertThat(list).bodyJson().extractingPath("$.limitReached").isEqualTo(true);
        assertThat(list).bodyJson().extractingPath("$.ventures.length()").isEqualTo(1);
    }

    @Test
    void closedDoesNotCount() {
        UUID first = id(create("{\"name\":\"Primeiro\",\"type\":\"OTHER\"}"));
        assertThat(status(first, "{\"version\":0,\"status\":\"CLOSED\",\"on\":null}"))
                .hasStatus(200);

        assertThat(create("{\"name\":\"Segundo\",\"type\":\"OTHER\"}")).hasStatus(201);
        assertThat(send(HttpMethod.GET, "/ventures", null))
                .bodyJson()
                .extractingPath("$.ventures.length()")
                .isEqualTo(2);
    }

    @Test
    void familyPlanAndBillingOffHaveNoLimit() {
        jdbc.sql("""
                        insert into workspace_plans (workspace_id, plan_key, founder, starts_at, ends_at)
                        values (:ws, 'FAMILY', false, :starts, :ends)""")
                .param("ws", ws)
                .param("starts", Timestamp.from(Instant.parse("2026-11-01T00:00:00Z")))
                .param("ends", Timestamp.from(Instant.parse("2027-11-20T12:00:00Z")))
                .update();
        for (int i = 0; i < 3; i++) {
            assertThat(create("{\"name\":\"Projeto\",\"type\":\"OTHER\"}")).hasStatus(201);
        }
        jdbc.sql("delete from workspace_plans where workspace_id = :ws")
                .param("ws", ws)
                .update();
        jdbc.sql("delete from ventures where workspace_id = :ws")
                .param("ws", ws)
                .update();

        doReturn(false).when(plans).legalSetEnabled();
        for (int i = 0; i < 3; i++) {
            assertThat(create("{\"name\":\"Projeto\",\"type\":\"OTHER\"}")).hasStatus(201);
        }
        assertThat(send(HttpMethod.GET, "/ventures", null))
                .bodyJson()
                .extractingPath("$.limitReached")
                .isEqualTo(false);
    }

    @Test
    void viewerNeverSeesLimitReached() {
        assertThat(create("{\"name\":\"Primeiro\",\"type\":\"OTHER\"}")).hasStatus(201);
        UUID vera = users.create("Vera Teste", "vera@example.com");
        workspaces.addMember(ws, vera, Role.VIEWER, "Vera");

        var list = mvc.get()
                .uri("/v1/workspaces/" + ws + "/ventures")
                .with(TestUsers.signedIn(vera, null))
                .exchange();

        assertThat(list).hasStatus(200);
        assertThat(list).bodyJson().extractingPath("$.limitReached").isEqualTo(false);
        assertThat(list).bodyJson().extractingPath("$.ventures.length()").isEqualTo(1);
    }

    @Test
    void otherFamilyIs404() {
        UUID bia = users.create("Bia Teste", "bia@example.com");
        UUID other = workspaces.createFor(bia);
        jdbc.sql("insert into workspace_modules (workspace_id, module_key, enabled) values (:ws, 'ventures', true)")
                .param("ws", other)
                .update();
        UUID foreign = jdbc.sql("""
                        insert into ventures (workspace_id, name, type, currency, created_by)
                        values (:ws, 'Dela', 'OTHER', 'BRL', :m)
                        returning id""")
                .param("ws", other)
                .param("m", workspaces.membershipOf(other, bia))
                .query(UUID.class)
                .single();

        for (var result : List.of(
                send(HttpMethod.GET, "/ventures/" + foreign, null),
                send(HttpMethod.PUT, "/ventures/" + foreign, blankUpdate(0, "X")),
                send(HttpMethod.POST, "/ventures/" + foreign + "/status", "{\"version\":0,\"status\":\"ACTIVE\"}"),
                send(HttpMethod.DELETE, "/ventures/" + foreign, null))) {
            assertThat(result).hasStatus(404);
            assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("venture.not-found");
        }
        assertThat(jdbc.sql("select count(*) from ventures where id = :id")
                        .param("id", foreign)
                        .query(Integer.class)
                        .single())
                .isEqualTo(1);
    }

    @Test
    void deleteRemovesEverything() {
        UUID venture = id(create("{\"templateKey\":\"food-sweets\",\"name\":\"Doces\"}"));

        assertThat(send(HttpMethod.DELETE, "/ventures/" + venture, null)).hasStatus(204);

        for (String table : new String[] {"ventures", "venture_cost_items", "venture_products", "venture_steps"}) {
            String column = table.equals("ventures") ? "id" : "venture_id";
            assertThat(jdbc.sql("select count(*) from " + table + " where " + column + " = :id")
                            .param("id", venture)
                            .query(Integer.class)
                            .single())
                    .as(table)
                    .isZero();
        }
        assertThat(send(HttpMethod.DELETE, "/ventures/" + venture, null)).hasStatus(404);
    }

    @Test
    void moduleOffIs403() {
        modules(false);

        var list = send(HttpMethod.GET, "/ventures", null);
        var created = create("{\"name\":\"Doces\",\"type\":\"OTHER\"}");

        assertThat(list).hasStatus(403);
        assertThat(list).bodyJson().extractingPath("$.code").isEqualTo("module.disabled");
        assertThat(created).hasStatus(403);
        assertThat(created).bodyJson().extractingPath("$.code").isEqualTo("module.disabled");
    }

    @Test
    void templatesListTheTracks() {
        var result = send(HttpMethod.GET, "/ventures/templates", null);

        assertThat(result).hasStatus(200);
        assertThat(result).bodyJson().extractingPath("$.tracks").asList().isNotEmpty();
        List<String> profit = JsonPath.read(
                body(result), "$.tracks[*].templates[?(@.key=='food-sweets')].figures.monthlyProfit.amount");
        assertThat(profit).containsExactly("540.00");
    }

    @Test
    void logsCarryNoNames(CapturedOutput output) {
        UUID venture = id(create("{\"name\":\"Segredo Doce\",\"type\":\"OTHER\"}"));
        assertThat(update(
                        venture, withLists(0, "Segredo Doce", "{\"name\":\"Item Secreto\",\"amount\":\"123.45\"}", "")))
                .hasStatus(200);

        assertThat(output.getAll()).doesNotContain("Segredo Doce", "Item Secreto", "123.45");
    }

    @Test
    void recipeProductStoresTheComputedCost() {
        UUID venture = id(create("{\"name\":\"Natal\",\"type\":\"FOOD\"}"));

        var updated = update(venture, sketchUpdate(0));

        assertThat(updated).hasStatus(200);
        assertThat(updated).bodyJson().extractingPath("$.hourlyRate.amount").isEqualTo("15.00");
        assertThat(updated).bodyJson().extractingPath("$.cardFeePercent").isEqualTo("3.0");
        assertThat(updated).bodyJson().extractingPath("$.targetMarginPercent").isEqualTo("50.0");
        assertThat(updated).bodyJson().extractingPath("$.supplies.length()").isEqualTo(4);
        assertThat(updated).bodyJson().extractingPath("$.products[0].costMode").isEqualTo("RECIPE");
        assertThat(updated)
                .bodyJson()
                .extractingPath("$.products[0].recipeYield")
                .isEqualTo(4);
        assertThat(updated)
                .bodyJson()
                .extractingPath("$.products[0].lossPercent")
                .isEqualTo("5.0");
        assertThat(updated)
                .bodyJson()
                .extractingPath("$.products[0].labourMinutes")
                .isEqualTo(45);
        assertThat(updated)
                .bodyJson()
                .extractingPath("$.products[0].recipeLines.length()")
                .isEqualTo(4);
        assertThat(updated)
                .bodyJson()
                .extractingPath("$.figures.products[0].unitCost.amount")
                .isEqualTo("11.46");
        assertThat(updated)
                .bodyJson()
                .extractingPath("$.figures.products[0].labourPerUnit.amount")
                .isEqualTo("2.81");
        assertThat(updated)
                .bodyJson()
                .extractingPath("$.figures.products[0].suggestedPrice.amount")
                .isEqualTo("30.50");
        assertThat(updated)
                .bodyJson()
                .extractingPath("$.figures.products[0].priceMarginPercent")
                .isEqualTo("49.3");
        assertThat(jdbc.sql("select unit_variable_cost from venture_products where venture_id = :v")
                        .param("v", venture)
                        .query(java.math.BigDecimal.class)
                        .single())
                .isEqualTo(new java.math.BigDecimal("11.4600"));
    }

    @Test
    void saveKeepsTheIds() {
        UUID venture = id(create("{\"name\":\"Natal\",\"type\":\"FOOD\"}"));
        var first = update(venture, sketchUpdate(0));
        assertThat(first).hasStatus(200);
        String s0 = read(first, "$.supplies[0].id");
        String s1 = read(first, "$.supplies[1].id");
        String s2 = read(first, "$.supplies[2].id");
        String s3 = read(first, "$.supplies[3].id");
        String p0 = read(first, "$.products[0].id");
        String l0 = read(first, "$.products[0].recipeLines[0].id");
        String l1 = read(first, "$.products[0].recipeLines[1].id");
        String l2 = read(first, "$.products[0].recipeLines[2].id");
        String l3 = read(first, "$.products[0].recipeLines[3].id");

        var second = update(venture, """
                {"version":1,"name":"Natal","type":"FOOD","startedOn":null,
                 "hourlyRate":"15.00","cardFeePercent":"3.0","targetMarginPercent":"50.0",
                 "initialItems":[],"fixedItems":[],
                 "supplies":[
                   {"id":"%s","name":"Manteiga","kind":"INGREDIENT","unit":"G","packageQuantity":"500","packagePrice":"30.00"},
                   {"id":"%s","name":"Farinha","kind":"INGREDIENT","unit":"G","packageQuantity":"1000","packagePrice":"6.00"},
                   {"id":"%s","name":"Chocolate","kind":"INGREDIENT","unit":"G","packageQuantity":"1000","packagePrice":"44.10"},
                   {"id":"%s","name":"Forma 250 g","kind":"PACKAGING","unit":"UN","packageQuantity":"25","packagePrice":"24.00"}
                 ],
                 "products":[
                   {"id":"%s","name":"Chocotone 250 g","costMode":"RECIPE","unitPrice":"29.90",
                    "plannedUnitsMonth":10,"recipeYield":4,"lossPercent":"5.0","labourMinutes":45,
                    "recipeLines":[
                      {"id":"%s","supplyIndex":0,"quantity":"250","per":"BATCH"},
                      {"id":"%s","supplyIndex":1,"quantity":"500","per":"BATCH"},
                      {"id":"%s","supplyIndex":2,"quantity":"500","per":"BATCH"},
                      {"id":"%s","supplyIndex":3,"quantity":"1","per":"UNIT"}
                    ]}
                 ]}""".formatted(s0, s1, s2, s3, p0, l0, l1, l2, l3));

        assertThat(second).hasStatus(200);
        assertThat(read(second, "$.supplies[0].id")).isEqualTo(s0);
        assertThat(read(second, "$.products[0].id")).isEqualTo(p0);
        assertThat(read(second, "$.products[0].recipeLines[0].id")).isEqualTo(l0);
        assertThat(read(second, "$.products[0].recipeLines[3].id")).isEqualTo(l3);
    }

    @Test
    void missingRowsAreRemoved() {
        UUID venture = id(create("{\"name\":\"Natal\",\"type\":\"FOOD\"}"));
        var first = update(venture, sketchUpdate(0));
        assertThat(first).hasStatus(200);
        String s0 = read(first, "$.supplies[0].id");
        String p0 = read(first, "$.products[0].id");
        String l0 = read(first, "$.products[0].recipeLines[0].id");

        var second = update(venture, """
                {"version":1,"name":"Natal","type":"FOOD","startedOn":null,
                 "initialItems":[],"fixedItems":[],
                 "supplies":[
                   {"id":"%s","name":"Manteiga","kind":"INGREDIENT","unit":"G","packageQuantity":"500","packagePrice":"29.90"}
                 ],
                 "products":[
                   {"id":"%s","name":"Chocotone 250 g","costMode":"RECIPE","unitPrice":"29.90",
                    "plannedUnitsMonth":10,"recipeYield":4,"lossPercent":"5.0","labourMinutes":45,
                    "recipeLines":[
                      {"id":"%s","supplyIndex":0,"quantity":"250","per":"BATCH"}
                    ]}
                 ]}""".formatted(s0, p0, l0));

        assertThat(second).hasStatus(200);
        assertThat(jdbc.sql("select count(*) from venture_supplies where venture_id = :v")
                        .param("v", venture)
                        .query(Integer.class)
                        .single())
                .isEqualTo(1);
        assertThat(jdbc.sql("select count(*) from venture_recipe_lines where venture_id = :v")
                        .param("v", venture)
                        .query(Integer.class)
                        .single())
                .isEqualTo(1);

        var third = update(venture, blankUpdate(2, "Natal"));
        assertThat(third).hasStatus(200);
        assertThat(jdbc.sql("select count(*) from venture_products where venture_id = :v")
                        .param("v", venture)
                        .query(Integer.class)
                        .single())
                .isZero();
        assertThat(jdbc.sql("select count(*) from venture_supplies where venture_id = :v")
                        .param("v", venture)
                        .query(Integer.class)
                        .single())
                .isZero();
        assertThat(jdbc.sql("select count(*) from venture_recipe_lines where venture_id = :v")
                        .param("v", venture)
                        .query(Integer.class)
                        .single())
                .isZero();
    }

    @Test
    void oldProjectKeepsFiguresAndIds() {
        var created = create("{\"templateKey\":\"food-sweets\",\"name\":\"Doces\"}");
        UUID venture = id(created);
        String productId = read(created, "$.products[0].id");
        String profitBefore = read(created, "$.figures.monthlyProfit.amount");
        String costBefore = read(created, "$.figures.plannedCost.amount");
        String marginBefore = read(created, "$.figures.products[0].margin.amount");

        var updated = update(venture, """
                {"version":0,"name":"Doces","type":"FOOD","startedOn":null,
                 "initialItems":[{"id":"%s","name":"Panelas e utensílios","amount":"350.00"},
                                 {"id":"%s","name":"Batedeira","amount":"300.00"},
                                 {"id":"%s","name":"Embalagens e forminhas iniciais","amount":"150.00"}],
                 "fixedItems":[{"id":"%s","name":"Gás","amount":"80.00"},
                               {"id":"%s","name":"Energia","amount":"60.00"},
                               {"id":"%s","name":"Embalagens de venda","amount":"100.00"},
                               {"id":"%s","name":"Celular/internet","amount":"30.00"}],
                 "products":[{"id":"%s","name":"Brigadeiro gourmet","unitVariableCost":"1.80","unitPrice":"4.50",
                              "plannedUnitsMonth":300}]}""".formatted(
                        read(created, "$.initialItems[0].id"),
                        read(created, "$.initialItems[1].id"),
                        read(created, "$.initialItems[2].id"),
                        read(created, "$.fixedItems[0].id"),
                        read(created, "$.fixedItems[1].id"),
                        read(created, "$.fixedItems[2].id"),
                        read(created, "$.fixedItems[3].id"),
                        productId));

        assertThat(updated).hasStatus(200);
        assertThat(read(updated, "$.products[0].id")).isEqualTo(productId);
        assertThat(read(updated, "$.figures.monthlyProfit.amount")).isEqualTo(profitBefore);
        assertThat(read(updated, "$.figures.plannedCost.amount")).isEqualTo(costBefore);
        assertThat(read(updated, "$.figures.products[0].margin.amount")).isEqualTo(marginBefore);
        assertThat(read(updated, "$.figures.cardFee.amount")).isEqualTo("0.00");
        assertThat(updated)
                .bodyJson()
                .extractingPath("$.figures.profitPayingLabour")
                .isNull();
    }

    @Test
    void duplicateSupplyNameIgnoringCaseIsRefused() {
        UUID venture = id(create("{\"name\":\"Natal\",\"type\":\"FOOD\"}"));

        var result = update(venture, """
                {"version":0,"name":"Natal","type":"FOOD","startedOn":null,
                 "initialItems":[],"fixedItems":[],
                 "supplies":[
                   {"name":"Manteiga","kind":"INGREDIENT","unit":"G","packageQuantity":"500","packagePrice":"29.90"},
                   {"name":"manteiga","kind":"INGREDIENT","unit":"G","packageQuantity":"200","packagePrice":"12.00"}
                 ],
                 "products":[]}""");

        assertInvalid(result);
        assertThat(result).bodyJson().extractingPath("$.detail").isEqualTo("Já existe um insumo com esse nome.");
    }

    @Test
    void foreignProductIdIsRefused() {
        doReturn(false).when(plans).legalSetEnabled();
        UUID ventureA = id(create("{\"name\":\"A\",\"type\":\"FOOD\"}"));
        var updatedA = update(ventureA, sketchUpdate(0));
        assertThat(updatedA).hasStatus(200);
        String productA = read(updatedA, "$.products[0].id");

        UUID ventureB = id(create("{\"templateKey\":\"food-sweets\",\"name\":\"B\"}"));
        var otherProject = update(ventureB, """
                {"version":0,"name":"B alterado","type":"FOOD","startedOn":null,
                 "initialItems":[],"fixedItems":[],
                 "products":[{"id":"%s","name":"Outro","unitVariableCost":"1.00","unitPrice":"2.00","plannedUnitsMonth":1}]}""".formatted(productA));
        assertInvalid(otherProject);
        assertThat(otherProject)
                .bodyJson()
                .extractingPath("$.detail")
                .isEqualTo("Este item não é deste projeto. Recarregue a página.");

        UUID bia = users.create("Bia Teste", "bia@example.com");
        UUID otherWs = workspaces.createFor(bia);
        jdbc.sql("insert into workspace_modules (workspace_id, module_key, enabled) values (:ws, 'ventures', true)")
                .param("ws", otherWs)
                .update();
        UUID foreignVenture = jdbc.sql("""
                        insert into ventures (workspace_id, name, type, currency, created_by)
                        values (:ws, 'Dela', 'FOOD', 'BRL', :m) returning id""")
                .param("ws", otherWs)
                .param("m", workspaces.membershipOf(otherWs, bia))
                .query(UUID.class)
                .single();
        UUID foreignProduct = jdbc.sql("""
                        insert into venture_products
                            (workspace_id, venture_id, name, unit_variable_cost, unit_price, planned_units_month, currency, position)
                        values (:ws, :v, 'Dela', 1, 2, 1, 'BRL', 0) returning id""")
                .param("ws", otherWs)
                .param("v", foreignVenture)
                .query(UUID.class)
                .single();

        var otherFamily = update(ventureB, """
                {"version":0,"name":"B alterado","type":"FOOD","startedOn":null,
                 "initialItems":[],"fixedItems":[],
                 "products":[{"id":"%s","name":"Outro","unitVariableCost":"1.00","unitPrice":"2.00","plannedUnitsMonth":1}]}""".formatted(foreignProduct));
        assertInvalid(otherFamily);
        assertThat(otherFamily)
                .bodyJson()
                .extractingPath("$.detail")
                .isEqualTo("Este item não é deste projeto. Recarregue a página.");
        assertThat(jdbc.sql("select name from ventures where id = :v")
                        .param("v", ventureB)
                        .query(String.class)
                        .single())
                .isEqualTo("B");
        assertThat(jdbc.sql("select version from ventures where id = :v")
                        .param("v", ventureB)
                        .query(Long.class)
                        .single())
                .isZero();
    }

    @Test
    void recipeWithoutLinesIsRefused() {
        UUID venture = id(create("{\"name\":\"Natal\",\"type\":\"FOOD\"}"));

        var result = update(venture, """
                {"version":0,"name":"Natal","type":"FOOD","startedOn":null,
                 "initialItems":[],"fixedItems":[],"supplies":[],
                 "products":[{"name":"Chocotone","costMode":"RECIPE","unitPrice":"29.90",
                              "plannedUnitsMonth":10,"recipeYield":4,"lossPercent":"5.0","labourMinutes":0,
                              "recipeLines":[]}]}""");

        assertInvalid(result);
        assertThat(result)
                .bodyJson()
                .extractingPath("$.detail")
                .isEqualTo("A ficha técnica precisa de pelo menos um insumo.");
    }

    @Test
    void supplyIndexOutOfRangeIsRefused() {
        UUID venture = id(create("{\"name\":\"Natal\",\"type\":\"FOOD\"}"));

        var result = update(venture, """
                {"version":0,"name":"Natal","type":"FOOD","startedOn":null,
                 "initialItems":[],"fixedItems":[],
                 "supplies":[
                   {"name":"A","kind":"INGREDIENT","unit":"G","packageQuantity":"100","packagePrice":"10.00"},
                   {"name":"B","kind":"INGREDIENT","unit":"G","packageQuantity":"100","packagePrice":"10.00"}
                 ],
                 "products":[{"name":"Chocotone","costMode":"RECIPE","unitPrice":"29.90",
                              "plannedUnitsMonth":10,"recipeYield":4,"lossPercent":"5.0","labourMinutes":0,
                              "recipeLines":[{"supplyIndex":5,"quantity":"10","per":"BATCH"}]}]}""");

        assertInvalid(result);
        assertThat(result).bodyJson().extractingPath("$.detail").isEqualTo("Esse insumo não está na lista.");
    }

    @Test
    void limitsAreEnforced() {
        UUID venture = id(create("{\"name\":\"Natal\",\"type\":\"FOOD\"}"));

        StringBuilder supplies61 = new StringBuilder();
        for (int i = 0; i < 61; i++) {
            if (i > 0) supplies61.append(',');
            supplies61.append(
                    "{\"name\":\"S%d\",\"kind\":\"INGREDIENT\",\"unit\":\"G\",\"packageQuantity\":\"100\",\"packagePrice\":\"1.00\"}"
                            .formatted(i));
        }
        var tooManySupplies = update(venture, """
                {"version":0,"name":"Natal","type":"FOOD","startedOn":null,
                 "initialItems":[],"fixedItems":[],"supplies":[%s],"products":[]}""".formatted(supplies61));
        assertInvalid(tooManySupplies);
        assertThat(tooManySupplies).bodyJson().extractingPath("$.detail").isEqualTo("Até 60 insumos por projeto.");

        StringBuilder lines31 = new StringBuilder();
        for (int i = 0; i < 31; i++) {
            if (i > 0) lines31.append(',');
            lines31.append("{\"supplyIndex\":0,\"quantity\":\"1\",\"per\":\"BATCH\"}");
        }
        var tooManyLines = update(venture, """
                {"version":0,"name":"Natal","type":"FOOD","startedOn":null,
                 "initialItems":[],"fixedItems":[],
                 "supplies":[{"name":"S0","kind":"INGREDIENT","unit":"G","packageQuantity":"100","packagePrice":"1.00"}],
                 "products":[{"name":"P","costMode":"RECIPE","unitPrice":"29.90",
                              "plannedUnitsMonth":1,"recipeYield":1,"lossPercent":"0","labourMinutes":0,
                              "recipeLines":[%s]}]}""".formatted(lines31));
        assertInvalid(tooManyLines);
        assertThat(tooManyLines).bodyJson().extractingPath("$.detail").isEqualTo("Até 30 linhas por ficha técnica.");
    }

    @Test
    void cardFeeShowsAsACost() {
        UUID venture = id(create("{\"name\":\"Loja\",\"type\":\"RESALE\"}"));

        var updated = update(venture, """
                {"version":0,"name":"Loja","type":"RESALE","startedOn":null,
                 "hourlyRate":"0","cardFeePercent":"3.0","targetMarginPercent":"50.0",
                 "initialItems":[],"fixedItems":[{"name":"Aluguel","amount":"500.00"}],
                 "products":[{"name":"Camisa","unitVariableCost":"10.00","unitPrice":"30.00","plannedUnitsMonth":100}]}""");

        assertThat(updated).hasStatus(200);
        assertThat(read(updated, "$.figures.plannedRevenue.amount")).isEqualTo("3000.00");
        assertThat(read(updated, "$.figures.cardFee.amount")).isEqualTo("90.00");
        assertThat(read(updated, "$.figures.plannedCost.amount")).isEqualTo("1590.00");
        assertThat(read(updated, "$.figures.monthlyProfit.amount")).isEqualTo("1410.00");
    }

    @Test
    void createAndUpdateSeasonVenture() {
        var created = create("""
                {"name":"Doces de fim de ano","type":"FOOD","periodKind":"SEASON",
                 "seasonStartsOn":"2026-11-01","seasonEndsOn":"2026-12-24"}""");

        assertThat(created).hasStatus(201);
        assertThat(read(created, "$.periodKind")).isEqualTo("SEASON");
        assertThat(read(created, "$.seasonStartsOn")).isEqualTo("2026-11-01");
        assertThat(read(created, "$.seasonEndsOn")).isEqualTo("2026-12-24");

        UUID venture = id(created);
        var updated = update(venture, """
                {"version":0,"name":"Doces de fim de ano","type":"FOOD","startedOn":null,
                 "periodKind":"SEASON","seasonStartsOn":"2026-11-01","seasonEndsOn":"2026-12-24",
                 "hourlyRate":"15.00","cardFeePercent":"3.0","targetMarginPercent":"50.0",
                 "initialItems":[{"name":"Utensílios","amount":"260.00"}],
                 "fixedItems":[{"name":"Divulgação","amount":"120.00"}],
                 "products":[{"name":"Chocotone 250 g","unitVariableCost":"11.58","unitPrice":"33.00",
                              "plannedUnits":100}]}""");

        assertThat(updated).hasStatus(200);
        assertThat(read(updated, "$.periodKind")).isEqualTo("SEASON");
        assertThat(JsonPath.<Integer>read(body(updated), "$.products[0].plannedUnits"))
                .isEqualTo(100);
        assertThat(read(updated, "$.figures.periodKind")).isEqualTo("SEASON");
        assertThat(read(updated, "$.figures.investmentPerUnit.amount")).isEqualTo("2.60");
        assertThat(read(updated, "$.figures.paybackState")).isEqualTo("UNITS");
        assertThat(JsonPath.<Integer>read(body(updated), "$.figures.paybackUnits"))
                .isEqualTo(19);
        assertThat(read(updated, "$.figures.monthlyProfit.amount")).isEqualTo("1663.00");
        assertThat(read(updated, "$.figures.roi12mPercent")).isEqualTo("639.6");
    }

    @Test
    void seasonDatesLimitsAreEnforced() {
        UUID venture = id(create("{\"name\":\"Temporada\",\"type\":\"FOOD\"}"));

        // SEASON without dates -> 422
        var missingDates = update(venture, """
                {"version":0,"name":"Temporada","type":"FOOD","startedOn":null,
                 "periodKind":"SEASON","initialItems":[],"fixedItems":[],"products":[]}""");
        assertInvalid(missingDates);
        assertThat(missingDates)
                .bodyJson()
                .extractingPath("$.detail")
                .isEqualTo("Informe as datas de início e fim da temporada.");

        // end before start -> 422
        var reversed = update(venture, """
                {"version":0,"name":"Temporada","type":"FOOD","startedOn":null,
                 "periodKind":"SEASON","seasonStartsOn":"2026-12-24","seasonEndsOn":"2026-11-01",
                 "initialItems":[],"fixedItems":[],"products":[]}""");
        assertInvalid(reversed);
        assertThat(reversed)
                .bodyJson()
                .extractingPath("$.detail")
                .isEqualTo("O fim da temporada não pode ser antes do início.");

        // 367 days -> 422
        var tooLong = update(venture, """
                {"version":0,"name":"Temporada","type":"FOOD","startedOn":null,
                 "periodKind":"SEASON","seasonStartsOn":"2026-01-01","seasonEndsOn":"2027-01-03",
                 "initialItems":[],"fixedItems":[],"products":[]}""");
        assertInvalid(tooLong);
        assertThat(tooLong).bodyJson().extractingPath("$.detail").isEqualTo("A temporada pode ter no máximo 366 dias.");

        // MONTHLY with dates -> 422
        var monthlyWithDates = update(venture, """
                {"version":0,"name":"Temporada","type":"FOOD","startedOn":null,
                 "periodKind":"MONTHLY","seasonStartsOn":"2026-11-01","seasonEndsOn":"2026-12-24",
                 "initialItems":[],"fixedItems":[],"products":[]}""");
        assertInvalid(monthlyWithDates);
        assertThat(monthlyWithDates)
                .bodyJson()
                .extractingPath("$.detail")
                .isEqualTo("Um projeto mensal não tem datas de temporada.");

        // 366 days -> 200
        var exactLimit = update(venture, """
                {"version":0,"name":"Temporada","type":"FOOD","startedOn":null,
                 "periodKind":"SEASON","seasonStartsOn":"2026-01-01","seasonEndsOn":"2027-01-02",
                 "initialItems":[],"fixedItems":[],"products":[]}""");
        assertThat(exactLimit).hasStatus(200);
        assertThat(read(exactLimit, "$.periodKind")).isEqualTo("SEASON");
    }

    @Test
    void plannedUnitsWinsOverLegacyAlias() {
        UUID venture = id(create("{\"name\":\"Doces\",\"type\":\"FOOD\"}"));

        // legacy first, new second -> 100
        var first = update(venture, """
                {"version":0,"name":"Doces","type":"FOOD","startedOn":null,
                 "initialItems":[],"fixedItems":[],
                 "products":[{"name":"Bolo","unitVariableCost":"5.00","unitPrice":"20.00",
                              "plannedUnitsMonth":50,"plannedUnits":100}]}""");
        assertThat(first).hasStatus(200);
        assertThat(JsonPath.<Integer>read(body(first), "$.products[0].plannedUnits"))
                .isEqualTo(100);

        // new first, legacy second -> still 100
        var second = update(venture, """
                {"version":1,"name":"Doces","type":"FOOD","startedOn":null,
                 "initialItems":[],"fixedItems":[],
                 "products":[{"name":"Bolo","unitVariableCost":"5.00","unitPrice":"20.00",
                              "plannedUnits":100,"plannedUnitsMonth":50}]}""");
        assertThat(second).hasStatus(200);
        assertThat(JsonPath.<Integer>read(body(second), "$.products[0].plannedUnits"))
                .isEqualTo(100);

        // only legacy -> 50
        var legacyOnly = update(venture, """
                {"version":2,"name":"Doces","type":"FOOD","startedOn":null,
                 "initialItems":[],"fixedItems":[],
                 "products":[{"name":"Bolo","unitVariableCost":"5.00","unitPrice":"20.00",
                              "plannedUnitsMonth":50}]}""");
        assertThat(legacyOnly).hasStatus(200);
        assertThat(JsonPath.<Integer>read(body(legacyOnly), "$.products[0].plannedUnits"))
                .isEqualTo(50);

        // neither -> 422
        var missing = update(venture, """
                {"version":3,"name":"Doces","type":"FOOD","startedOn":null,
                 "initialItems":[],"fixedItems":[],
                 "products":[{"name":"Bolo","unitVariableCost":"5.00","unitPrice":"20.00"}]}""");
        assertInvalid(missing);
        assertThat(missing)
                .bodyJson()
                .extractingPath("$.detail")
                .isEqualTo("A venda prevista precisa ficar entre 0 e 1.000.000.");
    }

    @Test
    void createFromChristmasTemplateCopiesSeasonSuppliesAndRecipe() {
        var created = create("{\"templateKey\":\"food-christmas\",\"name\":\"Natal da Família\"}");

        assertThat(created).hasStatus(201);
        assertThat(read(created, "$.periodKind")).isEqualTo("SEASON");
        assertThat(read(created, "$.seasonStartsOn")).isEqualTo("2026-11-01");
        assertThat(read(created, "$.seasonEndsOn")).isEqualTo("2026-12-24");
        assertThat(JsonPath.<Integer>read(body(created), "$.supplies.length()")).isEqualTo(11);
        assertThat(JsonPath.<Integer>read(body(created), "$.products.length()")).isEqualTo(1);
        assertThat(read(created, "$.products[0].name")).isEqualTo("Chocotone 250 g");
        assertThat(read(created, "$.products[0].costMode")).isEqualTo("RECIPE");
        assertThat(JsonPath.<Boolean>read(body(created), "$.products[0].isExample"))
                .isTrue();
        assertThat(JsonPath.<Integer>read(body(created), "$.products[0].recipeLines.length()"))
                .isEqualTo(11);
        assertThat(read(created, "$.figures.paybackState")).isEqualTo("UNITS");
        assertThat(JsonPath.<Integer>read(body(created), "$.figures.paybackUnits"))
                .isEqualTo(19);
        assertThat(read(created, "$.figures.monthlyProfit.amount")).isEqualTo("1663.00");
        assertThat(read(created, "$.figures.investmentPerUnit.amount")).isEqualTo("2.60");
        assertThat(read(created, "$.hourlyRate.amount")).isEqualTo("15.00");
        assertThat(read(created, "$.cardFeePercent")).isEqualTo("3.0");
        assertThat(read(created, "$.targetMarginPercent")).isEqualTo("50.0");
    }

    // --- helpers ---

    private static String sketchUpdate(long version) {
        return """
                {"version":%d,"name":"Natal","type":"FOOD","startedOn":null,
                 "hourlyRate":"15.00","cardFeePercent":"3.0","targetMarginPercent":"50.0",
                 "initialItems":[],"fixedItems":[],
                 "supplies":[
                   {"name":"Manteiga","kind":"INGREDIENT","unit":"G","packageQuantity":"500","packagePrice":"29.90"},
                   {"name":"Farinha","kind":"INGREDIENT","unit":"G","packageQuantity":"1000","packagePrice":"6.00"},
                   {"name":"Chocolate","kind":"INGREDIENT","unit":"G","packageQuantity":"1000","packagePrice":"44.10"},
                   {"name":"Forma 250 g","kind":"PACKAGING","unit":"UN","packageQuantity":"25","packagePrice":"24.00"}
                 ],
                 "products":[
                   {"name":"Chocotone 250 g","costMode":"RECIPE","unitPrice":"29.90",
                    "plannedUnitsMonth":10,"recipeYield":4,"lossPercent":"5.0","labourMinutes":45,
                    "recipeLines":[
                      {"supplyIndex":0,"quantity":"250","per":"BATCH"},
                      {"supplyIndex":1,"quantity":"500","per":"BATCH"},
                      {"supplyIndex":2,"quantity":"500","per":"BATCH"},
                      {"supplyIndex":3,"quantity":"1","per":"UNIT"}
                    ]}
                 ]}""".formatted(version);
    }

    @Test
    void productViewExposesSalesCount() {
        UUID venture = id(create("{\"templateKey\":\"food-sweets\",\"name\":\"Doces\"}"));
        UUID productId = jdbc.sql("select id from venture_products where venture_id = :v limit 1")
                .param("v", venture)
                .query(UUID.class)
                .single();
        UUID memberId = workspaces.membershipOf(ws, ana);
        UUID accountId = ledger.walletOf(ws);
        UUID categoryId = ledger.categoryOf(ws, "INCOME", "Salário");
        UUID sale1 = TestIds.v7();
        UUID sale2 = TestIds.v7();
        for (UUID saleId : List.of(sale1, sale2)) {
            jdbc.sql("""
                            insert into transactions
                                (id, workspace_id, kind, amount, currency, occurred_on, account_id, category_id,
                                 member_id, created_by, status, venture_id, venture_product_id, quantity)
                            values (:id, :ws, 'INCOME', 30.00, 'BRL', date '2026-11-05', :account, :category,
                                    :member, :member, 'CONFIRMED', :venture, :productId, 2)""")
                    .param("id", saleId)
                    .param("ws", ws)
                    .param("account", accountId)
                    .param("category", categoryId)
                    .param("member", memberId)
                    .param("venture", venture)
                    .param("productId", productId)
                    .update();
        }

        var before = send(HttpMethod.GET, "/ventures/" + venture, null);
        assertThat(before).hasStatus(200);
        assertThat(JsonPath.<Integer>read(body(before), "$.products[0].salesCount"))
                .isEqualTo(2);

        jdbc.sql("update transactions set deleted_at = now() where id = :id")
                .param("id", sale1)
                .update();

        var after = send(HttpMethod.GET, "/ventures/" + venture, null);
        assertThat(after).hasStatus(200);
        assertThat(JsonPath.<Integer>read(body(after), "$.products[0].salesCount"))
                .isEqualTo(1);
    }

    private void modules(boolean on) {
        jdbc.sql("delete from workspace_modules where workspace_id = :ws and module_key = 'ventures'")
                .param("ws", ws)
                .update();
        if (on) {
            jdbc.sql("insert into workspace_modules (workspace_id, module_key, enabled) values (:ws, 'ventures', true)")
                    .param("ws", ws)
                    .update();
        }
    }

    private static String blankUpdate(long version, String name) {
        return withLists(version, name, "", "");
    }

    private static String withLists(long version, String name, String initial, String products) {
        return """
                {"version":%d,"name":"%s","type":"OTHER","startedOn":null,
                 "initialItems":[%s],"fixedItems":[],"products":[%s]}""".formatted(version, name, initial, products);
    }

    private static String startedOn(long version, String startedOn) {
        return """
                {"version":%d,"name":"Doces","type":"OTHER","startedOn":%s,
                 "initialItems":[],"fixedItems":[],"products":[]}""".formatted(version, startedOn);
    }

    private static void assertInvalid(MvcTestResult result) {
        assertThat(result).hasStatus(422);
        assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("venture.invalid");
    }

    private MvcTestResult create(String body) {
        return send(HttpMethod.POST, "/ventures", body);
    }

    private MvcTestResult update(UUID venture, String body) {
        return send(HttpMethod.PUT, "/ventures/" + venture, body);
    }

    private MvcTestResult status(UUID venture, String body) {
        return send(HttpMethod.POST, "/ventures/" + venture + "/status", body);
    }

    private static String body(MvcTestResult result) {
        try {
            return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String read(MvcTestResult result, String path) {
        return JsonPath.read(body(result), path);
    }

    private static UUID id(MvcTestResult result) {
        assertThat(result.getResponse().getStatus()).as(body(result)).isEqualTo(201);
        return UUID.fromString(read(result, "$.id"));
    }

    private MvcTestResult send(HttpMethod method, String path, @Nullable String body) {
        var request = mvc.method(method).uri("/v1/workspaces/" + ws + path).with(TestUsers.signedIn(ana, null));
        if (method != HttpMethod.GET) {
            request.with(CsrfSession.start(mvc, TestUsers.signedIn(ana, null)));
        }
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return request.exchange();
    }
}
