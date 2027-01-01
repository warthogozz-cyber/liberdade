package br.com.liberdadefamilia.indicators;

import static org.assertj.core.api.Assertions.assertThat;

import br.com.liberdadefamilia.TestcontainersConfiguration;
import br.com.liberdadefamilia.indicators.internal.FetchedPoint;
import br.com.liberdadefamilia.indicators.internal.IndicatorCode;
import br.com.liberdadefamilia.indicators.internal.IndicatorRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class InflationReferenceIT {

    @Autowired
    InflationReference inflationReference;

    @Autowired
    IndicatorRepository repository;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    Clock clock;

    @BeforeEach
    @AfterEach
    void resetSeed() {
        jdbc.sql("delete from indicator_points").update();
        jdbc.sql("update indicator_series set last_success_at = null, last_failure_at = null, failure_streak = 0")
                .update();
    }

    @Test
    void returnsEmptyWhenNoIpcaPointsExist() {
        assertThat(inflationReference.latestIpca12m()).isEmpty();
    }

    @Test
    void returnsFormattedSnapshotAndStaleness() {
        LocalDate refDate = LocalDate.of(2026, 11, 1);
        String url = "https://api.bcb.gov.br/dados/serie/bcdata.sgs.13522/dados";
        Instant recent = clock.instant();
        repository.upsertPoints(
                IndicatorCode.IPCA_12M,
                List.of(new FetchedPoint(refDate, new BigDecimal("4.567"), url)),
                recent);
        repository.markSuccess(IndicatorCode.IPCA_12M, recent);

        InflationSnapshot fresh = inflationReference.latestIpca12m().orElseThrow();
        assertThat(fresh.code()).isEqualTo("IPCA_12M");
        assertThat(fresh.value()).isEqualTo("4.57");
        assertThat(fresh.referenceDate()).isEqualTo(refDate);
        assertThat(fresh.sourceName()).isEqualTo("Banco Central do Brasil");
        assertThat(fresh.sourceRef()).isEqualTo("13522");
        assertThat(fresh.sourceUrl()).isEqualTo(url);
        assertThat(fresh.updatedAt()).isNotNull();
        assertThat(fresh.stale()).isFalse();

        Instant old = clock.instant().minus(Duration.ofDays(10));
        repository.markSuccess(IndicatorCode.IPCA_12M, old);

        InflationSnapshot stale = inflationReference.latestIpca12m().orElseThrow();
        assertThat(stale.value()).isEqualTo("4.57");
        assertThat(stale.stale()).isTrue();
    }
}
