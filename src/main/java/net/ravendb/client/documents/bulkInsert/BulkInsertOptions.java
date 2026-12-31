package net.ravendb.client.documents.bulkInsert;

import net.ravendb.client.documents.operations.backups.CompressionLevel;

public class BulkInsertOptions {
    private CompressionLevel compressionLevel = CompressionLevel.NO_COMPRESSION;
    private boolean skipOverwriteIfUnchanged;

    /**
     * @return compression level of the bulk insert request, NO_COMPRESSION by default
     */
    public CompressionLevel getCompressionLevel() {
        return compressionLevel;
    }

    /**
     * @param compressionLevel compression level of the bulk insert request, NO_COMPRESSION disables compression
     */
    public void setCompressionLevel(CompressionLevel compressionLevel) {
        this.compressionLevel = compressionLevel;
    }

    /**
     * @return true if the compression level is other than NO_COMPRESSION
     * @deprecated use {@link #getCompressionLevel()} instead
     */
    @Deprecated
    public boolean isUseCompression() {
        return compressionLevel != null && compressionLevel != CompressionLevel.NO_COMPRESSION;
    }

    /**
     * @param useCompression true sets the compression level to OPTIMAL, false to NO_COMPRESSION
     * @deprecated use {@link #setCompressionLevel(CompressionLevel)} instead
     */
    @Deprecated
    public void setUseCompression(boolean useCompression) {
        this.compressionLevel = useCompression ? CompressionLevel.OPTIMAL : CompressionLevel.NO_COMPRESSION;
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
}
