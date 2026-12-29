package net.ravendb.client.util;

import net.ravendb.client.documents.operations.backups.CompressionLevel;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.io.entity.AbstractHttpEntity;
import org.apache.hc.core5.http.io.entity.ByteArrayEntity;
import org.apache.commons.io.IOUtils;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Random;
import java.util.zip.GZIPInputStream;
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

    @Test
    public void compressionLevelShouldBeApplied() throws Exception {
        byte[] data = sampleData();

        byte[] fastest = compress(data, CompressionLevel.FASTEST);
        byte[] optimal = compress(data, CompressionLevel.OPTIMAL);
        byte[] smallest = compress(data, CompressionLevel.SMALLEST_SIZE);

        assertThat(optimal)
                .isEqualTo(compress(new GzipSyncFlushCompressingEntity(new ByteArrayEntity(data, ContentType.APPLICATION_JSON))));
        assertThat(fastest.length)
                .isGreaterThan(optimal.length);
        assertThat(optimal.length)
                .isGreaterThan(smallest.length);

        for (byte[] compressed : new byte[][] { fastest, optimal, smallest }) {
            try (GZIPInputStream gzip = new GZIPInputStream(new ByteArrayInputStream(compressed))) {
                assertThat(IOUtils.toByteArray(gzip))
                        .isEqualTo(data);
            }
        }
    }

    private static byte[] compress(byte[] data, CompressionLevel level) throws IOException {
        return compress(new GzipSyncFlushCompressingEntity(new ByteArrayEntity(data, ContentType.APPLICATION_JSON), level));
    }

    private static byte[] compress(GzipSyncFlushCompressingEntity entity) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        entity.writeTo(out);
        return out.toByteArray();
    }

    static byte[] sampleData() {
        String[] words = { "users", "orders", "products", "Name", "Price", "Id", "Type", "PUT", "true", "false", "null" };
        Random random = new Random(42);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 20_000; i++) {
            sb.append("{\"").append(words[random.nextInt(words.length)]).append("\":\"")
                    .append(words[random.nextInt(words.length)]).append('/').append(random.nextInt(100_000)).append("\"}");
        }
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }
}
