package com.pharmasync.common.batch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class FefoStrategyTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 20);
    private final FefoStrategy fefo = new FefoStrategy();

    private Batch batch(String id, String number, int expiresInDays, long qty) {
        return new Batch(id, "m1", number, TODAY.plusDays(expiresInDays), qty);
    }

    @Test
    void picksEarliestExpiryFirst() {
        Batch late = batch("late", "B-2", 200, 50);
        Batch early = batch("early", "B-1", 30, 50);
        List<Allocation> plan = fefo.pick(List.of(late, early), 20, TODAY);
        assertEquals(List.of(new Allocation("early", 20)), plan);
    }

    @Test
    void splitsASaleAcrossBatches() {
        Batch early = batch("early", "B-1", 30, 10);
        Batch late = batch("late", "B-2", 200, 50);
        List<Allocation> plan = fefo.pick(List.of(late, early), 25, TODAY);
        assertEquals(List.of(new Allocation("early", 10), new Allocation("late", 15)), plan);
    }

    @Test
    void skipsExpiredRecalledAndQuarantinedBatches() {
        Batch expired = batch("expired", "B-0", -1, 100);
        Batch recalled = batch("recalled", "B-1", 10, 100);
        recalled.recall();
        Batch quarantined = batch("quarantined", "B-2", 20, 100);
        quarantined.quarantine();
        Batch good = batch("good", "B-3", 300, 100);
        List<Allocation> plan = fefo.pick(List.of(expired, recalled, quarantined, good), 5, TODAY);
        assertEquals(List.of(new Allocation("good", 5)), plan);
    }

    @Test
    void failsWhenOnlyUnsellableStockExists() {
        Batch expired = batch("expired", "B-0", -1, 100);
        InsufficientStockException e = assertThrows(InsufficientStockException.class,
                () -> fefo.pick(List.of(expired), 1, TODAY));
        assertEquals(0, e.getAvailable());
    }

    @Test
    void failsWhenNotEnoughSellableStock() {
        Batch a = batch("a", "B-1", 30, 10);
        assertThrows(InsufficientStockException.class,
                () -> fefo.pick(List.of(a), 11, TODAY));
    }

    @Test
    void sameExpiryIsBrokenByBatchNumber() {
        Batch second = batch("second", "B-2", 30, 10);
        Batch first = batch("first", "B-1", 30, 10);
        List<Allocation> plan = fefo.pick(List.of(second, first), 5, TODAY);
        assertEquals(List.of(new Allocation("first", 5)), plan);
    }

    @Test
    void doesNotChangeBatchesWhilePlanning() {
        Batch a = batch("a", "B-1", 30, 10);
        fefo.pick(List.of(a), 5, TODAY);
        assertEquals(10, a.getQuantityOnHand());
    }
}
