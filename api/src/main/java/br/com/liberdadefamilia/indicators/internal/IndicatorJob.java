package br.com.liberdadefamilia.indicators.internal;

import br.com.liberdadefamilia.indicators.domain.Staleness;
import br.com.liberdadefamilia.indicators.domain.ValueRange;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.context.SmartLifecycle;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Collects the five series twice a day (D4). Each series stands alone: a failure marks that series and the others go
 * on. The logs carry the series code and the kind of failure, never a value and never a URL.
 */
@Component
public class IndicatorJob implements SmartLifecycle, DisposableBean {

    /** What one collection did. */
    public record RunReport(int ok, int failed) {}

    private enum Outcome {
        OK,
        FAILED,
        INTERRUPTED
    }

    private record ActiveRun(Thread thread, CountDownLatch done) {}

    private static final Logger log = LoggerFactory.getLogger(IndicatorJob.class);
    private static final ZoneId ZONE = ZoneId.of("America/Sao_Paulo");
    private static final int DAILY_DAYS = 30;
    private static final int MONTHLY_MONTHS = 24;
    private static final int FIRST_RUN_MONTHS = 13;
    private static final Duration SHUTDOWN_WAIT = Duration.ofSeconds(5);

    private final IndicatorRepository repository;
    private final IndicatorSource source;
    private final IndicatorAlerts alerts;
    private final Sleeper sleeper;
    private final IndicatorProperties properties;
    private final Clock clock;
    private final TransactionTemplate tx;
    private final AtomicBoolean running = new AtomicBoolean();
    private final AtomicBoolean stopping = new AtomicBoolean();
    private final AtomicReference<@Nullable ActiveRun> activeRun = new AtomicReference<>();
    private volatile boolean lifecycleRunning;

    IndicatorJob(
            IndicatorRepository repository,
            IndicatorSource source,
            IndicatorAlerts alerts,
            Sleeper sleeper,
            IndicatorProperties properties,
            Clock clock,
            PlatformTransactionManager transactions) {
        this.repository = repository;
        this.source = source;
        this.alerts = alerts;
        this.sleeper = sleeper;
        this.properties = properties;
        this.clock = clock;
        this.tx = new TransactionTemplate(transactions);
    }

    /**
     * The scheduled entry. The scheduler has one thread shared with the other jobs and a BCB outage holds a run for
     * minutes, so the work goes to a virtual thread and this returns at once. A trigger that finds a run going is
     * skipped by the guard in {@link #runOnce}.
     */
    @Scheduled(cron = "0 30 8,19 * * *", zone = "America/Sao_Paulo")
    public void run() {
        if (stopping.get()) {
            return;
        }
        boolean checkStale = clock.instant().atZone(ZONE).getHour() < 12;
        Thread.ofVirtual().name("indicator-job").start(() -> runGuarded(() -> runOnce(checkStale)));
    }

    /**
     * Runs the work and keeps a crash from escaping the thread: it logs the kind of exception, never the message
     * (it could carry a value or a URL). A crashed run writes no INDICATOR_RUN line, which the run-missing alarm
     * catches.
     */
    static void runGuarded(Runnable work) {
        try {
            work.run();
        } catch (RuntimeException failure) {
            log.warn("indicator run crashed kind={}", failure.getClass().getName());
        }
    }

    /** One collection of all series. A call while another is running, or after shutdown, returns at once. */
    public RunReport runOnce(boolean checkStale) {
        if (stopping.get() || !running.compareAndSet(false, true)) {
            return new RunReport(0, 0);
        }
        ActiveRun current = new ActiveRun(Thread.currentThread(), new CountDownLatch(1));
        activeRun.set(current);
        try {
            if (stopping.get()) {
                alerts.run(0, 0);
                return new RunReport(0, 0);
            }
            return collect(checkStale);
        } finally {
            activeRun.compareAndSet(current, null);
            running.set(false);
            current.done().countDown();
        }
    }

    @Override
    public void start() {
        lifecycleRunning = true;
    }

    @Override
    public void stop() {
        lifecycleRunning = false;
        shutdown();
    }

    @Override
    public boolean isRunning() {
        return lifecycleRunning;
    }

    /**
     * Stops an in-flight collection when a deploy shuts down the API, so a wait between retries or between series ends
     * cleanly and still writes {@code INDICATOR_RUN} instead of triggering a false missing-run alert.
     */
    @Override
    public void destroy() {
        lifecycleRunning = false;
        shutdown();
    }

    private void shutdown() {
        stopping.set(true);
        ActiveRun current = activeRun.get();
        if (current != null && current.thread() != Thread.currentThread()) {
            current.thread().interrupt();
            try {
                current.done().await(SHUTDOWN_WAIT.toMillis(), TimeUnit.MILLISECONDS);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private boolean interruptedForShutdown() {
        return stopping.get() || Thread.currentThread().isInterrupted();
    }

    private RunReport collect(boolean checkStale) {
        int ok = 0;
        int failed = 0;
        List<IndicatorSeries> all;
        try {
            all = repository.allSeries();
        } catch (RuntimeException failure) {
            if (interruptedForShutdown()) {
                alerts.run(0, 0);
                return new RunReport(0, 0);
            }
            throw failure;
        }
        for (int i = 0; i < all.size(); i++) {
            if (interruptedForShutdown() || (i > 0 && !pause())) {
                alerts.run(ok, failed);
                return new RunReport(ok, failed);
            }
            Outcome outcome = collectOne(all.get(i));
            if (outcome == Outcome.INTERRUPTED) {
                alerts.run(ok, failed);
                return new RunReport(ok, failed);
            }
            if (outcome == Outcome.OK) {
                ok++;
            } else {
                failed++;
            }
        }
        if (checkStale && !interruptedForShutdown()) {
            try {
                Instant now = clock.instant();
                for (IndicatorSeries series : repository.allSeries()) {
                    if (Staleness.isStale(series.lastSuccessAt(), now, ZONE)) {
                        alerts.stale(series.code());
                    }
                }
            } catch (RuntimeException failure) {
                if (!interruptedForShutdown()) {
                    throw failure;
                }
            }
        }
        alerts.run(ok, failed);
        return new RunReport(ok, failed);
    }

    /** False when the thread was interrupted while waiting; the interruption is given back to the thread. */
    private boolean pause() {
        try {
            sleeper.sleep(properties.pauseBetweenSeries());
            return true;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    private Outcome collectOne(IndicatorSeries series) {
        IndicatorCode code = series.code();
        try {
            LocalDate today = clock.instant().atZone(ZONE).toLocalDate();
            List<FetchedPoint> points = source.fetch(code, series.sourceRef(), windowStart(code, today), today);
            if (points.isEmpty()) {
                throw new IndicatorFetchException(IndicatorFetchException.Kind.EMPTY);
            }
            if (points.stream().anyMatch(p -> !ValueRange.accepts(series.unit(), p.value()))) {
                throw new IndicatorFetchException(IndicatorFetchException.Kind.OUT_OF_RANGE);
            }
            if (interruptedForShutdown()) {
                return Outcome.INTERRUPTED;
            }
            Instant at = clock.instant();
            tx.executeWithoutResult(status -> {
                repository.upsertPoints(code, points, at);
                repository.markSuccess(code, at);
            });
            return Outcome.OK;
        } catch (IndicatorFetchException failure) {
            if (failure.kind() == IndicatorFetchException.Kind.INTERRUPTED || interruptedForShutdown()) {
                return Outcome.INTERRUPTED;
            }
            failed(code, failure.kind().name());
        } catch (RuntimeException failure) {
            if (interruptedForShutdown()) {
                return Outcome.INTERRUPTED;
            }
            failed(code, failure.getClass().getName());
        }
        return Outcome.FAILED;
    }

    private void failed(IndicatorCode code, String kind) {
        // The lines come first: if the database fails on markFailure, the alert is already written.
        log.warn("indicator fetch failed series={} kind={}", code, kind);
        alerts.fetchFailed(code);
        repository.markFailure(code, clock.instant());
    }

    private LocalDate windowStart(IndicatorCode code, LocalDate today) {
        if (repository.lastRefDate(code).isEmpty()) {
            return today.minusMonths(FIRST_RUN_MONTHS);
        }
        return code.frequency() == IndicatorCode.Frequency.DAILY
                ? today.minusDays(DAILY_DAYS)
                : today.minusMonths(MONTHLY_MONTHS).withDayOfMonth(1);
    }
}
