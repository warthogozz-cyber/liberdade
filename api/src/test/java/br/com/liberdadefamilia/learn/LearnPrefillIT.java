package br.com.liberdadefamilia.learn;

import static br.com.liberdadefamilia.workspace.Role.ADULT;
import static br.com.liberdadefamilia.workspace.Role.VIEWER;
import static br.com.liberdadefamilia.workspace.Role.YOUTH;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doReturn;

import br.com.liberdadefamilia.TestcontainersConfiguration;
import br.com.liberdadefamilia.billing.Plans;
import br.com.liberdadefamilia.indicators.internal.FetchedPoint;
import br.com.liberdadefamilia.indicators.internal.IndicatorCode;
import br.com.liberdadefamilia.indicators.internal.IndicatorRepository;
import br.com.liberdadefamilia.support.CsrfSession;
import br.com.liberdadefamilia.support.TestClock;
import br.com.liberdadefamilia.support.TestLedger;
import br.com.liberdadefamilia.support.TestUsers;
import br.com.liberdadefamilia.support.TestWorkspaces;
import com.jayway.jsonpath.JsonPath;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, LearnPrefillIT.Config.class})
class LearnPrefillIT {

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
    IndicatorRepository indicators;

    @Autowired
    TestUsers users;

    @Autowired
    TestWorkspaces workspaces;

    @Autowired
    TestLedger ledger;

    @Autowired
    TestClock clock;

    @MockitoSpyBean
    Plans plans;

    private UUID ana;
    private UUID anaMember;
    private UUID bia;
    private UUID leo;
    private UUID vera;
    private UUID ws;

    @BeforeEach
    void setup() {
        clock.freeze(Instant.parse("2026-11-20T12:00:00Z"));
        jdbc.sql("delete from indicator_points").update();
        ana = users.create("Ana Teste", "ana@example.com");
        bia = users.create("Bia Teste", "bia@example.com");
        leo = users.create("Leo Teste", "leo@example.com");
        vera = users.create("Vera Teste", "vera@example.com");
        ws = workspaces.createFor(ana);
        anaMember = workspaces.membershipOf(ws, ana);
        workspaces.addMember(ws, bia, ADULT);
        workspaces.addMember(ws, leo, YOUTH);
        workspaces.addMember(ws, vera, VIEWER);
        toggle(ana, ws, "learn", true);

        // Seed reserve and 3 months of expenses
        jdbc.sql("""
                        insert into accounts (workspace_id, name, type, currency, initial_balance, is_reserve)
                        values (:ws, 'Reserva', 'SAVINGS', 'BRL', 12000.00, true)""").param("ws", ws).update();
        UUID mercado = ledger.categoryOf(ws, "EXPENSE", "Mercado");
        ledger.expense(ws, anaMember, mercado, "100.00", LocalDate.of(2026, 7, 10));
        ledger.expense(ws, anaMember, mercado, "3000.00", LocalDate.of(2026, 8, 10));
        ledger.expense(ws, anaMember, mercado, "4500.00", LocalDate.of(2026, 9, 10));
        ledger.expense(ws, anaMember, mercado, "6000.00", LocalDate.of(2026, 10, 10));

        // Seed public rates
        Instant fetched = Instant.parse("2026-11-19T22:30:00Z");
        indicators.upsertPoints(
                IndicatorCode.SELIC_TARGET,
                List.of(new FetchedPoint(
                        LocalDate.of(2026, 11, 18), new BigDecimal("11.25"), "https://api.bcb.gov.br/selic")),
                fetched);
        indicators.markSuccess(IndicatorCode.SELIC_TARGET, fetched);
        indicators.upsertPoints(
                IndicatorCode.CDI,
                List.of(new FetchedPoint(
                        LocalDate.of(2026, 11, 18), new BigDecimal("11.15"), "https://api.bcb.gov.br/cdi")),
                fetched);
        indicators.markSuccess(IndicatorCode.CDI, fetched);
        indicators.upsertPoints(
                IndicatorCode.IPCA_12M,
                List.of(new FetchedPoint(
                        LocalDate.of(2026, 10, 1), new BigDecimal("4.50"), "https://api.bcb.gov.br/ipca12m")),
                fetched);
        indicators.markSuccess(IndicatorCode.IPCA_12M, fetched);
    }

    @AfterEach
    void restoreClock() {
        clock.release();
    }

    @Test
    void youthNeverGetsReservePrefillEvenWithPlanningOn() {
        toggle(ana, ws, "indicators", true);
        toggle(ana, ws, "planning", true);

        MvcTestResult result = getPrefill(leo, ws);
        assertThat(result).hasStatusOk();
        String json = body(result);
        assertThat(JsonPath.<Object>read(json, "$.rates.selicTarget.value")).isEqualTo("11.25");
        assertThat(JsonPath.<Object>read(json, "$.rates.cdi.value")).isEqualTo("11.15");
        assertThat(JsonPath.<Object>read(json, "$.rates.ipca12m.value")).isEqualTo("4.50");
        assertThat(JsonPath.<Object>read(json, "$.reserve")).isNull();
        assertThat(JsonPath.<Object>read(json, "$.personalInflation")).isNull();
    }

    @Test
    void adultsAndViewerGetRatesAndReserveWhenModulesOn() {
        toggle(ana, ws, "indicators", true);
        toggle(ana, ws, "planning", true);

        for (UUID caller : List.of(ana, bia, vera)) {
            MvcTestResult result = getPrefill(caller, ws);
            assertThat(result).hasStatusOk();
            String json = body(result);
            assertThat(JsonPath.<Object>read(json, "$.rates.selicTarget.value")).isEqualTo("11.25");
            assertThat(JsonPath.<Object>read(json, "$.reserve.monthlyEssentialCost"))
                    .isEqualTo("4500.00");
            assertThat(JsonPath.<Object>read(json, "$.reserve.currentReserve")).isEqualTo("12000.00");
            assertThat(JsonPath.<Object>read(json, "$.reserve.costSource")).isEqualTo("HISTORY");
            assertThat(JsonPath.<Integer>read(json, "$.reserve.targetMonths")).isEqualTo(6);
            assertThat(JsonPath.<String>read(json, "$.reserve.currency")).isEqualTo("BRL");
            assertThat(JsonPath.<Object>read(json, "$.personalInflation")).isNull();
        }
    }

    @Test
    void disabledModulesReturnNullSections() {
        toggle(ana, ws, "indicators", false);
        toggle(ana, ws, "planning", false);

        MvcTestResult result = getPrefill(ana, ws);
        assertThat(result).hasStatusOk();
        String json = body(result);
        assertThat(JsonPath.<Object>read(json, "$.rates")).isNull();
        assertThat(JsonPath.<Object>read(json, "$.reserve")).isNull();
        assertThat(JsonPath.<Object>read(json, "$.personalInflation")).isNull();
    }

    @Test
    void personalInflationIsNullWhenMarketsDisabledEvenOnFamilyPlan() {
        activateFamilyPlan();
        seedEligibleBasket();
        toggle(ana, ws, "markets", false);

        MvcTestResult result = getPrefill(ana, ws);
        assertThat(result).hasStatusOk();
        assertThat(JsonPath.<Object>read(body(result), "$.personalInflation")).isNull();
    }

    @Test
    void personalInflationIsNullOnFreePlanWhenBillingEnabled() {
        doReturn(true).when(plans).legalSetEnabled();
        seedEligibleBasket();
        toggle(ana, ws, "markets", true);

        MvcTestResult result = getPrefill(ana, ws);
        assertThat(result).hasStatusOk();
        assertThat(JsonPath.<Object>read(body(result), "$.personalInflation")).isNull();
    }

    @Test
    void personalInflationIsReturnedOnFamilyPlanForAllRolesKeepingYouthReserveNull() {
        doReturn(true).when(plans).legalSetEnabled();
        activateFamilyPlan();
        seedEligibleBasket();
        toggle(ana, ws, "indicators", true);
        toggle(ana, ws, "planning", true);
        toggle(ana, ws, "markets", true);

        for (UUID caller : List.of(ana, bia, vera)) {
            MvcTestResult result = getPrefill(caller, ws);
            assertThat(result).hasStatusOk();
            String json = body(result);
            assertThat(JsonPath.<Object>read(json, "$.reserve.currentReserve")).isEqualTo("12000.00");
            assertPersonalInflation(json, "10.00", "12m", 3);
        }

        MvcTestResult youthResult = getPrefill(leo, ws);
        assertThat(youthResult).hasStatusOk();
        String youthJson = body(youthResult);
        assertThat(JsonPath.<Object>read(youthJson, "$.reserve")).isNull();
        assertPersonalInflation(youthJson, "10.00", "12m", 3);
    }

    @Test
    void personalInflationIsReturnedOnFreePlanWhenBillingDisabled() {
        doReturn(false).when(plans).legalSetEnabled();
        seedEligibleBasket();
        toggle(ana, ws, "markets", true);

        MvcTestResult result = getPrefill(leo, ws);
        assertThat(result).hasStatusOk();
        String json = body(result);
        assertThat(JsonPath.<Object>read(json, "$.reserve")).isNull();
        assertPersonalInflation(json, "10.00", "12m", 3);
    }

    @Test
    void personalInflationIsNullWhenFamilyPlanExpiredAndBillingEnabled() {
        doReturn(true).when(plans).legalSetEnabled();
        insertFamilyPlan(clock.instant().minusSeconds(86400 * 30L), clock.instant());
        seedEligibleBasket();
        toggle(ana, ws, "markets", true);

        MvcTestResult result = getPrefill(ana, ws);
        assertThat(result).hasStatusOk();
        assertThat(JsonPath.<Object>read(body(result), "$.personalInflation")).isNull();
    }

    @Test
    void personalInflationIsNullWhenBasketHasInsufficientData() {
        activateFamilyPlan();
        UUID market = seedMarket();
        insertProduct(market, "Arroz", "KG", "10.00", "11.00");
        insertProduct(market, "Feijao", "KG", "10.00", "12.00");
        toggle(ana, ws, "markets", true);

        MvcTestResult result = getPrefill(ana, ws);
        assertThat(result).hasStatusOk();
        assertThat(JsonPath.<Object>read(body(result), "$.personalInflation")).isNull();
    }

    private static void assertPersonalInflation(String json, String percent, String window, int sampleSize) {
        Map<String, Object> inflation = JsonPath.read(json, "$.personalInflation");
        assertThat(inflation).containsEntry("percent", percent);
        assertThat(inflation).containsEntry("windowLabel", window);
        assertThat(inflation).containsEntry("sampleSize", sampleSize);
    }

    private void activateFamilyPlan() {
        insertFamilyPlan(clock.instant().minusSeconds(60), clock.instant().plusSeconds(86400 * 30L));
    }

    private void insertFamilyPlan(Instant startsAt, Instant endsAt) {
        jdbc.sql("""
                        insert into workspace_plans (workspace_id, plan_key, founder, starts_at, ends_at)
                        values (:ws, 'FAMILY', true, :startsAt, :endsAt)""")
                .param("ws", ws)
                .param("startsAt", Timestamp.from(startsAt))
                .param("endsAt", Timestamp.from(endsAt))
                .update();
    }

    private void seedEligibleBasket() {
        UUID market = seedMarket();
        insertProduct(market, "Arroz", "KG", "10.00", "11.00");
        insertProduct(market, "Feijao", "KG", "10.00", "12.00");
        insertProduct(market, "Leite", "L", "10.00", "10.00");
    }

    private UUID seedMarket() {
        return jdbc.sql("""
                        insert into markets (workspace_id, origin, name, kind)
                        values (:ws, 'FAMILY', 'Feira Central', 'SUPERMARKET')
                        returning id""").param("ws", ws).query(UUID.class).single();
    }

    private void insertProduct(UUID market, String name, String unit, String startPrice, String endPrice) {
        LocalDate start = LocalDate.of(2026, 6, 1);
        LocalDate end = LocalDate.of(2026, 10, 1);
        UUID product = jdbc.sql(
                        "insert into products (workspace_id, name, unit) values (:ws, :name, :unit) returning id")
                .param("ws", ws)
                .param("name", name)
                .param("unit", unit)
                .query(UUID.class)
                .single();
        insertPrice(market, product, start, unit, startPrice);
        insertPrice(market, product, end, unit, endPrice);
    }

    private void insertPrice(UUID market, UUID product, LocalDate observedOn, String unit, String price) {
        jdbc.sql("""
                        insert into price_records
                            (workspace_id, market_id, product_id, receipt_id, observed_on, unit, unit_price, created_by)
                        values (:ws, :market, :product, null, :observedOn, :unit, :price, :actor)""")
                .param("ws", ws)
                .param("market", market)
                .param("product", product)
                .param("observedOn", observedOn)
                .param("unit", unit)
                .param("price", new BigDecimal(price))
                .param("actor", anaMember)
                .update();
    }

    private void toggle(UUID caller, UUID workspaceId, String key, boolean enabled) {
        MvcTestResult result = mvc.put()
                .uri("/v1/workspaces/" + workspaceId + "/modules/" + key)
                .with(TestUsers.signedIn(caller, null))
                .with(CsrfSession.start(mvc, TestUsers.signedIn(caller, null)))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"enabled\":" + enabled + "}")
                .exchange();
        assertThat(result).hasStatusOk();
    }

    private MvcTestResult getPrefill(UUID caller, UUID workspaceId) {
        return mvc.get()
                .uri("/v1/workspaces/" + workspaceId + "/learn/prefill")
                .with(TestUsers.signedIn(caller, null))
                .exchange();
    }

    private static String body(MvcTestResult result) {
        try {
            return result.getResponse().getContentAsString();
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
