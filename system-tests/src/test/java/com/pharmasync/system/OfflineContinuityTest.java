package com.pharmasync.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pharmasync.branch.core.BranchNode;
import com.pharmasync.branch.core.Link;
import com.pharmasync.branch.core.LinkDownException;
import com.pharmasync.branch.core.SyncClient;
import com.pharmasync.branch.core.SyncResult;
import com.pharmasync.common.sync.OperationType;
import com.pharmasync.head.core.HeadOfficeLedger;
import java.time.Instant;
import org.junit.jupiter.api.Test;

/** QA1 (logic level): a branch sells offline for 72 simulated hours, then syncs. */
class OfflineContinuityTest {

    private static final long INITIAL_STOCK = 100_000;

    private BranchNode branchWithFiveThousandOfflineSales() {
        BranchNode branch = new BranchNode("BR1", Fixtures.catalogue());
        branch.setInitialPrice("m-para", 500);
        branch.receiveStock("m-para", "B-1", "LOT-1", Fixtures.START.plusYears(2), INITIAL_STOCK,
                Fixtures.at(Fixtures.START, 0));
        Instant t = Fixtures.at(Fixtures.START, 0).plusSeconds(1);
        for (int i = 0; i < 5000; i++) {
            branch.sell("m-para", 1 + (i % 3), t.plusSeconds(i * 51L), null);   // 5000 x 51 s = 70.8 hours
        }
        return branch;
    }

    private long unitsSold() {
        long sold = 0;
        for (int i = 0; i < 5000; i++) sold += 1 + (i % 3);
        return sold;
    }

    @Test
    void fiveThousandOfflineSalesSyncWithNoLossOrDuplication() {
        HeadOfficeLedger head = new HeadOfficeLedger();
        BranchNode branch = branchWithFiveThousandOfflineSales();

        SyncResult result = new SyncClient(500).sync(branch, head, Link.alwaysUp());

        assertTrue(result.completed());
        assertEquals(5000L, head.countOperations(OperationType.SALE));
        assertEquals(INITIAL_STOCK - unitsSold(), head.stockOf("B-1", "BR1"));
        assertEquals(branch.onHand("B-1"), head.stockOf("B-1", "BR1"));
        assertEquals(0L, branch.log().pendingCount());
        assertEquals(0L, head.duplicatesIgnored());
    }

    @Test
    void lostAcknowledgementCausesResendButNoDoubleCounting() {
        HeadOfficeLedger head = new HeadOfficeLedger();
        BranchNode branch = branchWithFiveThousandOfflineSales();

        Link loseFirstAck = new Link() {
            private int calls = 0;
            @Override public void afterReceive() {
                if (calls++ == 0) throw new LinkDownException("ack lost");
            }
        };
        SyncResult first = new SyncClient(500).sync(branch, head, loseFirstAck);
        assertEquals(false, first.completed());

        SyncResult second = new SyncClient(500).sync(branch, head, Link.alwaysUp());
        assertTrue(second.completed());

        assertEquals(500L, head.duplicatesIgnored());          // the batch whose ack was lost was sent twice
        assertEquals(5001L, head.operationsReceived());        // 5000 sales + 1 receive, each exactly once
        assertEquals(INITIAL_STOCK - unitsSold(), head.stockOf("B-1", "BR1"));
    }

    @Test
    void interruptedSyncResumesWithoutResendingAcknowledgedOperations() {
        HeadOfficeLedger head = new HeadOfficeLedger();
        BranchNode branch = branchWithFiveThousandOfflineSales();

        Link dropsOnThirdRequest = new Link() {
            private int requests = 0;
            @Override public void beforeSend() {
                if (++requests == 3) throw new LinkDownException("link dropped");
            }
        };
        SyncResult first = new SyncClient(500).sync(branch, head, dropsOnThirdRequest);
        SyncResult second = new SyncClient(500).sync(branch, head, Link.alwaysUp());

        assertEquals(false, first.completed());
        assertEquals(1000, first.operationsSent());
        assertTrue(second.completed());
        assertEquals(5001, first.operationsSent() + second.operationsSent());   // nothing sent twice
        assertEquals(0L, head.duplicatesIgnored());
        assertEquals(INITIAL_STOCK - unitsSold(), head.stockOf("B-1", "BR1"));
    }
}
