package net.ravendb.client.documents.operations.dataArchival;

/**
 * The configuration for data archival in RavenDB.
 * Allows setting archive frequency, maximum items to process, and enabling/disabling the feature.
 */
public class DataArchivalConfiguration {
    private boolean disabled;
    private Long archiveFrequencyInSec;
    private Long maxItemsToProcess;

    /**
     * @return Indicates whether data archival is disabled.
     */
    public boolean isDisabled() {
        return disabled;
    }

    /**
     * @param disabled Indicates whether data archival is disabled.
     */
    public void setDisabled(boolean disabled) {
        this.disabled = disabled;
    }

    /**
     * @return The frequency of archival operations in seconds.
     * If null, the default frequency is used.
     */
    public Long getArchiveFrequencyInSec() {
        return archiveFrequencyInSec;
    }

    /**
     * @param archiveFrequencyInSec The frequency of archival operations in seconds.
     * If null, the default frequency is used.
     */
    public void setArchiveFrequencyInSec(Long archiveFrequencyInSec) {
        this.archiveFrequencyInSec = archiveFrequencyInSec;
    }

    /**
     * @return The maximum number of items to process in each archival operation.
     * If null, it defaults to Integer.MAX_VALUE.
     */
    public Long getMaxItemsToProcess() {
        return maxItemsToProcess;
    }

    /**
     * @param maxItemsToProcess The maximum number of items to process in each archival operation.
     * If null, it defaults to Integer.MAX_VALUE.
     */
    public void setMaxItemsToProcess(Long maxItemsToProcess) {
        this.maxItemsToProcess = maxItemsToProcess;
    }
}
