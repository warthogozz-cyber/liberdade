package br.com.liberdadefamilia.indicators.internal;

import java.time.Duration;
import java.util.List;
import java.util.Locale;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.ConstructorBinding;

/**
 * How the indicators are collected.
 *
 * @param source {@code bcb} (the real one) or {@code fake} (dev, e2e and tests; refused under the prod profile)
 * @param botUrl the public page that describes the robot; it goes in the {@code User-Agent}
 * @param timeout connection and read timeout
 * @param retryWaits one wait per new attempt
 * @param pauseBetweenSeries the pause between one series and the next
 * @param maxResponseBytes the largest response body accepted from the Banco Central, in bytes
 */
@ConfigurationProperties("liberdade.indicators")
public record IndicatorProperties(
        String source,
        String sgsBaseUrl,
        String ptaxBaseUrl,
        String botUrl,
        Duration timeout,
        List<Duration> retryWaits,
        Duration pauseBetweenSeries,
        Integer maxResponseBytes) {

    /** Two mebibytes: orders of magnitude above any real BCB window, small enough to protect the heap. */
    static final int DEFAULT_MAX_RESPONSE_BYTES = 2 * 1024 * 1024;

    public IndicatorProperties(
            String source,
            String sgsBaseUrl,
            String ptaxBaseUrl,
            String botUrl,
            Duration timeout,
            List<Duration> retryWaits,
            Duration pauseBetweenSeries) {
        this(source, sgsBaseUrl, ptaxBaseUrl, botUrl, timeout, retryWaits, pauseBetweenSeries, null);
    }

    @ConstructorBinding
    public IndicatorProperties {
        source = source == null || source.isBlank() ? "bcb" : source.strip().toLowerCase(Locale.ROOT);
        sgsBaseUrl = sgsBaseUrl == null ? "https://api.bcb.gov.br" : sgsBaseUrl;
        ptaxBaseUrl = ptaxBaseUrl == null ? "https://olinda.bcb.gov.br/olinda/servico/PTAX/versao/v1" : ptaxBaseUrl;
        botUrl = botUrl == null ? "" : botUrl;
        timeout = timeout == null ? Duration.ofSeconds(10) : timeout;
        retryWaits =
                retryWaits == null ? List.of(Duration.ofSeconds(2), Duration.ofSeconds(8)) : List.copyOf(retryWaits);
        pauseBetweenSeries = pauseBetweenSeries == null ? Duration.ofSeconds(1) : pauseBetweenSeries;
        maxResponseBytes = maxResponseBytes == null ? DEFAULT_MAX_RESPONSE_BYTES : maxResponseBytes;
        if (maxResponseBytes <= 0 || maxResponseBytes == Integer.MAX_VALUE) {
            throw new IllegalArgumentException("maxResponseBytes must be positive and below Integer.MAX_VALUE");
        }
    }

    /** True when the source is the fake one. */
    public boolean fake() {
        return "fake".equals(source);
    }
}
