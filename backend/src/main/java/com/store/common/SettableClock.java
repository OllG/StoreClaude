package com.store.common;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

/**
 * The application clock: the system UTC clock unless a fixed instant is set. Only the dev data seeder sets it
 * (to backdate orders); it always resets it afterwards.
 */
public class SettableClock extends Clock {

    private volatile Instant fixed;

    /** Freezes the clock at the instant. */
    public void setFixed(Instant instant) {
        this.fixed = instant;
    }

    /** Back to the real time. */
    public void reset() {
        this.fixed = null;
    }

    @Override
    public ZoneId getZone() {
        return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
        return Clock.system(zone);
    }

    @Override
    public Instant instant() {
        Instant f = fixed;
        return f != null ? f : Instant.now();
    }
}
