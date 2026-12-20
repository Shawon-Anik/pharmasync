package com.pharmasync.common.batch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class BatchStateTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 20);

    private Batch batch(LocalDate expiry) {
        return new Batch("b1", "m1", "B-001", expiry, 100);
    }

    @Test
    void newBatchIsActiveAndSellable() {
        Batch b = batch(TODAY.plusDays(30));
        assertEquals("ACTIVE", b.getState().name());
        assertTrue(b.isSellableOn(TODAY));
    }

    @Test
    void batchIsSellableOnItsLastDayButNotAfter() {
        Batch b = batch(TODAY);
        assertTrue(b.isSellableOn(TODAY));
        assertFalse(b.isSellableOn(TODAY.plusDays(1)));
    }

    @Test
    void expiredBatchIsNotSellableEvenIfStateWasNotUpdated() {
        Batch b = batch(TODAY.minusDays(1));
        assertEquals("ACTIVE", b.getState().name());
        assertFalse(b.isSellableOn(TODAY));
    }

    @Test
    void applyExpiryMovesToExpiredState() {
        Batch b = batch(TODAY.minusDays(1));
        b.applyExpiry(TODAY);
        assertEquals("EXPIRED", b.getState().name());
    }

    @Test
    void recalledBatchIsNeverSellable() {
        Batch b = batch(TODAY.plusDays(30));
        b.recall();
        assertEquals("RECALLED", b.getState().name());
        assertFalse(b.isSellableOn(TODAY));
        assertThrows(IllegalStateException.class, b::release);
    }

    @Test
    void recalledStaysRecalledWhenItExpires() {
        Batch b = batch(TODAY.minusDays(1));
        b.recall();
        b.applyExpiry(TODAY);
        assertEquals("RECALLED", b.getState().name());
    }

    @Test
    void quarantineCanBeReleased() {
        Batch b = batch(TODAY.plusDays(30));
        b.quarantine();
        assertFalse(b.isSellableOn(TODAY));
        b.release();
        assertTrue(b.isSellableOn(TODAY));
    }

    @Test
    void expiresWithinReportsNearExpiryOnly() {
        assertTrue(batch(TODAY.plusDays(90)).expiresWithin(TODAY, 90));
        assertFalse(batch(TODAY.plusDays(91)).expiresWithin(TODAY, 90));
        assertFalse(batch(TODAY.minusDays(1)).expiresWithin(TODAY, 90));
    }

    @Test
    void deductCannotGoBelowZero() {
        Batch b = batch(TODAY.plusDays(30));
        b.deduct(100);
        assertEquals(0, b.getQuantityOnHand());
        assertThrows(IllegalArgumentException.class, () -> b.deduct(1));
    }
}
