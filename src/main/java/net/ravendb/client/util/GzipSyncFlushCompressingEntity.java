package net.ravendb.client.util;

import net.ravendb.client.documents.operations.backups.CompressionLevel;
import org.apache.hc.core5.http.HttpEntity;
import org.apache.hc.core5.http.io.entity.HttpEntityWrapper;
import org.apache.hc.core5.util.Args;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.zip.Deflater;
import java.util.zip.GZIPOutputStream;

/**
 * Gzip compressing entity whose flush pushes all data written so far to the underlying stream.
 */
public class GzipSyncFlushCompressingEntity extends HttpEntityWrapper {

    private static final String GZIP_CODEC = "gzip";

    private final int _level;

    public GzipSyncFlushCompressingEntity(final HttpEntity entity) {
        this(entity, CompressionLevel.OPTIMAL);
    }

    public GzipSyncFlushCompressingEntity(final HttpEntity entity, final CompressionLevel compressionLevel) {
        super(entity);
        _level = toDeflaterLevel(compressionLevel);
    }

    private static int toDeflaterLevel(CompressionLevel compressionLevel) {
        switch (compressionLevel) {
            case OPTIMAL:
                return Deflater.DEFAULT_COMPRESSION;
            case FASTEST:
                return Deflater.BEST_SPEED;
            case SMALLEST_SIZE:
                return Deflater.BEST_COMPRESSION;
            default:
                throw new IllegalArgumentException("Invalid compression level: " + compressionLevel);
        }
    }

    @Override
    public String getContentEncoding() {
        return GZIP_CODEC;
    }

    @Override
    public long getContentLength() {
        return -1;
    }

    @Override
    public boolean isChunked() {
        return true;
    }

    @Override
    public InputStream getContent() throws IOException {
        throw new UnsupportedOperationException();
    }

    @Override
    public void writeTo(final OutputStream outStream) throws IOException {
        Args.notNull(outStream, "Output stream");
        final GZIPOutputStream gzip = new GZIPOutputStream(outStream, true) {
            {
                def.setLevel(_level);
            }
        };
        super.writeTo(gzip);

        gzip.close();
    }
}
