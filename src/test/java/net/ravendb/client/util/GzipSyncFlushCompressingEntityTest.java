package net.ravendb.client.util;

import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.io.entity.AbstractHttpEntity;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.Inflater;

import static org.assertj.core.api.Assertions.assertThat;

public class GzipSyncFlushCompressingEntityTest {

    private static final int GZIP_HEADER_SIZE = 10;

    @Test
    public void flushShouldWriteAllDataWrittenSoFar() throws Exception {
        String text = "{\"Id\":\"users/1\",\"Type\":\"PUT\"}";
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[][] afterFlush = new byte[1][];

        AbstractHttpEntity entity = new AbstractHttpEntity(ContentType.APPLICATION_JSON, null, true) {
            @Override
            public void writeTo(OutputStream outStream) throws IOException {
                outStream.write(text.getBytes(StandardCharsets.UTF_8));
                outStream.flush();
                afterFlush[0] = out.toByteArray();
            }

            @Override
            public InputStream getContent() {
                return new ByteArrayInputStream(new byte[0]);
            }

            @Override
            public boolean isStreaming() {
                return true;
            }

            @Override
            public long getContentLength() {
                return -1;
            }

            @Override
            public void close() {
            }
        };

        new GzipSyncFlushCompressingEntity(entity).writeTo(out);

        assertThat(afterFlush[0].length)
                .isGreaterThan(GZIP_HEADER_SIZE);

        Inflater inflater = new Inflater(true);
        inflater.setInput(afterFlush[0], GZIP_HEADER_SIZE, afterFlush[0].length - GZIP_HEADER_SIZE);
        byte[] result = new byte[1024];
        int length = inflater.inflate(result);
        inflater.end();

        assertThat(new String(result, 0, length, StandardCharsets.UTF_8))
                .isEqualTo(text);
    }
}
