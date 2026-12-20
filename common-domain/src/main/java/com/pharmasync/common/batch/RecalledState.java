package com.pharmasync.common.batch;

/** A recalled batch can never be sold or released again. */
public final class RecalledState implements BatchState {
    public static final RecalledState INSTANCE = new RecalledState();

    private RecalledState() { }

    @Override public String name() { return "RECALLED"; }
    @Override public boolean allowsSale() { return false; }
    @Override public BatchState recall() { return this; }
    @Override public BatchState quarantine() {
        throw new IllegalStateException("A recalled batch cannot be quarantined");
    }
    @Override public BatchState release() {
        throw new IllegalStateException("A recalled batch cannot be released");
    }
    /** Recalled is stronger than expired, so the batch stays recalled. */
    @Override public BatchState expire() { return this; }
}
