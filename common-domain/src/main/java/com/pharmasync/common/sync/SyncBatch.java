package com.pharmasync.common.sync;

import java.util.List;

/** A group of operations from one branch, sent in one request. */
public record SyncBatch(String branchId, List<Operation> operations) {
    public SyncBatch {
        operations = List.copyOf(operations);
    }
}
