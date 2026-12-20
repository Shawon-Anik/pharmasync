package com.pharmasync.common.batch;

public class InsufficientStockException extends RuntimeException {

    private final long requested;
    private final long available;

    public InsufficientStockException(long requested, long available) {
        super("Requested " + requested + " but only " + available + " sellable units available");
        this.requested = requested;
        this.available = available;
    }

    public long getRequested() { return requested; }
    public long getAvailable() { return available; }
}
