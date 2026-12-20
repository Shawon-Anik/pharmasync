package com.pharmasync.branch.core;

public record SyncResult(int batchesSent, int operationsSent, boolean completed) { }
