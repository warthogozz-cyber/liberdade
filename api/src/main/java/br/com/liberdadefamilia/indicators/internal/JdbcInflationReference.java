package br.com.liberdadefamilia.indicators.internal;

import br.com.liberdadefamilia.indicators.InflationReference;
import br.com.liberdadefamilia.indicators.InflationSnapshot;
import br.com.liberdadefamilia.indicators.domain.Point;
import br.com.liberdadefamilia.indicators.domain.Staleness;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;

/** Reads {@code IPCA_12M} from {@link IndicatorRepository} for other modules such as {@code markets}. */
@Service
class JdbcInflationReference implements InflationReference {

    private static final String SOURCE_NAME = "Banco Central do Brasil";
    private static final ZoneId ZONE = ZoneId.of("America/Sao_Paulo");

    private final IndicatorRepository repository;
    private final Clock clock;

    JdbcInflationReference(IndicatorRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Override
    public Optional<InflationSnapshot> latestIpca12m() {
        Optional<IndicatorSeries> found = repository.allSeries().stream()
                .filter(series -> series.code() == IndicatorCode.IPCA_12M)
                .findFirst();
        if (found.isEmpty()) {
            return Optional.empty();
        }
        List<Point> points = repository.recentPoints(IndicatorCode.IPCA_12M, 1);
        if (points.isEmpty()) {
            return Optional.empty();
        }
        IndicatorSeries series = found.get();
        Point last = points.getLast();
        String value = last.value()
                .setScale(IndicatorCode.IPCA_12M.decimals(), RoundingMode.HALF_UP)
                .toPlainString();
        String sourceUrl = repository.latestSourceUrl(IndicatorCode.IPCA_12M).orElse(null);
        boolean stale = Staleness.isStale(series.lastSuccessAt(), clock.instant(), ZONE);
        return Optional.of(new InflationSnapshot(
                IndicatorCode.IPCA_12M.name(),
                value,
                last.refDate(),
                SOURCE_NAME,
                series.sourceRef(),
                sourceUrl,
                series.lastSuccessAt(),
                stale));
    }
}
