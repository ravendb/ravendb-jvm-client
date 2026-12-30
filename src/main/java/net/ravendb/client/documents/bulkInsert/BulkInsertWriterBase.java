package net.ravendb.client.documents.bulkInsert;

import com.github.luben.zstd.Zstd;
import com.github.luben.zstd.ZstdOutputStream;
import net.ravendb.client.documents.BulkInsertOperation;
import net.ravendb.client.documents.operations.backups.CompressionLevel;
import net.ravendb.client.http.HttpCompressionAlgorithm;
import net.ravendb.client.primitives.ExceptionsUtils;
import org.apache.commons.io.output.CloseShieldOutputStream;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.zip.Deflater;
import java.util.zip.GZIPOutputStream;

public abstract class BulkInsertWriterBase implements Closeable {

    private final ExecutorService _executorService;

    protected final int _maxSizeInBuffer = 1024 * 1024;

    private static final int GZIP_BUFFER_SIZE = 8 * 1024;

    private CompletableFuture<Void> _asyncWrite = CompletableFuture.completedFuture(null);

    protected Writer _currentWriteStream;
    private Writer _backgroundWriteStream;

    private ByteArrayOutputStream _memoryBuffer;
    private ByteArrayOutputStream _backgroundMemoryBuffer;

    private boolean _isInitialWrite = true;
    private boolean _isCompressionEnabled;

    private OutputStream _requestBodyStream;

    private volatile Date _lastFlushToStream;

    public final BulkInsertOperation.BulkInsertStreamExposerContent streamExposer;

    protected BulkInsertWriterBase(ExecutorService executorService) {
        _executorService = executorService;
        streamExposer = new BulkInsertOperation.BulkInsertStreamExposerContent();

        _memoryBuffer = new ByteArrayOutputStream();
        _backgroundMemoryBuffer = new ByteArrayOutputStream();

        _currentWriteStream = new OutputStreamWriter(_memoryBuffer, StandardCharsets.UTF_8);
        _backgroundWriteStream = new OutputStreamWriter(_backgroundMemoryBuffer, StandardCharsets.UTF_8);

        _asyncWrite = CompletableFuture.completedFuture(null);
        updateFlushTime();
    }

    /**
     * @return time of the last flush of the request body stream, or of the writer creation if nothing was flushed yet
     */
    public Date getLastFlushToStream() {
        return _lastFlushToStream;
    }

    public void initialize() {
        onCurrentWriteStreamSet(_memoryBuffer);
    }

    public Writer getWriter() {
        return _currentWriteStream;
    }

    public ByteArrayOutputStream getBuffer() {
        return _memoryBuffer;
    }

    public boolean flushIfNeeded() throws IOException, ExecutionException, InterruptedException {
        return flushIfNeeded(false);
    }

    public boolean flushIfNeeded(boolean force) throws IOException, ExecutionException, InterruptedException {
        if (_memoryBuffer.size() > _maxSizeInBuffer || _asyncWrite.isDone() || force) {
            waitForAsyncWrite();

            Writer tmp = _currentWriteStream;
            _currentWriteStream = _backgroundWriteStream;
            _backgroundWriteStream = tmp;

            ByteArrayOutputStream tmpBaos = _memoryBuffer;
            _memoryBuffer = _backgroundMemoryBuffer;
            _backgroundMemoryBuffer = tmpBaos;

            _memoryBuffer.reset();

            onCurrentWriteStreamSet(_memoryBuffer);

            final byte[] buffer = _backgroundMemoryBuffer.toByteArray();
            _asyncWrite = writeToStream(_requestBodyStream, buffer, _isInitialWrite || force);
            _isInitialWrite = false;
            return _isInitialWrite || force;
        }

        return false;
    }

    private void waitForAsyncWrite() throws IOException, InterruptedException, ExecutionException {
        try {
            _asyncWrite.get();
        } catch (ExecutionException e) {
            if (e.getCause() instanceof IOException) {
                throw (IOException) e.getCause();
            }

            if (e.getCause() instanceof RuntimeException) {
                throw (RuntimeException) e.getCause();
            }

            throw e;
        }
    }

    private void updateFlushTime() {
        _lastFlushToStream = new Date();
    }

    protected void onCurrentWriteStreamSet(ByteArrayOutputStream baos) {
        // empty
    }

    private CompletableFuture<Void> writeToStream(OutputStream dst, byte[] buffer, boolean forceFlush) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                dst.write(buffer);

                if (forceFlush) {
                    // send this chunk
                    updateFlushTime();
                    dst.flush();
                }

            } catch (IOException e) {
                throw new CompletionException(e);
            }
            return null;
        }, _executorService);
    }

    public void ensureStream(HttpCompressionAlgorithm compressionAlgorithm, CompressionLevel compressionLevel) throws IOException, InterruptedException, ExecutionException {
        OutputStream stream = streamExposer.outputStream.get();

        if (compressionLevel != null && compressionLevel != CompressionLevel.NO_COMPRESSION) {
            _isCompressionEnabled = true;

            switch (compressionAlgorithm) {
                case Gzip:
                    stream = createGzipStream(CloseShieldOutputStream.wrap(stream), toGzipLevel(compressionLevel));
                    break;
                case Zstd:
                    stream = new ZstdOutputStream(CloseShieldOutputStream.wrap(stream), toZstdLevel(compressionLevel));
                    break;
                default:
                    throw new IllegalArgumentException("Invalid compression algorithm: " + compressionAlgorithm);
            }
        }

        _requestBodyStream = stream;

        _currentWriteStream.write('[');
    }


    private static GZIPOutputStream createGzipStream(OutputStream stream, int level) throws IOException {
        return new GZIPOutputStream(stream, GZIP_BUFFER_SIZE, true) {
            {
                def.setLevel(level);
            }
        };
    }

    private static int toGzipLevel(CompressionLevel compressionLevel) {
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

    private static int toZstdLevel(CompressionLevel compressionLevel) {
        switch (compressionLevel) {
            case OPTIMAL:
                return Zstd.defaultCompressionLevel();
            case FASTEST:
                return 1;
            case SMALLEST_SIZE:
                return Zstd.maxCompressionLevel();
            default:
                throw new IllegalArgumentException("Invalid compression level: " + compressionLevel);
        }
    }

    @Override
    public void close() throws IOException {
        try {
            if (this.streamExposer.isDone()) {
                return;
            }

            try {
                if (_requestBodyStream != null) {
                    _currentWriteStream.write("]");
                    _currentWriteStream.flush();

                    try {
                        waitForAsyncWrite();
                    } catch (InterruptedException | ExecutionException e) {
                        throw ExceptionsUtils.unwrapException(e);
                    }

                    byte[] buffer = _memoryBuffer.toByteArray();
                    _requestBodyStream.write(buffer);
                    _requestBodyStream.flush();

                    if (_isCompressionEnabled) {
                        _requestBodyStream.close();
                    }
                }
            } finally {
                streamExposer.done();
            }
        } finally {
            streamExposer.close();
        }
    }
}
