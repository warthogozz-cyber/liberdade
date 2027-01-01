package br.com.liberdadefamilia.support;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;
import org.jspecify.annotations.Nullable;

/**
 * A clock a test can stop and move. It follows the system clock until {@link #freeze} is called, so the tests that
 * never touch it behave as with the real one.
 */
public final class TestClock extends Clock {

    private final ZoneId zone;
    private final AtomicReference<@Nullable Instant> frozen;

    public TestClock() {
        this(ZoneOffset.UTC, new AtomicReference<>());
    }

    private TestClock(ZoneId zone, AtomicReference<@Nullable Instant> frozen) {
        this.zone = zone;
        this.frozen = frozen;
    }

    /** Stops the clock at the instant; calling it again moves it. */
    public void freeze(Instant instant) {
        frozen.set(instant);
    }

    /** Goes back to the system clock. */
    public void release() {
        frozen.set(null);
    }

    @Override
    public ZoneId getZone() {
        return zone;
    }

    @Override
    public Clock withZone(ZoneId zone) {
        return this.zone.equals(zone) ? this : new TestClock(zone, frozen);
    }

    @Override
    public Instant instant() {
        Instant stopped = frozen.get();
        return stopped != null ? stopped : Instant.now();
    }
}
