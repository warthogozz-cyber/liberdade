package br.com.liberdadefamilia.indicators.internal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

import br.com.liberdadefamilia.indicators.domain.IndicatorUnit;
import com.sun.net.httpserver.HttpServer;
import java.math.BigDecimal;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.web.client.RestClient;

/** The job with stand-ins for the database and the source: no container, no background threads left behind. */
@ExtendWith(OutputCaptureExtension.class)
class IndicatorJobTest {

    private static final Instant NOW = Instant.parse("2026-11-24T12:00:00Z");
    private static final String SGS_432_FIRST_RUN =
            "https://sgs.test/dados/serie/bcdata.sgs.432/dados?formato=json&dataInicial=24/10/2025&dataFinal=24/11/2026";

    private final IndicatorRepository repository = mock(IndicatorRepository.class);
    private final IndicatorSeries series = new IndicatorSeries(
            IndicatorCode.SELIC_TARGET, "BCB", "432", IndicatorUnit.PERCENT_YEAR, "Selic", null, null, 0);

    private IndicatorJob job(IndicatorSource source) {
        when(repository.allSeries()).thenReturn(List.of(series));
        when(repository.lastRefDate(any())).thenReturn(Optional.empty());
        return new IndicatorJob(
                repository,
                source,
                new IndicatorAlerts(),
                duration -> {},
                new IndicatorProperties(null, null, null, null, null, null, Duration.ZERO),
                Clock.fixed(NOW, ZoneOffset.UTC),
                mock(PlatformTransactionManager.class));
    }

    private static FetchedPoint point() {
        return new FetchedPoint(LocalDate.parse("2026-11-23"), new BigDecimal("15.00"), "https://example.test/x");
    }

    @Test
    void alertIsLoggedEvenWhenRecordingTheFailureFails(CapturedOutput output) {
        IndicatorJob job = job((code, ref, from, to) -> List.of());
        doThrow(new IllegalStateException("db down")).when(repository).markFailure(any(), any());

        assertThatThrownBy(() -> job.runOnce(false)).isInstanceOf(IllegalStateException.class);

        assertThat(output.getAll())
                .contains("INDICATOR_ALERT type=FETCH_FAILED series=SELIC_TARGET")
                .contains("indicator fetch failed series=SELIC_TARGET kind=EMPTY")
                // A crashed run writes no INDICATOR_RUN line: that is what the run-missing alarm catches.
                .doesNotContain("INDICATOR_RUN");
    }

    @Test
    void scheduledEntryReturnsWithoutWaitingForTheWork(CapturedOutput output) throws Exception {
        CountDownLatch entered = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        IndicatorJob job = job((code, ref, from, to) -> {
            entered.countDown();
            try {
                release.await(10, TimeUnit.SECONDS);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
            return List.of(point());
        });

        job.run();

        // The fetch is parked on the latch, so the work is running elsewhere while run() has already returned.
        assertThat(entered.await(5, TimeUnit.SECONDS)).isTrue();
        // The guard still holds: a second trigger while one runs is skipped.
        assertThat(job.runOnce(false)).isEqualTo(new IndicatorJob.RunReport(0, 0));
        release.countDown();
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (!output.getAll().contains("INDICATOR_RUN ok=1 failed=0") && System.nanoTime() < deadline) {
            Thread.sleep(10);
        }
        assertThat(output.getAll()).contains("INDICATOR_RUN ok=1 failed=0");
    }

    @Test
    void aCrashOnTheScheduledThreadIsLoggedByClassOnly(CapturedOutput output) throws Exception {
        IndicatorJob job = job((code, ref, from, to) -> List.of());
        doThrow(new IllegalStateException("secret-value-1500.123456"))
                .when(repository)
                .markFailure(any(), any());

        job.run();

        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (!output.getAll().contains("indicator run crashed") && System.nanoTime() < deadline) {
            Thread.sleep(10);
        }
        assertThat(output.getAll())
                .contains("indicator run crashed kind=java.lang.IllegalStateException")
                .doesNotContain("secret-value")
                .doesNotContain("INDICATOR_RUN");
    }

    @Test
    void tooLargeResponseFailsOnlyThatSeries(CapturedOutput output) {
        IndicatorSeries cdi =
                new IndicatorSeries(IndicatorCode.CDI, "BCB", "4389", IndicatorUnit.PERCENT_YEAR, "CDI", null, null, 0);
        when(repository.allSeries()).thenReturn(List.of(series, cdi));
        when(repository.lastRefDate(any())).thenReturn(Optional.empty());
        IndicatorJob job = new IndicatorJob(
                repository,
                (code, ref, from, to) -> {
                    if (code == IndicatorCode.SELIC_TARGET) {
                        throw new IndicatorFetchException(IndicatorFetchException.Kind.TOO_LARGE);
                    }
                    return List.of(point());
                },
                new IndicatorAlerts(),
                duration -> {},
                new IndicatorProperties(null, null, null, null, null, null, Duration.ZERO),
                Clock.fixed(NOW, ZoneOffset.UTC),
                mock(PlatformTransactionManager.class));

        IndicatorJob.RunReport report = job.runOnce(false);

        assertThat(report).isEqualTo(new IndicatorJob.RunReport(1, 1));
        verify(repository).markFailure(eq(IndicatorCode.SELIC_TARGET), any());
        verify(repository).markSuccess(eq(IndicatorCode.CDI), any());
        assertThat(output.getAll())
                .contains("INDICATOR_ALERT type=FETCH_FAILED series=SELIC_TARGET")
                .contains("indicator fetch failed series=SELIC_TARGET kind=TOO_LARGE")
                .contains("INDICATOR_RUN ok=1 failed=1")
                .doesNotContain("series=CDI");
    }

    @Test
    void shutdownDuringRetryWaitWritesIndicatorRunWithoutFalseAlert(CapturedOutput output) throws Exception {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(once(), requestTo(SGS_432_FIRST_RUN)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        CountDownLatch waitingForRetry = new CountDownLatch(1);
        Sleeper retrySleeper = duration -> {
            waitingForRetry.countDown();
            Thread.sleep(Duration.ofSeconds(30));
        };
        IndicatorProperties properties = new IndicatorProperties(
                "bcb",
                "https://sgs.test",
                "https://ptax.test/v1",
                "https://app.test/robo",
                Duration.ofSeconds(10),
                List.of(Duration.ofSeconds(2), Duration.ofSeconds(8)),
                Duration.ZERO);
        BcbIndicatorSource bcbSource = new BcbIndicatorSource(builder, properties, retrySleeper);
        IndicatorJob job = job(bcbSource);

        job.run();
        assertThat(waitingForRetry.await(5, TimeUnit.SECONDS)).isTrue();

        job.destroy();

        assertThat(output.getAll())
                .contains("INDICATOR_RUN ok=0 failed=0")
                .doesNotContain("INDICATOR_ALERT")
                .doesNotContain("indicator fetch failed");
        verify(repository, never()).markFailure(any(), any());
        assertThat(job.runOnce(false)).isEqualTo(new IndicatorJob.RunReport(0, 0));
        server.verify();
    }

    @Test
    void interruptedFetchAfterFirstSeriesKeepsSuccessAndWritesRun(CapturedOutput output) {
        IndicatorSeries cdi =
                new IndicatorSeries(IndicatorCode.CDI, "BCB", "4389", IndicatorUnit.PERCENT_YEAR, "CDI", null, null, 0);
        when(repository.allSeries()).thenReturn(List.of(series, cdi));
        when(repository.lastRefDate(any())).thenReturn(Optional.empty());
        IndicatorJob job = new IndicatorJob(
                repository,
                (code, ref, from, to) -> {
                    if (code == IndicatorCode.CDI) {
                        throw new IndicatorFetchException(IndicatorFetchException.Kind.INTERRUPTED);
                    }
                    return List.of(point());
                },
                new IndicatorAlerts(),
                duration -> {},
                new IndicatorProperties(null, null, null, null, null, null, Duration.ZERO),
                Clock.fixed(NOW, ZoneOffset.UTC),
                mock(PlatformTransactionManager.class));

        IndicatorJob.RunReport report = job.runOnce(true);

        assertThat(report).isEqualTo(new IndicatorJob.RunReport(1, 0));
        verify(repository).markSuccess(eq(IndicatorCode.SELIC_TARGET), any());
        verify(repository, never()).markFailure(any(), any());
        assertThat(output.getAll()).contains("INDICATOR_RUN ok=1 failed=0").doesNotContain("INDICATOR_ALERT");
    }

    @Test
    void shutdownDuringDatabaseCommitWritesIndicatorRunWithoutFalseAlert(CapturedOutput output) throws Exception {
        CountDownLatch inCommit = new CountDownLatch(1);
        doAnswer(invocation -> {
                    inCommit.countDown();
                    try {
                        Thread.sleep(Duration.ofSeconds(30));
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        throw new IllegalStateException("jdbc interrupted", interrupted);
                    }
                    return null;
                })
                .when(repository)
                .upsertPoints(any(), any(), any());
        IndicatorJob job = job((code, ref, from, to) -> List.of(point()));

        job.run();
        assertThat(inCommit.await(5, TimeUnit.SECONDS)).isTrue();

        job.stop();

        assertThat(output.getAll())
                .contains("INDICATOR_RUN ok=0 failed=0")
                .doesNotContain("INDICATOR_ALERT")
                .doesNotContain("indicator fetch failed")
                .doesNotContain("indicator run crashed");
        verify(repository, never()).markFailure(any(), any());
    }

    @Test
    void shutdownDuringRealHttpRequestWritesIndicatorRunWithoutFalseAlert(CapturedOutput output) throws Exception {
        CountDownLatch requestReceived = new CountDownLatch(1);
        CountDownLatch releaseServer = new CountDownLatch(1);
        HttpServer http = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        http.createContext("/", exchange -> {
            requestReceived.countDown();
            try {
                releaseServer.await(15, TimeUnit.SECONDS);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
            exchange.close();
        });
        http.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        http.start();
        try {
            IndicatorProperties properties = new IndicatorProperties(
                    "bcb",
                    "http://127.0.0.1:" + http.getAddress().getPort(),
                    "http://127.0.0.1:" + http.getAddress().getPort(),
                    "https://app.test/robo",
                    Duration.ofSeconds(15),
                    List.of(Duration.ofSeconds(2), Duration.ofSeconds(8)),
                    Duration.ZERO);
            IndicatorJob job = job(new BcbIndicatorSource(properties, Thread::sleep));

            job.run();
            assertThat(requestReceived.await(5, TimeUnit.SECONDS)).isTrue();

            long started = System.nanoTime();
            job.stop();
            long elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);

            assertThat(elapsedMs).isLessThan(3_000);
            assertThat(output.getAll())
                    .contains("INDICATOR_RUN ok=0 failed=0")
                    .doesNotContain("INDICATOR_ALERT")
                    .doesNotContain("indicator fetch failed")
                    .doesNotContain("indicator run crashed");
            verify(repository, never()).markFailure(any(), any());
        } finally {
            releaseServer.countDown();
            http.stop(0);
        }
    }

    @Test
    void shutdownOnNonTerminatingThreadReturnsPromptly(CapturedOutput output) throws Exception {
        CountDownLatch started = new CountDownLatch(1);
        IndicatorJob job = job((code, ref, from, to) -> {
            started.countDown();
            try {
                Thread.sleep(Duration.ofSeconds(30));
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new IndicatorFetchException(IndicatorFetchException.Kind.INTERRUPTED);
            }
            return List.of(point());
        });
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            Future<IndicatorJob.RunReport> future = pool.submit(() -> job.runOnce(false));
            assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();

            long begin = System.nanoTime();
            job.stop();
            long elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - begin);

            assertThat(elapsedMs).isLessThan(2_000);
            assertThat(future.get(5, TimeUnit.SECONDS)).isEqualTo(new IndicatorJob.RunReport(0, 0));
            assertThat(output.getAll()).contains("INDICATOR_RUN ok=0 failed=0").doesNotContain("INDICATOR_ALERT");
        } finally {
            pool.shutdownNow();
        }
    }
}
