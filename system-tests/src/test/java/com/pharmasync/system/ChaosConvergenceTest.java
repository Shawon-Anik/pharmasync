package com.pharmasync.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pharmasync.branch.core.BranchNode;
import com.pharmasync.branch.core.Link;
import com.pharmasync.branch.core.LinkDownException;
import com.pharmasync.branch.core.SaleRejectedException;
import com.pharmasync.branch.core.SyncClient;
import com.pharmasync.common.batch.Batch;
import com.pharmasync.common.sync.Operation;
import com.pharmasync.common.sync.PrescriptionRecord;
import com.pharmasync.head.core.HeadOfficeLedger;
import com.pharmasync.head.core.Reports;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

/**
 * QA2 (logic level): three branches, random disconnects, transfers, a price change and a recall.
 * After a final clean sync every node must agree on stock per batch, and stock must equal
 * receipts minus sales plus returns plus or minus transfers and adjustments.
 */
class ChaosConvergenceTest {

    private static final class FlakyLink implements Link {
        private final Random random;
        private final double probability;
        FlakyLink(Random random, double probability) { this.random = random; this.probability = probability; }
        @Override public void beforeSend() {
            if (random.nextDouble() < probability) throw new LinkDownException("down");
        }
        @Override public void afterReceive() {
            if (random.nextDouble() < probability) throw new LinkDownException("ack lost");
        }
    }

    private static final String[] BATCHES = {"B-P1", "B-P2", "B-A1"};

    @Test
    void allNodesConvergeAfterChaos() {
        Random rnd = new Random(2026);
        HeadOfficeLedger head = new HeadOfficeLedger();
        List<BranchNode> branches = List.of(
                new BranchNode("BR1", Fixtures.catalogue()),
                new BranchNode("BR2", Fixtures.catalogue()),
                new BranchNode("BR3", Fixtures.catalogue()));
        Link flaky = new FlakyLink(rnd, 0.3);
        SyncClient client = new SyncClient(40);
        PrescriptionRecord rx = new PrescriptionRecord("BMDC-A-777", "Test Patient", Fixtures.START);

        Instant t = Fixtures.at(Fixtures.START, 0);
        for (BranchNode b : branches) {
            b.setInitialPrice("m-para", 500);
            b.setInitialPrice("m-amox", 1200);
            b.receiveStock("m-para", "B-P1", "P1", Fixtures.START.plusDays(400), 5000, t);
            b.receiveStock("m-para", "B-P2", "P2", Fixtures.START.plusDays(200), 3000, t);
            b.receiveStock("m-amox", "B-A1", "A1", Fixtures.START.plusDays(300), 2000, t);
        }

        Instant recallTime = null;
        int recallViolations = 0;
        int rejected = 0;

        for (int step = 0; step < 3000; step++) {
            t = t.plusSeconds(60 + rnd.nextInt(120));
            BranchNode b = branches.get(rnd.nextInt(branches.size()));
            int action = rnd.nextInt(100);
            try {
                if (action < 55) {
                    boolean recalledKnown = b.batch("B-P2").getState().name().equals("RECALLED");
                    List<Operation> ops = b.sell("m-para", 1 + rnd.nextInt(4), t, null);
                    if (recalledKnown && ops.stream().anyMatch(o -> o.batchId().equals("B-P2"))) recallViolations++;
                } else if (action < 62) {
                    b.sell("m-amox", 1 + rnd.nextInt(2), t, rx);
                } else if (action < 68) {
                    b.returnItem(BATCHES[rnd.nextInt(2)], 1, t);
                } else if (action < 74) {
                    BranchNode other = branches.get((branches.indexOf(b) + 1) % branches.size());
                    long qty = 1 + rnd.nextInt(20);
                    if (b.onHand("B-P1") >= qty) {
                        Batch src = b.batch("B-P1");
                        b.transferOut("B-P1", qty, other.branchId(), t);
                        other.transferIn("m-para", "B-P1", src.getBatchNumber(), src.getExpiryDate(), qty, b.branchId(), t);
                    }
                } else if (action < 80) {
                    String id = BATCHES[rnd.nextInt(BATCHES.length)];
                    b.countStock(id, Math.max(0, b.onHand(id) + rnd.nextInt(5) - 2), t);
                } else if (action < 90) {
                    client.sync(b, head, flaky);
                } else if (action < 93) {
                    head.publishPrice("m-para", 500 + rnd.nextInt(100), t);
                } else if (action == 93 && recallTime == null && step > 1500) {
                    recallTime = t;
                    head.publishRecall("B-P2", t);
                }
            } catch (SaleRejectedException e) {
                rejected++;
            }
        }

        // Final clean syncs (two rounds so every branch also pulls the last central updates).
        for (int round = 0; round < 2; round++) {
            for (BranchNode b : branches) {
                assertTrue(client.sync(b, head, Link.alwaysUp()).completed());
            }
        }

        long totalOps = 0;
        for (BranchNode b : branches) {
            assertEquals(0L, b.log().pendingCount());
            totalOps += b.log().all().size();
            assertEquals(b.log().all().size(), head.contiguousSequence(b.branchId()));
            for (String batchId : BATCHES) {
                long fromOperations = b.log().all().stream()
                        .filter(o -> o.batchId().equals(batchId))
                        .mapToLong(Operation::stockDelta).sum();
                assertEquals(fromOperations, b.onHand(batchId));              // stock = sum of operations
                assertEquals(b.onHand(batchId), head.stockOf(batchId, b.branchId()));   // head agrees with branch
                assertTrue(b.onHand(batchId) >= 0);
            }
        }
        assertEquals(totalOps, head.operationsReceived());                    // nothing lost, nothing counted twice
        assertEquals(0L, head.transferDifference("B-P1"));                    // every transfer completed
        assertTrue(head.countTasks().isEmpty());
        assertTrue(head.expiredSaleFlags().isEmpty());                        // QA4
        assertEquals(0, recallViolations);                                    // QA4
        assertTrue(head.duplicatesIgnored() > 0);                             // the retries really happened
        assertTrue(recallTime != null);
        for (BranchNode b : branches) {
            assertEquals("RECALLED", b.batch("B-P2").getState().name());      // recall reached every branch
        }
        for (Reports.RecallSaleFlag flag : head.recallSaleFlags()) {
            assertTrue(!flag.occurredAt().isBefore(recallTime));              // only sales after the recall are flagged
        }
        assertTrue(rejected >= 0);
    }
}
