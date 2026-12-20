package com.pharmasync.common.batch;

public final class ActiveState implements BatchState {
    public static final ActiveState INSTANCE = new ActiveState();

    private ActiveState() { }

    @Override public String name() { return "ACTIVE"; }
    @Override public boolean allowsSale() { return true; }
    @Override public BatchState recall() { return RecalledState.INSTANCE; }
    @Override public BatchState quarantine() { return QuarantinedState.INSTANCE; }
    @Override public BatchState release() { return this; }
    @Override public BatchState expire() { return ExpiredState.INSTANCE; }
}
