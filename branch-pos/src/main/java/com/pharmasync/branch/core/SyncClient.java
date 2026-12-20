package com.pharmasync.branch.core;

import com.pharmasync.common.sync.CentralUpdate;
import com.pharmasync.common.sync.Operation;
import com.pharmasync.common.sync.SyncAck;
import com.pharmasync.common.sync.SyncBatch;
import com.pharmasync.common.sync.SyncGateway;
import java.util.List;

/**
 * Pushes unacknowledged operations to head office in fixed-size batches, then pulls central
 * updates (FR4). If the link drops at any point the call returns and the next call resumes
 * from the last acknowledged position; operations already received are ignored by head office.
 */
public final class SyncClient {

    private final int batchSize;

    public SyncClient(int batchSize) {
        if (batchSize <= 0) {
            throw new IllegalArgumentException("batchSize must be positive");
        }
        this.batchSize = batchSize;
    }

    public SyncResult sync(BranchNode branch, SyncGateway head, Link link) {
        int batchesSent = 0;
        int operationsSent = 0;
        try {
            while (true) {
                List<Operation> pending = branch.log().unsent(batchSize);
                if (pending.isEmpty()) {
                    break;
                }
                link.beforeSend();
                SyncAck ack = head.receive(new SyncBatch(branch.branchId(), pending));
                batchesSent++;
                operationsSent += pending.size();
                link.afterReceive();
                branch.log().acknowledge(ack.contiguousSequence());
            }
            link.beforeSend();
            List<CentralUpdate> updates = head.updatesSince(branch.updateCursor());
            link.afterReceive();
            branch.applyCentralUpdates(updates);
            return new SyncResult(batchesSent, operationsSent, true);
        } catch (LinkDownException e) {
            return new SyncResult(batchesSent, operationsSent, false);
        }
    }
}
