package br.com.liberdadefamilia.indicators;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.liberdadefamilia.TestcontainersConfiguration;
import br.com.liberdadefamilia.indicators.internal.FetchedPoint;
import br.com.liberdadefamilia.indicators.internal.IndicatorCode;
import br.com.liberdadefamilia.indicators.internal.IndicatorRepository;
import br.com.liberdadefamilia.support.TestClock;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Public read-only rate and inflation reference snapshots exposed by the indicators module. */
@SpringBootTest
@Import({TestcontainersConfiguration.class, IndicatorRatesIT.Config.class})
class IndicatorRatesIT {

    @TestConfiguration(proxyBeanMethods = false)
    static class Config {

        @Bean
        @Primary
        TestClock testClock() {
            return new TestClock();
        }
    }

    @Autowired
    IndicatorRates rates;

    @Autowired
    InflationReference inflation;

    @Autowired
    IndicatorRepository repository;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    TestClock clock;

    @BeforeEach
    void clean() {
        clock.freeze(Instant.parse("2026-12-26T15:00:00Z"));
        jdbc.sql("delete from indicator_points").update();
        jdbc.sql("update indicator_series set last_success_at = null, last_failure_at = null, failure_streak = 0")
                .update();
    }

    @AfterEach
    void restoreClock() {
        clock.release();
    }

    @Test
    void returnsSelicAndCdiWithSourceAndStaleness() {
        Instant fetched = Instant.parse("2026-12-25T22:30:00Z");
        repository.upsertPoints(
                IndicatorCode.SELIC_TARGET,
                List.of(new FetchedPoint(
                        LocalDate.of(2026, 12, 23), new BigDecimal("11.25"), "https://api.bcb.gov.br/selic")),
                fetched);
        repository.markSuccess(IndicatorCode.SELIC_TARGET, fetched);

        repository.upsertPoints(
                IndicatorCode.CDI,
                List.of(new FetchedPoint(
                        LocalDate.of(2026, 12, 23), new BigDecimal("11.154"), "https://api.bcb.gov.br/cdi")),
                Instant.parse("2026-12-01T12:00:00Z"));
        repository.markSuccess(IndicatorCode.CDI, Instant.parse("2026-12-01T12:00:00Z"));

        assertThat(rates.latest("SELIC_TARGET")).hasValueSatisfying(selic -> {
            assertThat(selic.code()).isEqualTo("SELIC_TARGET");
            assertThat(selic.value()).isEqualTo("11.25");
            assertThat(selic.referenceDate()).isEqualTo(LocalDate.of(2026, 12, 23));
            assertThat(selic.sourceName()).isEqualTo("Banco Central do Brasil");
            assertThat(selic.sourceUrl()).isEqualTo("https://api.bcb.gov.br/selic");
            assertThat(selic.updatedAt()).isEqualTo(fetched);
            assertThat(selic.stale()).isFalse();
        });

        assertThat(rates.latest("CDI")).hasValueSatisfying(cdi -> {
            assertThat(cdi.code()).isEqualTo("CDI");
            assertThat(cdi.value()).isEqualTo("11.15");
            assertThat(cdi.referenceDate()).isEqualTo(LocalDate.of(2026, 12, 23));
            assertThat(cdi.sourceName()).isEqualTo("Banco Central do Brasil");
            assertThat(cdi.sourceUrl()).isEqualTo("https://api.bcb.gov.br/cdi");
            assertThat(cdi.updatedAt()).isEqualTo(Instant.parse("2026-12-01T12:00:00Z"));
            assertThat(cdi.stale()).isTrue();
        });
    }

    @Test
    void rejectsNonRateCodes() {
        Instant fetched = Instant.parse("2026-12-25T22:30:00Z");
        repository.upsertPoints(
                IndicatorCode.USD_PTAX_SELL,
                List.of(new FetchedPoint(
                        LocalDate.of(2026, 12, 23), new BigDecimal("5.8000"), "https://olinda.bcb.gov.br/usd")),
                fetched);
        repository.upsertPoints(
                IndicatorCode.IPCA_MONTH,
                List.of(new FetchedPoint(
                        LocalDate.of(2026, 11, 1), new BigDecimal("0.39"), "https://api.bcb.gov.br/ipca")),
                fetched);

        assertThat(rates.latest("USD_PTAX_SELL")).isEmpty();
        assertThat(rates.latest("IPCA_MONTH")).isEmpty();
        assertThat(rates.latest("IPCA_12M")).isEmpty();
        assertThat(rates.latest("UNKNOWN")).isEmpty();
    }

    @Test
    void latestIpca12mReturnsEmptyWhenNoPoints() {
        assertThat(inflation.latestIpca12m()).isEmpty();

        Instant fetched = Instant.parse("2026-12-25T22:30:00Z");
        repository.upsertPoints(
                IndicatorCode.IPCA_12M,
                List.of(new FetchedPoint(
                        LocalDate.of(2026, 11, 1), new BigDecimal("4.5"), "https://api.bcb.gov.br/ipca12m")),
                fetched);
        repository.markSuccess(IndicatorCode.IPCA_12M, fetched);

        assertThat(inflation.latestIpca12m()).hasValueSatisfying(ipca -> {
            assertThat(ipca.code()).isEqualTo("IPCA_12M");
            assertThat(ipca.value()).isEqualTo("4.50");
            assertThat(ipca.referenceDate()).isEqualTo(LocalDate.of(2026, 11, 1));
            assertThat(ipca.sourceName()).isEqualTo("Banco Central do Brasil");
            assertThat(ipca.sourceRef()).isNotBlank();
            assertThat(ipca.sourceUrl()).isEqualTo("https://api.bcb.gov.br/ipca12m");
            assertThat(ipca.updatedAt()).isEqualTo(fetched);
            assertThat(ipca.stale()).isFalse();
        });
    }
}
