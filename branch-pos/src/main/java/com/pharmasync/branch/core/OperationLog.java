package com.pharmasync.branch.core;

import com.pharmasync.common.sync.Operation;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Append-only log of everything that happened at the branch, plus the acknowledged position. */
public final class OperationLog {

    private final List<Operation> operations = new ArrayList<>();
    private long acknowledged = 0;

    long nextSequence() { return operations.size() + 1L; }

    void append(Operation op) {
        if (op.sequence() != nextSequence()) {
            throw new IllegalStateException("Out of order append: " + op.sequence());
        }
        operations.add(op);
    }

    /** Operations that head office has not yet acknowledged, oldest first. */
    public List<Operation> unsent(int max) {
        int from = (int) acknowledged;
        int to = (int) Math.min(operations.size(), acknowledged + max);
        return List.copyOf(operations.subList(from, to));
    }

    public void acknowledge(long contiguousSequence) {
        acknowledged = Math.max(acknowledged, Math.min(contiguousSequence, operations.size()));
    }

    public long pendingCount() { return operations.size() - acknowledged; }

    public long acknowledgedSequence() { return acknowledged; }

    public List<Operation> all() { return Collections.unmodifiableList(operations); }
}
