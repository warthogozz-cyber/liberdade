package br.com.liberdadefamilia.indicators;

import java.util.Optional;

/** Public read-only reference for official inflation series. */
public interface InflationReference {

    /** Returns the latest {@code IPCA_12M} snapshot, or empty when no point has been collected yet. */
    Optional<InflationSnapshot> latestIpca12m();
}
