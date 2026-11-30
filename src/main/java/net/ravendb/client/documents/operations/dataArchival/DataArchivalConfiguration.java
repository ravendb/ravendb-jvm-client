package net.ravendb.client.documents.operations.dataArchival;

import java.util.Objects;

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

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        DataArchivalConfiguration that = (DataArchivalConfiguration) o;
        return disabled == that.disabled
                && Objects.equals(archiveFrequencyInSec, that.archiveFrequencyInSec)
                && Objects.equals(maxItemsToProcess, that.maxItemsToProcess);
    }

    @Override
    public int hashCode() {
        int hashCode = Boolean.hashCode(disabled);
        hashCode = (hashCode * 397) ^ (archiveFrequencyInSec != null ? archiveFrequencyInSec.hashCode() : 0);
        hashCode = (hashCode * 397) ^ (maxItemsToProcess != null ? maxItemsToProcess.hashCode() : 0);
        return hashCode;
    }
}
