package net.ravendb.client.documents.operations.expiration;

import java.util.Objects;

/**
 * The configuration for document expiration feature.
 * Allows setting deletion frequency, maximum items to process, and enabling/disabling expiration.
 */
public class ExpirationConfiguration {
    private boolean disabled;
    private Long deleteFrequencyInSec;
    private Long maxItemsToProcess;

    /**
     * @return The frequency of document deletion operations in seconds.
     * If null, the default frequency is used.
     */
    public Long getDeleteFrequencyInSec() {
        return deleteFrequencyInSec;
    }

    /**
     * @param deleteFrequencyInSec The frequency of document deletion operations in seconds.
     * If null, the default frequency is used.
     */
    public void setDeleteFrequencyInSec(Long deleteFrequencyInSec) {
        this.deleteFrequencyInSec = deleteFrequencyInSec;
    }

    /**
     * @return Indicates whether document expiration is disabled.
     */
    public boolean isDisabled() {
        return disabled;
    }

    /**
     * @param disabled Indicates whether document expiration is disabled.
     */
    public void setDisabled(boolean disabled) {
        this.disabled = disabled;
    }

    /**
     * @return The maximum number of items to process in each expiration operation.
     * If null, it defaults to Integer.MAX_VALUE.
     */
    public Long getMaxItemsToProcess() {
        return maxItemsToProcess;
    }

    /**
     * @param maxItemsToProcess The maximum number of items to process in each expiration operation.
     * If null, it defaults to Integer.MAX_VALUE.
     */
    public void setMaxItemsToProcess(Long maxItemsToProcess) {
        this.maxItemsToProcess = maxItemsToProcess;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        ExpirationConfiguration that = (ExpirationConfiguration) o;
        return disabled == that.disabled
                && Objects.equals(deleteFrequencyInSec, that.deleteFrequencyInSec)
                && Objects.equals(maxItemsToProcess, that.maxItemsToProcess);
    }

    @Override
    public int hashCode() {
        int hashCode = Boolean.hashCode(disabled);
        hashCode = (hashCode * 397) ^ (deleteFrequencyInSec != null ? deleteFrequencyInSec.hashCode() : 0);
        hashCode = (hashCode * 397) ^ (maxItemsToProcess != null ? maxItemsToProcess.hashCode() : 0);
        return hashCode;
    }
}
