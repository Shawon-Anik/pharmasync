package com.pharmasync.common.batch;

public final class QuarantinedState implements BatchState {
    public static final QuarantinedState INSTANCE = new QuarantinedState();

    private QuarantinedState() { }

    @Override public String name() { return "QUARANTINED"; }
    @Override public boolean allowsSale() { return false; }
    @Override public BatchState recall() { return RecalledState.INSTANCE; }
    @Override public BatchState quarantine() { return this; }
    @Override public BatchState release() { return ActiveState.INSTANCE; }
    @Override public BatchState expire() { return ExpiredState.INSTANCE; }
}
