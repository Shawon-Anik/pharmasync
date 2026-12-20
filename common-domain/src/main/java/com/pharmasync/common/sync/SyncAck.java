package com.pharmasync.common.sync;

/**
 * Head office's answer. contiguousSequence is the highest sequence number such that every
 * operation from 1 up to it has been received; the branch may forget everything up to it.
 */
public record SyncAck(String branchId, long contiguousSequence, int accepted, int duplicates) { }
