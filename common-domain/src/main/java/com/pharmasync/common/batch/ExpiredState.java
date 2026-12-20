package com.pharmasync.common.batch;

public final class ExpiredState implements BatchState {
    public static final ExpiredState INSTANCE = new ExpiredState();

    private ExpiredState() { }

    @Override public String name() { return "EXPIRED"; }
    @Override public boolean allowsSale() { return false; }
    /** An expired batch can still be recalled so that it is pulled and reported. */
    @Override public BatchState recall() { return RecalledState.INSTANCE; }
    @Override public BatchState quarantine() {
        throw new IllegalStateException("An expired batch cannot be quarantined");
    }
    @Override public BatchState release() {
        throw new IllegalStateException("An expired batch cannot be released");
    }
    @Override public BatchState expire() { return this; }
}
