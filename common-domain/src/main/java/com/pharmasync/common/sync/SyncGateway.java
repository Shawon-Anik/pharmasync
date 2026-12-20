package com.pharmasync.common.sync;

import java.util.List;

/** The contract between a branch and head office. Head office implements it. */
public interface SyncGateway {

    SyncAck receive(SyncBatch batch);

    List<CentralUpdate> updatesSince(long version);
}
