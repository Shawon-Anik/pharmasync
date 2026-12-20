package com.pharmasync.common.batch;

/** How many units are taken from one batch for a sale. */
public record Allocation(String batchId, long quantity) { }
