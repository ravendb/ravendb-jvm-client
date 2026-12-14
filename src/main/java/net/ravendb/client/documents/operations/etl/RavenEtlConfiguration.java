package net.ravendb.client.documents.operations.etl;

public class RavenEtlConfiguration extends EtlConfiguration<RavenConnectionString> {

    private Integer loadRequestTimeoutInSec;

    private boolean skipOverwriteIfUnchanged;

    public Integer getLoadRequestTimeoutInSec() {
        return loadRequestTimeoutInSec;
    }

    public void setLoadRequestTimeoutInSec(Integer loadRequestTimeoutInSec) {
        this.loadRequestTimeoutInSec = loadRequestTimeoutInSec;
    }

    /**
     * When enabled, the destination keeps a document as-is if the transformed result equals what it already stores,
     * so its etag doesn't change and nothing downstream (indexes, subscriptions, revisions, replication, ETL) is triggered.
     * <p>
     * Applies only when the script loads into the same collection as the source document (or there is no script).
     * Loads into a different collection, and scripts calling addAttachment, addCounter or addTimeSeries,
     * delete the destination document before putting it, so those documents are always rewritten.
     * Changes to {@code @collection}, {@code @expires}, {@code @refresh}, {@code @archive-at} and {@code @archived} metadata
     * are still written; changes to other {@code @}-prefixed metadata alone are not.
     * @return true if unchanged documents are not overwritten on the destination
     */
    public boolean isSkipOverwriteIfUnchanged() {
        return skipOverwriteIfUnchanged;
    }

    /**
     * When enabled, the destination keeps a document as-is if the transformed result equals what it already stores,
     * so its etag doesn't change and nothing downstream (indexes, subscriptions, revisions, replication, ETL) is triggered.
     * <p>
     * Applies only when the script loads into the same collection as the source document (or there is no script).
     * Loads into a different collection, and scripts calling addAttachment, addCounter or addTimeSeries,
     * delete the destination document before putting it, so those documents are always rewritten.
     * Changes to {@code @collection}, {@code @expires}, {@code @refresh}, {@code @archive-at} and {@code @archived} metadata
     * are still written; changes to other {@code @}-prefixed metadata alone are not.
     * @param skipOverwriteIfUnchanged true to skip overwriting unchanged documents on the destination
     */
    public void setSkipOverwriteIfUnchanged(boolean skipOverwriteIfUnchanged) {
        this.skipOverwriteIfUnchanged = skipOverwriteIfUnchanged;
    }

    @Override
    public EtlType getEtlType() { return EtlType.RAVEN; }
}
