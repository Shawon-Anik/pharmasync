package com.pharmasync.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.pharmasync.branch.core.BranchNode;
import com.pharmasync.branch.core.Link;
import com.pharmasync.branch.core.SyncClient;
import com.pharmasync.common.sync.CentralUpdate;
import com.pharmasync.common.sync.CentralUpdateDto;
import com.pharmasync.common.sync.Operation;
import com.pharmasync.common.sync.SyncBatch;
import com.pharmasync.head.core.HeadOfficeLedger;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

/** What the stores rely on: a branch and head office can be rebuilt from saved operations. */
class RestoreAndReplayTest {

    private static final LocalDate DAY = LocalDate.of(2026, 12, 20);

    @Test
    void centralUpdateSurvivesTheFlatJsonForm() {
        CentralUpdate recall = new CentralUpdate.RecallUpdate(3, "B-1", Fixtures.at(DAY, 10));
        CentralUpdate price = new CentralUpdate.PriceUpdate(4, "m-para", 650, Fixtures.at(DAY, 11));
        assertEquals(recall, CentralUpdateDto.from(recall).toUpdate());
        assertEquals(price, CentralUpdateDto.from(price).toUpdate());
        assertThrows(IllegalArgumentException.class,
                () -> new CentralUpdateDto(1, "OTHER", null, null, 0, Instant.now()).toUpdate());
    }

    @Test
    void branchRestoredFromStoredOperationsMatchesTheOriginal() {
        HeadOfficeLedger head = new HeadOfficeLedger();
        BranchNode original = new BranchNode("BR1", Fixtures.catalogue());
        original.setInitialPrice("m-para", 500);
        original.receiveStock("m-para", "B-1", "LOT-1", DAY.plusDays(100), 200, Fixtures.at(DAY, 8));
        original.receiveStock("m-para", "B-2", "LOT-2", DAY.plusDays(300), 100, Fixtures.at(DAY, 8));
        original.sell("m-para", 30, Fixtures.at(DAY, 9), null);
        head.publishPrice("m-para", 600, Fixtures.at(DAY, 9));
        head.publishRecall("B-2", Fixtures.at(DAY, 10));
        new SyncClient(2).sync(original, head, Link.alwaysUp());
        original.sell("m-para", 5, Fixtures.at(DAY, 11), null);          // not synced yet
        original.countStock("B-1", 160, Fixtures.at(DAY, 12));           // not synced yet

        BranchNode restored = new BranchNode("BR1", Fixtures.catalogue());
        restored.setInitialPrice("m-para", 500);
        restored.restore(original.log().all(), head.updatesSince(0), original.log().acknowledgedSequence());

        assertEquals(original.onHand("B-1"), restored.onHand("B-1"));
        assertEquals(original.onHand("B-2"), restored.onHand("B-2"));
        assertEquals(original.log().pendingCount(), restored.log().pendingCount());
        assertEquals(600L, restored.priceOf("m-para"));
        assertEquals("RECALLED", restored.batch("B-2").getState().name());
        assertEquals(original.updateCursor(), restored.updateCursor());

        // The restored node carries on numbering where the original stopped.
        List<Operation> next = restored.sell("m-para", 1, Fixtures.at(DAY, 13), null);
        assertEquals(original.log().all().size() + 1L, next.get(0).sequence());

        // And what it still has to send reaches head office exactly once.
        new SyncClient(10).sync(restored, head, Link.alwaysUp());
        assertEquals(restored.onHand("B-1"), head.stockOf("B-1", "BR1"));
        assertEquals(0L, head.duplicatesIgnored());
    }

    @Test
    void restoreRefusesANodeThatAlreadyHasOperations() {
        BranchNode node = new BranchNode("BR1", Fixtures.catalogue());
        node.setInitialPrice("m-para", 500);
        node.receiveStock("m-para", "B-1", "LOT-1", DAY.plusDays(100), 10, Fixtures.at(DAY, 8));
        assertThrows(IllegalStateException.class, () -> node.restore(List.of(), List.of(), 0));
    }

    @Test
    void headOfficeRebuiltFromStoredUpdatesAndOperationsGivesTheSameReports() {
        HeadOfficeLedger first = new HeadOfficeLedger();
        BranchNode branch = new BranchNode("BR1", Fixtures.catalogue());
        branch.setInitialPrice("m-para", 500);
        branch.receiveStock("m-para", "B-1", "LOT-1", DAY.plusDays(100), 100, Fixtures.at(DAY, 8));
        first.publishPrice("m-para", 600, Fixtures.at(DAY, 9));
        first.publishRecall("B-1", Fixtures.at(DAY, 10));
        branch.sell("m-para", 4, Fixtures.at(DAY, 11), null);            // after recall, at old price
        new SyncClient(50).sync(branch, first, Link.alwaysUp());

        // Restart: replay the stored updates first, then the stored operations.
        HeadOfficeLedger second = new HeadOfficeLedger();
        for (CentralUpdate u : first.updatesSince(0)) {
            switch (u) {
                case CentralUpdate.RecallUpdate r -> second.publishRecall(r.batchId(), r.recalledAt());
                case CentralUpdate.PriceUpdate p -> second.publishPrice(p.medicineId(), p.priceMinor(), p.effectiveAt());
            }
        }
        second.receive(new SyncBatch("BR1", branch.log().all()));

        assertEquals(first.stockOf("B-1", "BR1"), second.stockOf("B-1", "BR1"));
        assertEquals(first.recallSaleFlags().size(), second.recallSaleFlags().size());
        assertEquals(first.priceDifferences().size(), second.priceDifferences().size());
        assertEquals(first.updatesSince(0), second.updatesSince(0));
        assertTrue(second.isRecalled("B-1"));
        assertEquals("LOT-1", second.batchInfo("B-1").orElseThrow().batchNumber());
    }
}
