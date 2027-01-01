package br.com.liberdadefamilia.indicators;

import java.util.Optional;

/** Public read-only access to official benchmark interest rates ({@code SELIC_TARGET} and {@code CDI} only). */
public interface IndicatorRates {

    /** Returns the latest stored snapshot for {@code "SELIC_TARGET"} or {@code "CDI"}, or empty otherwise. */
    Optional<RateSnapshot> latest(String code);
}
