package net.ravendb.client.util;

import net.ravendb.client.primitives.ExceptionsUtils;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.function.Supplier;
import org.apache.hc.core5.http.Header;
import org.apache.hc.core5.http.HttpEntity;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UnsupportedEncodingException;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

public class StreamExposerContent implements HttpEntity {
    public final CompletableFuture<OutputStream> outputStream;
    protected final CompletableFuture<Void> _done;
    private volatile String _contentEncoding;

    public StreamExposerContent() {
        outputStream = new CompletableFuture<>();
        _done = new CompletableFuture<>();
    }

    @Override
    public InputStream getContent() throws IOException, UnsupportedOperationException {
        throw new UnsupportedEncodingException();
    }

    @Override
    public boolean isRepeatable() {
        return false;
    }

    @SuppressWarnings("SameReturnValue")
    @Override
    public boolean isStreaming() {
        return false;
    }


    public boolean isDone() {
        return _done.isDone();
    }

    @Override
    public String getContentType() {
        return ContentType.APPLICATION_JSON.toString();
    }

    @Override
    public String getContentEncoding() {
        return _contentEncoding;
    }

    /**
     * @param contentEncoding value of the Content-Encoding header of the request, null for none
     */
    public void setContentEncoding(String contentEncoding) {
        _contentEncoding = contentEncoding;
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
    public Set<String> getTrailerNames() {
        return Collections.emptySet();
    }

    @Override
    public Supplier<List<? extends Header>> getTrailers() {
        return null;
    }

    @Override
    public void writeTo(OutputStream outputStream) throws IOException {
        outputStream.flush();

        this.outputStream.complete(outputStream);
        try {
            _done.get();
        } catch (Exception e) {
            throw ExceptionsUtils.unwrapException(e);
        }
    }

    @Override
    public void close() throws IOException {
        // no-op
    }

    protected Throwable getException() {
        try {
            _done.getNow(null);
            return null;
        } catch (CompletionException e) {
            return e.getCause();
        } catch (CancellationException e) {
            return e;
        }
    }

    public boolean complete() {
        return _done.complete(null);
    }

    public void errorOnProcessingRequest(Exception exception) {
        _done.completeExceptionally(exception);
    }

    public void errorOnRequestStart(Exception exception) {
        outputStream.completeExceptionally(exception);
    }
}
