package com.pharmasync.common.sync;

/** Logical clock used to order operations without trusting wall clocks. */
public final class LamportClock {
    private long value;

    public long tick() { return ++value; }

    public long observe(long other) {
        value = Math.max(value, other) + 1;
        return value;
    }

    public long current() { return value; }
}
