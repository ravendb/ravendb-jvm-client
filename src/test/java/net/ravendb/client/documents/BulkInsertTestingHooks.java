package net.ravendb.client.documents;

import net.ravendb.client.documents.bulkInsert.BulkInsertOptions;

public class BulkInsertTestingHooks {
    private final BulkInsertOperation.TestingStuff _testing = new BulkInsertOperation.TestingStuff();

    public BulkInsertTestingHooks setOnSendHeartBeatDoBulkStore(Runnable action) {
        _testing.onSendHeartBeatDoBulkStore = action;
        return this;
    }

    public BulkInsertTestingHooks setOnSendHeartBeatAfterFlush(Runnable action) {
        _testing.onSendHeartBeatAfterFlush = action;
        return this;
    }

    public BulkInsertTestingHooks setOverrideHeartbeatCheckInterval(int interval) {
        _testing.overrideHeartbeatCheckInterval = interval;
        return this;
    }

    public BulkInsertOperation bulkInsert(IDocumentStore store, BulkInsertOptions options) {
        return new BulkInsertOperation(store.getDatabase(), (DocumentStore) store, options, _testing);
    }
}
