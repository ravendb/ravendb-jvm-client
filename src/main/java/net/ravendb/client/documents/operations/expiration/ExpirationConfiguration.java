package net.ravendb.client.documents.operations.expiration;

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
}
