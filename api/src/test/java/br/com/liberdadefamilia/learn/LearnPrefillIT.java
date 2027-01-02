package br.com.liberdadefamilia.learn;

import static br.com.liberdadefamilia.workspace.Role.ADULT;
import static br.com.liberdadefamilia.workspace.Role.VIEWER;
import static br.com.liberdadefamilia.workspace.Role.YOUTH;
import static org.assertj.core.api.Assertions.assertThat;

import br.com.liberdadefamilia.TestcontainersConfiguration;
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
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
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

    private UUID ana;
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
        UUID anaMember = workspaces.membershipOf(ws, ana);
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
