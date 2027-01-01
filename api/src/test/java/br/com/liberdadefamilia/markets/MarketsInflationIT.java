package br.com.liberdadefamilia.markets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doReturn;

import br.com.liberdadefamilia.TestcontainersConfiguration;
import br.com.liberdadefamilia.billing.Plans;
import br.com.liberdadefamilia.support.TestClock;
import br.com.liberdadefamilia.support.TestUsers;
import br.com.liberdadefamilia.support.TestWorkspaces;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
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
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, MarketsInflationIT.Config.class})
class MarketsInflationIT {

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
    private UUID market;

    @BeforeEach
    void setup() {
        doReturn(false).when(plans).legalSetEnabled();
        clock.freeze(Instant.parse("2026-11-20T15:00:00Z"));
        resetIndicators();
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
        market = jdbc.sql("""
                        insert into markets (workspace_id, origin, name, kind)
                        values (:ws, 'FAMILY', 'Feira Central', 'SUPERMARKET')
                        returning id""").param("ws", ws).query(UUID.class).single();
        seedThreeProducts();
    }

    @AfterEach
    void resetIndicators() {
        jdbc.sql("delete from indicator_points").update();
        jdbc.sql("update indicator_series set last_success_at = null, last_failure_at = null, failure_streak = 0")
                .update();
    }

    private void seedThreeProducts() {
        LocalDate start = LocalDate.of(2026, 6, 1);
        LocalDate end = LocalDate.of(2026, 10, 1);
        insertProductWithPrices("Arroz", "KG", start, "10.00", end, "11.00");
        insertProductWithPrices("Feijao", "KG", start, "10.00", end, "12.00");
        insertProductWithPrices("Leite", "L", start, "10.00", end, "10.00");
    }

    private void insertProductWithPrices(
            String name, String unit, LocalDate start, String startPrice, LocalDate end, String endPrice) {
        UUID product = jdbc.sql(
                        "insert into products (workspace_id, name, unit) values (:ws, :name, :unit) returning id")
                .param("ws", ws)
                .param("name", name)
                .param("unit", unit)
                .query(UUID.class)
                .single();
        jdbc.sql("""
                        insert into price_records
                            (workspace_id, market_id, product_id, receipt_id, observed_on, unit, unit_price, created_by)
                        values (:ws, :market, :product, null, :observedOn, :unit, :price, :actor)""")
                .param("ws", ws)
                .param("market", market)
                .param("product", product)
                .param("observedOn", start)
                .param("unit", unit)
                .param("price", new BigDecimal(startPrice))
                .param("actor", anaMembership)
                .update();
        jdbc.sql("""
                        insert into price_records
                            (workspace_id, market_id, product_id, receipt_id, observed_on, unit, unit_price, created_by)
                        values (:ws, :market, :product, null, :observedOn, :unit, :price, :actor)""")
                .param("ws", ws)
                .param("market", market)
                .param("product", product)
                .param("observedOn", end)
                .param("unit", unit)
                .param("price", new BigDecimal(endPrice))
                .param("actor", anaMembership)
                .update();
    }

    private void setIndicatorsModule(boolean enabled) {
        jdbc.sql("""
                        insert into workspace_modules (workspace_id, module_key, enabled)
                        values (:ws, 'indicators', :enabled)
                        on conflict (workspace_id, module_key) do update set enabled = excluded.enabled""").param("ws", ws).param("enabled", enabled).update();
    }

    private MvcTestResult getInflation(String query) {
        return mvc.get()
                .uri("/v1/workspaces/" + ws + "/markets/inflation" + query)
                .with(TestUsers.signedIn(ana, null))
                .exchange();
    }

    @Test
    void indicatorsModuleOffOrMissingOrStaleDegradesGracefully() {
        // 1. MODULE_OFF
        setIndicatorsModule(false);
        MvcTestResult off = getInflation("?window=12m");
        assertThat(off).hasStatusOk();
        assertThat(off).bodyJson().extractingPath("$.personalVariationPercent").isEqualTo("10.00");
        assertThat(off).bodyJson().extractingPath("$.ipcaStatus").isEqualTo("MODULE_OFF");
        assertThat(off).bodyJson().extractingPath("$.ipca12m").isNull();

        // 2. UNAVAILABLE (module on, no points)
        setIndicatorsModule(true);
        MvcTestResult unavailable = getInflation("?window=12m");
        assertThat(unavailable).hasStatusOk();
        assertThat(unavailable)
                .bodyJson()
                .extractingPath("$.personalVariationPercent")
                .isEqualTo("10.00");
        assertThat(unavailable).bodyJson().extractingPath("$.ipcaStatus").isEqualTo("UNAVAILABLE");
        assertThat(unavailable).bodyJson().extractingPath("$.ipca12m").isNull();

        // 3. STALE (point exists, last_success_at older than 3 weekdays)
        Instant old = clock.instant().minus(Duration.ofDays(10));
        jdbc.sql("""
                        insert into indicator_points (series_code, ref_date, value, fetched_at, source_url)
                        values ('IPCA_12M', :refDate, 4.567, :fetchedAt, 'https://api.bcb.gov.br/sgs/13522')""")
                .param("refDate", LocalDate.of(2026, 10, 1))
                .param("fetchedAt", Timestamp.from(old))
                .update();
        jdbc.sql("update indicator_series set last_success_at = :at where code = 'IPCA_12M'")
                .param("at", Timestamp.from(old))
                .update();
        MvcTestResult stale = getInflation("?window=12m");
        assertThat(stale).hasStatusOk();
        assertThat(stale)
                .bodyJson()
                .extractingPath("$.personalVariationPercent")
                .isEqualTo("10.00");
        assertThat(stale).bodyJson().extractingPath("$.ipcaStatus").isEqualTo("STALE");
        assertThat(stale).bodyJson().extractingPath("$.ipca12m.value").isEqualTo("4.57");
        assertThat(stale).bodyJson().extractingPath("$.ipca12m.stale").isEqualTo(true);

        // 4. OK (fresh last_success_at)
        jdbc.sql("update indicator_series set last_success_at = :at where code = 'IPCA_12M'")
                .param("at", Timestamp.from(clock.instant()))
                .update();
        MvcTestResult ok = getInflation("");
        assertThat(ok).hasStatusOk();
        assertThat(ok).bodyJson().extractingPath("$.personalVariationPercent").isEqualTo("10.00");
        assertThat(ok).bodyJson().extractingPath("$.ipcaStatus").isEqualTo("OK");
        assertThat(ok).bodyJson().extractingPath("$.ipca12m.value").isEqualTo("4.57");
        assertThat(ok).bodyJson().extractingPath("$.ipca12m.stale").isEqualTo(false);
        assertThat(ok).bodyJson().extractingPath("$.ipca12m.sourceName").isEqualTo("Banco Central do Brasil");
    }

    @Test
    void rejectsInvalidWindowWith422() {
        MvcTestResult res = getInflation("?window=90d");
        assertThat(res).hasStatus(422);
        assertThat(res).bodyJson().extractingPath("$.code").isEqualTo("history.window_invalid");
    }
}
