package net.ravendb.client.documents.bulkInsert;

import com.github.luben.zstd.ZstdInputStream;
import net.ravendb.client.documents.operations.backups.CompressionLevel;
import net.ravendb.client.http.HttpCompressionAlgorithm;
import org.apache.commons.io.IOUtils;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.GZIPInputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class BulkInsertWriterTest {

    private static ExecutorService executorService;

    @BeforeAll
    public static void init() {
        executorService = Executors.newCachedThreadPool();
    }

    @AfterAll
    public static void shutdown() {
        executorService.shutdownNow();
    }

    @ParameterizedTest
    @EnumSource(HttpCompressionAlgorithm.class)
    public void forcedFlushShouldSendAllDataWrittenSoFar(HttpCompressionAlgorithm algorithm) throws Exception {
        String text = "{\"Id\":\"users/1\",\"Type\":\"PUT\"}";
        RequestStream request = new RequestStream();
        BulkInsertWriter writer = createWriter(request, algorithm, CompressionLevel.OPTIMAL);

        writer.write(text);
        writer.flushIfNeeded(true);
        writer.flushIfNeeded(true);

        byte[] expected = ("[" + text).getBytes(StandardCharsets.UTF_8);
        try (InputStream sent = decompress(algorithm, request.toByteArray())) {
            assertThat(IOUtils.readFully(sent, expected.length))
                    .isEqualTo(expected);
        }

        writer.close();

        assertThat(request.closed)
                .isFalse();
        try (InputStream sent = decompress(algorithm, request.toByteArray())) {
            assertThat(new String(IOUtils.toByteArray(sent), StandardCharsets.UTF_8))
                    .isEqualTo("[" + text + "]");
        }
    }

    @ParameterizedTest
    @EnumSource(HttpCompressionAlgorithm.class)
    public void compressionLevelShouldBeApplied(HttpCompressionAlgorithm algorithm) throws Exception {
        String data = sampleData();

        byte[] fastest = send(algorithm, CompressionLevel.FASTEST, data);
        byte[] optimal = send(algorithm, CompressionLevel.OPTIMAL, data);
        byte[] smallest = send(algorithm, CompressionLevel.SMALLEST_SIZE, data);

        assertThat(fastest.length)
                .isGreaterThan(optimal.length);
        assertThat(optimal.length)
                .isGreaterThan(smallest.length);

        for (byte[] compressed : new byte[][] { fastest, optimal, smallest }) {
            try (InputStream sent = decompress(algorithm, compressed)) {
                assertThat(new String(IOUtils.toByteArray(sent), StandardCharsets.UTF_8))
                        .isEqualTo("[" + data + "]");
            }
        }
    }

    @Test
    public void noCompressionShouldSendPlainJson() throws Exception {
        String text = "{\"Id\":\"users/1\",\"Type\":\"PUT\"}";

        assertThat(new String(send(HttpCompressionAlgorithm.Gzip, CompressionLevel.NO_COMPRESSION, text), StandardCharsets.UTF_8))
                .isEqualTo("[" + text + "]");
    }

    @Test
    public void requestStreamErrorShouldBeThrownAsIs() throws Exception {
        IOException error = new IOException("request stream failed");
        OutputStream request = new OutputStream() {
            @Override
            public void write(int b) throws IOException {
                throw error;
            }

            @Override
            public void write(byte[] b, int off, int len) throws IOException {
                throw error;
            }
        };

        BulkInsertWriter writer = new BulkInsertWriter(executorService);
        writer.initialize();
        writer.streamExposer.outputStream.complete(request);
        writer.ensureStream(HttpCompressionAlgorithm.Gzip, CompressionLevel.NO_COMPRESSION);

        writer.write("{}");
        writer.flushIfNeeded(true);

        assertThatThrownBy(() -> writer.flushIfNeeded(true))
                .isSameAs(error);
        assertThatThrownBy(writer::close)
                .isSameAs(error);
    }

    private static BulkInsertWriter createWriter(RequestStream request, HttpCompressionAlgorithm algorithm, CompressionLevel level) throws Exception {
        BulkInsertWriter writer = new BulkInsertWriter(executorService);
        writer.initialize();
        writer.streamExposer.outputStream.complete(request);
        writer.ensureStream(algorithm, level);
        return writer;
    }

    private static byte[] send(HttpCompressionAlgorithm algorithm, CompressionLevel level, String data) throws Exception {
        RequestStream request = new RequestStream();
        BulkInsertWriter writer = createWriter(request, algorithm, level);
        writer.write(data);
        writer.close();

        assertThat(request.closed)
                .isFalse();
        return request.toByteArray();
    }

    private static InputStream decompress(HttpCompressionAlgorithm algorithm, byte[] data) throws IOException {
        switch (algorithm) {
            case Gzip:
                return new GZIPInputStream(new ByteArrayInputStream(data));
            case Zstd:
                return new ZstdInputStream(new ByteArrayInputStream(data));
            default:
                throw new IllegalArgumentException("Invalid compression algorithm: " + algorithm);
        }
    }

    private static String sampleData() {
        String[] words = { "users", "orders", "products", "Name", "Price", "Id", "Type", "PUT", "true", "false", "null" };
        Random random = new Random(42);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 20_000; i++) {
            sb.append("{\"").append(words[random.nextInt(words.length)]).append("\":\"")
                    .append(words[random.nextInt(words.length)]).append('/').append(random.nextInt(100_000)).append("\"}");
        }
        return sb.toString();
    }

    private static class RequestStream extends ByteArrayOutputStream {
        private volatile boolean closed;

        @Override
        public void close() {
            closed = true;
        }
    }
}
