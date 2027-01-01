package br.com.liberdadefamilia.markets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doReturn;

import br.com.liberdadefamilia.TestcontainersConfiguration;
import br.com.liberdadefamilia.billing.Plans;
import br.com.liberdadefamilia.support.TestClock;
import br.com.liberdadefamilia.support.TestUsers;
import br.com.liberdadefamilia.support.TestWorkspaces;
import java.math.BigDecimal;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, ProductHistoryIT.Config.class})
class ProductHistoryIT {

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

    @MockitoSpyBean
    Plans plans;

    private UUID ana;
    private UUID ws;
    private UUID anaMembership;
    private UUID marketA;
    private UUID marketB;

    @BeforeEach
    void setup() {
        doReturn(false).when(plans).legalSetEnabled();
        // 2026-11-20 15:00 UTC -> 2026-11-20 12:00 America/Sao_Paulo.
        clock.freeze(Instant.parse("2026-11-20T15:00:00Z"));
        ana = users.create("Ana Teste", "ana@example.com");
        ws = workspaces.createFor(ana);
        anaMembership = jdbc.sql("select id from memberships where workspace_id = :ws and user_id = :user")
                .param("ws", ws)
                .param("user", ana)
                .query(UUID.class)
                .single();
        jdbc.sql("insert into workspace_modules (workspace_id, module_key, enabled) values (:ws, 'markets', true)")
                .param("ws", ws)
                .update();
        marketA = insertMarket(ws, "Feira Central");
        marketB = insertMarket(ws, "Mercado Bairro");
    }

    private UUID insertMarket(UUID workspaceId, String name) {
        return jdbc.sql("""
                        insert into markets (workspace_id, origin, name, kind)
                        values (:ws, 'FAMILY', :name, 'SUPERMARKET')
                        returning id""")
                .param("ws", workspaceId)
                .param("name", name)
                .query(UUID.class)
                .single();
    }

    private UUID insertProduct(UUID workspaceId, String name, String unit) {
        return jdbc.sql("insert into products (workspace_id, name, unit) values (:ws, :name, :unit) returning id")
                .param("ws", workspaceId)
                .param("name", name)
                .param("unit", unit)
                .query(UUID.class)
                .single();
    }

    private UUID insertReceipt(UUID workspaceId, UUID marketId, LocalDate issuedOn) {
        String keyHash = "test-hash-" + UUID.randomUUID();
        return jdbc.sql("""
                        insert into receipts (workspace_id, market_id, key_hash, issued_on, mode, item_count, created_by)
                        values (:ws, :market, :keyHash, :issuedOn, 'MANUAL', 1, :actor)
                        returning id""")
                .param("ws", workspaceId)
                .param("market", marketId)
                .param("keyHash", keyHash)
                .param("issuedOn", issuedOn)
                .param("actor", anaMembership)
                .query(UUID.class)
                .single();
    }

    private void insertPrice(
            UUID workspaceId,
            UUID marketId,
            UUID productId,
            @Nullable UUID receiptId,
            LocalDate observedOn,
            String unit,
            String unitPrice,
            Instant createdAt) {
        jdbc.sql("""
                        insert into price_records
                            (workspace_id, market_id, product_id, receipt_id, observed_on, unit, unit_price,
                             created_by, created_at)
                        values (:ws, :market, :product, :receipt, :observedOn, :unit, :price, :actor, :createdAt)""")
                .param("ws", workspaceId)
                .param("market", marketId)
                .param("product", productId)
                .param("receipt", receiptId, Types.OTHER)
                .param("observedOn", observedOn)
                .param("unit", unit)
                .param("price", new BigDecimal(unitPrice))
                .param("actor", anaMembership)
                .param("createdAt", java.sql.Timestamp.from(createdAt))
                .update();
    }

    @Test
    void returnsChronologicalHistoryWithReceiptAndQuickSources() {
        UUID product = insertProduct(ws, "Arroz", "KG");
        UUID receipt = insertReceipt(ws, marketA, LocalDate.of(2026, 7, 1));
        insertPrice(
                ws,
                marketA,
                product,
                receipt,
                LocalDate.of(2026, 7, 1),
                "KG",
                "10.00",
                Instant.parse("2026-07-01T12:00:00Z"));
        insertPrice(
                ws,
                marketB,
                product,
                null,
                LocalDate.of(2026, 10, 1),
                "KG",
                "11.00",
                Instant.parse("2026-10-01T12:00:00Z"));
        insertPrice(
                ws,
                marketA,
                product,
                null,
                LocalDate.of(2026, 10, 1),
                "KG",
                "12.00",
                Instant.parse("2026-10-01T13:00:00Z"));

        MvcTestResult full = mvc.get()
                .uri("/v1/workspaces/" + ws + "/markets/products/" + product + "/history")
                .with(TestUsers.signedIn(ana, null))
                .exchange();

        assertThat(full).hasStatusOk();
        assertThat(full).bodyJson().extractingPath("$.window").isEqualTo("12m");
        assertThat(full)
                .bodyJson()
                .extractingPath("$.points[*].source")
                .asArray()
                .containsExactly("RECEIPT", "QUICK", "QUICK");
        assertThat(full)
                .bodyJson()
                .extractingPath("$.points[*].marketName")
                .asArray()
                .containsExactly("Feira Central", "Mercado Bairro", "Feira Central");
        assertThat(full).bodyJson().extractingPath("$.summary.firstPrice").isEqualTo("10.0000");
        assertThat(full).bodyJson().extractingPath("$.summary.lastPrice").isEqualTo("11.5000");
        assertThat(full).bodyJson().extractingPath("$.summary.minPrice").isEqualTo("10.0000");
        assertThat(full).bodyJson().extractingPath("$.summary.maxPrice").isEqualTo("12.0000");
        assertThat(full).bodyJson().extractingPath("$.summary.variationPercent").isEqualTo("15.00");

        MvcTestResult ninetyDays = mvc.get()
                .uri("/v1/workspaces/" + ws + "/markets/products/" + product + "/history?window=90d")
                .with(TestUsers.signedIn(ana, null))
                .exchange();

        assertThat(ninetyDays).hasStatusOk();
        assertThat(ninetyDays).bodyJson().extractingPath("$.points").asArray().hasSize(2);
        assertThat(ninetyDays)
                .bodyJson()
                .extractingPath("$.summary.variationPercent")
                .isNull();
    }

    @Test
    void incompatibleUnitHistoryPointsAreKeptButExcludedFromSummary() {
        UUID product = insertProduct(ws, "Banana", "KG");
        insertPrice(
                ws,
                marketA,
                product,
                null,
                LocalDate.of(2026, 8, 1),
                "UN",
                "2.00",
                Instant.parse("2026-08-01T12:00:00Z"));
        insertPrice(
                ws,
                marketA,
                product,
                null,
                LocalDate.of(2026, 8, 1),
                "G",
                "0.0100",
                Instant.parse("2026-08-01T13:00:00Z"));
        insertPrice(
                ws,
                marketB,
                product,
                null,
                LocalDate.of(2026, 10, 15),
                "KG",
                "12.00",
                Instant.parse("2026-10-15T12:00:00Z"));

        MvcTestResult res = mvc.get()
                .uri("/v1/workspaces/" + ws + "/markets/products/" + product + "/history?window=12m")
                .with(TestUsers.signedIn(ana, null))
                .exchange();

        assertThat(res).hasStatusOk();
        assertThat(res).bodyJson().extractingPath("$.canonicalUnit").isEqualTo("KG");
        assertThat(res).bodyJson().extractingPath("$.hasIncompatibleUnits").isEqualTo(true);
        assertThat(res).bodyJson().extractingPath("$.points").asArray().hasSize(3);
        assertThat(res)
                .bodyJson()
                .extractingPath("$.points[0].normalizedUnitPrice")
                .isNull();
        assertThat(res)
                .bodyJson()
                .extractingPath("$.points[1].normalizedUnitPrice")
                .isEqualTo("10.0000");
        assertThat(res).bodyJson().extractingPath("$.summary.firstPrice").isEqualTo("10.0000");
        assertThat(res).bodyJson().extractingPath("$.summary.lastPrice").isEqualTo("12.0000");
        assertThat(res).bodyJson().extractingPath("$.summary.variationPercent").isEqualTo("20.00");
    }

    @Test
    void returns404ForOtherWorkspaceAnd422ForInvalidWindow() {
        UUID product = insertProduct(ws, "Cafe", "KG");
        UUID bia = users.create("Bia Teste", "bia@example.com");
        UUID otherWs = workspaces.createFor(bia);
        jdbc.sql("insert into workspace_modules (workspace_id, module_key, enabled) values (:ws, 'markets', true)")
                .param("ws", otherWs)
                .update();

        assertThat(mvc.get()
                        .uri("/v1/workspaces/" + otherWs + "/markets/products/" + product + "/history")
                        .with(TestUsers.signedIn(bia, null))
                        .exchange())
                .hasStatus(404);

        MvcTestResult invalid = mvc.get()
                .uri("/v1/workspaces/" + ws + "/markets/products/" + product + "/history?window=30d")
                .with(TestUsers.signedIn(ana, null))
                .exchange();
        assertThat(invalid).hasStatus(422);
        assertThat(invalid).bodyJson().extractingPath("$.code").isEqualTo("history.window_invalid");
    }

    @Test
    void historyVariationMatchesBasketInflationOn12m() {
        UUID arroz = insertProduct(ws, "Arroz", "KG");
        UUID feijao = insertProduct(ws, "Feijao", "KG");
        UUID leite = insertProduct(ws, "Leite", "L");

        LocalDate start = LocalDate.of(2026, 6, 1);
        LocalDate end = LocalDate.of(2026, 10, 1);
        insertPrice(ws, marketA, arroz, null, start, "KG", "10.00", Instant.parse("2026-06-01T10:00:00Z"));
        insertPrice(ws, marketB, arroz, null, start, "KG", "10.00", Instant.parse("2026-06-01T11:00:00Z"));
        insertPrice(ws, marketA, arroz, null, start, "KG", "10.01", Instant.parse("2026-06-01T12:00:00Z"));
        insertPrice(ws, marketA, arroz, null, end, "KG", "11.00", Instant.parse("2026-10-01T12:00:00Z"));

        insertPrice(ws, marketA, feijao, null, start, "KG", "8.00", Instant.parse("2026-06-01T12:00:00Z"));
        insertPrice(ws, marketA, feijao, null, end, "KG", "8.80", Instant.parse("2026-10-01T12:00:00Z"));

        insertPrice(ws, marketA, leite, null, start, "L", "5.00", Instant.parse("2026-06-01T12:00:00Z"));
        insertPrice(ws, marketA, leite, null, end, "L", "5.00", Instant.parse("2026-10-01T12:00:00Z"));

        MvcTestResult history = mvc.get()
                .uri("/v1/workspaces/" + ws + "/markets/products/" + arroz + "/history?window=12m")
                .with(TestUsers.signedIn(ana, null))
                .exchange();
        MvcTestResult inflation = mvc.get()
                .uri("/v1/workspaces/" + ws + "/markets/inflation?window=12m")
                .with(TestUsers.signedIn(ana, null))
                .exchange();

        assertThat(history).hasStatusOk();
        assertThat(inflation).hasStatusOk();
        assertThat(history)
                .bodyJson()
                .extractingPath("$.summary.variationPercent")
                .isEqualTo("9.96");
        assertThat(inflation)
                .bodyJson()
                .extractingPath("$.products[0].variationPercent")
                .isEqualTo("9.96");
        assertThat(inflation).bodyJson().extractingPath("$.status").isEqualTo("OK");
    }
}
