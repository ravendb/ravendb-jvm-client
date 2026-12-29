package net.ravendb.client.documents.bulkInsert;

public class BulkInsertOptions {
    private boolean useCompression;
    private boolean skipOverwriteIfUnchanged;
    private TestingStuff forTestingPurposes;

    public boolean isUseCompression() {
        return useCompression;
    }

    public void setUseCompression(boolean useCompression) {
        this.useCompression = useCompression;
    }

    /**
     * Determines whether we should skip overwriting a document when it is updated by exactly the same document (by comparing the content and the metadata)
     * @return skip
     */
    public boolean isSkipOverwriteIfUnchanged() {
        return skipOverwriteIfUnchanged;
    }

    /**
     * Determines whether we should skip overwriting a document when it is updated by exactly the same document (by comparing the content and the metadata)
     * @param skipOverwriteIfUnchanged skip
     */
    public void setSkipOverwriteIfUnchanged(boolean skipOverwriteIfUnchanged) {
        this.skipOverwriteIfUnchanged = skipOverwriteIfUnchanged;
    }

    /**
     * Testing hooks of the bulk insert operation. For internal testing purposes only.
     * @return testing hooks or null if they were never requested
     */
    public TestingStuff getForTestingPurposes() {
        return forTestingPurposes;
    }

    /**
     * Returns the testing hooks of the bulk insert operation, creating them if needed. For internal testing purposes only.
     * @return testing hooks
     */
    public TestingStuff forTestingPurposesOnly() {
        if (forTestingPurposes != null) {
            return forTestingPurposes;
        }

        return forTestingPurposes = new TestingStuff();
    }

    /**
     * Testing hooks of the bulk insert operation. For internal testing purposes only.
     */
    public static class TestingStuff {
        private Runnable onSendHeartBeatDoBulkStore;
        private Runnable onSendHeartBeatAfterFlush;
        private int overrideHeartbeatCheckInterval;

        /**
         * @return action invoked when a heartbeat is about to be written to the stream
         */
        public Runnable getOnSendHeartBeatDoBulkStore() {
            return onSendHeartBeatDoBulkStore;
        }

        /**
         * @param onSendHeartBeatDoBulkStore action invoked when a heartbeat is about to be written to the stream
         */
        public void setOnSendHeartBeatDoBulkStore(Runnable onSendHeartBeatDoBulkStore) {
            this.onSendHeartBeatDoBulkStore = onSendHeartBeatDoBulkStore;
        }

        /**
         * @return action invoked after a heartbeat was flushed to the stream
         */
        public Runnable getOnSendHeartBeatAfterFlush() {
            return onSendHeartBeatAfterFlush;
        }

        /**
         * @param onSendHeartBeatAfterFlush action invoked after a heartbeat was flushed to the stream
         */
        public void setOnSendHeartBeatAfterFlush(Runnable onSendHeartBeatAfterFlush) {
            this.onSendHeartBeatAfterFlush = onSendHeartBeatAfterFlush;
        }

        /**
         * @return server stream read timeout in milliseconds to adjust the heartbeat check interval to (a quarter of it), 0 to use the default interval
         */
        public int getOverrideHeartbeatCheckInterval() {
            return overrideHeartbeatCheckInterval;
        }

        /**
         * @param overrideHeartbeatCheckInterval server stream read timeout in milliseconds to adjust the heartbeat check interval to (a quarter of it), 0 to use the default interval
         */
        public void setOverrideHeartbeatCheckInterval(int overrideHeartbeatCheckInterval) {
            this.overrideHeartbeatCheckInterval = overrideHeartbeatCheckInterval;
        }
    }
}
