package com.pharmasync.common.batch;

import java.time.LocalDate;
import java.util.List;

/**
 * Strategy pattern (FR2): decides which batches a sale is taken from.
 * Implementations must not change the batches; they only return a plan.
 */
public interface BatchPickingStrategy {

    List<Allocation> pick(List<Batch> batches, long quantity, LocalDate today);
}
