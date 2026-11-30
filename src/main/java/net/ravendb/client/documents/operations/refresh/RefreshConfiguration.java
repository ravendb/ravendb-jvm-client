package net.ravendb.client.documents.operations.refresh;

import java.util.Objects;

/**
 * The configuration settings for the refresh feature.
 * Refresh settings control the automatic update behavior of documents at specified intervals.
 */
public class RefreshConfiguration {

    private boolean disabled;
    private Long refreshFrequencyInSec;
    private Long maxItemsToProcess;

    /**
     * @return A value indicating whether the refresh feature is disabled.
     * When true, the refresh operation will not process any documents.
     */
    public boolean isDisabled() {
        return disabled;
    }

    /**
     * @param disabled A value indicating whether the refresh feature is disabled.
     * When true, the refresh operation will not process any documents.
     */
    public void setDisabled(boolean disabled) {
        this.disabled = disabled;
    }

    /**
     * @return The frequency, in seconds, at which documents are refreshed.
     * If null, the default system refresh interval will be used.
     */
    public Long getRefreshFrequencyInSec() {
        return refreshFrequencyInSec;
    }

    /**
     * @param refreshFrequencyInSec The frequency, in seconds, at which documents are refreshed.
     * If null, the default system refresh interval will be used.
     */
    public void setRefreshFrequencyInSec(Long refreshFrequencyInSec) {
        this.refreshFrequencyInSec = refreshFrequencyInSec;
    }

    /**
     * @return The maximum number of documents to process in a single refresh cycle.
     * If null, the system default maximum will be used.
     */
    public Long getMaxItemsToProcess() {
        return maxItemsToProcess;
    }

    /**
     * @param maxItemsToProcess The maximum number of documents to process in a single refresh cycle.
     * If null, the system default maximum will be used.
     */
    public void setMaxItemsToProcess(Long maxItemsToProcess) {
        this.maxItemsToProcess = maxItemsToProcess;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        RefreshConfiguration that = (RefreshConfiguration) o;
        return disabled == that.disabled
                && Objects.equals(refreshFrequencyInSec, that.refreshFrequencyInSec)
                && Objects.equals(maxItemsToProcess, that.maxItemsToProcess);
    }

    @Override
    public int hashCode() {
        int hashCode = Boolean.hashCode(disabled);
        hashCode = (hashCode * 397) ^ (refreshFrequencyInSec != null ? refreshFrequencyInSec.hashCode() : 0);
        hashCode = (hashCode * 397) ^ (maxItemsToProcess != null ? maxItemsToProcess.hashCode() : 0);
        return hashCode;
    }
}
