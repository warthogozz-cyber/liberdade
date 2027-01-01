package br.com.liberdadefamilia.markets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.verify;

import br.com.liberdadefamilia.TestcontainersConfiguration;
import br.com.liberdadefamilia.billing.Plans;
import br.com.liberdadefamilia.live.internal.Audience.Everyone;
import br.com.liberdadefamilia.live.internal.LiveChange;
import br.com.liberdadefamilia.live.internal.LiveStreams;
import br.com.liberdadefamilia.support.CsrfSession;
import br.com.liberdadefamilia.support.TestClock;
import br.com.liberdadefamilia.support.TestUsers;
import br.com.liberdadefamilia.support.TestWorkspaces;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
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
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** Recording quick shelf or street-market prices without an NFC-e receipt. */
@SpringBootTest
@AutoConfigureMockMvc
@RecordApplicationEvents
@ExtendWith(OutputCaptureExtension.class)
@Import({TestcontainersConfiguration.class, QuickPriceIT.Config.class})
class QuickPriceIT {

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
    ApplicationEvents events;

    @MockitoSpyBean
    Plans plans;

    @MockitoSpyBean
    LiveStreams liveStreams;

    private UUID ana;
    private UUID ws;

    @BeforeEach
    void family() {
        doReturn(false).when(plans).legalSetEnabled();
        // 2026-11-20 01:30 UTC is still 2026-11-19 22:30 in America/Sao_Paulo.
        clock.freeze(Instant.parse("2026-11-20T01:30:00Z"));
        events.clear();
        MarketsTestData.clearExtract(jdbc);
        ana = users.create("Ana Teste", "ana@example.com");
        ws = workspaces.createFor(ana);
        jdbc.sql("insert into workspace_modules (workspace_id, module_key, enabled) values (:ws, 'markets', true)")
                .param("ws", ws)
                .update();
    }

    @AfterEach
    void releaseClock() {
        clock.release();
    }

    @Test
    void recordsQuickPriceForOsmAndFamilyMarkets() {
        MarketsTestData.osm(jdbc, 900101L, "Feira OSM Exemplo", "-23.00100", "-46.00100");
        UUID familyMarket = MarketsTestData.family(jdbc, ws, "Barraca Exemplo", "-23.00200", "-46.00200");
        UUID existingProduct = jdbc.sql(
                        "insert into products (workspace_id, name, unit) values (:ws, 'Banana Exemplo', 'KG') returning id")
                .param("ws", ws)
                .query(UUID.class)
                .single();

        MvcTestResult osmResult = post("""
                {"marketRef":"osm-n-900101","productId":"%s","unit":"KG","quantity":"1.5","unitPrice":"7.5",
                 "observedOn":"2026-11-18"}""".formatted(existingProduct));
        assertThat(osmResult).hasStatus(201);
        assertThat(osmResult).bodyJson().extractingPath("$.marketRef").isEqualTo("osm-n-900101");
        assertThat(osmResult).bodyJson().extractingPath("$.productId").isEqualTo(existingProduct.toString());
        assertThat(osmResult).bodyJson().extractingPath("$.productName").isEqualTo("Banana Exemplo");
        assertThat(osmResult).bodyJson().extractingPath("$.unit").isEqualTo("KG");
        assertThat(osmResult).bodyJson().extractingPath("$.quantity").isEqualTo("1.5");
        assertThat(osmResult).bodyJson().extractingPath("$.unitPrice").isEqualTo("7.5000");
        assertThat(osmResult).bodyJson().extractingPath("$.observedOn").isEqualTo("2026-11-18");
        assertThat(osmResult).bodyJson().extractingPath("$.source").isEqualTo("QUICK");

        MvcTestResult familyResult = post("""
                {"marketRef":"%s","productId":"%s","unit":"KG","unitPrice":"8.25"}""".formatted(familyMarket, existingProduct));
        assertThat(familyResult).hasStatus(201);
        assertThat(familyResult).bodyJson().extractingPath("$.marketRef").isEqualTo(familyMarket.toString());
        assertThat(familyResult).bodyJson().extractingPath("$.unitPrice").isEqualTo("8.2500");
        assertThat(familyResult).bodyJson().extractingPath("$.source").isEqualTo("QUICK");
        assertThat(familyResult).bodyJson().extractingPath("$.quantity").isNull();

        Integer osmRows = jdbc.sql(
                        "select count(*) from markets where workspace_id = :ws and origin = 'OSM' and osm_id = 900101")
                .param("ws", ws)
                .query(Integer.class)
                .single();
        assertThat(osmRows).isEqualTo(1);

        Integer nullReceipts = jdbc.sql(
                        "select count(*) from price_records where workspace_id = :ws and receipt_id is null")
                .param("ws", ws)
                .query(Integer.class)
                .single();
        assertThat(nullReceipts).isEqualTo(2);
    }

    @Test
    void createsProductAndAliasOrReusesNormalizedName() throws Exception {
        UUID marketA = MarketsTestData.family(jdbc, ws, "Feira A", null, null);
        UUID marketB = MarketsTestData.family(jdbc, ws, "Feira B", null, null);

        MvcTestResult first = post("""
                {"marketRef":"%s","newProductName":"Tomate Exemplo","unit":"KG","unitPrice":"9.90"}""".formatted(marketA));
        assertThat(first).hasStatus(201);
        String productId = first.getResponse().getContentAsString().replaceAll(".*\"productId\":\"([^\"]+)\".*", "$1");

        MvcTestResult sameMarket = post("""
                {"marketRef":"%s","newProductName":"tomate exemplo","unit":"KG","unitPrice":"10.10"}""".formatted(marketA));
        assertThat(sameMarket).hasStatus(201);
        assertThat(sameMarket).bodyJson().extractingPath("$.productId").isEqualTo(productId);

        MvcTestResult otherMarket = post("""
                {"marketRef":"%s","newProductName":"TOMATE EXEMPLO","unit":"KG","unitPrice":"8.80"}""".formatted(marketB));
        assertThat(otherMarket).hasStatus(201);
        assertThat(otherMarket).bodyJson().extractingPath("$.productId").isEqualTo(productId);

        Integer productsCount = jdbc.sql("select count(*) from products where workspace_id = :ws")
                .param("ws", ws)
                .query(Integer.class)
                .single();
        Integer aliasesCount = jdbc.sql(
                        "select count(*) from product_aliases where workspace_id = :ws and product_id = :p")
                .param("ws", ws)
                .param("p", UUID.fromString(productId))
                .query(Integer.class)
                .single();
        assertThat(productsCount).isEqualTo(1);
        assertThat(aliasesCount).isEqualTo(1);
    }

    @Test
    void validatesXorPriceQuantityAndDate() {
        UUID market = MarketsTestData.family(jdbc, ws, "Feira Validação", null, null);
        UUID product = jdbc.sql(
                        "insert into products (workspace_id, name, unit) values (:ws, 'Cenoura', 'KG') returning id")
                .param("ws", ws)
                .query(UUID.class)
                .single();

        // Both present and both absent
        assertProblem(post("""
                        {"marketRef":"%s","productId":"%s","newProductName":"Outra","unit":"KG","unitPrice":"5.00"}""".formatted(market, product)), 422, "price.product_required");
        assertProblem(post("""
                        {"marketRef":"%s","unit":"KG","unitPrice":"5.00"}""".formatted(market)), 422, "price.product_required");

        // Invalid unitPrice
        for (String badPrice : new String[] {"0", "-1", "1.12345", "abc"}) {
            assertProblem(post("""
                            {"marketRef":"%s","productId":"%s","unit":"KG","unitPrice":"%s"}""".formatted(market, product, badPrice)), 422, "price.price_invalid");
        }

        // Invalid quantity
        for (String badQty : new String[] {"0", "abc", "-2"}) {
            assertProblem(post("""
                            {"marketRef":"%s","productId":"%s","unit":"KG","quantity":"%s","unitPrice":"5.00"}""".formatted(market, product, badQty)), 422, "price.quantity_invalid");
        }

        // Missing or unknown market
        assertThat(post("""
                {"marketRef":"%s","productId":"%s","unit":"KG","unitPrice":"5.00"}""".formatted(UUID.randomUUID(), product))).hasStatus(404);
    }

    @Test
    void futureDateRefusedAndRoleMatrixEnforced() {
        UUID market = MarketsTestData.family(jdbc, ws, "Feira Data", null, null);
        UUID product = jdbc.sql(
                        "insert into products (workspace_id, name, unit) values (:ws, 'Cebola', 'KG') returning id")
                .param("ws", ws)
                .query(UUID.class)
                .single();

        // Clock is 2026-11-20T01:30Z -> 2026-11-19 in America/Sao_Paulo, so 2026-11-20 is tomorrow there.
        assertProblem(post("""
                        {"marketRef":"%s","productId":"%s","unit":"KG","unitPrice":"5.00","observedOn":"2026-11-20"}""".formatted(market, product)), 422, "price.date_invalid");

        // Null observedOn defaults to today in America/Sao_Paulo (2026-11-19).
        MvcTestResult today = post("""
                {"marketRef":"%s","productId":"%s","unit":"KG","unitPrice":"5.00"}""".formatted(market, product));
        assertThat(today).hasStatus(201);
        assertThat(today).bodyJson().extractingPath("$.observedOn").isEqualTo("2026-11-19");

        // Another family gets 404 on workspace-scoped path
        UUID bob = users.create("Bia Teste", "bia@example.com");
        var bobSession = TestUsers.signedIn(bob, null);
        MvcTestResult foreign = mvc.post()
                .uri("/v1/workspaces/" + ws + "/markets/prices")
                .with(bobSession)
                .with(CsrfSession.start(mvc, bobSession))
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"marketRef":"%s","productId":"%s","unit":"KG","unitPrice":"5.00"}""".formatted(market, product))
                .exchange();
        assertThat(foreign).hasStatus(404);
    }

    @Test
    void archivedMarketRefusedForQuickPrice() {
        UUID market = MarketsTestData.family(jdbc, ws, "Feira Arquivada", null, null);
        MarketsTestData.archive(jdbc, market);
        UUID product = jdbc.sql(
                        "insert into products (workspace_id, name, unit) values (:ws, 'Alho', 'KG') returning id")
                .param("ws", ws)
                .query(UUID.class)
                .single();

        MvcTestResult result = post("""
                {"marketRef":"%s","productId":"%s","unit":"KG","unitPrice":"25.00"}""".formatted(market, product));

        assertProblem(result, 409, "market.archived");
        Integer prices = jdbc.sql("select count(*) from price_records where workspace_id = :ws")
                .param("ws", ws)
                .query(Integer.class)
                .single();
        assertThat(prices).isZero();
    }

    @Test
    void writesPrivacySafeAuditAndPublishesLiveNotice(CapturedOutput output) {
        UUID market = MarketsTestData.family(jdbc, ws, "Feira Auditoria", "-23.00123", "-46.00456");

        MvcTestResult result = post("""
                {"marketRef":"%s","newProductName":"Produto Sigiloso","unit":"KG","unitPrice":"42.1350"}""".formatted(market));

        assertThat(result).hasStatus(201);
        assertThat(events.stream(PriceRecorded.class).toList()).hasSize(1);
        PriceRecorded recorded = events.stream(PriceRecorded.class).findFirst().orElseThrow();
        assertThat(recorded.workspaceId()).isEqualTo(ws);
        assertThat(recorded.marketId()).isEqualTo(market);
        assertThat(recorded.actorUserId()).isEqualTo(ana);

        Map<String, Object> audit = jdbc.sql("""
                        select action, target_type, target_id, metadata::text as metadata
                        from audit_events
                        where workspace_id = :ws and action = 'price.recorded'""").param("ws", ws).query().singleRow();
        assertThat(audit.get("target_type")).isEqualTo("MARKET");
        assertThat(audit.get("target_id")).isEqualTo(market);
        String metadata = String.valueOf(audit.get("metadata"));
        assertThat(metadata).contains("\"source\"").contains("\"QUICK\"");
        assertThat(metadata).doesNotContain("42.1350", "42.13", "Produto Sigiloso", "-23.00", "-46.00");

        assertThat(output.getAll()).doesNotContain("42.1350", "Produto Sigiloso", "-23.00123", "-46.00456");
        verify(liveStreams).publish(eq(ws), eq(new LiveChange("shopping-list", null)), eq(new Everyone()));
    }

    private MvcTestResult post(String json) {
        var session = TestUsers.signedIn(ana, null);
        return mvc.post()
                .uri("/v1/workspaces/" + ws + "/markets/prices")
                .with(session)
                .with(CsrfSession.start(mvc, session))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json)
                .exchange();
    }

    private static void assertProblem(MvcTestResult result, int status, String code) {
        assertThat(result).hasStatus(status);
        assertThat(result).bodyJson().extractingPath("$.code").isEqualTo(code);
    }
}
