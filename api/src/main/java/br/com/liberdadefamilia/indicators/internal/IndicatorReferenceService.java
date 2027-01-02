package br.com.liberdadefamilia.indicators.internal;

import br.com.liberdadefamilia.indicators.IndicatorRates;
import br.com.liberdadefamilia.indicators.RateSnapshot;
import br.com.liberdadefamilia.indicators.domain.Point;
import br.com.liberdadefamilia.indicators.domain.Staleness;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Service;

/** Implements the public read-only rate snapshots over {@link IndicatorRepository}. */
@Service
class IndicatorReferenceService implements IndicatorRates {

    private static final String SOURCE_NAME = "Banco Central do Brasil";
    private static final ZoneId ZONE = ZoneId.of("America/Sao_Paulo");
    private static final Set<String> ALLOWED_RATE_CODES = Set.of("SELIC_TARGET", "CDI");

    private final IndicatorRepository repository;
    private final Clock clock;

    IndicatorReferenceService(IndicatorRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Override
    public Optional<RateSnapshot> latest(String code) {
        if (!ALLOWED_RATE_CODES.contains(code)) {
            return Optional.empty();
        }
        IndicatorCode indicatorCode = IndicatorCode.valueOf(code);
        List<Point> points = repository.recentPoints(indicatorCode, 1);
        if (points.isEmpty()) {
            return Optional.empty();
        }
        Point last = points.getLast();
        IndicatorSeries series = seriesFor(indicatorCode);
        if (series == null) {
            return Optional.empty();
        }
        Instant updatedAt = series.lastSuccessAt();
        return Optional.of(new RateSnapshot(
                indicatorCode.name(),
                last.value()
                        .setScale(indicatorCode.decimals(), RoundingMode.HALF_UP)
                        .toPlainString(),
                last.refDate(),
                SOURCE_NAME,
                repository.latestSourceUrl(indicatorCode).orElse(null),
                updatedAt,
                Staleness.isStale(updatedAt, clock.instant(), ZONE)));
    }

    private IndicatorSeries seriesFor(IndicatorCode code) {
        return repository.allSeries().stream()
                .filter(s -> s.code() == code)
                .findFirst()
                .orElse(null);
    }
}
