package com.pharmasync.common.batch;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * First-expiry-first-out. Only sellable batches are considered, so expired, recalled
 * and quarantined batches can never be picked. Ties on expiry date are broken by
 * batch number so the result is deterministic on every node.
 */
public class FefoStrategy implements BatchPickingStrategy {

    @Override
    public List<Allocation> pick(List<Batch> batches, long quantity, LocalDate today) {
        if (quantity <= 0) {
            throw new IllegalArgumentException("quantity must be positive");
        }
        List<Batch> candidates = batches.stream()
                .filter(b -> b.isSellableOn(today))
                .sorted(Comparator.comparing(Batch::getExpiryDate)
                        .thenComparing(Batch::getBatchNumber))
                .toList();

        long available = candidates.stream().mapToLong(Batch::getQuantityOnHand).sum();
        if (available < quantity) {
            throw new InsufficientStockException(quantity, available);
        }

        List<Allocation> plan = new ArrayList<>();
        long remaining = quantity;
        for (Batch batch : candidates) {
            if (remaining == 0) {
                break;
            }
            long take = Math.min(remaining, batch.getQuantityOnHand());
            plan.add(new Allocation(batch.getId(), take));
            remaining -= take;
        }
        return plan;
    }
}
